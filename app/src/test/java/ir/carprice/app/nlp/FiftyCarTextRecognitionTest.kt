package ir.carprice.app.nlp

import ir.carprice.app.domain.PartState
import org.junit.Assert.*
import org.junit.Test

/**
 * 50 distinct real-world model mentions, most without brand.
 * Each scenario also asserts year, mileage, color and body-condition extraction.
 */
class FiftyCarTextRecognitionTest {
    private val parser = PersianCarParser()
    private val cases = listOf(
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

    @Test fun fiftyDistinctBrandOptionalVehicles() {
        assertEquals(50, cases.size)
        cases.forEachIndexed { index, (mention, key) ->
            val year = if (index % 2 == 0) 1398 else 2017
            val mileage = (index + 1) * 1000L
            val color = if (index % 2 == 0) "سفید" else "مشکی"
            val body = if (index % 2 == 0) "کاپوت رنگ شده" else "کاپوت تعویض شده"
            val text = "$mention مدل $year، $color، ${index + 1} هزار کار، $body"
            val result = parser.parse(text)
            assertEquals("car #${index + 1} / $text", key, result.spec.carKey)
            assertEquals("year #${index + 1}", year, result.spec.year)
            assertEquals("mileage #${index + 1}", mileage, result.spec.mileage)
            assertEquals("color #${index + 1}", color, result.spec.color)
            assertEquals("body #${index + 1}",
                if (index % 2 == 0) PartState.PAINTED else PartState.REPLACED,
                result.spec.parts["کاپوت"])
        }
    }

    @Test fun sharedNamesRequireSelectionRatherThanGuessing() {
        listOf("سراتو", "ریو", "X5", "S5").forEach { name ->
            val result = parser.parse("$name مدل ۱۳۹۸، ۲۰ هزار کار")
            assertNull("Should be ambiguous: $name", result.spec.carKey)
            assertTrue("Must offer options: $name", result.choices.size >= 2)
            assertTrue(result.choices.all { it.kind == "catalog" })
        }
    }

    @Test fun clearFullNamesResolveSharedModels() {
        assertEquals("saipa_cerato", parser.parse("سراتو سایپا مدل ۱۳۹۷").spec.carKey)
        assertEquals("kia_cerato", parser.parse("کیا سراتو مدل ۲۰۱۷").spec.carKey)
        assertEquals("saipa_rio", parser.parse("ریو سایپا مدل ۱۳۹۱").spec.carKey)
        assertEquals("bmw_x5", parser.parse("بی ام و X5 مدل ۲۰۱۵").spec.carKey)
    }

    @Test fun oneTypoCanStillResolveUniqueModel() {
        assertEquals("hyundai_sonata", parser.parse("سونتا مدل ۲۰۱۷").spec.carKey)
        assertEquals("quick", parser.parse("کویئک مدل ۱۳۹۹").spec.carKey)
    }
}
