package ir.carprice.app.data

import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class ParsTu5LiveTest {
    private val parser = PersianCarParser()

    @Test fun parsWithoutTrimSelectsRegularVariant() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val message = "پارس مدل ۱۴۰۰"
        val result = PriceClient().getBasePrice(parser.parse(message).spec, listOf(message))
        assertTrue(result.detail, result.available)
        assertTrue(result.detail.contains("تیپ: معمولی"))
        assertTrue(result.detail.contains("به‌طور خودکار انتخاب شد"))
    }

    @Test fun tu5WithSingleCompatibleTrimReturnsLx() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val message = "پارس tu5 مدل ۱۴۰۰ سفید ۸۰ هزار کار"
        val result = PriceClient().getBasePrice(parser.parse(message).spec, listOf(message))
        println("single: ${result.status}: ${result.detail}")
        assertTrue(result.detail, result.available)
        assertTrue(result.detail.contains("تیپ: LX"))
    }

    @Test fun tu5WithDifferentGearboxesAsksForTrim() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val message = "پارس tu5 مدل ۱۳۹۸"
        val result = PriceClient().getBasePrice(parser.parse(message).spec, listOf(message))
        println("ambiguous: ${result.status}: ${result.detail}")
        assertFalse(result.available)
        assertTrue(result.detail.startsWith("تیپ خودرو مبهم"))
        assertTrue(result.detail.contains("LX"))
        assertTrue(result.detail.contains("اتوماتیک"))
    }
}
