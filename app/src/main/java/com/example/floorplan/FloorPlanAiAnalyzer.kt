package com.example.floorplan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "FloorPlanAiAnalyzer"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_DIM = 1600

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

private val roomIdGen = AtomicLong(1L)

class FloorPlanAiAnalyzer {

    private val floorPlanSchema = Schema.obj(
        properties = mapOf(
            "buildingType" to Schema.enumeration(
                values = listOf("House", "Room", "Shop", "Roof only", "Ceiling only"),
                description = "Detected structure type"
            ),
            "dimensionsClear" to Schema.boolean(
                description = "True ONLY if numeric measurements are clearly readable on the plan; false if unclear or photo of an actual room/house without written dimensions."
            ),
            "totalLengthM" to Schema.double(
                description = "Overall outer building length in metres if explicitly written, else 0",
                nullable = true
            ),
            "totalWidthM" to Schema.double(
                description = "Overall outer building width in metres if explicitly written, else 0",
                nullable = true
            ),
            "doorCount" to Schema.integer(
                description = "Number of doors visible on the plan or photo"
            ),
            "windowCount" to Schema.integer(
                description = "Number of windows visible on the plan or photo"
            ),
            "notes" to Schema.string(
                description = "Short observation noting what was read clearly or what measurements are missing."
            ),
            "rooms" to Schema.array(
                description = "List of detected rooms. Set lengthM and widthM to 0 if not clearly written on the image.",
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Room label e.g. Bedroom 1, Lounge, Kitchen, Bathroom, Main Shop"),
                        "lengthM" to Schema.double(description = "Room length in metres (convert mm/cm/ft if clearly written). 0 if unreadable."),
                        "widthM" to Schema.double(description = "Room width in metres (convert mm/cm/ft if clearly written). 0 if unreadable.")
                    )
                )
            )
        ),
        optionalProperties = listOf("totalLengthM", "totalWidthM")
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = floorPlanSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeImage(context: Context, imageUri: Uri): Result<FloorPlanAnalysisResult> {
        return try {
            val bitmap = decodeScaledBitmap(context, imageUri)
                ?: return Result.failure(IllegalArgumentException("Could not open the selected image."))

            val promptText = """
                You are a quantity surveyor reading a floor plan, architectural drawing, hand sketch, or photo of a building/room for a Zimbabwe building materials quotation app.

                STRICT RULES:
                1. Read EVERY visible room name/label, written dimension, door symbol/count, window symbol/count, and overall length/width.
                2. Convert clearly printed millimetres (e.g. 3600 = 3.6m), centimetres (e.g. 360cm = 3.6m), or feet into metres.
                3. NEVER guess or fabricate missing dimensions! If this is a real-world photo without written dimensions OR if numbers are blurry/unreadable, set "dimensionsClear" to false and set room "lengthM" and "widthM" to 0 (and totalLengthM/totalWidthM to 0).
                4. Always still list any clearly visible rooms/spaces you see (e.g. "Main Room", "Bedroom 1", "Lounge", "Kitchen") with 0 if their size isn't written.
                5. Choose the closest buildingType: "House", "Room", "Shop", "Roof only", or "Ceiling only".
                6. Keep "notes" short (1-2 sentences) explaining what was read and whether the user needs to enter the longest wall length in metres.
            """.trimIndent()

            val multimodalPrompt = content {
                image(bitmap)
                text(promptText)
            }

            val jsonString = try {
                runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(multimodalPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }
            } finally {
                bitmap.recycle()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response. Please try a clearer photo or enter rooms manually."))
            }

            Result.success(parseResponse(jsonString))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Floor plan analysis timed out", e)
            Result.failure(Exception("AI analysis timed out. Please check your connection or enter rooms manually."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Floor plan AI analysis failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Failed to read floor plan image. You can still enter rooms manually."))
        }
    }

    private fun parseResponse(jsonString: String): FloorPlanAnalysisResult {
        val json = JSONObject(jsonString)
        val buildingType = BuildingType.fromAiValue(json.optString("buildingType", "House"))
        val dimensionsClear = json.optBoolean("dimensionsClear", false)
        val totalLen = json.optDouble("totalLengthM", 0.0).takeIf { !it.isNaN() && it > 0.0 }
        val totalWid = json.optDouble("totalWidthM", 0.0).takeIf { !it.isNaN() && it > 0.0 }
        val doors = json.optInt("doorCount", 0).coerceAtLeast(0)
        val windows = json.optInt("windowCount", 0).coerceAtLeast(0)
        val notes = json.optString("notes", "").trim()

        val roomsArr = json.optJSONArray("rooms")
        val rooms = mutableListOf<DetectedRoom>()
        if (roomsArr != null) {
            for (i in 0 until roomsArr.length()) {
                val obj = roomsArr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "Room ${i + 1}").trim().ifBlank { "Room ${i + 1}" }
                val len = obj.optDouble("lengthM", 0.0).let { if (it.isNaN() || it < 0.0) 0.0 else it }
                val wid = obj.optDouble("widthM", 0.0).let { if (it.isNaN() || it < 0.0) 0.0 else it }
                rooms.add(
                    DetectedRoom(
                        id = roomIdGen.getAndIncrement(),
                        name = name,
                        lengthM = len,
                        widthM = wid
                    )
                )
            }
        }

        // Strict honesty rule: if no positive dimensions were actually read, force dimensionsClear = false
        val hasAnyPositiveDims = rooms.any { it.lengthM > 0.0 && it.widthM > 0.0 } ||
            (totalLen != null && totalWid != null)

        return FloorPlanAnalysisResult(
            buildingType = buildingType,
            dimensionsClear = dimensionsClear && hasAnyPositiveDims,
            rooms = rooms,
            totalLengthM = totalLen,
            totalWidthM = totalWid,
            doorCount = doors,
            windowCount = windows,
            notes = notes
        )
    }

    private suspend fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                // Pass 1: measure dimensions only
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

                var sampleSize = 1
                var maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                while (maxSide / sampleSize > MAX_IMAGE_DIM * 2) {
                    sampleSize *= 2
                }

                // Pass 2: decode downsampled bitmap
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@withContext null

                val w = decoded.width
                val h = decoded.height
                val longest = maxOf(w, h)
                if (longest <= MAX_IMAGE_DIM) {
                    decoded
                } else {
                    val scale = MAX_IMAGE_DIM.toFloat() / longest.toFloat()
                    val scaled = Bitmap.createScaledBitmap(
                        decoded,
                        (w * scale).toInt().coerceAtLeast(1),
                        (h * scale).toInt().coerceAtLeast(1),
                        true
                    )
                    if (scaled != decoded) decoded.recycle()
                    scaled
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to decode floor plan bitmap", e)
                null
            }
        }

    companion object {
        fun nextRoomId(): Long = roomIdGen.getAndIncrement()
    }
}
