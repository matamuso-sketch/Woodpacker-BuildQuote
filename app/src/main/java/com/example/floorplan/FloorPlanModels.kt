package com.example.floorplan

enum class BuildingType(val label: String) {
    HOUSE("House"),
    ROOM("Room"),
    SHOP("Shop"),
    ROOF_ONLY("Roof only"),
    CEILING_ONLY("Ceiling only");

    companion object {
        fun fromAiValue(raw: String?): BuildingType {
            val norm = raw?.trim()?.lowercase().orEmpty()
            return when {
                "roof" in norm -> ROOF_ONLY
                "ceiling" in norm -> CEILING_ONLY
                "shop" in norm || "store" in norm || "commercial" in norm -> SHOP
                "room" in norm && "house" !in norm -> ROOM
                else -> HOUSE
            }
        }
    }
}

enum class RoofPitch(val label: String, val factor: Double, val description: String) {
    FLAT("Flat", 1.05, "5% slope allowance"),
    LOW("Low pitch", 1.15, "15% gable/hip slope"),
    HIGH("High pitch", 1.32, "32% steep roof slope")
}

enum class QuoteScope(val label: String) {
    ROOFING("Roofing"),
    CEILING("Ceiling"),
    FLOOR_TILES("Floor tiles"),
    WALL_BRICKS("Wall bricks/plaster"),
    PAINTING("Painting"),
    CARPENTRY("Carpentry/wardrobes")
}

data class DetectedRoom(
    val id: Long,
    val name: String,
    val lengthM: Double,
    val widthM: Double
) {
    val areaSqm: Double
        get() = (lengthM.coerceAtLeast(0.0) * widthM.coerceAtLeast(0.0))
}

data class FloorPlanAnalysisResult(
    val buildingType: BuildingType,
    val dimensionsClear: Boolean,
    val rooms: List<DetectedRoom>,
    val totalLengthM: Double?,
    val totalWidthM: Double?,
    val doorCount: Int,
    val windowCount: Int,
    val notes: String
)

data class RecommendedMaterial(
    val id: String,
    val scope: QuoteScope,
    val description: String,
    val category: String,
    val quantity: Double,
    val unit: String,
    val unitPrice: Double,
    val needsPrice: Boolean,
    val reason: String,
    val formula: String
) {
    val lineTotal: Double
        get() = (quantity * unitPrice).coerceAtLeast(0.0)
}

data class FloorPlanEstimateSummary(
    val totalFloorAreaSqm: Double,
    val wallAreaSqm: Double,
    val roofAreaSqm: Double,
    val perimeterM: Double,
    val recommendations: List<RecommendedMaterial>
)
