package ir.carprice.app.domain

data class CatalogCar(
    val key: String,
    val title: String,
    val brand: String,
    val aliases: List<String>,
    val providerAliases: List<String> = emptyList()
)

object CarCatalog {
    val cars = listOf(
        CatalogCar("kmc_j7", "کی‌ام‌سی J7", "کرمان موتور", listOf("kmc j7", "جک جی 7", "جک j7", "کی ام سی جی 7", "جی 7", "جی۷", "j7", "جی هفت")),
        CatalogCar("kmc_x5", "کی‌ام‌سی X5", "کرمان موتور", listOf("kmc x5", "ایکس 5", "کی ام سی ایکس 5", "کی ام سی x5", "x5")),
        CatalogCar("kmc_t9", "کی‌ام‌سی T9", "کرمان موتور", listOf("kmc t9", "کی ام سی تی 9", "تی 9", "t9")),
        CatalogCar("kmc_t8", "کی‌ام‌سی T8", "کرمان موتور", listOf("kmc t8", "کی ام سی تی 8", "تی 8", "t8")),
        CatalogCar("jac_s5", "جک S5", "جک", listOf("جک اس 5", "جک s5", "jac s5", "s5")),
        CatalogCar("jac_s3", "جک S3", "جک", listOf("جک اس 3", "جک s3", "jac s3"), providerAliases = listOf("S3")),
        CatalogCar("peugeot_207", "پژو ۲۰۷", "ایران خودرو", listOf("پژو 207", "207", "۲۰۷", "peugeot 207", "207i")),
        CatalogCar("peugeot_207_sd", "پژو ۲۰۷ صندوقدار", "ایران خودرو", listOf("پژو 207 صندوقدار", "207 صندوقدار", "207 صندوق دار", "207 sd", "peugeot 207 sd")),
        CatalogCar("peugeot_207_mc", "پژو ۲۰۷ MC", "ایران خودرو", listOf("پژو 207 mc", "207 mc", "peugeot 207 mc", "207 ام سی", "پژو 207 ام سی")),
        CatalogCar("peugeot_206", "پژو ۲۰۶", "ایران خودرو", listOf("پژو 206", "206", "۲۰۶", "peugeot 206")),
        CatalogCar("peugeot_206_sd", "پژو ۲۰۶ صندوقدار", "ایران خودرو", listOf("پژو 206 صندوقدار", "206 صندوقدار", "206 صندوق دار", "206 sd", "peugeot 206 sd")),
        CatalogCar("peugeot_pars", "پژو پارس", "ایران خودرو", listOf("پژو پارس", "پارس سال", "پارس", "pars", "peugeot pars", "persia", "peugeot persia", "پژو پرشیا", "پرشیا")),
        CatalogCar("tara", "تارا", "ایران خودرو", listOf("تارا", "tara")),
        CatalogCar("dena", "دنا پلاس", "ایران خودرو", listOf("دنا پلاس", "دناپلاس", "dena plus", "denaplus")),
        CatalogCar("dena_base", "دنا", "ایران خودرو", listOf("دنا", "dena")),
        CatalogCar("saipa_cerato", "سراتو سایپا", "سایپا", listOf("سراتو سایپا", "سراتو مونتاژ", "سراتو", "saipa cerato", "cerato")),
        CatalogCar("kia_optima", "کیا اپتیما", "کیا", listOf("کیا اپتیما", "اپتیما", "optima", "kia optima")),
        CatalogCar("fidelity", "فیدلیتی", "بهمن موتور", listOf("فیدلیتی", "fidelity")),
        CatalogCar("dignity", "دیگنیتی", "بهمن موتور", listOf("دیگنیتی", "dignity")),
        CatalogCar("shahin", "شاهین", "سایپا", listOf("شاهین", "shahin")),
        CatalogCar("quick", "کوییک", "سایپا", listOf("کوییک", "quick")),
        CatalogCar("pride", "پراید", "سایپا", listOf("پراید", "pride")),
        CatalogCar("citroen_xantia", "سیتروئن زانتیا", "سیتروئن", listOf("زانتیا", "xantia", "سیتروئن زانتیا", "citroen xantia", "citroën xantia", "زانتیا سیتروئن")),
        CatalogCar("peugeot_405", "پژو ۴۰۵", "ایران خودرو", listOf("پژو 405", "405", "۴۰۵", "peugeot 405")),
        CatalogCar("kia_cerato", "کیا سراتو", "کیا", listOf("کیا سراتو", "سراتو کیا", "سراتو", "kia cerato", "cerato")),
        CatalogCar("kia_rio", "کیا ریو", "کیا", listOf("کیا ریو", "ریو", "kia rio", "rio")),
        CatalogCar("kia_rio_sedan", "کیا ریو صندوقدار", "کیا", listOf("ریو صندوقدار", "ریو صندوق دار", "kia rio sedan", "rio sedan", "ریو sedan")),
        CatalogCar("saipa_rio", "ریو سایپا", "سایپا", listOf("ریو سایپا", "ریو مونتاژ", "ریو", "saipa rio", "rio"), providerAliases = listOf("کیا ریو مونتاژ")),
        CatalogCar("toyota_camry", "تویوتا کمری", "تویوتا", listOf("تویوتا کمری", "کمری", "camry")),
        CatalogCar("toyota_corolla", "تویوتا کرولا", "تویوتا", listOf("تویوتا کرولا", "کرولا", "corolla")),
        CatalogCar("toyota_corolla_cross", "تویوتا کرولا کراس", "تویوتا", listOf("کرولا کراس", "corolla cross", "تویوتا کرولا کراس", "toyota corolla cross")),
        CatalogCar("toyota_rav4", "تویوتا راو۴", "تویوتا", listOf("تویوتا راو 4", "راو4", "راو 4", "rav4", "toyota rav4")),
        CatalogCar("toyota_prado", "تویوتا پرادو", "تویوتا", listOf("تویوتا پرادو", "پرادو", "prado")),
        CatalogCar("toyota_landcruiser", "تویوتا لندکروزر", "تویوتا", listOf("تویوتا لندکروزر", "لندکروزر", "لند کروزر", "لندکروز", "لند کروز", "land cruiser", "landcruiser", "toyota land cruiser")),
        CatalogCar("hyundai_elantra", "هیوندای النترا", "هیوندای", listOf("هیوندای النترا", "النترا", "الانترا", "elantra")),
        CatalogCar("hyundai_sonata", "هیوندای سوناتا", "هیوندای", listOf("هیوندای سوناتا", "سوناتا", "sonata")),
        CatalogCar("hyundai_tucson", "هیوندای توسان", "هیوندای", listOf("هیوندای توسان", "توسان", "tucson")),
        CatalogCar("hyundai_santafe", "هیوندای سانتافه", "هیوندای", listOf("هیوندای سانتافه", "سانتافه", "سانتا فه", "santafe", "santa fe", "hyundai santa fe")),
        CatalogCar("hyundai_azera", "هیوندای آزرا", "هیوندای", listOf("هیوندای آزرا", "آزرا", "ازرا", "azera")),
        CatalogCar("kia_sportage", "کیا اسپورتیج", "کیا", listOf("کیا اسپورتیج", "اسپورتیج", "sportage")),
        CatalogCar("kia_sorento", "کیا سورنتو", "کیا", listOf("کیا سورنتو", "سورنتو", "sorento")),
        CatalogCar("kia_picanto", "کیا پیکانتو", "کیا", listOf("کیا پیکانتو", "پیکانتو", "picanto")),
        CatalogCar("kia_mohave", "کیا موهاوی", "کیا", listOf("کیا موهاوی", "موهاوی", "mohave")),
        CatalogCar("renault_talisman", "رنو تالیسمان", "رنو", listOf("رنو تالیسمان", "تالیسمان", "تلیسمان", "talisman")),
        CatalogCar("renault_megane", "رنو مگان", "رنو", listOf("رنو مگان", "مگان", "megane")),
        CatalogCar("renault_sandero", "رنو ساندرو", "رنو", listOf("رنو ساندرو", "ساندرو", "sandero")),
        CatalogCar("renault_duster", "رنو داستر", "رنو", listOf("رنو داستر", "داستر", "duster")),
        CatalogCar("renault_koleos", "رنو کولیوس", "رنو", listOf("رنو کولیوس", "کولیوس", "koleos")),
        CatalogCar("mazda_3", "مزدا ۳", "مزدا", listOf("مزدا 3", "مزدا سه", "mazda 3")),
        CatalogCar("mazda_6", "مزدا ۶", "مزدا", listOf("مزدا 6", "مزدا شش", "mazda 6")),
        CatalogCar("nissan_juke", "نیسان جوک", "نیسان", listOf("نیسان جوک", "جوک", "juke")),
        CatalogCar("nissan_xtrail", "نیسان ایکس تریل", "نیسان", listOf("نیسان ایکس تریل", "ایکس تریل", "xtrail", "x-trail", "nissan x-trail", "nissan xtrail")),
        CatalogCar("nissan_maxima", "نیسان ماکسیما", "نیسان", listOf("نیسان ماکسیما", "ماکسیما", "maxima")),
        CatalogCar("mitsubishi_lancer", "میتسوبیشی لنسر", "میتسوبیشی", listOf("میتسوبیشی لنسر", "لنسر", "lancer")),
        CatalogCar("mitsubishi_outlander", "میتسوبیشی اوتلندر", "میتسوبیشی", listOf("میتسوبیشی اوتلندر", "اوتلندر", "outlander")),
        CatalogCar("suzuki_vitara", "سوزوکی ویتارا", "سوزوکی", listOf("سوزوکی ویتارا", "ویتارا", "vitara")),
        CatalogCar("suzuki_baleno", "سوزوکی بالنو", "سوزوکی", listOf("سوزوکی بالنو", "بالنو", "baleno")),
        CatalogCar("honda_civic", "هوندا سیویک", "هوندا", listOf("هوندا سیویک", "سیویک", "civic")),
        CatalogCar("honda_accord", "هوندا آکورد", "هوندا", listOf("هوندا آکورد", "آکورد", "اکورد", "accord")),
        CatalogCar("bmw_320", "بی‌ام‌و ۳۲۰", "بی ام و", listOf("بی ام و 320", "ب ام و 320", "bmw 320", "320i", "320")),
        CatalogCar("bmw_520", "بی‌ام‌و ۵۲۰", "بی ام و", listOf("بی ام و 520", "ب ام و 520", "bmw 520", "520i", "520")),
        CatalogCar("bmw_x1", "بی‌ام‌و X1", "بی ام و", listOf("بی ام و x1", "ب ام و x1", "bmw x1", "x1")),
        CatalogCar("bmw_x3", "بی‌ام‌و X3", "بی ام و", listOf("بی ام و x3", "ب ام و x3", "bmw x3", "x3")),
        CatalogCar("bmw_x5", "بی‌ام‌و X5", "بی ام و", listOf("بی ام و x5", "ب ام و x5", "bmw x5", "x5")),
        CatalogCar("benz_c200", "مرسدس C200", "بنز", listOf("بنز c200", "مرسدس c200", "c200")),
        CatalogCar("benz_c_class", "بنز کلاس C", "بنز", listOf("بنز c", "مرسدس c", "بنز کلاس c", "مرسدس کلاس c", "benz c class", "mercedes c class", "cclass"), providerAliases = listOf("C", "cclass")),
        CatalogCar("benz_a_class", "بنز کلاس A", "بنز", listOf("بنز a", "مرسدس a", "بنز کلاس a", "مرسدس کلاس a", "benz a class", "mercedes a class", "aclass"), providerAliases = listOf("A", "aclass")),
        CatalogCar("benz_e200", "مرسدس E200", "بنز", listOf("بنز e200", "مرسدس e200", "e200")),
        CatalogCar("benz_e250", "مرسدس E250", "بنز", listOf("بنز e250", "مرسدس e250", "e250")),
        CatalogCar("benz_s500", "مرسدس S500", "بنز", listOf("بنز s500", "مرسدس s500", "s500")),
        CatalogCar("benz_cla", "مرسدس CLA", "بنز", listOf("بنز cla", "مرسدس cla", "cla")),
        CatalogCar("chery_tiggo7", "چری تیگو ۷", "چری", listOf("چری تیگو 7", "تیگو 7", "tiggo 7", "تیگو7")),
        CatalogCar("chery_arrizo5", "چری آریزو ۵", "مدیران خودرو",
            listOf("چری آریزو 5", "آریزو 5", "اریزو 5", "آریزو5", "اریزو5", "arizo 5", "arrizo 5", "chery arrizo 5"),
            providerAliases = listOf("چری آریزو 5")),
        CatalogCar("chery_arrizo5_fl", "چری آریزو ۵ FL", "مدیران خودرو",
            listOf("چری آریزو 5 fl", "آریزو 5 fl", "اریزو 5 fl", "آریزو 5 اف ال", "اریزو 5 اف ال", "آریزو5 fl", "اریزو5 fl", "arrizo 5 fl", "arrizo 5fl", "arizo 5 fl", "arizo 5fl", "chery arrizo 5 fl"),
            providerAliases = listOf("چری آریزو 5 FL")),
        CatalogCar("chery_tiggo7_pro", "فونیکس تیگو ۷ پرو", "فونیکس", listOf("تیگو 7 پرو", "تیگو7 پرو", "چری تیگو 7 پرو", "فونیکس تیگو 7 پرو", "tiggo 7 pro", "tiggo7 pro", "تیگو 7 پرو f7", "f7")),
        CatalogCar("chery_tiggo8", "چری تیگو ۸", "چری", listOf("چری تیگو 8", "تیگو 8", "tiggo 8", "تیگو8")),
        CatalogCar("mvm_x22", "ام‌وی‌ام X22", "ام وی ام", listOf("ام وی ام x22", "mvm x22", "x22", "ام وی ام ایکس 22", "mvm x 22", "x 22", "x-22", "ایکس 22", "ایکس۲۲")),
        CatalogCar("mvm_x33", "ام‌وی‌ام X33", "ام وی ام", listOf("ام وی ام x33", "mvm x33", "x33", "ام وی ام ایکس 33", "mvm x 33", "x 33", "x-33", "ایکس 33", "ایکس۳۳")),
        CatalogCar("mvm_x33_cross", "ام‌وی‌ام X33 کراس", "ام وی ام", listOf("x33 کراس", "x33 cross", "x33cross", "mvm x33 cross", "ام وی ام x33 کراس", "ام وی ام ایکس 33 کراس", "mvm ایکس 33 کراس", "ایکس 33 کراس", "ایکس۳۳ کراس", "x33 کراس")),
        CatalogCar("mvm_x33_s", "ام‌وی‌ام X33 S", "ام وی ام", listOf("x33 s", "x33 اس", "ام وی ام x33 s", "mvm x33 s", "ام وی ام ایکس 33 اس", "ایکس 33 اس")),
        CatalogCar("mvm_x55", "ام‌وی‌ام X55", "ام وی ام", listOf("ام وی ام x55", "mvm x55", "x55", "ام وی ام ایکس 55", "mvm x 55", "x 55", "x-55", "ایکس 55", "ایکس۵۵")),
        CatalogCar("mvm_x55_pro", "ام‌وی‌ام X55 پرو", "ام وی ام", listOf("ام وی ام x55 پرو", "mvm x55 pro", "ام وی ام ایکس 55 پرو", "mvm ایکس 55 پرو", "x55 pro", "x55 پرو", "x 55 pro", "x-55 pro", "ایکس 55 پرو", "ایکس۵۵ پرو")),
        CatalogCar("lifan_x60", "لیفان X60", "لیفان", listOf("لیفان x60", "x60")),
        CatalogCar("lifan_820", "لیفان ۸۲۰", "لیفان", listOf("لیفان 820", "820")),
        CatalogCar("haima_s7", "هایما S7", "هایما", listOf("هایما s7", "s7")),
        CatalogCar("haima_s5", "هایما S5", "هایما", listOf("هایما s5", "s5")),
        CatalogCar("changan_cs35", "چانگان CS35", "چانگان", listOf("چانگان cs35", "cs35")),
        CatalogCar("changan_cs35_plus", "چانگان CS35 پلاس", "چانگان", listOf("cs35 plus", "cs35 پلاس", "چانگان cs35 پلاس", "changan cs35 plus")),
        CatalogCar("changan_cs55_plus", "چانگان CS55 پلاس", "چانگان", listOf("cs55 plus", "cs55 پلاس", "چانگان cs55 پلاس", "changan cs55 plus")),
        CatalogCar("samand_ef7", "سمند EF7", "ایران خودرو", listOf("سمند ef7", "سمند ای اف 7", "سمند", "samand", "samand ef7")),
        CatalogCar("saipa_131", "پراید ۱۳۱", "سایپا", listOf("پراید 131", "131", "saipa 131", "pride 131")),
        CatalogCar("saipa_111", "پراید ۱۱۱", "سایپا", listOf("پراید 111", "111", "saipa 111", "pride 111"))
    )
    fun byKey(key: String?) = cars.firstOrNull { it.key == key }
        ?: key?.takeIf { it.startsWith("search:") }?.removePrefix("search:")?.let { CatalogCar(key, it, "", listOf(it)) }
}

