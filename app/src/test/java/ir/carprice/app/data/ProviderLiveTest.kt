package ir.carprice.app.data

import ir.carprice.app.domain.PartState
import ir.carprice.app.domain.VehicleSpec
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.URL

/** Explicit opt-in: exercises the real client and sends multiple live read-only requests. */
class ProviderLiveTest {
    @Test fun oldVehicleBrandDoesNotResolveNewAmbiguousModel() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val spec = VehicleSpec(carKey = "search:X3", year = 2024, mileage = 10000, color = "سفید", overall = "بدنه بدون رنگ")
        val result = PriceClient().getBasePrice(spec, listOf("بی ام و X3 مدل ۲۰۲۴", "X3 مدل ۲۰۲۴"))
        assertTrue("brand from old message must not be used: ${result.detail}",
            !result.available && result.detail.startsWith("مدل خودرو مبهم"))
    }

    @Test fun fiftyDistinctModels() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val html = URL("https://www.hamrah-mechanic.com/carprice/").readText()
        val match = Regex("<script[^>]*id=[\\\"']__NEXT_DATA__[\\\"'][^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL).find(html)!!
        val groups = JSONObject(match.groupValues[1]).getJSONObject("props").getJSONObject("pageProps").getJSONArray("brandPricesList")
        val unique = linkedMapOf<Int, JSONObject>()
        for (i in 0 until groups.length()) {
            val rows = groups.getJSONObject(i).getJSONArray("carPriceOnBrandDetails")
            for (j in 0 until rows.length()) {
                val row = rows.getJSONObject(j)
                unique.putIfAbsent(row.getInt("carModelId"), row)
            }
        }
        val cars = unique.values.take(50)
        assertTrue("50 distinct models required", cars.size == 50)
        var success = 0
        val rejected = mutableListOf<String>()
        cars.forEachIndexed { index, row ->
            val model = row.getString("modelName").trim()
            val brand = row.getString("brandName").trim()
            val trim = row.getString("carTypeName").trim()
            val part = if (index % 2 == 0) PartState.PAINTED else PartState.REPLACED
            val spec = VehicleSpec(carKey = "search:$model", year = row.getInt("carYear"),
                mileage = (index + 1) * 1000L, color = "سفید", trim = trim, parts = mapOf("کاپوت" to part))
            val result = PriceClient().getBasePrice(spec, listOf("$brand $model مدل ${row.getInt("carYear")} $trim"))
            if (result.available && result.detail.contains(brand) && result.detail.contains(model)) success++
            else rejected += "$brand $model: ${result.status}: ${result.detail}"
        }
        println("LIVE CLIENT: $success/50 returned a price; ${rejected.size} returned a handled error")
        rejected.forEach(::println)
        assertTrue("Some live client scenarios did not return the requested model and price", success == 50)
    }
}
