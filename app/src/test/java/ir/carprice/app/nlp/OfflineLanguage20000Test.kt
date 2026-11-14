package ir.carprice.app.nlp

import ir.carprice.app.domain.BodyDamageResolver
import ir.carprice.app.domain.PartState
import ir.carprice.app.domain.VehicleSpec
import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/**
 * Exactly 20,000 deterministic, network-free scenarios.
 * All expected values below are test oracles, not values inferred from the parser.
 * No PriceClient, URL or HTTP call is made by this test class.
 */
class OfflineLanguage20000Test {
    private val parser = PersianCarParser()
    private val cars = listOf(
        "پژو ۲۰۷" to "peugeot_207", "پژو ۲۰۶" to "peugeot_206",
        "پژو پارس" to "peugeot_pars", "تارا" to "tara",
        "دنا پلاس" to "dena", "شاهین" to "shahin",
        "کوییک" to "quick", "پراید ۱۳۱" to "saipa_131",
        "جک S3" to "jac_s3", "کی ام سی J7" to "kmc_j7",
        "کی ام سی T8" to "kmc_t8", "ام وی ام X22" to "mvm_x22",
        "ام وی ام X33" to "mvm_x33", "ام وی ام X55" to "mvm_x55",
        "تویوتا کمری" to "toyota_camry", "هیوندای سوناتا" to "hyundai_sonata",
        "کیا اپتیما" to "kia_optima", "رنو ساندرو" to "renault_sandero",
        "مزدا سه" to "mazda_3", "نیسان ماکسیما" to "nissan_maxima"
    )
    private val panels = listOf(
        "درب جلو چپ", "درب جلو راست", "درب عقب چپ", "درب عقب راست",
        "گلگیر جلو چپ", "گلگیر جلو راست", "گلگیر عقب چپ", "گلگیر عقب راست",
        "کاپوت", "صندوق"
    )
    private val contexts = listOf(
        "", "ببین ", "گزارش: ", "خودرو: ", "طبق بررسی ",
        "طبق گفته فروشنده ", "در پرونده نوشته ", "کارشناس گفته ",
        "توضیحات: ", "یادداشت بدنه: ", "برای بررسی ",
        "وضعیت فعلی: ", "برای مشتری ", "در فرم ثبت شده ",
        "نتیجه بررسی: ", "ثبت کن: ", "پاسخ: ",
        "مورد مشاهده: ", "طبق اعلام ", "شرح وضعیت: "
    )
    private val years = listOf(1396, 1398, 1399, 1401, 1402)
    private val colors = listOf("سفید", "مشکی", "قرمز", "آبی")

    private class Audit(private val countExpected: Int, private val section: String) {
        private var executed = 0
        private val unique = HashSet<String>()
        private val failures = mutableListOf<String>()
        fun verify(key: String, valid: Boolean, details: String) {
            executed++
            if (!unique.add(key) && failures.size < 25) failures += "duplicate: $key"
            if (!valid && failures.size < 25) failures += "$key -> $details"
        }
        fun finish() {
            assertEquals("$section count", countExpected, executed)
            assertEquals("$section distinct", countExpected, unique.size)
            assertTrue("$section failures:\n" + failures.joinToString("\n"), failures.isEmpty())
        }
    }

    private fun fa(value: Long): String = value.toString().map {
        if (it in '0'..'9') "۰۱۲۳۴۵۶۷۸۹"[it - '0'] else it
    }.joinToString("")

    @Test fun profileExtraction2000() {
        val a = Audit(2000, "profiles")
        for ((name, key) in cars) for (year in years)
            for (k in 1..5) for (color in colors) {
                val mileage = k * 20000L
                val input = "$name مدل $year، $color، کارکرد $mileage کیلومتر، کاپوت رنگ شده"
                val x = parser.parse(input).spec
                a.verify(input, x.carKey == key && x.year == year &&
                    x.mileage == mileage && x.color == color &&
                    x.parts["کاپوت"] == PartState.PAINTED, "actual=$x")
            }
        a.finish()
    }