enum class PartState(val label: String) {
    PAINTED("رنگ‌شده"), REPLACED("تعویض‌شده"), HIT("ضربه‌دیده"),
    REPAIRED("صافکاری‌شده"), PAINTLESS_REPAIRED("صافکاری بدون رنگ"), ORIGINAL("بدون رنگ"), HEALTHY("سالم"),
    NOT_REPLACED("تعویض‌نشده")
}

data class VehicleSpec(
    val carKey: String? = null,
    val year: Int? = null,
    val mileage: Long? = null,
    val color: String? = null,
    val trim: String? = null,
    val parts: Map<String, PartState> = emptyMap(),
    val chassisSeverities: Map<String, ChassisDamageSeverity> = emptyMap(),
    val overall: String? = null,
    val notes: List<String> = emptyList(),
    val modelId: Int? = null,
    val typeId: Int? = null,
    val brandSlug: String? = null,
    val modelSlug: String? = null,
    val selectedModelName: String? = null,
    val selectedBrandName: String? = null,
    val mileageIsDefault: Boolean = false,
    val pendingBodyGroups: List<PendingBodyGroup> = emptyList(),
    val bodyConflicts: Set<String> = emptySet()
) {
    val car get() = CarCatalog.byKey(carKey)
    val ready get() = car != null && year != null
    fun title() = (selectedModelName ?: car?.title ?: "خودروی نامشخص") + (year?.let { " · ${faDigits(it.toString())}" } ?: "")
}

