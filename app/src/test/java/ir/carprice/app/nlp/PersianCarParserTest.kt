package ir.carprice.app.nlp

import ir.carprice.app.domain.PartState
import ir.carprice.app.domain.VehicleSpec
import org.junit.Assert.*
import org.junit.Test

class PersianCarParserTest {
    private val parser = PersianCarParser()

    @Test fun recognizesCamryAsKnownModel() {
        val result = parser.parse("تویوتا کمری مدل ۲۰۱۷، سفید، ۸۰ هزار کار")
        assertEquals("toyota_camry", result.spec.carKey)
        assertEquals(2017, result.spec.year)
        assertEquals(80000L, result.spec.mileage)
    }

    @Test fun extractsPersianNumbersAndCar() {
        val r = parser.parse("جک جی ۷ مدل ۱۴۰۲ سفید، ۴۵ هزار کار، گلگیر جلو چپ رنگ")
        assertEquals("kmc_j7", r.spec.carKey)
        assertEquals(1402, r.spec.year)
        assertEquals(45000L, r.spec.mileage)
        assertEquals("سفید", r.spec.color)
        assertEquals(PartState.PAINTED, r.spec.parts["گلگیر جلو چپ"])
    }

    @Test fun previousFieldsSurviveCorrection() {
        val a = parser.parse("سراتو سایپا مدل ۹۷ اتومات آپشنال سفید، ۸۰ هزار تا")
        val b = parser.parse("کارکردش ۶۰ هزار بود", a.spec)
        assertEquals("saipa_cerato", b.spec.carKey)
        assertEquals(1397, b.spec.year)
        assertEquals(60000L, b.spec.mileage)
        assertEquals("سفید", b.spec.color)
    }

    @Test fun identifiesSeveralPartsWithSharedStatus() {
        val r = parser.parse("درب عقب راست و گلگیر جلو چپ رنگ شده")
        assertEquals(PartState.PAINTED, r.spec.parts["درب عقب راست"])
        assertEquals(PartState.PAINTED, r.spec.parts["گلگیر جلو چپ"])
    }

    @Test fun distinguishesReplacedFromPainted() {
        val r = parser.parse("کاپوت تعویض، گلگیر جلو راست رنگ")
        assertEquals(PartState.REPLACED, r.spec.parts["کاپوت"])
        assertEquals(PartState.PAINTED, r.spec.parts["گلگیر جلو راست"])
    }

    @Test fun negationMustNotBecomePainted() {
        val r = parser.parse("کاپوت رنگ نیست، شاسی سالم")
        assertEquals(PartState.ORIGINAL, r.spec.parts["کاپوت"])
        assertEquals(PartState.HEALTHY, r.spec.parts["شاسی (محل نامشخص)"])
    }

    @Test fun missingBodyInfoIsUnknown() {
        val r = parser.parse("پژو ۲۰۷ مدل ۱۴۰۰، ۷۵ هزار کار")
        assertTrue(r.spec.parts.isEmpty())
        assertNull(r.spec.overall)
    }

    @Test fun correctsDamageWithoutResettingOtherParts() {
        val initial = parser.parse("کاپوت تعویض، گلگیر جلو راست رنگ")
        val changed = parser.parse("کاپوت سالمه", initial.spec)
        assertEquals(PartState.HEALTHY, changed.spec.parts["کاپوت"])
        assertEquals(PartState.PAINTED, changed.spec.parts["گلگیر جلو راست"])
    }

    @Test fun unpaintedCorrectionReplacesOnlyTheNamedPanel() {
        val first = parser.parse("کاپوت رنگ شده، گلگیر جلو راست رنگ شده")
        for (correction in listOf("کاپوت بیرنگ", "کاپوت بی‌رنگه", "کاپوت بی رنگ", "کاپوت بدونرنگ", "کاپوت رنگنخورده")) {
            val updated = parser.parse(correction, first.spec).spec
            assertEquals(correction, PartState.ORIGINAL, updated.parts["کاپوت"])
            assertEquals(correction, PartState.PAINTED, updated.parts["گلگیر جلو راست"])
            assertNull(correction, updated.overall)
        }
    }

    @Test fun negatingUnpaintedDoesNotAssertOriginalPaint() {
        val first = parser.parse("کاپوت رنگ شده").spec
        assertEquals(PartState.PAINTED, parser.parse("کاپوت بی رنگ نیست", first).spec.parts["کاپوت"])
        assertEquals(PartState.PAINTED, parser.parse("کاپوت بیرنگ نبود", first).spec.parts["کاپوت"])
        val unknownHood = parser.parse("کاپوت بیرنگ نیست و گلگیر جلو راست رنگ شده").spec
        assertNull(unknownHood.parts["کاپوت"])
        assertEquals(PartState.PAINTED, unknownHood.parts["گلگیر جلو راست"])
    }

    @Test fun brandChangeResetsUnrelatedProperties() {
        val first = parser.parse("جک جی۷ مدل ۱۴۰۲ سفید ۴۵ هزار تا")
        val next = parser.parse("پژو ۲۰۶ مدل ۱۳۹۸", first.spec)
        assertEquals("peugeot_206", next.spec.carKey)
        assertNull(next.spec.mileage)
        assertNull(next.spec.color)
    }

    @Test fun numericMileageWithSeparators() {
        val r = parser.parse("کارکرد ۱۲۰٬۰۰۰ کیلومتر")
        assertEquals(120000L, r.spec.mileage)
    }

    @Test fun noHallucinationWhenTextUnknown() {
        val r = parser.parse("ماشین خوب و کم کاره")
        assertEquals(VehicleSpec(), r.spec)
    }
}