    @Test fun numericFieldsAndPatchNonInterference2000() {
        val a = Audit(2000, "fields")
        val aliases = listOf("سفید" to "سفید", "مشکی" to "مشکی", "قرمز" to "قرمز",
            "آبی" to "آبی", "نقره ای" to "نقره‌ای")
        for (year in 1396..1405) for (k in 1..10)
            for ((color, expectedColor) in aliases) for (style in 0..3) {
                val km = k * 10000L
                val input = when (style) {
                    0 -> "مدل $year، رنگ $color، کارکرد $km کیلومتر"
                    1 -> "سال $year، $color، $km کیلومتر کارکرد"
                    2 -> "ساخت $year، $color، $km تا کار"
                    else -> "مدل $year؛ $color؛ کارکردش $km کیلومتر"
                }
                val before = VehicleSpec(carKey = "peugeot_207", year = 1395,
                    mileage = 2000L, color = "سبز", parts = mapOf("کاپوت" to PartState.REPLACED))
                val x = parser.parse(input, before).spec
                a.verify("$year/$km/$color/$style",
                    x.carKey == before.carKey && x.year == year &&
                    x.mileage == km && x.color == expectedColor &&
                    x.parts == before.parts, "input=$input actual=$x")
            }
        a.finish()
    }

    @Test fun bodyStates4000() {
        val a = Audit(4000, "body")
        val conditions = listOf(
            "رنگ" to PartState.PAINTED, "رنگ شده" to PartState.PAINTED,
            "تعویض" to PartState.REPLACED, "تعویض شده" to PartState.REPLACED,
            "ضربه" to PartState.HIT, "ضربه خورده" to PartState.HIT,
            "صافکاری" to PartState.REPAIRED, "صافکاری شده" to PartState.REPAIRED,
            "pdr" to PartState.PAINTLESS_REPAIRED,
            "صافکاری بدون رنگ" to PartState.PAINTLESS_REPAIRED
        )
        for (panel in panels) for ((phrase, expected) in conditions)
            for (context in contexts) for (ending in listOf("", ".")) {
                val input = "$context$panel $phrase$ending"
                val x = parser.parse(input).spec
                a.verify(input, x.parts[panel] == expected &&
                    x.pendingBodyGroups.none { it.remaining > 0 } &&
                    x.bodyConflicts.isEmpty(), "actual=$x")
            }
        a.finish()
    }

    @Test fun fiveTurnConversation4000() {
        val a = Audit(4000, "conversation")
        for ((name, key) in cars.take(10)) for (year in years)
            for (k in 1..10) for (panel in panels.take(8)) {
                val km = k * 10000L
                val one = parser.parse("$name مدل $year").spec
                val two = parser.parse("کارکرد $km کیلومتر", one).spec
                val three = parser.parse("$panel رنگ شده", two).spec
                val four = parser.parse("رنگ خودرو سفید", three).spec
                val five = parser.parse("کارکرد " + (km + 1000L) + " کیلومتر", four).spec
                a.verify("$key/$year/$km/$panel",
                    one.carKey == key && two.mileage == km &&
                    three.parts[panel] == PartState.PAINTED &&
                    four.color == "سفید" && five.carKey == key &&
                    five.year == year && five.mileage == km + 1000L &&
                    five.color == "سفید" && five.parts[panel] == PartState.PAINTED,
                    "states: $one / $two / $three / $four / $five")
            }
        a.finish()
    }

    @Test fun correctionAndNegation2000() {
        val a = Audit(2000, "corrections")
        val forms = listOf("بدون رنگ", "بی رنگ", "رنگ نخورده", "فابریکه",
            "سالمه", "رنگ نیست", "بدون رنگ", "رنگ نخورده")
        for ((index, target) in panels.withIndex()) for (offset in 1..5)
            for (year in years) for ((variant, form) in forms.withIndex()) {
                val other = panels[(index + offset) % panels.size]
                val before = VehicleSpec(carKey = "peugeot_207", year = year,
                    mileage = 20000L, color = "آبی",
                    parts = mapOf(target to PartState.PAINTED,
                        other to PartState.REPLACED, "شاسی جلو" to PartState.HIT))
                val input = when (variant) {
                    6 -> "نه، $target $form"
                    7 -> "اصلاح: $target $form"
                    else -> "$target $form"
                }
                val x = parser.parse(input, before).spec
                a.verify("$target/$other/$year/$variant",
                    target !in x.parts && x.parts[other] == PartState.REPLACED &&
                    x.parts["شاسی جلو"] == PartState.HIT &&
                    x.carKey == before.carKey && x.year == year &&
                    x.mileage == before.mileage && x.color == before.color,
                    "input=$input actual=$x")
            }
        a.finish()
    }