/** Uses whole model-year differences and never overwrites user-entered mileage. */
fun withDefaultMileage(spec: VehicleSpec, persianYear: Int, gregorianYear: Int): VehicleSpec {
    val year = spec.year ?: return spec
    if (!spec.ready || spec.notes.any { it.startsWith("کارکرد نامعتبر") } ||
        (spec.mileage != null && !spec.mileageIsDefault)) return spec
    val currentYear = if (year < 1700) persianYear else gregorianYear
    return spec.copy(mileage = (currentYear - year).coerceAtLeast(0).toLong() * 30_000L, mileageIsDefault = true)
}

data class ParseResult(val spec: VehicleSpec, val changed: List<String>, val warnings: List<String> = emptyList(), val choices: List<PriceChoice> = emptyList())

data class PriceChoice(
    val kind: String,
    val id: Int = 0,
    val label: String,
    val brand: String? = null,
    val brandSlug: String? = null,
    val modelSlug: String? = null,
    val modelId: Int? = null,
    val part: String? = null,
    val value: String? = null
)

data class PriceResult(
    val low: Long? = null,
    val high: Long? = null,
    val source: String = "hamrah-base",
    val status: String,
    val detail: String,
    val resolvedModel: String? = null,
    val resolvedTrim: String? = null,
    val retrievedAt: Long = System.currentTimeMillis(),
    val choices: List<PriceChoice> = emptyList()
) {
    val available get() = status in setOf("base_only", "estimate") && low != null && high != null
    val midpoint: Long? get() {
        if (!available) return null
        val lower = low ?: return null
        val upper = high ?: return null
        return lower / 2 + upper / 2 + (lower % 2 + upper % 2) / 2
    }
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
