package ir.carprice.app.nlp

import org.junit.Assert.*
import org.junit.Test

class CarColorCorrectionTest {
    private val parser = PersianCarParser()

    @Test fun correctionsUseLastAssertedColorNotFirstDictionaryEntry() {
        val initial = parser.parse("۲۰۷ مدل ۱۴۰۰ سفید")
        val corrected = parser.parse("سفید نیست، مشکیه", initial.spec)
        assertEquals("مشکی", corrected.spec.color)
        assertEquals("peugeot_207", corrected.spec.carKey)
        assertEquals(1400, corrected.spec.year)
    }

    @Test fun negatedColorWithoutReplacementClearsOldValue() {
        val original = parser.parse("۲۰۷ مدل ۱۴۰۰ سفید")
        val correction = parser.parse("نه، سفید نیست", original.spec)
        assertNull(correction.spec.color)
    }

    @Test fun compoundColorShouldWinOverItsPrefix() {
        assertEquals("سفید صدفی", parser.parse("تارا مدل ۱۴۰۲ سفید صدفی").spec.color)
    }

    @Test fun lastColorIsUserCorrectionInSingleMessage() {
        assertEquals("قرمز", parser.parse("اول مشکی بود، الان قرمز").spec.color)
    }
}
