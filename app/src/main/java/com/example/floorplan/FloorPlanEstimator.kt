package com.example.floorplan

import com.example.data.PriceListItemEntity
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * Pure Kotlin offline quantity surveyor estimator tailored for Zimbabwe building materials.
 * Shows the exact formula and waste allowance used for every recommended item.
 */
object FloorPlanEstimator {

    private const val WALL_HEIGHT_M = 2.7
    private const val DOOR_AREA_SQM = 1.68 // 0.8m x 2.1m
    private const val WINDOW_AREA_SQM = 1.44 // 1.2m x 1.2m
    private const val ROOF_OVERHANG_FACTOR = 1.12

    // Typical Zimbabwe material coverage constants
    private const val IBR_SHEET_COVERAGE_SQM = 3.2 // 3.6m x 0.88m effective width
    private const val CEILING_BOARD_SQM = 2.88 // 2.4m x 1.2m board
    private const val BRICKS_PER_SQM = 52.0 // standard wall single-skin/115mm allowance
    private const val TILE_BOX_SQM = 1.5
    private const val PAINT_COVERAGE_SQM_PER_L = 9.0 // per coat (2 coats applied)
    private const val PRIMER_COVERAGE_SQM_PER_L = 10.0

    fun calculate(
        rooms: List<DetectedRoom>,
        buildingType: BuildingType,
        roofPitch: RoofPitch,
        doorCount: Int,
        windowCount: Int,
        selectedScopes: Set<QuoteScope>,
        priceList: List<PriceListItemEntity>,
        priceOverrides: Map<String, Double> = emptyMap()
    ): FloorPlanEstimateSummary {
        val validRooms = rooms.filter { it.lengthM > 0.0 && it.widthM > 0.0 }
        val floorArea = validRooms.sumOf { it.areaSqm }

        // Estimate wall perimeter from room geometry (shared internal walls discounted ~30%)
        val sumRoomPerimeters = validRooms.sumOf { 2.0 * (it.lengthM + it.widthM) }
        val approxOuterPerimeter = if (floorArea > 0.0) 4.0 * sqrt(floorArea) * 1.15 else 0.0
        val effectiveWallLength = if (validRooms.size <= 1) {
            sumRoomPerimeters
        } else {
            approxOuterPerimeter + (sumRoomPerimeters - approxOuterPerimeter) * 0.55
        }
        val openingsDeduction = (doorCount * DOOR_AREA_SQM) + (windowCount * WINDOW_AREA_SQM)
        val wallArea = ((effectiveWallLength * WALL_HEIGHT_M) - openingsDeduction).coerceAtLeast(0.0)

        val roofArea = if (floorArea > 0.0) floorArea * ROOF_OVERHANG_FACTOR * roofPitch.factor else 0.0

        val recommendations = mutableListOf<RecommendedMaterial>()

        if (floorArea > 0.0 || wallArea > 0.0) {
            if (QuoteScope.ROOFING in selectedScopes) {
                addRoofingMaterials(recommendations, roofArea, approxOuterPerimeter, priceList, priceOverrides)
            }
            if (QuoteScope.CEILING in selectedScopes) {
                addCeilingMaterials(recommendations, floorArea, sumRoomPerimeters, priceList, priceOverrides)
            }
            if (QuoteScope.FLOOR_TILES in selectedScopes) {
                addFloorTileMaterials(recommendations, floorArea, priceList, priceOverrides)
            }
            if (QuoteScope.WALL_BRICKS in selectedScopes && buildingType != BuildingType.ROOF_ONLY && buildingType != BuildingType.CEILING_ONLY) {
                addWallMaterials(recommendations, wallArea, floorArea, priceList, priceOverrides)
            }
            if (QuoteScope.PAINTING in selectedScopes && buildingType != BuildingType.ROOF_ONLY) {
                addPaintingMaterials(recommendations, wallArea, floorArea, selectedScopes, priceList, priceOverrides)
            }
            if (QuoteScope.CARPENTRY in selectedScopes && buildingType != BuildingType.ROOF_ONLY && buildingType != BuildingType.CEILING_ONLY) {
                addCarpentryMaterials(recommendations, validRooms, doorCount, priceList, priceOverrides)
            }
        }

        return FloorPlanEstimateSummary(
            totalFloorAreaSqm = floorArea,
            wallAreaSqm = wallArea,
            roofAreaSqm = roofArea,
            perimeterM = approxOuterPerimeter,
            recommendations = recommendations
        )
    }

