package ir.carprice.app.domain

data class CatalogCar(
    val key: String,
    val title: String,
    val brand: String,
    val aliases: List<String>
)

object CarCatalog {
    val cars = listOf(
        CatalogCar("kmc_j7", "کی‌ام‌سی J7", "کرمان موتور", listOf("kmc j7", "جک جی 7", "جک j7", "کی ام سی جی 7", "جی 7", "جی۷")),
        CatalogCar("kmc_x5", "کی‌ام‌سی X5", "کرمان موتور", listOf("kmc x5", "ایکس 5", "کی ام سی ایکس 5")),
        CatalogCar("kmc_t9", "کی‌ام‌سی T9", "کرمان موتور", listOf("kmc t9", "کی ام سی تی 9", "تی 9")),
        CatalogCar("kmc_t8", "کی‌ام‌سی T8", "کرمان موتور", listOf("kmc t8", "کی ام سی تی 8", "تی 8")),
        CatalogCar("jac_s5", "جک S5", "جک", listOf("جک اس 5", "جک s5", "jac s5")),
        CatalogCar("jac_s3", "جک S3", "جک", listOf("جک اس 3", "جک s3", "jac s3")),
        CatalogCar("peugeot_207", "پژو ۲۰۷", "ایران خودرو", listOf("پژو 207", "207", "۲۰۷")),
        CatalogCar("peugeot_206", "پژو ۲۰۶", "ایران خودرو", listOf("پژو 206", "206", "۲۰۶")),
        CatalogCar("peugeot_pars", "پژو پارس", "ایران خودرو", listOf("پژو پارس", "پارس سال", "پارس")),
        CatalogCar("tara", "تارا", "ایران خودرو", listOf("تارا", "tara")),
        CatalogCar("dena", "دنا پلاس", "ایران خودرو", listOf("دنا پلاس", "دناپلاس")),
        CatalogCar("saipa_cerato", "سراتو سایپا", "سایپا", listOf("سراتو سایپا", "سراتو مونتاژ", "سراتو")),
        CatalogCar("kia_optima", "کیا اپتیما", "کیا", listOf("کیا اپتیما", "اپتیما", "optima")),
        CatalogCar("fidelity", "فیدلیتی", "بهمن موتور", listOf("فیدلیتی", "fidelity")),
        CatalogCar("dignity", "دیگنیتی", "بهمن موتور", listOf("دیگنیتی", "dignity")),
        CatalogCar("shahin", "شاهین", "سایپا", listOf("شاهین")),
        CatalogCar("quick", "کوییک", "سایپا", listOf("کوییک", "quick")),
        CatalogCar("pride", "پراید", "سایپا", listOf("پراید", "pride"))
    )
    fun byKey(key: String?) = cars.firstOrNull { it.key == key }
        ?: key?.takeIf { it.startsWith("search:") }?.removePrefix("search:")?.let { CatalogCar(key, it, "", listOf(it)) }
}

enum class PartState(val label: String) {
    PAINTED("رنگ‌شده"), REPLACED("تعویض‌شده"), HIT("ضربه‌دیده"),
    REPAIRED("صافکاری‌شده"), ORIGINAL("بدون رنگ"), HEALTHY("سالم"),
    NOT_REPLACED("تعویض‌نشده")
}

data class VehicleSpec(
    val carKey: String? = null,
    val year: Int? = null,
    val mileage: Long? = null,
    val color: String? = null,
    val trim: String? = null,
    val parts: Map<String, PartState> = emptyMap(),
    val overall: String? = null,
    val notes: List<String> = emptyList()
) {
    val car get() = CarCatalog.byKey(carKey)
    val ready get() = car != null && year != null
    fun title() = (car?.title ?: "خودروی نامشخص") + (year?.let { " · ${faDigits(it.toString())}" } ?: "")
}

data class ParseResult(val spec: VehicleSpec, val changed: List<String>, val warnings: List<String> = emptyList())

data class PriceResult(
    val low: Long? = null,
    val high: Long? = null,
    val source: String = "hamrah-base",
    val status: String,
    val detail: String,
    val retrievedAt: Long = System.currentTimeMillis()
) {
    val available get() = status in setOf("base_only", "estimate") && low != null && high != null
}

data class ChatMessage(
    val role: String,
    val text: String,
    val at: Long = System.currentTimeMillis(),
    val spec: VehicleSpec? = null,
    val result: PriceResult? = null
)

data class ChatSession(
    val id: String,
    val spec: VehicleSpec = VehicleSpec(),
    val messages: List<ChatMessage> = emptyList()
)

fun faDigits(source: String): String = buildString {
    for (c in source) append(if (c in '0'..'9') "۰۱۲۳۴۵۶۷۸۹"[c - '0'] else c)
}

fun formatMoney(value: Long): String = faDigits("%,d".format(java.util.Locale.US, value))
