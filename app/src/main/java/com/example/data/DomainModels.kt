package com.example.data

enum class QuotationStatus(val label: String) {
    DRAFT("Draft"),
    SENT("Sent"),
    ACCEPTED("Accepted"),
    REJECTED("Rejected");

    companion object {
        fun fromStored(value: String): QuotationStatus =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: DRAFT
    }
}

object QuotationConstants {
    val CATEGORIES: List<String> = listOf(
        "Carpentry",
        "Roofing",
        "Ceiling",
        "Building",
        "Roofing Material",
        "Fascia Boards",
        "Coffins",
        "Other"
    )

    val UNITS: List<String> = listOf(
        "each",
        "bag",
        "load",
        "metre",
        "sheet",
        "board",
        "bundle",
        "kg",
        "trip"
    )

    const val DEFAULT_TERMS =
        "1. Prices are quoted in USD and valid until the date stated above.\n" +
        "2. 50% deposit required to confirm order; balance due on delivery or collection.\n" +
        "3. Delivery timeframe depends on stock availability and site access.\n" +
        "4. Goods remain the property of the business until paid in full."

    fun preloadedPriceList(): List<PriceListItemEntity> = listOf(
        PriceListItemEntity(name = "Pit sand", category = "Building", unit = "load", defaultPrice = 65.0, isPreloaded = true),
        PriceListItemEntity(name = "River sand", category = "Building", unit = "load", defaultPrice = 75.0, isPreloaded = true),
        PriceListItemEntity(name = "3/4\" Quarry stones", category = "Building", unit = "load", defaultPrice = 110.0, isPreloaded = true),
        PriceListItemEntity(name = "Common bricks (per 1000)", category = "Building", unit = "load", defaultPrice = 95.0, isPreloaded = true),
        PriceListItemEntity(name = "Cement (PC15 / 50kg)", category = "Building", unit = "bag", defaultPrice = 11.5, isPreloaded = true),
        PriceListItemEntity(name = "IBR sheets (3.6m, 0.4mm)", category = "Roofing Material", unit = "sheet", defaultPrice = 22.0, isPreloaded = true),
        PriceListItemEntity(name = "IBR sheets (4.2m, 0.4mm)", category = "Roofing Material", unit = "sheet", defaultPrice = 26.0, isPreloaded = true),
        PriceListItemEntity(name = "Asbestos sheets (3.0m)", category = "Roofing Material", unit = "sheet", defaultPrice = 18.5, isPreloaded = true),
        PriceListItemEntity(name = "Ridge cap (Galvanized)", category = "Roofing", unit = "each", defaultPrice = 6.5, isPreloaded = true),
        PriceListItemEntity(name = "Roofing trusses fabrication", category = "Roofing", unit = "each", defaultPrice = 38.0, isPreloaded = true),
        PriceListItemEntity(name = "Fascia boards (3.6m)", category = "Fascia Boards", unit = "board", defaultPrice = 14.0, isPreloaded = true),
        PriceListItemEntity(name = "Ceiling boards (1.2×2.4m)", category = "Ceiling", unit = "board", defaultPrice = 9.5, isPreloaded = true),
        PriceListItemEntity(name = "Ceiling cornice (3.0m)", category = "Ceiling", unit = "each", defaultPrice = 3.2, isPreloaded = true),
        PriceListItemEntity(name = "Custom carpentry design", category = "Carpentry", unit = "each", defaultPrice = 85.0, isPreloaded = true),
        PriceListItemEntity(name = "Brandering (38×38mm)", category = "Carpentry", unit = "metre", defaultPrice = 1.2, isPreloaded = true),
        PriceListItemEntity(name = "Timber rafters (38×114mm)", category = "Carpentry", unit = "metre", defaultPrice = 2.8, isPreloaded = true),
        PriceListItemEntity(name = "Standard wooden coffin", category = "Coffins", unit = "each", defaultPrice = 160.0, isPreloaded = true),
        PriceListItemEntity(name = "Executive solid wood coffin", category = "Coffins", unit = "each", defaultPrice = 340.0, isPreloaded = true),
        PriceListItemEntity(name = "Roofing nails / screws", category = "Other", unit = "kg", defaultPrice = 3.5, isPreloaded = true),
        PriceListItemEntity(name = "Wire nails bundle", category = "Other", unit = "bundle", defaultPrice = 5.0, isPreloaded = true),
        PriceListItemEntity(name = "Delivery trip (local)", category = "Other", unit = "trip", defaultPrice = 35.0, isPreloaded = true)
    )
}