    /**
     * Scales/generates sensible rooms from a user-entered longest wall length when AI couldn't read numbers.
     */
    fun generateRoomsFromLongestWall(
        longestWallM: Double,
        buildingType: BuildingType,
        existingRoomNames: List<String>
    ): List<DetectedRoom> {
        val len = longestWallM.coerceAtLeast(1.0)
        return when (buildingType) {
            BuildingType.ROOM -> listOf(
                DetectedRoom(
                    id = FloorPlanAiAnalyzer.nextRoomId(),
                    name = existingRoomNames.firstOrNull()?.ifBlank { "Room" } ?: "Room",
                    lengthM = round1(len),
                    widthM = round1((len * 0.78).coerceAtLeast(2.0))
                )
            )
            BuildingType.SHOP -> listOf(
                DetectedRoom(
                    id = FloorPlanAiAnalyzer.nextRoomId(),
                    name = existingRoomNames.firstOrNull()?.ifBlank { "Main Shop Floor" } ?: "Main Shop Floor",
                    lengthM = round1(len),
                    widthM = round1((len * 0.65).coerceAtLeast(3.0))
                )
            )
            BuildingType.ROOF_ONLY, BuildingType.CEILING_ONLY -> listOf(
                DetectedRoom(
                    id = FloorPlanAiAnalyzer.nextRoomId(),
                    name = if (buildingType == BuildingType.ROOF_ONLY) "Roof Footprint" else "Ceiling Area",
                    lengthM = round1(len),
                    widthM = round1((len * 0.72).coerceAtLeast(2.5))
                )
            )
            BuildingType.HOUSE -> {
                val width = round1((len * 0.72).coerceAtLeast(3.0))
                if (existingRoomNames.size >= 2) {
                    val totalArea = len * width
                    val perRoomArea = totalArea / existingRoomNames.size
                    val rSide = round1(sqrt(perRoomArea))
                    existingRoomNames.map { name ->
                        DetectedRoom(
                            id = FloorPlanAiAnalyzer.nextRoomId(),
                            name = name.ifBlank { "Room" },
                            lengthM = rSide,
                            widthM = rSide
                        )
                    }
                } else {
                    listOf(
                        DetectedRoom(
                            id = FloorPlanAiAnalyzer.nextRoomId(),
                            name = existingRoomNames.firstOrNull()?.ifBlank { "Main Building Footprint" }
                                ?: "Main Building Footprint",
                            lengthM = round1(len),
                            widthM = width
                        )
                    )
                }
            }
        }
    }

