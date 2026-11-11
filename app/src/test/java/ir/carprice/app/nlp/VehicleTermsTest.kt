package ir.carprice.app.nlp

import org.junit.Assert.assertEquals
import org.junit.Test

class VehicleTermsTest {
    @Test fun persianAndEnglishTrimNamesMatch() {
        val parser = PersianCarParser()
        listOf("LX", "ال ایکس", "الایکس").forEach {
            assertEquals("LX", parser.parse("پژو پارس مدل ۱۴۰۱ $it").spec.trim)
        }
        listOf("excellent", "excelent", "اکسلنت", "اکسلننت").forEach {
            assertEquals("اکسلنت", parser.parse("x55 pro ۱۴۰۲ $it").spec.trim)
        }
        assertEquals("IE", parser.parse("x55 pro ۱۴۰۲ آی ای").spec.trim)
    }
}
