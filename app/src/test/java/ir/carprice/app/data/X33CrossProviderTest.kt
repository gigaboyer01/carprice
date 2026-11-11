package ir.carprice.app.data

import ir.carprice.app.domain.VehicleSpec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class X33CrossProviderTest {
    @Test fun crossAutomaticUsesCorrectModelAndType() = runBlocking {
        var typePath = ""
        var pricePath = ""
        val client = PriceClient { path -> when {
            path.contains("brand-model-search") -> """{"status":0,"result":{"models":[{"modelId":78,"modelName":"ام وی ام x33","brandName":"مدیران خودرو","brandEnglishName":"modirankhodro","modelEnglishName":"x33"},{"modelId":553,"modelName":"X33 کراس","brandName":"مدیران خودرو","brandEnglishName":"modirankhodro","modelEnglishName":"x33-cross"}]}}"""
            path.contains("getcartypenew") -> {
                typePath = path
                """{"isSuccess":true,"data":{"result":[{"carTypeId":2679,"carYear":1403,"carTypeName":"اتوماتیک"},{"carTypeId":2680,"carYear":1403,"carTypeName":"دنده ای"}]}}"""
            }
            else -> {
                pricePath = path
                """<script id="__NEXT_DATA__">{"props":{"pageProps":{"typeId":"2679","kilometer":"10000","color":"ColorWhite","price":{"priceDown":100,"priceUp":200,"year":1403,"carModelId":553}}}}</script>"""
            }
        } }
        val spec = VehicleSpec(carKey = "mvm_x33_cross", year = 1403, trim = "اتوماتیک",
            mileage = 10000, color = "سفید", overall = "بدنه بدون رنگ")
        assertNull(client.checkModelYear(spec))
        assertTrue(typePath, typePath.contains("modelId=[553]"))
        val result = client.getBasePrice(spec, listOf("ایکس ۳۳ کراس اتومات"))
        assertTrue(result.detail, result.available)
        assertTrue(pricePath, pricePath.contains("/1403/2679/"))
    }
}