    private fun addRoofingMaterials(
        out: MutableList<RecommendedMaterial>,
        roofArea: Double,
        perimeter: Double,
        priceList: List<PriceListItemEntity>,
        overrides: Map<String, Double>
    ) {
        val sheetsRaw = roofArea / IBR_SHEET_COVERAGE_SQM
        val sheets = ceil(sheetsRaw * 1.10).toInt().coerceAtLeast(1)
        out.add(
            buildItem(
                id = "roof_sheets",
                scope = QuoteScope.ROOFING,
                description = "IBR Roofing Sheets (3.6m)",
                category = "Roofing Material",
                qty = sheets.toDouble(),
                unit = "sheet",
                priceList = priceList,
                searchKeywords = listOf("ibr sheet", "ibr", "asbestos sheet", "roofing sheet"),
                overrides = overrides,
                reason = "Primary roof weather covering (incl. 10% overlap & cutting waste)",
                formula = "Roof area ${fmt(roofArea)}m² ÷ ${fmt(IBR_SHEET_COVERAGE_SQM)}m² + 10% waste = $sheets sheets"
            )
        )

        val branderingM = ceil((roofArea * 1.8) * 1.10).toInt().coerceAtLeast(10)
        out.add(
            buildItem(
                id = "roof_brandering",
                scope = QuoteScope.ROOFING,
                description = "Timber brandering / purlins",
                category = "Roofing",
                qty = branderingM.toDouble(),
                unit = "metre",
                priceList = priceList,
                searchKeywords = listOf("brandering", "timber rafter", "purlin", "rafter"),
                overrides = overrides,
                reason = "Roof sheet support battens spaced across roof area (+10% waste)",
                formula = "Roof area ${fmt(roofArea)}m² × 1.8m/m² + 10% waste = $branderingM m"
            )
        )

        val nailsKg = ceil((roofArea / 12.0) * 1.10).toInt().coerceAtLeast(2)
        out.add(
            buildItem(
                id = "roof_nails",
                scope = QuoteScope.ROOFING,
                description = "Roofing nails / screws",
                category = "Roofing Material",
                qty = nailsKg.toDouble(),
                unit = "kg",
                priceList = priceList,
                searchKeywords = listOf("roofing nail", "nails", "screws"),
                overrides = overrides,
                reason = "Fasteners for securing roofing sheets to timber",
                formula = "Roof area ${fmt(roofArea)}m² ÷ 12m²/kg + 10% waste = $nailsKg kg"
            )
        )

        val ridgeLength = sqrt((roofArea / ROOF_OVERHANG_FACTOR).coerceAtLeast(1.0)) * 1.15
        val ridgeCaps = ceil((ridgeLength / 1.8) * 1.05).toInt().coerceAtLeast(1)
        out.add(
            buildItem(
                id = "roof_ridge",
                scope = QuoteScope.ROOFING,
                description = "Ridge cap",
                category = "Roofing Material",
                qty = ridgeCaps.toDouble(),
                unit = "each",
                priceList = priceList,
                searchKeywords = listOf("ridge cap", "ridge"),
                overrides = overrides,
                reason = "Seals the roof apex against rain leaks",
                formula = "Est. ridge ${fmt(ridgeLength)}m ÷ 1.8m/cap + 5% waste = $ridgeCaps pcs"
            )
        )

        val fasciaBoards = ceil((perimeter / 3.0) * 1.10).toInt().coerceAtLeast(2)
        out.add(
            buildItem(
                id = "roof_fascia",
                scope = QuoteScope.ROOFING,
                description = "Fascia boards",
                category = "Fascia Boards",
                qty = fasciaBoards.toDouble(),
                unit = "board",
                priceList = priceList,
                searchKeywords = listOf("fascia board", "fascia"),
                overrides = overrides,
                reason = "Eaves edge finishing & gutter mounting around perimeter",
                formula = "Perimeter ${fmt(perimeter)}m ÷ 3.0m/board + 10% waste = $fasciaBoards boards"
            )
        )
    }

