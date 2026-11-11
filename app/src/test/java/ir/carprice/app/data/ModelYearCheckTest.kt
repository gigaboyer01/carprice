package ir.carprice.app.data

import ir.carprice.app.domain.VehicleSpec
import ir.carprice.app.domain.ChatMessage
import ir.carprice.app.domain.PriceResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class ModelYearCheckTest {
    private fun client(types: String): PriceClient = PriceClient { path ->
        if (path.contains("brand-model-search"))
            """{"status":0,"result":{"models":[{"modelId":497,"modelName":"ام وی ام x55"},{"modelId":533,"modelName":"ام وی ام x55 پرو"}]}}"""
        else {
            assertTrue("Pro must use its own provider ID", path.contains("modelId=[533]"))
            """{"isSuccess":true,"data":{"result":$types}}"""
        }
    }
    private val pro = VehicleSpec(carKey = "mvm_x55_pro", year = 1400)

    @Test fun absentYearIsReportedAsMissingProviderData() = runBlocking {
        assertTrue(client("[]").checkModelYear(pro)!!.detail.contains("در سرویس تیپی پیدا نشد"))
    }
    @Test fun validAndZeroYearProviderRowsAreAccepted() = runBlocking {
        assertNull(client("""[{"carTypeId":1,"carYear":1400}]""").checkModelYear(pro))
        assertNull(client("""[{"carTypeId":1,"carYear":0}]""").checkModelYear(pro))
    }
    @Test fun networkErrorIsNotReportedAsInvalidYear() = runBlocking {
        val warning = PriceClient { throw IOException() }.checkModelYear(pro)!!
        assertTrue(warning.detail.contains("ممکن نشد"))
    }
    @Test fun malformedProviderResponseIsNotReportedAsInvalidYear() = runBlocking {
        val warning = client("null").checkModelYear(pro)!!
        assertTrue(warning.detail.contains("ممکن نشد"))
    }
    @Test fun ambiguousModelsAreOfferedForConfirmation() = runBlocking {
        val client = PriceClient { path ->
            check(path.contains("brand-model-search"))
            """{"status":0,"result":{"models":[{"modelId":1,"modelName":"x55 pro"},{"modelId":2,"modelModel":"x","modelName":"ام وی ام x55 پرو"}]}}"""
        }
        val result = client.checkModelYear(pro)!!
        assertEquals("needs_choice", result.status)
        assertEquals(setOf(1, 2), result.choices.map { it.id }.toSet())
    }
    @Test fun incompatibleTrimRequiresAnotherChoice() = runBlocking {
        val response = client("""[{"carTypeId":12,"carYear":1400,"carTypeName":"اکسلنت"}]""")
            .checkModelYear(pro.copy(trim = "اسپرت"))!!
        assertEquals("needs_choice", response.status)
        assertEquals("trim", response.choices.single().kind)
    }
    @Test fun selectedTrimMustBelongToModelAndYear() = runBlocking {
        val response = client("""[{"carTypeId":12,"carYear":1400,"carTypeName":"اکسلنت"}]""")
            .checkModelYear(pro.copy(typeId = 99))!!
        assertEquals("model_year_missing", response.status)
    }
    @Test fun resolvedVehicleSurvivesHistoryRoundTrip() {
        val result = PriceResult(status = "estimate", detail = "", low = 1, high = 2,
            resolvedModel = "مدیران خودرو X55 پرو", resolvedTrim = "اکسلنت اسپرت")
        val restored = SessionJson.parseMessages(SessionJson.messages(listOf(ChatMessage("estimate", "", result = result)))).single().result!!
        assertEquals(result.resolvedModel, restored.resolvedModel)
        assertEquals(result.resolvedTrim, restored.resolvedTrim)
    }
}
