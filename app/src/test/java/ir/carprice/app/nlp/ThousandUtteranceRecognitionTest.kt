package ir.carprice.app.nlp

import ir.carprice.app.domain.PartState
import ir.carprice.app.domain.VehicleSpec
import org.junit.Assert.*
import org.junit.Test

/**
 * 1,000 DISTINCT text utterances: 50 verified cars x 16 speaking styles
 * plus 10 adversarial ambiguous/brand-only/conflicting targets x 20 styles.
 *
 * These are text inputs (including colloquial speech-to-text-like phrases);
 * they do NOT measure a microphone, ASR, or acoustic speech recognition.
 * Assertions run against the actual PersianCarParser, not a mocked matcher.
 */
class ThousandUtteranceRecognitionTest {
    private val parser = PersianCarParser()

    private val verifiedCars = listOf(
        "۲۰۷" to "peugeot_207",
        "۲۰۶" to "peugeot_206",
        "۴۰۵" to "peugeot_405",
        "پارس" to "peugeot_pars",
        "تارا" to "tara",
        "دنا پلاس" to "dena",
        "شاهین" to "shahin",
        "کوییک" to "quick",
        "پراید" to "pride",
        "پراید ۱۳۱" to "saipa_131",
        "پراید ۱۱۱" to "saipa_111",
        "جی ۷" to "kmc_j7",
        "کی ام سی X5" to "kmc_x5",
        "تی ۹" to "kmc_t9",
        "تی ۸" to "kmc_t8",
        "جک اس ۵" to "jac_s5",
        "جک S3" to "jac_s3",
        "سراتو سایپا" to "saipa_cerato",
        "اپتیما" to "kia_optima",
        "فیدلیتی" to "fidelity",
        "دیگنیتی" to "dignity",
        "کمری" to "toyota_camry",
        "کرولا" to "toyota_corolla",
        "راو۴" to "toyota_rav4",
        "پرادو" to "toyota_prado",
        "لندکروزر" to "toyota_landcruiser",
        "النترا" to "hyundai_elantra",
        "سوناتا" to "hyundai_sonata",
        "توسان" to "hyundai_tucson",
        "سانتافه" to "hyundai_santafe",
        "آزرا" to "hyundai_azera",
        "اسپورتیج" to "kia_sportage",
        "سورنتو" to "kia_sorento",
        "پیکانتو" to "kia_picanto",
        "موهاوی" to "kia_mohave",
        "تالیسمان" to "renault_talisman",
        "مگان" to "renault_megane",
        "ساندرو" to "renault_sandero",
        "داستر" to "renault_duster",
        "کولیوس" to "renault_koleos",
        "مزدا سه" to "mazda_3",
        "جوک" to "nissan_juke",
        "ایکس تریل" to "nissan_xtrail",
        "ماکسیما" to "nissan_maxima",
        "لنسر" to "mitsubishi_lancer",
        "اوتلندر" to "mitsubishi_outlander",
        "ویتارا" to "suzuki_vitara",
        "سیویک" to "honda_civic",
        "آکورد" to "honda_accord",
        "تیگو ۷" to "chery_tiggo7"
    )