    private fun addCeilingMaterials(
        out: MutableList<RecommendedMaterial>,
        floorArea: Double,
        roomPerimeters: Double,
        priceList: List<PriceListItemEntity>,
        overrides: Map<String, Double>
    ) {
        val boards = ceil((floorArea / CEILING_BOARD_SQM) * 1.10).toInt().coerceAtLeast(1)
        out.add(
            buildItem(
                id = "ceil_boards",
                scope = QuoteScope.CEILING,
                description = "Ceiling boards (2.4m x 1.2m)",
                category = "Ceiling",
                qty = boards.toDouble(),
                unit = "board",
                priceList = priceList,
                searchKeywords = listOf("ceiling board", "ceiling"),
                overrides = overrides,
                reason = "Covers total interior ceiling area (+10% cutting waste)",
                formula = "Floor/ceiling area ${fmt(floorArea)}m² ÷ ${fmt(CEILING_BOARD_SQM)}m² + 10% waste = $boards boards"
            )
        )

        val timberM = ceil((floorArea * 2.2) * 1.10).toInt().coerceAtLeast(10)
        out.add(
            buildItem(
                id = "ceil_brandering",
                scope = QuoteScope.CEILING,
                description = "Brandering timber (ceiling)",
                category = "Ceiling",
                qty = timberM.toDouble(),
                unit = "metre",
                priceList = priceList,
                searchKeywords = listOf("brandering"),
                overrides = overrides,
                reason = "Timber grid framing to fix ceiling boards (+10% waste)",
                formula = "Area ${fmt(floorArea)}m² × 2.2m/m² + 10% waste = $timberM m"
            )
        )

        val nailsKg = ceil((floorArea / 20.0) * 1.10).toInt().coerceAtLeast(1)
        out.add(
            buildItem(
                id = "ceil_nails",
                scope = QuoteScope.CEILING,
                description = "Ceiling nails / screws",
                category = "Ceiling",
                qty = nailsKg.toDouble(),
                unit = "kg",
                priceList = priceList,
                searchKeywords = listOf("wire nail", "ceiling nail", "nails", "screws"),
                overrides = overrides,
                reason = "Secures ceiling boards to brandering battens",
                formula = "Area ${fmt(floorArea)}m² ÷ 20m²/kg + 10% waste = $nailsKg kg"
            )
        )

        val cornice = ceil((roomPerimeters / 2.4) * 1.08).toInt().coerceAtLeast(2)
        out.add(
            buildItem(
                id = "ceil_cornice",
                scope = QuoteScope.CEILING,
                description = "Cornice (2.4m lengths)",
                category = "Ceiling",
                qty = cornice.toDouble(),
                unit = "each",
                priceList = priceList,
                searchKeywords = listOf("cornice"),
                overrides = overrides,
                reason = "Clean wall-to-ceiling edge trim",
                formula = "Room perimeters ${fmt(roomPerimeters)}m ÷ 2.4m + 8% waste = $cornice pcs"
            )
        )
    }

    private fun addFloorTileMaterials(
        out: MutableList<RecommendedMaterial>,
        floorArea: Double,
        priceList: List<PriceListItemEntity>,
        overrides: Map<String, Double>
    ) {
        val boxes = ceil((floorArea / TILE_BOX_SQM) * 1.10).toInt().coerceAtLeast(1)
        out.add(
            buildItem(
                id = "tile_boxes",
                scope = QuoteScope.FLOOR_TILES,
                description = "Floor tiles (1.5m² per box)",
                category = "Building",
                qty = boxes.toDouble(),
                unit = "bundle",
                priceList = priceList,
                searchKeywords = listOf("floor tile", "tile", "tiles"),
                overrides = overrides,
                reason = "Covers floor area with 10% allowance for cuts & spares",
                formula = "Floor area ${fmt(floorArea)}m² ÷ ${fmt(TILE_BOX_SQM)}m²/box + 10% waste = $boxes boxes"
            )
        )

        val adhesiveBags = ceil((floorArea / 4.5) * 1.10).toInt().coerceAtLeast(1)
        out.add(
            buildItem(
                id = "tile_adhesive",
                scope = QuoteScope.FLOOR_TILES,
                description = "Tile adhesive (20kg bag)",
                category = "Building",
                qty = adhesiveBags.toDouble(),
                unit = "bag",
                priceList = priceList,
                searchKeywords = listOf("tile adhesive", "adhesive"),
                overrides = overrides,
                reason = "Bonding mortar for floor tiles (~4.5m² per 20kg bag)",
                formula = "Floor area ${fmt(floorArea)}m² ÷ 4.5m²/bag + 10% waste = $adhesiveBags bags"
            )
        )

        val groutKg = ceil((floorArea / 4.0) * 1.10).toInt().coerceAtLeast(2)
        out.add(
            buildItem(
                id = "tile_grout",
                scope = QuoteScope.FLOOR_TILES,
                description = "Tile grout",
                category = "Building",
                qty = groutKg.toDouble(),
                unit = "kg",
                priceList = priceList,
                searchKeywords = listOf("grout", "tile grout"),
                overrides = overrides,
                reason = "Joint filler between floor tiles",
                formula = "Floor area ${fmt(floorArea)}m² ÷ 4.0m²/kg + 10% waste = $groutKg kg"
            )
        )
    }

