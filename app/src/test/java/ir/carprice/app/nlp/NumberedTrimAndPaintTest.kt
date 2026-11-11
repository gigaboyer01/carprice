package ir.carprice.app.nlp

import ir.carprice.app.domain.PartState
import org.junit.Assert.*
import org.junit.Test

class NumberedTrimAndPaintTest {
    private val parser = PersianCarParser()

    @Test fun numberedTrimsRecognizePersianAndEnglish() {
        for (value in listOf("تیپ ۲", "تیپ۲", "تیب ۲", "type 2", "tip 2", "تیپ دو")) {
            assertEquals(value, "تیپ 2", parser.parse("پژو ۲۰۶ مدل ۱۳۹۸ $value").spec.trim)
        }
    }
    @Test fun aCorrectionReplacesThePreviousNumber() {
        val first = parser.parse("پژو ۲۰۶ مدل ۱۳۹۸ تیپ ۲").spec.copy(typeId = 2)
        val next = parser.parse("تیپ ۵", first).spec
        assertEquals("تیپ 5", next.trim)
        assertNull(next.typeId)
    }
    @Test fun distinctTrimsAreNotSilentlySelected() {
        val result = parser.parse("پژو ۲۰۶ مدل ۱۳۹۸ تیپ ۲ یا تیپ ۵")
        assertNull(result.spec.trim)
        assertTrue(result.warnings.any { it.contains("چند تیپ") })
    }
    @Test fun standaloneNoPaintAndConservativeTypos() {
        listOf("بدون رنگ", "بدون رنگشدگی", "بدون رنگ شدگی", "بی رنگ", "بدوت رنگ", "بدون رنک", "بدون رنگشدکی").forEach {
            assertEquals(it, "بدنه بدون رنگ (طبق گفته کاربر)", parser.parse("پژو ۲۰۶ مدل ۱۳۹۸، $it").spec.overall)
        }
    }
    @Test fun noPaintOnOnePanelIsNotClaimedForWholeCar() {
        val result = parser.parse("پژو ۲۰۶ مدل ۱۳۹۸ کاپوت بدون رنگ")
        assertNull(result.spec.overall)
        assertEquals(PartState.ORIGINAL, result.spec.parts["کاپوت"])
    }
    @Test fun aNegatedNoPaintStatementIsNotAsserted() {
        assertNull(parser.parse("پژو ۲۰۶ مدل ۱۳۹۸ بدون رنگ نیست").spec.overall)
    }
}
