package ir.carprice.app.data

import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Explicit read-only live provider checks for both distinct Arrizo models. */
class ArrizoProviderLiveTest {
    @Test fun liveModelsAndPrices() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val parser = PersianCarParser()
        val cases = listOf(
            "آریزو ۵ مدل ۱۳۹۹ توربو اتوماتیک اکسلنت سفید ۶۰ هزار کار بدنه بدون رنگ" to "آریزو 5",
            "آریزو ۵ FL مدل ۱۴۰۳ اسپرت اکسلنت سفید ۳۰ هزار کار بدنه بدون رنگ" to "آریزو 5 FL"
        )
        for ((message, expected) in cases) {
            val spec = parser.parse(message).spec
            val year = PriceClient().checkModelYear(spec)
            assertNull("$message year check: ${year?.detail}", year)
            val result = PriceClient().getBasePrice(spec, listOf(message))
            println("$message -> ${result.status}: ${result.detail}")
            assertTrue("$message: ${result.detail}", result.available)
            assertTrue("$message: ${result.detail}", result.resolvedModel.orEmpty().contains(expected))
        }
    }
}