    private fun addWallMaterials(
        out: MutableList<RecommendedMaterial>,
        wallArea: Double,
        floorArea: Double,
        priceList: List<PriceListItemEntity>,
        overrides: Map<String, Double>
    ) {
        val bricks = ceil((wallArea * BRICKS_PER_SQM) * 1.08).toInt().coerceAtLeast(50)
        out.add(
            buildItem(
                id = "wall_bricks",
                scope = QuoteScope.WALL_BRICKS,
                description = "Common / building bricks",
                category = "Building",
                qty = bricks.toDouble(),
                unit = "each",
                priceList = priceList,
                searchKeywords = listOf("brick"),
                overrides = overrides,
                reason = "Estimated masonry bricks after door/window deductions (+8% breakage)",
                formula = "Wall area ${fmt(wallArea)}m² × ${fmt(BRICKS_PER_SQM)} bricks/m² + 8% waste = $bricks bricks"
            )
        )

        val cementBags = ceil((wallArea * 0.35 + floorArea * 0.25) * 1.10).toInt().coerceAtLeast(2)
        out.add(
            buildItem(
                id = "wall_cement",
                scope = QuoteScope.WALL_BRICKS,
                description = "Cement (50kg bags)",
                category = "Building",
                qty = cementBags.toDouble(),
                unit = "bag",
                priceList = priceList,
                searchKeywords = listOf("cement"),
                overrides = overrides,
                reason = "Brick mortar, plastering & basic floor screed allowance",
                formula = "(Wall ${fmt(wallArea)}m² × 0.35 + Floor ${fmt(floorArea)}m² × 0.25) + 10% waste = $cementBags bags"
            )
        )

        val pitSandLoads = ceil((wallArea / 38.0) * 1.10).toInt().coerceAtLeast(1)
        out.add(
            buildItem(
                id = "wall_pit_sand",
                scope = QuoteScope.WALL_BRICKS,
                description = "Pit sand",
                category = "Building",
                qty = pitSandLoads.toDouble(),
                unit = "load",
                priceList = priceList,
                searchKeywords = listOf("pit sand"),
                overrides = overrides,
                reason = "Bricklaying & plastering mortar sand",
                formula = "Wall area ${fmt(wallArea)}m² ÷ 38m²/load + 10% waste = $pitSandLoads loads"
            )
        )

        val riverSandLoads = ceil(((wallArea + floorArea) / 60.0) * 1.10).toInt().coerceAtLeast(1)
        out.add(
            buildItem(
                id = "wall_river_sand",
                scope = QuoteScope.WALL_BRICKS,
                description = "River sand",
                category = "Building",
                qty = riverSandLoads.toDouble(),
                unit = "load",
                priceList = priceList,
                searchKeywords = listOf("river sand"),
                overrides = overrides,
                reason = "Concrete work, screed & smooth plaster mix",
                formula = "(Wall + Floor ${fmt(wallArea + floorArea)}m²) ÷ 60m²/load + 10% waste = $riverSandLoads loads"
            )
        )

        val stoneLoads = ceil((floorArea / 50.0) * 1.10).toInt().coerceAtLeast(1)
        out.add(
            buildItem(
                id = "wall_stones",
                scope = QuoteScope.WALL_BRICKS,
                description = "3/4\" Quarry stones",
                category = "Building",
                qty = stoneLoads.toDouble(),
                unit = "load",
                priceList = priceList,
                searchKeywords = listOf("stone", "quarry"),
                overrides = overrides,
                reason = "Concrete slab / lintel / foundation aggregate",
                formula = "Floor area ${fmt(floorArea)}m² ÷ 50m²/load + 10% waste = $stoneLoads loads"
            )
        )
    }

