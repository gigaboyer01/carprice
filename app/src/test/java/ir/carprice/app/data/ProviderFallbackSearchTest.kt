package ir.carprice.app.data

import ir.carprice.app.domain.VehicleSpec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class ProviderFallbackSearchTest {
    @Test fun providerEnglishHintsFindOtherwiseUnsearchableModels() = runBlocking {
        val cases = listOf(Triple("VX(QX)", "vq", 587), Triple("کاپراB", "caprab", 665),
            Triple("تایرونL", "tayronl", 673), Triple("استارH", "starh", 678))
        for ((name, query, id) in cases) {
            val requests = mutableListOf<String>()
            val client = PriceClient { path ->
                requests += path
                if ("brand-model-search" in path) {
                    val term = URLDecoder.decode(path.substringAfter("search="), "UTF-8")
                    val rows = if (term == query) """[{"modelId":$id,"modelName":"$name"}]""" else "[]"
                    """{"status":0,"result":{"models":$rows}}"""
                } else {
                    assertTrue(path.contains("modelId=[$id]"))
                    """{"isSuccess":true,"data":{"result":[{"carTypeId":1,"carYear":1404}]}}"""
                }
            }
            assertNull(name, client.checkModelYear(VehicleSpec(carKey = "search:$name", year = 1404)))
            assertEquals(name, 1, requests.count { it.contains("modelId=[$id]") })
        }
    }
}
