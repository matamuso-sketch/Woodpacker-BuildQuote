package com.example.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Architecture
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.R
import com.example.data.PriceListItemEntity
import kotlinx.coroutines.launch
import com.example.floorplan.BuildingType
import com.example.floorplan.DetectedRoom
import com.example.floorplan.FloorPlanAiAnalyzer
import com.example.floorplan.FloorPlanEstimator
import com.example.floorplan.QuoteScope
import com.example.floorplan.RecommendedMaterial
import com.example.floorplan.RoofPitch
import com.example.ui.FloorPlanUiState
import com.example.ui.components.LabeledFormSection
import com.example.ui.components.SectionHeader
import com.example.ui.components.adaptiveHorizontalPadding
import com.example.ui.components.rememberIsImeVisible
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MonoAmountLarge
import com.example.ui.theme.MonoAmountMedium
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.WoodpeckerRed
import com.example.ui.theme.WoodpeckerRedBg
import com.example.util.Formatters
import java.io.File
import java.util.Locale

private data class EditableRoomRow(
    val id: Long,
    val name: String,
    val lengthText: String,
    val widthText: String
) {
    val lengthM: Double get() = lengthText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val widthM: Double get() = widthText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val areaSqm: Double get() = lengthM * widthM
    fun toDetectedRoom(): DetectedRoom = DetectedRoom(id, name.ifBlank { "Room" }, lengthM, widthM)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FloorPlanScreen(
    priceList: List<PriceListItemEntity>,
    isOnline: Boolean,
    analysisState: FloorPlanUiState,
    onBack: () -> Unit,
    onAnalyzePhoto: (Uri) -> Unit,
    onClearAnalysis: () -> Unit,
    onCreateQuotation: (
        photoUri: Uri?,
        recommendations: List<RecommendedMaterial>,
        summaryNotes: String
    ) -> Unit,
    onMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var photoHelperMessage by remember { mutableStateOf<String?>(null) }

    var buildingType by remember { mutableStateOf(BuildingType.HOUSE) }
    var roofPitch by remember { mutableStateOf(RoofPitch.LOW) }
    var doorCount by remember { mutableIntStateOf(2) }
    var windowCount by remember { mutableIntStateOf(4) }

    var showLongestWallPrompt by remember { mutableStateOf(false) }
    var longestWallText by remember { mutableStateOf("") }
    var analysisNotes by remember { mutableStateOf("") }

    var rooms by remember {
        mutableStateOf(
            listOf(
                EditableRoomRow(FloorPlanAiAnalyzer.nextRoomId(), "Lounge", "", ""),
                EditableRoomRow(FloorPlanAiAnalyzer.nextRoomId(), "Bedroom 1", "", "")
            )
        )
    }

    var selectedScopes by remember {
        mutableStateOf(setOf(QuoteScope.ROOFING, QuoteScope.CEILING))
    }

    val priceOverridesText = remember { mutableStateMapOf<String, String>() }

    // Apply AI result when received
    LaunchedEffect(analysisState) {
        if (analysisState is FloorPlanUiState.Success) {
            val res = analysisState.result
            buildingType = res.buildingType
            doorCount = res.doorCount.coerceAtLeast(0)
            windowCount = res.windowCount.coerceAtLeast(0)
            analysisNotes = res.notes

            if (res.rooms.isNotEmpty()) {
                rooms = res.rooms.map { r ->
                    EditableRoomRow(
                        id = r.id,
                        name = r.name,
                        lengthText = if (r.lengthM > 0.0) fmtNumInput(r.lengthM) else "",
                        widthText = if (r.widthM > 0.0) fmtNumInput(r.widthM) else ""
                    )
                }
            } else if (res.totalLengthM != null && res.totalWidthM != null) {
                rooms = listOf(
                    EditableRoomRow(
                        id = FloorPlanAiAnalyzer.nextRoomId(),
                        name = "Main Footprint",
                        lengthText = fmtNumInput(res.totalLengthM),
                        widthText = fmtNumInput(res.totalWidthM)
                    )
                )
            }

            if (!res.dimensionsClear) {
                showLongestWallPrompt = true
                if (res.totalLengthM != null && res.totalLengthM > 0.0) {
                    longestWallText = fmtNumInput(res.totalLengthM)
                }
            } else {
                showLongestWallPrompt = false
            }

            // Suggest appropriate scopes based on building type
            selectedScopes = when (res.buildingType) {
                BuildingType.ROOF_ONLY -> setOf(QuoteScope.ROOFING)
                BuildingType.CEILING_ONLY -> setOf(QuoteScope.CEILING)
                else -> selectedScopes.ifEmpty { setOf(QuoteScope.ROOFING, QuoteScope.CEILING) }
            }
        }
    }

    val noPhotosMessage = "No photos found. Take photo, use sample, or enter rooms manually."

    val getContentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri
            photoHelperMessage = null
            onClearAnalysis()
        } else {
            photoHelperMessage = noPhotosMessage
            onMessage(noPhotosMessage)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri
            photoHelperMessage = null
            onClearAnalysis()
        } else {
            photoHelperMessage = noPhotosMessage
            onMessage(noPhotosMessage)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        if (success && captured != null) {
            selectedPhotoUri = captured
            photoHelperMessage = null
            onClearAnalysis()
        } else if (!success && selectedPhotoUri == null) {
            photoHelperMessage = "Camera closed without taking a photo. Upload a photo, use sample, or enter rooms manually."
        }
    }

    fun launchCameraNow() {
        val uri = createTempCameraUri(context)
        if (uri == null) {
            val msg = "Could not open camera. Upload a photo, use sample, or enter rooms manually."
            photoHelperMessage = msg
            onMessage(msg)
            return
        }
        pendingCameraUri = uri
        try {
            takePictureLauncher.launch(uri)
        } catch (_: ActivityNotFoundException) {
            val msg = "No camera app found. Upload a photo, use sample, or enter rooms manually."
            photoHelperMessage = msg
            onMessage(msg)
        } catch (_: Exception) {
            val msg = "Could not open camera. Upload a photo, use sample, or enter rooms manually."
            photoHelperMessage = msg
            onMessage(msg)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraNow()
        } else {
            val msg = "Camera permission denied. Upload a photo, use sample, or enter rooms manually."
            photoHelperMessage = msg
            onMessage(msg)
        }
    }

    fun onTakePhotoClick() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraNow()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun onUploadPhotoClick() {
        try {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: ActivityNotFoundException) {
            try {
                getContentFallbackLauncher.launch("image/*")
            } catch (_: Exception) {
                photoHelperMessage = noPhotosMessage
                onMessage(noPhotosMessage)
            }
        } catch (_: Exception) {
            photoHelperMessage = noPhotosMessage
            onMessage(noPhotosMessage)
        }
    }

    fun onUseSampleFloorPlan() {
        val sampleUri = createSampleFloorPlanUri(context)
        if (sampleUri == null) {
            val msg = "Could not load sample floor plan. Enter rooms manually below."
            photoHelperMessage = msg
            onMessage(msg)
            return
        }
        selectedPhotoUri = sampleUri
        photoHelperMessage = null
        onClearAnalysis()
        if (isOnline) {
            onAnalyzePhoto(sampleUri)
        } else {
            val msg = "Sample floor plan loaded. AI photo reading needs internet — enter rooms manually below to quote offline."
            photoHelperMessage = msg
            onMessage(msg)
        }
    }

    val numericOverrides = remember(priceOverridesText.toMap()) {
        priceOverridesText.mapNotNull { (k, v) ->
            val parsed = v.toDoubleOrNull()
            if (parsed != null && parsed >= 0.0) k to parsed else null
        }.toMap()
    }

    val detectedRooms = remember(rooms) { rooms.map { it.toDetectedRoom() } }

    val estimate = remember(
        detectedRooms,
        buildingType,
        roofPitch,
        doorCount,
        windowCount,
        selectedScopes,
        priceList,
        numericOverrides
    ) {
        FloorPlanEstimator.calculate(
            rooms = detectedRooms,
            buildingType = buildingType,
            roofPitch = roofPitch,
            doorCount = doorCount,
            windowCount = windowCount,
            selectedScopes = selectedScopes,
            priceList = priceList,
            priceOverrides = numericOverrides
        )
    }

    val estimatedTotalUsd = remember(estimate.recommendations) {
        estimate.recommendations.sumOf { it.lineTotal }
    }
    val missingPriceCount = remember(estimate.recommendations) {
        estimate.recommendations.count { it.needsPrice }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Architecture,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Quote from Floor Plan",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("floor_plan_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                tonalElevation = 2.dp
            ) {
                val isImeVisible = rememberIsImeVisible()
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = if (isImeVisible) 8.dp else 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.padding(end = 8.dp)) {
                            Text(
                                text = "EST. MATERIALS TOTAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.money(estimatedTotalUsd),
                                style = MonoAmountLarge,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                            if (missingPriceCount > 0) {
                                Text(
                                    text = "$missingPriceCount item${if (missingPriceCount == 1) "" else "s"} need price",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WoodpeckerRed
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (estimate.recommendations.isEmpty()) {
                                    onMessage("Enter at least one room dimension and select what to quote")
                                } else {
                                    val summaryNotes = buildString {
                                        append("Floor plan estimate (${buildingType.label}, ${roofPitch.label}). ")
                                        append("Floor: ${fmt1(estimate.totalFloorAreaSqm)}m², ")
                                        append("Walls: ${fmt1(estimate.wallAreaSqm)}m², ")
                                        append("Roof: ${fmt1(estimate.roofAreaSqm)}m².\n")
                                        append("AI estimate only. Confirm measurements on site before buying materials.")
                                    }
                                    onCreateQuotation(
                                        selectedPhotoUri,
                                        estimate.recommendations,
                                        summaryNotes
                                    )
                                }
                            },
                            enabled = estimate.recommendations.isNotEmpty(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("floor_plan_create_quote_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            )
                        ) {
                            Text(
                                text = "Create Quotation",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            val horizontalPadding = adaptiveHorizontalPadding(maxWidth)
            val isNarrow = maxWidth < 380.dp

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 900.dp),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = 8.dp,
                    bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Mandatory Accuracy Warning Banner
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "AI estimate only. Confirm measurements on site before buying materials.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF78350F)
                            )
                        }
                    }
                }

                // Step 1: Photo Upload / Camera Capture Card
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SectionHeader(
                                title = "1. Floor Plan or Room Photo",
                                subtitle = "Take a photo or upload a house plan, sketch, or room photo"
                            )

                            if (selectedPhotoUri != null) {
                                AsyncImage(
                                    model = selectedPhotoUri,
                                    contentDescription = "Selected floor plan photo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(4f / 3f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                )
                            } else {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 104.dp)
                                        .clickable { onUploadPhotoClick() },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 20.dp),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Architecture,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "No photo selected yet. Take a photo, upload a plan, try the sample, or enter rooms manually.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }

                            if (isNarrow) {
                                OutlinedButton(
                                    onClick = ::onTakePhotoClick,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("floor_plan_take_photo_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Take Photo", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = ::onUploadPhotoClick,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("floor_plan_upload_photo_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Upload Photo", maxLines = 1)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = ::onTakePhotoClick,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 50.dp)
                                            .testTag("floor_plan_take_photo_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Take Photo", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = ::onUploadPhotoClick,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 50.dp)
                                            .testTag("floor_plan_upload_photo_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Upload Photo", maxLines = 1)
                                    }
                                }
                            }

                            // Built-in labelled sample house floor plan for quick testing / trying AI detection
                            Button(
                                onClick = ::onUseSampleFloorPlan,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("floor_plan_use_sample_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            ) {
                                Icon(Icons.Outlined.Architecture, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Use Sample Floor Plan",
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }

                            // Clearly visible offline-friendly manual entry button (no photo needed)
                            OutlinedButton(
                                onClick = {
                                    photoHelperMessage = null
                                    scope.launch {
                                        listState.animateScrollToItem(3)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("floor_plan_enter_manual_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EditNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Enter Rooms Manually",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }

                            // Inline feedback when photo picker is empty/cancelled or camera denied
                            photoHelperMessage?.let { hint ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Info,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = hint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            // Offline notice or AI analyze trigger
                            if (!isOnline) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CloudOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "AI photo reading needs internet. Enter rooms manually below — calculations work offline!",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (selectedPhotoUri != null) {
                                val isAnalyzing = analysisState is FloorPlanUiState.Analyzing
                                Button(
                                    onClick = {
                                        if (!isOnline) {
                                            onMessage("Offline — AI photo reading needs internet. Enter rooms manually below.")
                                        } else {
                                            selectedPhotoUri?.let(onAnalyzePhoto)
                                        }
                                    },
                                    enabled = !isAnalyzing && isOnline,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("floor_plan_analyze_ai_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    if (isAnalyzing) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Reading Floor Plan with AI…")
                                    } else {
                                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Read Plan with AI")
                                    }
                                }
                            }

                            if (analysisState is FloorPlanUiState.Error) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = WoodpeckerRedBg,
                                    border = BorderStroke(1.dp, WoodpeckerRed.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "${analysisState.message}\nYou can still enter rooms manually below.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WoodpeckerRed,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            if (analysisNotes.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                ) {
                                    Text(
                                        text = "AI Note: $analysisNotes",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Missing Dimensions / Longest Wall Scale Helper (Shown when AI says unclear OR manually opened)
                item {
                    if (showLongestWallPrompt) {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                            ),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Straighten,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Dimensions unclear — never guessed",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Enter longest wall length in metres and pick building type.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = longestWallText,
                                    onValueChange = { longestWallText = sanitizeDec(it) },
                                    label = { Text("Enter longest wall length in metres") },
                                    placeholder = { Text("e.g. 12.0") },
                                    suffix = { Text("m") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("floor_plan_longest_wall_input")
                                )

                                Text(
                                    text = "Building Type",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    BuildingType.entries.forEach { type ->
                                        FilterChip(
                                            selected = buildingType == type,
                                            onClick = { buildingType = type },
                                            label = { Text(type.label) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        val longest = longestWallText.toDoubleOrNull()
                                        if (longest == null || longest <= 0.0) {
                                            onMessage("Enter a valid wall length in metres")
                                        } else {
                                            val generated = FloorPlanEstimator.generateRoomsFromLongestWall(
                                                longestWallM = longest,
                                                buildingType = buildingType,
                                                existingRoomNames = rooms.map { it.name }
                                            )
                                            rooms = generated.map { r ->
                                                EditableRoomRow(
                                                    id = r.id,
                                                    name = r.name,
                                                    lengthText = fmtNumInput(r.lengthM),
                                                    widthText = fmtNumInput(r.widthM)
                                                )
                                            }
                                            showLongestWallPrompt = false
                                            onMessage("Estimated room sizes from ${fmt1(longest)}m wall — review & edit below")
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("floor_plan_generate_rooms_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Generate Rooms")
                                }
                            }
                        }
                    } else {
                        TextButton(
                            onClick = { showLongestWallPrompt = true },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Straighten, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Don't have room sizes? Estimate from longest wall length")
                        }
                    }
                }

                // Step 2: Editable Rooms Table + Building Type + Doors/Windows
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SectionHeader(
                                title = "2. Rooms & Dimensions",
                                subtitle = "Edit, add, or delete rooms (metres)",
                                trailing = {
                                    OutlinedButton(
                                        onClick = {
                                            rooms = rooms + EditableRoomRow(
                                                id = FloorPlanAiAnalyzer.nextRoomId(),
                                                name = "Room ${rooms.size + 1}",
                                                lengthText = "",
                                                widthText = ""
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("floor_plan_add_room_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Add")
                                    }
                                }
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BuildingType.entries.forEach { type ->
                                    FilterChip(
                                        selected = buildingType == type,
                                        onClick = { buildingType = type },
                                        label = { Text(type.label) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            }

                            rooms.forEachIndexed { idx, row ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            MaterialTheme.colorScheme.surfaceContainerLow,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = row.name,
                                            onValueChange = { next ->
                                                rooms = rooms.toMutableList().apply { set(idx, row.copy(name = next)) }
                                            },
                                            label = { Text("Room name") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                if (rooms.size > 1) {
                                                    rooms = rooms.toMutableList().apply { removeAt(idx) }
                                                } else {
                                                    rooms = listOf(row.copy(lengthText = "", widthText = ""))
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = "Delete room",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        itemVerticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = row.lengthText,
                                            onValueChange = { next ->
                                                rooms = rooms.toMutableList().apply {
                                                    set(idx, row.copy(lengthText = sanitizeDec(next)))
                                                }
                                            },
                                            label = { Text("Length (m)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .widthIn(min = 104.dp)
                                                .heightIn(min = 52.dp)
                                        )
                                        OutlinedTextField(
                                            value = row.widthText,
                                            onValueChange = { next ->
                                                rooms = rooms.toMutableList().apply {
                                                    set(idx, row.copy(widthText = sanitizeDec(next)))
                                                }
                                            },
                                            label = { Text("Width (m)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .widthIn(min = 104.dp)
                                                .heightIn(min = 52.dp)
                                        )
                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            modifier = Modifier.widthIn(min = 64.dp)
                                        ) {
                                            Text(
                                                text = "Area",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "${fmt1(row.areaSqm)} m²",
                                                style = MonoAmountSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (row.areaSqm > 0.0) MaterialTheme.colorScheme.primary else WoodpeckerRed
                                            )
                                        }
                                    }
                                }
                            }

                            // Doors & Windows Steppers
                            if (isNarrow) {
                                CountStepperBox(
                                    label = "Doors",
                                    count = doorCount,
                                    onDecrement = { if (doorCount > 0) doorCount-- },
                                    onIncrement = { doorCount++ },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                CountStepperBox(
                                    label = "Windows",
                                    count = windowCount,
                                    onDecrement = { if (windowCount > 0) windowCount-- },
                                    onIncrement = { windowCount++ },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CountStepperBox(
                                        label = "Doors",
                                        count = doorCount,
                                        onDecrement = { if (doorCount > 0) doorCount-- },
                                        onIncrement = { doorCount++ },
                                        modifier = Modifier.weight(1f)
                                    )
                                    CountStepperBox(
                                        label = "Windows",
                                        count = windowCount,
                                        onDecrement = { if (windowCount > 0) windowCount-- },
                                        onIncrement = { windowCount++ },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Step 3: Calculated Areas & Roof Pitch Selector
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SectionHeader(
                                title = "3. Calculated Areas & Roof Pitch",
                                subtitle = "Updates automatically as you edit rooms"
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AreaMetricTile(
                                    label = "Floor Area",
                                    value = "${fmt1(estimate.totalFloorAreaSqm)} m²",
                                    modifier = Modifier.weight(1f).widthIn(min = 92.dp)
                                )
                                AreaMetricTile(
                                    label = "Wall Area",
                                    value = "${fmt1(estimate.wallAreaSqm)} m²",
                                    modifier = Modifier.weight(1f).widthIn(min = 92.dp)
                                )
                                AreaMetricTile(
                                    label = "Roof Area",
                                    value = "${fmt1(estimate.roofAreaSqm)} m²",
                                    modifier = Modifier.weight(1f).widthIn(min = 92.dp)
                                )
                            }

                            Text(
                                text = "Roof Pitch",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                RoofPitch.entries.forEach { pitch ->
                                    FilterChip(
                                        selected = roofPitch == pitch,
                                        onClick = { roofPitch = pitch },
                                        label = { Text("${pitch.label}") },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("floor_plan_pitch_${pitch.name.lowercase()}"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                        )
                                    )
                                }
                            }
                            Text(
                                text = "${roofPitch.label}: ${roofPitch.description} (+12% overhang allowance)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Step 4: What to Quote Checkboxes
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SectionHeader(
                                title = "4. What do you want quoted?",
                                subtitle = "Tick one or more work sections"
                            )
                            val allSelected = selectedScopes.size == QuoteScope.entries.size
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = allSelected,
                                    onClick = {
                                        selectedScopes = if (allSelected) {
                                            emptySet()
                                        } else {
                                            QuoteScope.entries.toSet()
                                        }
                                    },
                                    leadingIcon = if (allSelected) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    label = { Text("All") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("floor_plan_scope_all"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                                QuoteScope.entries.forEach { scopeItem ->
                                    val selected = scopeItem in selectedScopes
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            selectedScopes = if (selected) {
                                                selectedScopes - scopeItem
                                            } else {
                                                selectedScopes + scopeItem
                                            }
                                        },
                                        leadingIcon = if (selected) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        label = { Text(scopeItem.label) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("floor_plan_scope_${scopeItem.name.lowercase()}"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Step 5: Recommended Materials List with Formulas & Inline Price Edit
                item {
                    SectionHeader(
                        title = "5. Recommended Materials (${estimate.recommendations.size})",
                        subtitle = "Matched to your saved price list. Edit missing prices inline."
                    )
                }

                if (estimate.recommendations.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "Enter room length & width above and tick at least one section to see material quantities and formulas.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(estimate.recommendations.size, key = { estimate.recommendations[it].id }) { idx ->
                        val mat = estimate.recommendations[idx]
                        val priceText = priceOverridesText[mat.id] ?: if (mat.unitPrice > 0.0) {
                            fmtPriceInput(mat.unitPrice)
                        } else {
                            ""
                        }
                        MaterialRecommendationCard(
                            material = mat,
                            priceText = priceText,
                            onPriceTextChange = { next ->
                                priceOverridesText[mat.id] = sanitizeDec(next)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CountStepperBox(
    label: String,
    count: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onDecrement) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", modifier = Modifier.size(18.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = count.toString(),
                    style = MonoAmountSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            IconButton(onClick = onIncrement) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase $label", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun AreaMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MonoAmountSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MaterialRecommendationCard(
    material: RecommendedMaterial,
    priceText: String,
    onPriceTextChange: (String) -> Unit
) {
    val borderColor = if (material.needsPrice) WoodpeckerRed else MaterialTheme.colorScheme.outlineVariant
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (material.needsPrice) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = material.description,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${material.scope.label} • ${Formatters.quantity(material.quantity)} ${material.unit}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = Formatters.money(material.lineTotal),
                    style = MonoAmountMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (material.needsPrice) WoodpeckerRed else MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = material.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Exact formula strip
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Text(
                    text = material.formula,
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = onPriceTextChange,
                    label = {
                        Text(
                            if (material.needsPrice) "Enter price (USD)" else "Unit price (USD)"
                        )
                    },
                    prefix = { Text("$") },
                    placeholder = { Text("0.00") },
                    isError = material.needsPrice,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                if (material.needsPrice) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = WoodpeckerRedBg
                    ) {
                        Text(
                            text = "Enter price",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = WoodpeckerRed,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    Text(
                        text = "/ ${material.unit}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun createTempCameraUri(context: Context): Uri? {
    return try {
        val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
        val file = File(dir, "plan_${System.currentTimeMillis()}.jpg")
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (_: Exception) {
        null
    }
}

private fun createSampleFloorPlanUri(context: Context): Uri? {
    return try {
        val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
        val file = File(dir, "sample_house_floor_plan.png")
        context.resources.openRawResource(R.drawable.img_sample_floor_plan).use { input ->
            file.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (_: Exception) {
        null
    }
}

private fun sanitizeDec(raw: String): String {
    val filtered = raw.filter { it.isDigit() || it == '.' }
    val dot = filtered.indexOf('.')
    return if (dot >= 0) {
        filtered.substring(0, dot + 1) + filtered.substring(dot + 1).replace(".", "").take(2)
    } else {
        filtered
    }
}

private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)

private fun fmtNumInput(v: Double): String =
    if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.1f", v)

private fun fmtPriceInput(v: Double): String =
    if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.2f", v)
