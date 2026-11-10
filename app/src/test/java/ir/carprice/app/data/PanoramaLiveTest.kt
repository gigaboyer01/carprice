package ir.carprice.app.data

import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class PanoramaLiveTest {
    private val parser = PersianCarParser()

    @Test fun unspecified207TrimUsesManualSemiFull() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val message = "پژو ۲۰۷ مدل ۱۴۰۰"
        val result = PriceClient().getBasePrice(parser.parse(message).spec, listOf(message))
        assertTrue(result.detail, result.available)
        assertTrue(result.detail.contains("دنده ای نیمه فول"))
        assertTrue(result.detail.contains("به‌طور خودکار انتخاب شد"))
    }

    @Test fun panoramicAutomaticWithoutEngineAsksForClarification() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val message = "پژو ۲۰۷ مدل ۱۴۰۴ پانا اتو"
        val result = PriceClient().getBasePrice(parser.parse(message).spec, listOf(message))
        println("ambiguous: ${result.status}: ${result.detail}")
        assertFalse(result.available)
        assertTrue(result.detail.startsWith("تیپ خودرو مبهم"))
        assertFalse(result.detail.contains("دنده ای"))
    }

    @Test fun panoramicAutomaticWithEngineSelectsGlassRoofAutomatic() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val message = "پژو ۲۰۷ مدل ۱۴۰۴ پانا auto TU5P سفید، ۱۰ هزار کار"
        val parsed = parser.parse(message)
        val result = PriceClient().getBasePrice(parsed.spec, listOf(message))
        println("exact: ${result.status}: ${result.detail}")
        assertTrue(result.detail, result.available)
        assertTrue(result.detail.contains("اتوماتیک سقف شیشه ای - TU5P"))
    }

    @Test fun abbreviatedAnswerAfterQuestionIsNormalized() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val original = parser.parse("پژو ۲۰۷ مدل ۱۴۰۴").spec
        val answer = "پانا auto TU5P"
        val result = PriceClient().getBasePrice(original.copy(trim = answer), listOf(answer))
        assertTrue(result.detail, result.available)
        assertTrue(result.detail.contains("اتوماتیک سقف شیشه ای - TU5P"))
    }
}
