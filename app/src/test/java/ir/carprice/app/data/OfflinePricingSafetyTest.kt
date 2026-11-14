package ir.carprice.app.data

import ir.carprice.app.domain.ChassisDamageSeverity
import ir.carprice.app.domain.PartState
import ir.carprice.app.domain.PendingBodyGroup
import ir.carprice.app.domain.PriceResult
import ir.carprice.app.domain.VehicleSpec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Safe valuation contracts. Any accidental request fails loudly in the injected
 * transport, while the CI offline guard rejects even unmocked requests.
 */
class OfflinePricingSafetyTest {
    private val basic = VehicleSpec(
        carKey = "peugeot_207", year = 1402, mileage = 10000L,
        color = "سفید", overall = "بدنه بدون رنگ (طبق گفته کاربر)"
    )

    @Test fun incompleteOrContradictoryBodyNeverFetches() = runBlocking {
        var attemptedCalls = 0
        val client = PriceClient { path ->
            attemptedCalls++
            throw AssertionError("HTTP transport must not be reached for incomplete state: $path")
        }
        val impossibleGroup = PendingBodyGroup(id = 1, kind = "درب", area = "جلو",
            state = PartState.PAINTED, quantity = 3)
        val cases = listOf(
            basic.copy(mileage = null) to "needs_choice",
            basic.copy(color = null) to "needs_choice",
            basic.copy(bodyConflicts = setOf("کاپوت")) to "needs_choice",
            basic.copy(pendingBodyGroups = listOf(impossibleGroup)) to "unavailable",
            basic.copy(parts = mapOf("کاپوت" to PartState.PAINTLESS_REPAIRED)) to "unavailable",
            basic.copy(parts = mapOf("شاسی جلو" to PartState.HIT),
                chassisSeverities = mapOf("شاسی جلو" to ChassisDamageSeverity.SEVERE)) to "unavailable"
        )
        for ((spec, expectedStatus) in cases) {
            val result = client.getBasePrice(spec)
            assertFalse(result.detail, result.available)
            assertEquals(spec.toString(), expectedStatus, result.status)
        }
        assertEquals("Provider must never be contacted for these cases", 0, attemptedCalls)
    }

    @Test fun completePricingCanUseOnlyInjectedFakeResponses() = runBlocking {
        val requests = mutableListOf<String>()
        val client = PriceClient { path ->
            requests += path
            when {
                "brand-model-search" in path -> """
                    {"status":0,"result":{"models":[
                    {"modelId":553,"modelName":"X33 کراس","brandName":"مدیران خودرو",
                     "brandEnglishName":"modirankhodro","modelEnglishName":"x33-cross"}]}}
                """.trimIndent()
                "getcartypenew" in path -> """
                    {"isSuccess":true,"data":{"result":[
                    {"carTypeId":2679,"carYear":1403,"carTypeName":"اتوماتیک"}]}}
                """.trimIndent()
                path.startsWith("/carprice/") -> """
                    <script id="__NEXT_DATA__">{"props":{"pageProps":{
                    "typeId":"2679","kilometer":"10000","color":"ColorWhite",
                    "price":{"priceDown":1000000000,"priceUp":1200000000,
                    "year":1403,"carModelId":553}}}}</script>
                """.trimIndent()
                else -> throw AssertionError("Unexpected provider path: $path")
            }
        }
        val spec = VehicleSpec(carKey = "mvm_x33_cross", year = 1403,
            trim = "اتوماتیک", mileage = 10000L, color = "سفید",
            overall = "بدنه بدون رنگ (طبق گفته کاربر)")
        val result = client.getBasePrice(spec, listOf("ام وی ام ایکس ۳۳ کراس اتوماتیک"))
        assertTrue(result.detail, result.available)
        assertEquals(1000000000L, result.low)
        assertEquals(1200000000L, result.high)
        assertEquals(1100000000L, result.midpoint)
        assertTrue(requests.any { it.contains("getcartypenew") })
        assertTrue(requests.any { it.contains("kilometer=10000") })
        assertTrue(requests.any { it.contains("bodycondition=WithoutColor") })
        // All requests above are just strings consumed by the in-memory callback.
    }

    @Test fun ciGuardsUnmockedProviderHttpBeforeOpeningConnection() = runBlocking {
        assumeTrue("This test requires CARPRICE_OFFLINE_TESTS=1",
            System.getenv("CARPRICE_OFFLINE_TESTS") == "1")
        val result = PriceClient().getBasePrice(basic)
        assertEquals("offline_test", result.status)
        assertFalse(result.available)
    }
}
