package ir.carprice.app.data

import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class PanoramaLiveTest {
    private val parser = PersianCarParser()

    @Test fun missingMileageMustAskBeforeNetworkRequest() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val message = "پژو ۲۰۷ مدل ۱۴۰۰"
        val result = PriceClient().getBasePrice(parser.parse(message).spec, listOf(message))
        assertFalse(result.available)
        assertEquals("needs_choice", result.status)
        assertTrue(result.detail.contains("کارکرد"))
    }

    @Test fun panoramicAutomaticWithoutEngineAsksForClarification() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val message = "پژو ۲۰۷ مدل ۱۴۰۴ پانا اتو، ۱۰ هزار کار، سفید، بدنه بدون رنگ"
        val result = PriceClient().getBasePrice(parser.parse(message).spec, listOf(message))
        println("ambiguous: ${result.status}: ${result.detail}")
        assertFalse(result.available)
        assertTrue(result.detail.startsWith("تیپ خودرو مبهم"))
        assertEquals("needs_choice", result.status)
        assertTrue(result.choices.any { it.kind == "trim" })
    }

    @Test fun panoramicAutomaticWithEngineSelectsGlassRoofAutomatic() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val message = "پژو ۲۰۷ مدل ۱۴۰۴ پانا auto TU5P سفید، ۱۰ هزار کار، بدنه بدون رنگ"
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
        val result = PriceClient().getBasePrice(original.copy(trim = answer, mileage = 10000L, color = "سفید",
            overall = "بدنه بدون رنگ (طبق گفته کاربر)"), listOf(answer))
        assertTrue(result.detail, result.available)
        assertTrue(result.detail.contains("اتوماتیک سقف شیشه ای - TU5P"))
    }
}