    @Test fun impossibleQuantities2000() {
        val a = Audit(2000, "ambiguities")
        val impossible = listOf("سه درب سمت راننده رنگ شده",
            "سه درب جلو رنگ شده", "پنج گلگیر رنگ شده",
            "پنج درب رنگ شده", "دو گلگیر عقب شاگرد تعویض شده")
        for (phrase in impossible) for (context in contexts)
            for (car in cars.take(10)) for (year in listOf(1398, 1402)) {
                val before = VehicleSpec(carKey = car.second, year = year)
                val input = "$context$phrase"
                val x = parser.parse(input, before).spec
                a.verify("$input/" + car.second + "/$year",
                    x.pendingBodyGroups.any { it.remaining > 0 } &&
                    BodyDamageResolver.choices(x).isEmpty() &&
                    x.parts.isEmpty() && x.carKey == before.carKey &&
                    x.year == year, "actual=$x")
            }
        a.finish()
    }

    @Test fun conversationalPersian2000() {
        val a = Audit(2000, "colloquial")
        for ((name, key) in cars) for (year in years)
            for (style in 0..4) for (color in colors) {
                val input = when (style) {
                    0 -> "سلام یه $name مدل $year دارم، $color، ۲۵ هزار تا کار"
                    1 -> "برای فروش $name مدل $year با ۵۰ هزار تا کار و رنگ $color قیمت بگو"
                    2 -> "$name مدل $year؛ $color و کارکرد ۳۰۰۰۰ کیلومتر"
                    3 -> "بگو $name مدل $year با ۱۲۰۰۰ کیلومتر و رنگ $color چنده"
                    else -> "مشتری پرسیده $name مدل $year $color و کاپوت صافکاری بدون رنگ"
                }
                val expectedKm: Long? = when (style) {
                    0 -> 25000L; 1 -> 50000L; 2 -> 30000L; 3 -> 12000L; else -> null
                }
                val x = parser.parse(input).spec
                a.verify(input, x.carKey == key && x.year == year &&
                    x.color == color && (expectedKm == null || x.mileage == expectedKm) &&
                    (style != 4 || x.parts["کاپوت"] == PartState.PAINTLESS_REPAIRED),
                    "actual=$x")
            }
        a.finish()
    }

    @Test fun malformedInputs1000() {
        val a = Audit(1000, "malformed")
        val random = Random(1405L)
        val tokens = listOf("<script>alert(1)</script>", "DROP TABLE", "null",
            "undefined", "../", "%00", "\u0000", "💥", "🤖",
            "((()))", "++==", "🔥", "کارکرد", "کاپوت", "رنگ",
            "∞", "\u200c", "۲۰۷", "0".repeat(32), "ا".repeat(64))
        repeat(1000) { index ->
            val input = buildString {
                repeat(1 + random.nextInt(18)) {
                    append(tokens[random.nextInt(tokens.size)])
                    append(' ')
                }
            }
            val outcome = runCatching {
                val x = parser.parse(input).spec
                x.year == null || x.year in 1380..1406 || x.year in 1990..2027
            }
            a.verify("$index:$input", outcome.getOrDefault(false),
                outcome.exceptionOrNull()?.toString() ?: "invalid year")
        }
        a.finish()
    }

    @Test fun numeralAndPunctuationMetamorphisms1000() {
        val a = Audit(1000, "metamorphic")
        for (year in 1395..1404) for (k in 1..10) {
            val km = k * 10000L
            val yf = fa(year.toLong())
            val kf = fa(km)
            val texts = listOf(
                "پژو ۲۰۷ مدل $year سفید کارکرد $km کیلومتر",
                "پژو ۲۰۷ مدل $yf سفید کارکرد $kf کیلومتر",
                "پژو ۲۰۷ سال $year، رنگ سفید، $km کیلومتر",
                "پژو ۲۰۷ سال $yf؛ سفید؛ $kf تا کار",
                "پژو ۲۰۷ ساخت $year، سفید، کارکردش $km کیلومتر",
                "پژو ۲۰۷ ساخت $yf، سفید، کارکردش $kf کیلومتر",
                "پژو ۲۰۷ مدل $year، سفید، کارکرد $km کیلومتر.",
                "پژو ۲۰۷ مدل $yf، سفید، کارکرد $kf کیلومتر.",
                "پژو ۲۰۷ مدل $year؛ سفید؛ $km تا کار",
                "پژو ۲۰۷ مدل $yf؛ سفید؛ $kf تا کار"
            )
            for ((style, input) in texts.withIndex()) {
                val x = parser.parse(input).spec
                a.verify("$year/$km/$style", x.carKey == "peugeot_207" &&
                    x.year == year && x.mileage == km && x.color == "سفید",
                    "input=$input actual=$x")
            }
        }
        a.finish()
    }
}
