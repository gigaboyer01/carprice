package ir.carprice.app.data

import ir.carprice.app.domain.*
import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ChassisDamageSafetyTest {
    private val parser = PersianCarParser()
    private fun base() = VehicleSpec(carKey = "peugeot_206", modelId = 72, year = 1398,
        typeId = 11, trim = "تیپ 2", mileage = 10000, color = "سفید",
        overall = "بدنه بدون رنگ (طبق گفته کاربر)")

    @Test fun missingSeverityOffersSelectionBeforeNetwork() = runBlocking {
        val parsed = parser.parse("شاسی جلو ضربه خورده")
        assertEquals(PartState.HIT, parsed.spec.parts["شاسی جلو"])
        assertNull(parsed.spec.chassisSeverities["شاسی جلو"])
        val result = PriceClient { error("Network must not be called") }.getBasePrice(
            base().copy(parts = parsed.spec.parts))
        assertEquals("needs_choice", result.status)
        assertEquals(3, result.choices.count { it.kind == "chassis_severity" })
    }

    @Test fun ambiguousChassisRequestsFrontOrBack() = runBlocking {
        val parsed = parser.parse("شاسی ضربه جزیی")
        assertEquals(PartState.HIT, parsed.spec.parts["شاسی (محل نامشخص)"])
        assertEquals(2, parsed.choices.count { it.kind == "part" })
        val result = PriceClient { error("Network must not be called") }.getBasePrice(
            base().copy(parts = parsed.spec.parts, chassisSeverities = parsed.spec.chassisSeverities))
        assertEquals("needs_choice", result.status)
        assertEquals(2, result.choices.count { it.kind == "part" })
    }

    @Test fun severeStructuralDamageRequiresExpert() = runBlocking {
        for (word in listOf("کشیدگی شدید", "جوشکاری شدید", "برش شدید")) {
            val parsed = parser.parse("شاسی عقب $word")
            assertEquals(word, ChassisDamageSeverity.SEVERE, parsed.spec.chassisSeverities["شاسی عقب"])
            val result = PriceClient { error("Network must not be called") }.getBasePrice(
                base().copy(parts = parsed.spec.parts, chassisSeverities = parsed.spec.chassisSeverities))
            assertEquals(word, "unavailable", result.status)
        }
    }

    @Test fun shortCorrectionUpdatesSeverity() {
        val original = parser.parse("شاسی جلو ضربه جزئی")
        val corrected = parser.parse("نه متوسط بود", original.spec)
        assertEquals(PartState.HIT, corrected.spec.parts["شاسی جلو"])
        assertEquals(ChassisDamageSeverity.MODERATE, corrected.spec.chassisSeverities["شاسی جلو"])
    }

    @Test fun noImpactClearsSeverityToo() {
        val original = parser.parse("شاسی جلو ضربه جزئی")
        val corrected = parser.parse("شاسی جلو ضربه ندارد", original.spec)
        assertFalse(corrected.spec.parts.containsKey("شاسی جلو"))
        assertFalse(corrected.spec.chassisSeverities.containsKey("شاسی جلو"))
    }

    @Test fun noUnpaintedBaselineWithoutConfirmation() = runBlocking {
        val original = parser.parse("شاسی جلو آسیب جزئی")
        val result = PriceClient { error("Network must not be called") }.getBasePrice(
            base().copy(parts = original.spec.parts, chassisSeverities = original.spec.chassisSeverities, overall = null))
        assertEquals("needs_choice", result.status)
        assertTrue(result.detail.contains("وضعیت رنگ"))
    }

    @Test fun unknownPaintStatusCannotBeAssumedOriginal() = runBlocking {
        val input = parser.parse("شاسی جلو آسیب جزئی")
        val result = PriceClient { error("Network must not be called") }.getBasePrice(
            base().copy(parts = input.spec.parts, chassisSeverities = input.spec.chassisSeverities, overall = "نامشخص"))
        assertEquals("unavailable", result.status)
        assertTrue(result.detail.contains("وضعیت رنگ"))
    }

    @Test fun doubleChassisDamageDoesNotSumRates() = runBlocking {
        val original = parser.parse("شاسی جلو ضربه جزئی، شاسی عقب ضربه متوسط")
        val result = PriceClient { error("Network must not be called") }.getBasePrice(
            base().copy(parts = original.spec.parts, chassisSeverities = original.spec.chassisSeverities))
        assertEquals("unavailable", result.status)
        assertTrue(result.detail.contains("چند قسمت شاسی"))
    }

    @Test fun explicitFormulaExamples() {
        assertEquals(1_920_000_000L to 2_156_000_000L,
            ChassisPricing.adjust(2_000_000_000, 2_200_000_000, ChassisDamageSeverity.MINOR))
        assertEquals(1_800_000_000L to 2_068_000_000L,
            ChassisPricing.adjust(2_000_000_000, 2_200_000_000, ChassisDamageSeverity.MODERATE))
        assertNull(ChassisPricing.adjust(2_000_000_000, 2_200_000_000, ChassisDamageSeverity.SEVERE))
    }
}
