package ir.carprice.app.data

import ir.carprice.app.domain.VehicleSpec
import ir.carprice.app.domain.PartState
import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class NumberedTrimAvailabilityTest {
    private fun client(types: String) = PriceClient { """{"isSuccess":true,"data":{"result":$types}}""" }
    private val rows = """[{"carTypeId":11,"carYear":1398,"carTypeName":"تیپ 2 فول"},{"carTypeId":22,"carYear":1398,"carTypeName":"تیپ 5 نیمه فول"}]"""
    private val spec = VehicleSpec(carKey = "peugeot_206", modelId = 72, year = 1398)

    @Test fun matchingTrimIsAcceptedOnlyForTheRequestedNumber() = runBlocking {
        assertNull(client(rows).checkModelYear(spec.copy(trim = "تیپ 2")))
        assertEquals("needs_choice", client(rows).checkModelYear(spec.copy(trim = "تیپ 3"))!!.status)
        assertEquals("needs_choice", client(rows).checkModelYear(spec.copy(trim = "تیپ 20"))!!.status)
    }
    @Test fun selectedIdMustMatchTheRequestedTrim() = runBlocking {
        assertEquals("needs_choice", client(rows).checkModelYear(spec.copy(trim = "تیپ 2", typeId = 22))!!.status)
    }
    @Test fun excellentIsNotAppliedTo405WhenAbsent() = runBlocking {
        val car = VehicleSpec(carKey = "peugeot_405", modelId = 73, year = 1398, trim = "اکسلنت")
        val response = client("""[{"carTypeId":11,"carYear":1398,"carTypeName":"GLX"}]""").checkModelYear(car)!!
        assertEquals("needs_choice", response.status)
        assertTrue(response.detail.contains("تأیید نشد"))
    }

    @Test fun priceRequestUsesOnlyTheMatchingNumberedTrim() = runBlocking {
        var pricePath = ""
        val client = PriceClient { path ->
            when {
                path.contains("brand-model-search") -> """{"status":0,"result":{"models":[{"modelId":72,"modelName":"پژو 206","brandName":"پژو","brandEnglishName":"peugeot","modelEnglishName":"206"}]}}"""
                path.contains("getcartypenew") -> """{"isSuccess":true,"data":{"result":$rows}}"""
                else -> {
                    pricePath = path
                    """<script id="__NEXT_DATA__">{"props":{"pageProps":{"typeId":"11","kilometer":"10000","color":"ColorWhite","price":{"priceDown":100,"priceUp":200,"year":1398,"carModelId":72}}}}</script>"""
                }
            }
        }
        val requested = spec.copy(trim = "تیپ 2", mileage = 10000, color = "سفید", overall = "بدنه بدون رنگ")
        val result = client.getBasePrice(requested)
        assertTrue(result.detail, result.available)
        assertTrue(pricePath, pricePath.contains("/1398/11/"))
        assertEquals("تیپ 2 فول", result.resolvedTrim)
    }

    @Test fun priceRequestNeverSubstitutesAnAbsentTrim() = runBlocking {
        var fetchedPrice = false
        val client = PriceClient { path -> when {
            path.contains("brand-model-search") -> """{"status":0,"result":{"models":[{"modelId":72,"modelName":"پژو 206","brandName":"پژو","brandEnglishName":"peugeot","modelEnglishName":"206"}]}}"""
            path.contains("getcartypenew") -> """{"isSuccess":true,"data":{"result":$rows}}"""
            else -> { fetchedPrice = true; "" }
        } }
        val result = client.getBasePrice(spec.copy(trim = "تیپ 20", mileage = 10000, color = "سفید", overall = "بدنه بدون رنگ"))
        assertFalse(result.available)
        assertFalse(fetchedPrice)
    }

    @Test fun unpaintedCorrectionRemovesHoodFromPriceRequest() = runBlocking {
        val parser = PersianCarParser()
        val previous = parser.parse("پژو ۲۰۶ مدل ۱۳۹۸ تیپ ۲ سفید ۱۰ هزار کار کاپوت رنگ شده").spec.copy(modelId = 72)
        val corrected = parser.parse("کاپوت بیرنگ", previous).spec
        // A clean panel is not a stored part condition. Correcting the only
        // damaged panel must not silently assume the entire car is unpainted.
        assertFalse(corrected.parts.containsKey("کاپوت"))
        assertTrue(corrected.parts.isEmpty())
        assertNull(corrected.overall)
        var pricePath = ""
        val client = PriceClient { path -> when {
            path.contains("brand-model-search") -> """{"status":0,"result":{"models":[{"modelId":72,"modelName":"پژو 206","brandName":"پژو","brandEnglishName":"peugeot","modelEnglishName":"206"}]}}"""
            path.contains("getcartypenew") -> """{"isSuccess":true,"data":{"result":$rows}}"""
            else -> {
                pricePath = path
                """<script id="__NEXT_DATA__">{"props":{"pageProps":{"typeId":"11","kilometer":"10000","color":"ColorWhite","price":{"priceDown":100,"priceUp":200,"year":1398,"carModelId":72}}}}</script>"""
            }
        } }
        val incomplete = client.getBasePrice(corrected)
        assertEquals("needs_choice", incomplete.status)
        assertTrue(incomplete.detail, incomplete.detail.contains("وضعیت بدنه"))
        assertTrue("Must not request a price without a confirmed overall body status", pricePath.isBlank())

        // Only after the user explicitly confirms the entire body is unpainted
        // may pricing proceed. There must never be a paid/damaged hood parameter.
        val confirmed = corrected.copy(overall = "بدنه بدون رنگ (طبق گفته کاربر)")
        val result = client.getBasePrice(confirmed)
        assertTrue(result.detail, result.available)
        assertTrue(pricePath.isNotBlank())
        assertFalse(pricePath.contains("Hood"))
        assertTrue(pricePath, pricePath.contains("bodycondition=WithoutColor"))
    }
}