    private fun addPaintingMaterials(
        out: MutableList<RecommendedMaterial>,
        wallArea: Double,
        floorArea: Double,
        selectedScopes: Set<QuoteScope>,
        priceList: List<PriceListItemEntity>,
        overrides: Map<String, Double>
    ) {
        val paintableArea = (wallArea * 1.6) + if (QuoteScope.CEILING in selectedScopes) floorArea else 0.0
        val paintLitres = ceil(((paintableArea * 2.0) / PAINT_COVERAGE_SQM_PER_L) * 1.10).toInt().coerceAtLeast(5)
        out.add(
            buildItem(
                id = "paint_main",
                scope = QuoteScope.PAINTING,
                description = "Interior / Exterior wall paint (2 coats)",
                category = "Other",
                qty = paintLitres.toDouble(),
                unit = "each",
                priceList = priceList,
                searchKeywords = listOf("wall paint", "pva paint", "paint"),
                overrides = overrides,
                reason = "2-coat finish across walls (litres)",
                formula = "(${fmt(paintableArea)}m² × 2 coats ÷ 9m²/L) + 10% waste = $paintLitres L"
            )
        )

        val primerLitres = ceil((paintableArea / PRIMER_COVERAGE_SQM_PER_L) * 1.08).toInt().coerceAtLeast(5)
        out.add(
            buildItem(
                id = "paint_primer",
                scope = QuoteScope.PAINTING,
                description = "Primer / Undercoat (litres)",
                category = "Other",
                qty = primerLitres.toDouble(),
                unit = "each",
                priceList = priceList,
                searchKeywords = listOf("primer", "undercoat"),
                overrides = overrides,
                reason = "Seals plastered walls before topcoat paint",
                formula = "${fmt(paintableArea)}m² ÷ 10m²/L + 8% waste = $primerLitres L"
            )
        )
    }

    private fun addCarpentryMaterials(
        out: MutableList<RecommendedMaterial>,
        rooms: List<DetectedRoom>,
        doorCount: Int,
        priceList: List<PriceListItemEntity>,
        overrides: Map<String, Double>
    ) {
        val doors = doorCount.coerceAtLeast(rooms.size.coerceAtLeast(1))
        out.add(
            buildItem(
                id = "carp_doors",
                scope = QuoteScope.CARPENTRY,
                description = "Interior door & timber frame",
                category = "Carpentry",
                qty = doors.toDouble(),
                unit = "each",
                priceList = priceList,
                searchKeywords = listOf("door frame", "wooden door", "door"),
                overrides = overrides,
                reason = "Detected doors/rooms needing timber door units",
                formula = "Count = $doors door unit${if (doors == 1) "" else "s"} (from plan/room count)"
            )
        )

        val bedroomCount = rooms.count {
            val n = it.name.lowercase()
            "bed" in n || "room" in n || "master" in n
        }.coerceAtLeast(1)
        out.add(
            buildItem(
                id = "carp_wardrobes",
                scope = QuoteScope.CARPENTRY,
                description = "Custom carpentry design / built-in wardrobe",
                category = "Carpentry",
                qty = bedroomCount.toDouble(),
                unit = "each",
                priceList = priceList,
                searchKeywords = listOf("custom carpentry", "wardrobe", "carpentry"),
                overrides = overrides,
                reason = "Estimated built-in wardrobe / cabinetry per bedroom or room",
                formula = "$bedroomCount bedroom/room unit${if (bedroomCount == 1) "" else "s"}"
            )
        )
    }

    private fun buildItem(
        id: String,
        scope: QuoteScope,
        description: String,
        category: String,
        qty: Double,
        unit: String,
        priceList: List<PriceListItemEntity>,
        searchKeywords: List<String>,
        overrides: Map<String, Double>,
        reason: String,
        formula: String
    ): RecommendedMaterial {
        val matched = searchKeywords.firstNotNullOfOrNull { kw ->
            priceList.firstOrNull { item ->
                item.name.lowercase().contains(kw)
            }
        }
        val overridePrice = overrides[id]
        val finalPrice = overridePrice ?: matched?.defaultPrice ?: 0.0
        val finalUnit = matched?.unit?.ifBlank { unit } ?: unit
        return RecommendedMaterial(
            id = id,
            scope = scope,
            description = matched?.name ?: description,
            category = matched?.category ?: category,
            quantity = qty,
            unit = finalUnit,
            unitPrice = finalPrice,
            needsPrice = finalPrice <= 0.0,
            reason = reason,
            formula = formula
        )
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.1f", v)
    private fun round1(v: Double): Double = kotlin.math.round(v * 10.0) / 10.0
}
