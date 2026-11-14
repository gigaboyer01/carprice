package ir.carprice.app.data

import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * 100 independently reported JUnit parameterized offline integration pipelines: text -> spec -> JSON snapshot ->
 * model/trim resolution -> fake price-page response -> validated range.
 * This is NOT an Android UI or real-provider end-to-end test.
 */
@RunWith(Parameterized::class)
class OfflinePipeline100Test(private val iteration: Int) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "case_{0}")
        fun allCases(): Collection<Array<Any>> =
            (0 until 100).map { arrayOf<Any>(it) }
    }

    private val parser = PersianCarParser()

    @Test fun endToEndBusinessPipelineWithFakeTransport() = runBlocking {
            val km = 1000L + iteration * 1234L
            val text = "ام وی ام ایکس ۳۳ کراس اتوماتیک مدل ۱۴۰۳ سفید کارکرد $km کیلومتر بدنه بدون رنگ"
            val parsed = parser.parse(text).spec
            assertEquals(text, "mvm_x33_cross", parsed.carKey)
            assertEquals(text, 1403, parsed.year)
            assertEquals(text, km, parsed.mileage)
            assertEquals(text, "سفید", parsed.color)
            assertTrue(text, parsed.overall.orEmpty().contains("بدنه بدون رنگ"))
            val snapshot = SessionJson.parseSpec(SessionJson.spec(parsed))
            assertEquals(text, parsed, snapshot)

            val requests = mutableListOf<String>()
            val low = 1_000_000_000L + km * 100L
            val high = low + 100_000_000L
            val client = PriceClient { path ->
                requests += path
                when {
                    path.contains("brand-model-search") ->
                        """{"status":0,"result":{"models":[
                        {"modelId":553,"modelName":"X33 کراس","brandName":"مدیران خودرو",
                        "brandEnglishName":"modirankhodro","modelEnglishName":"x33-cross"}]}}"""
                    path.contains("getcartypenew") ->
                        """{"isSuccess":true,"data":{"result":[
                        {"carTypeId":2679,"carYear":1403,"carTypeName":"اتوماتیک"}]}}"""
                    path.startsWith("/carprice/") -> {
                        assertTrue(path, path.contains("kilometer=$km"))
                        assertTrue(path, path.contains("clr=ColorWhite"))
                        assertTrue(path, path.contains("bodycondition=WithoutColor"))
                        """<script id="__NEXT_DATA__">{"props":{"pageProps":{
                        "typeId":"2679","kilometer":"$km","color":"ColorWhite",
                        "price":{"priceDown":$low,"priceUp":$high,
                        "year":1403,"carModelId":553}}}}</script>"""
                    }
                    else -> throw AssertionError("Unexpected request to fake transport: $path")
                }
            }
            assertNull(text, client.checkModelYear(snapshot))
            val result = client.getBasePrice(snapshot, listOf(text))
            assertTrue("$iteration: " + result.detail, result.available)
            assertEquals(text, low, result.low)
            assertEquals(text, high, result.high)
            assertEquals(text, (low + high) / 2L, result.midpoint)
            assertTrue(text, requests.any { it.contains("brand-model-search") })
            assertTrue(text, requests.any { it.contains("getcartypenew") })
            assertTrue(text, requests.any { it.startsWith("/carprice/") })
    }
}