    private val realWorldStyles = listOf(
        "{car} مدل ۱۴۰۲، سفید، ۱۵ هزار کار، کاپوت رنگ شده",
        "لطفاً قیمت {car} مدل ۱۴۰۰ رو حساب کن؛ مشکی، کارکرد ۲۰۰۰۰، کاپوت تعویض شده",
        "سلام یه {car} سال ۱۳۹۸ دارم، سفید، ۲۵ هزار تا کار",
        "من ماشین {car} ساخت ۱۳۹۹ دارم، کیلومترش ۴۰ هزار، نقره ای",
        "قیمت {car} مدل ۲۰۱۸ قرمز با کارکرد ۸۵۰۰۰ کیلومتر",
        "یه {car} داریم مدل ۹۷، سفید، ۳۰ هزار تا کار",
        "{car} مدل ۱۴۰۱ بدنه سفید و کاپوت رنگ خورده",
        "مشتری پرسیده {car} مدل ۱۴۰۲ سفید و کاپوت صافکاری بدون رنگ",
        "این {car} مدل ۱۴۰۰ حدود ۱۵۰۰۰ تا کار کرده و رنگش مشکیه",
        "{car} مدل ۱۳۹۶؛ کاپوت ضربه خورده",
        "برای {car} مدل ۱۳۹۸ رنگ سفید نیست مشکیه",
        "این {car} مدل ۱۴۰۰، کاپوت تعویض نشده و بدنه فابریکه",
        "بگو {car} مدل ۱۴۰۲ با ۱۲۰۰۰ کیلومتر و رنگ آبی چنده",
        "درباره {car} مدل ۱۴۰۱ و گلگیر جلو چپ رنگ شده سوال دارم",
        "برای فروش {car} مدل ۱۳۹۷ با ۵۰ هزار تا کار قیمت بگو",
        "سلام من {car} دارم، میشه بررسیش کنی؟"
    )

    private enum class Expected { AMBIGUOUS, BRAND_ONLY, BRAND_CONFLICT }
    private data class Challenge(val utterance: String, val expected: Expected)
    private val challenges = listOf(
        Challenge("سراتو", Expected.AMBIGUOUS),
        Challenge("ریو", Expected.AMBIGUOUS),
        Challenge("X5", Expected.AMBIGUOUS),
        Challenge("S5", Expected.AMBIGUOUS),
        Challenge("MVM", Expected.BRAND_ONLY),
        Challenge("Toyota", Expected.BRAND_ONLY),
        Challenge("Citroen", Expected.BRAND_ONLY),
        Challenge("KIA X22", Expected.BRAND_CONFLICT),
        Challenge("Toyota Xantia", Expected.BRAND_CONFLICT),
        Challenge("MVM Camry", Expected.BRAND_CONFLICT)
    )

    private val challengeStyles = listOf(
        "{name} مدل ۱۴۰۲",
        "لطفا برای {name} مدل ۱۴۰۱ قیمت بده",
        "ببخشید این {name} مدل ۱۳۹۸ چنده؟",
        "قیمت روز {name} با کارکرد ۲۵ هزار",
        "یه {name} پیدا کردم، حدود قیمتش؟",
        "فقط {name} رو میگم",
        "مدل ۲۰۱۸ از {name} موجوده؟",
        "واسه {name} قیمت میخواستم",
        "{name} رو بررسی کنید",
        "{name} کارکرد ۳۰۰۰۰",
        "ماشین {name} مدل ۱۴۰۰",
        "خودرو: {name}، سال: ۱۳۹۹",
        "یه سوال دارم درباره {name}",
        "برای مشتری {name} مدل ۱۳۹۷",
        "در مورد {name} کمک میخوام",
        "{name} ساخت ۱۴۰۲",
        "استعلام {name} با رنگ سفید",
        "سلام، {name} چند میارزه؟",
        "قیمت گذاری {name} مدل ۹۶",
        "{name} مدل ۱۴۰۰، کاپوت رنگ شده"
    )

