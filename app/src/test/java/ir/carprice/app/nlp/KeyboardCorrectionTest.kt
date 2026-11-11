package ir.carprice.app.nlp

import org.junit.Assert.*
import org.junit.Test

class KeyboardCorrectionTest {
    private val parser = PersianCarParser()
    @Test fun mileageTyposAreRecognized() {
        listOf("کارکزذ", "کارکزد", "کارکزذش").forEach { typo ->
            assertEquals(60000L, parser.parse("پژو ۲۰۷ مدل ۱۴۰۰ $typo ۶۰ هزار").spec.mileage)
        }
    }
    @Test fun sportIsRecognizedInBothLanguages() {
        listOf("sport", "اسپورت", "اسپرت", "sporrt").forEach {
            assertTrue(it, parser.parse("x55 pro ۱۴۰۲ $it").spec.trim.orEmpty().contains("اسپرت"))
        }
    }
    @Test fun unrelatedWordsAndNumbersStayUnchanged() {
        assertEquals("کارکرد 12345 رنگ نیست", KeyboardCorrection.correct("کارکرد 12345 رنگ نیست"))
        assertEquals("سال 1402", KeyboardCorrection.correct("سال 1402"))
    }
}
