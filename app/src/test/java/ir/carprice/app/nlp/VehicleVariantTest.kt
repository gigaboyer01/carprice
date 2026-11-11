package ir.carprice.app.nlp

import org.junit.Assert.*
import org.junit.Test

class VehicleVariantTest {
    private val parser = PersianCarParser()
    @Test fun x33CrossAutomaticIsDistinctFromOrdinaryX33() {
        listOf("ایکس ۳۳ کراس اتومات", "MVM X33 CROSS auto", "ایکس۳۳ کراس اتوماتیک").forEach { text ->
            val spec = parser.parse("$text مدل ۱۴۰۳").spec
            assertEquals(text, "mvm_x33_cross", spec.carKey)
            assertEquals(text, "اتوماتیک", spec.trim)
            assertEquals(text, 1403, spec.year)
        }
        assertEquals("mvm_x33", parser.parse("ایکس ۳۳ مدل ۱۴۰۳").spec.carKey)
        assertEquals("mvm_x33_s", parser.parse("X33 S مدل ۱۴۰۰").spec.carKey)
    }
    @Test fun otherProviderModelsRemainDistinct() {
        val cases = mapOf("دنا" to "dena_base", "دنا پلاس" to "dena",
            "۲۰۶ صندوقدار" to "peugeot_206_sd", "207 SD" to "peugeot_207_sd",
            "207 MC" to "peugeot_207_mc", "تیگو ۷ پرو" to "chery_tiggo7_pro",
            "تیگو ۷" to "chery_tiggo7", "کرولا کراس" to "toyota_corolla_cross",
            "CS35 Plus" to "changan_cs35_plus", "ریو صندوقدار" to "kia_rio_sedan")
        cases.forEach { (name, expected) -> assertEquals(name, expected, parser.parse("$name مدل ۱۴۰۲").spec.carKey) }
    }
    @Test fun x22ProIsATrimAndX55ProIsAModel() {
        val x22 = parser.parse("X22 Pro auto مدل ۱۴۰۲").spec
        assertEquals("mvm_x22", x22.carKey)
        assertTrue(x22.trim.orEmpty().contains("پرو"))
        assertTrue(x22.trim.orEmpty().contains("اتوماتیک"))
        val x55 = parser.parse("X55 Pro مدل ۱۴۰۲").spec
        assertEquals("mvm_x55_pro", x55.carKey)
        assertNull(x55.trim)
    }
    @Test fun unrecognizedVariantDoesNotSilentlyBecomeTheBaseModel() {
        val result = parser.parse("X33 Pro مدل ۱۴۰۳")
        assertNull(result.spec.carKey)
        assertTrue(result.warnings.any { it.contains("تأیید نشده") })
    }
    @Test fun changingToCrossDoesNotCarryPriorVehicleSpecifications() {
        val previous = parser.parse("ایکس ۳۳ مدل ۱۴۰۰ سفید ۶۰ هزار کار").spec
        val next = parser.parse("ایکس ۳۳ کراس اتومات مدل ۱۴۰۳", previous).spec
        assertEquals("mvm_x33_cross", next.carKey)
        assertEquals("اتوماتیک", next.trim)
        assertNull(next.color)
        assertNull(next.mileage)
    }
}