    @Test fun thousandDistinctUtterancesRemainSafeAndAccurate() {
        assertEquals(50, verifiedCars.size)
        assertEquals(16, realWorldStyles.size)
        assertEquals(10, challenges.size)
        assertEquals(20, challengeStyles.size)

        var tested = 0
        val distinct = mutableSetOf<String>()

        verifiedCars.forEach { (mention, key) ->
            realWorldStyles.forEachIndexed { styleIndex, template ->
                val text = template.replace("{car}", mention)
                assertTrue("Repeated scenario: $text", distinct.add(text))
                val parsed = parser.parse(text)
                assertEquals("Car #$tested (style $styleIndex): $text", key, parsed.spec.carKey)
                assertTrue("No alternative for explicitly identified car: $text",
                    parsed.choices.none { it.kind == "catalog" })
                when (styleIndex) {
                    0 -> {
                        assertEquals("year: $text", 1402, parsed.spec.year)
                        assertEquals("mileage: $text", 15000L, parsed.spec.mileage)
                        assertEquals("color: $text", "سفید", parsed.spec.color)
                        assertEquals("paint: $text", PartState.PAINTED, parsed.spec.parts["کاپوت"])
                    }
                    1 -> {
                        assertEquals("year: $text", 1400, parsed.spec.year)
                        assertEquals("mileage: $text", 20000L, parsed.spec.mileage)
                        assertEquals("replacement: $text", PartState.REPLACED, parsed.spec.parts["کاپوت"])
                    }
                    5 -> assertEquals("short year: $text", 1397, parsed.spec.year)
                    7 -> assertEquals("PDR: $text", PartState.PAINTLESS_REPAIRED, parsed.spec.parts["کاپوت"])
                    8 -> assertEquals("15k colloquial mileage: $text", 15000L, parsed.spec.mileage)
                    10 -> assertEquals("negated color: $text", "مشکی", parsed.spec.color)
                    11 -> assertNotEquals("NOT replaced: $text", PartState.REPLACED, parsed.spec.parts["کاپوت"])
                    13 -> assertEquals("left fender: $text", PartState.PAINTED, parsed.spec.parts["گلگیر جلو چپ"])
                    14 -> assertEquals("50k: $text", 50000L, parsed.spec.mileage)
                }
                tested++
            }
        }

        challenges.forEach { challenge ->
            challengeStyles.forEach { template ->
                val text = template.replace("{name}", challenge.utterance)
                assertTrue("Repeated scenario: $text", distinct.add(text))
                val parsed = parser.parse(text)
                assertNull("Must not guess: $text", parsed.spec.carKey)
                when (challenge.expected) {
                    Expected.AMBIGUOUS -> {
                        assertTrue("Ambiguous model must offer at least two choices: $text",
                            parsed.choices.size >= 2)
                        assertTrue(parsed.choices.all { it.kind == "catalog" })
                    }
                    Expected.BRAND_ONLY -> {
                        // Some brands have only one supported catalog model (e.g., Citroen).
                        assertTrue("A brand is not an identified model: $text",
                            parsed.choices.isNotEmpty())
                        assertTrue(parsed.choices.all { it.kind == "catalog" })
                    }
                    Expected.BRAND_CONFLICT ->
                        assertTrue("Must warn about mismatch: $text", parsed.warnings.isNotEmpty())
                }
                tested++
            }
        }
        assertEquals(1000, tested)
        assertEquals(1000, distinct.size)
    }

    @Test fun oneHundredFiftyFollowUpCorrectionsDoNotLeakBetweenFields() {
        var tested = 0
        verifiedCars.forEach { (_, key) ->
            val previous = VehicleSpec(carKey = key, year = 1398, mileage = 40_000L,
                color = "سفید", parts = mapOf("کاپوت" to PartState.PAINTED))
            val color = parser.parse("نه مشکیه", previous).spec
            assertEquals("car lost after color correction: $key", key, color.carKey)
            assertEquals("مشکی", color.color)
            assertEquals(40_000L, color.mileage)
            tested++

            val km = parser.parse("کارکرد ۲۵ هزار", previous).spec
            assertEquals("car lost after odometer correction: $key", key, km.carKey)
            assertEquals(25_000L, km.mileage)
            assertEquals(1398, km.year)
            assertEquals(PartState.PAINTED, km.parts["کاپوت"])
            tested++

            val body = parser.parse("کاپوت تعویض شده", previous).spec
            assertEquals("car lost after body correction: $key", key, body.carKey)
            assertEquals(PartState.REPLACED, body.parts["کاپوت"])
            assertEquals("سفید", body.color)
            assertEquals(40_000L, body.mileage)
            tested++
        }
        assertEquals(150, tested)
    }
}
