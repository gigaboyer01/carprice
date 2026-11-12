package ir.carprice.app.data

import ir.carprice.app.domain.VehicleSpec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class GuidedPricingTest {
    private val spec = VehicleSpec(carKey = "peugeot_pars", modelId = 76, year = 1398)
    private fun response(rows: String) = """{"isSuccess":true,"data":{"result":$rows}}"""

    @Test fun missingTrimOffersProviderOptionsFirst() = runBlocking {
        val client = PriceClient { response("""[{"carTypeId":1,"carYear":1398,"carTypeName":"LX"},{"carTypeId":2,"carYear":1398,"carTypeName":"اتوماتیک"}]""") }
        val result = client.checkModelYear(spec, requireTrimChoice = true)!!
        assertEquals("needs_choice", result.status)
        assertEquals(listOf("trim", "trim"), result.choices.map { it.kind })
    }

    @Test fun parsTu5AutomaticDoesNotRequireLxToken() = runBlocking {
        val client = PriceClient { response("""[{"carTypeId":2,"carYear":1398,"carTypeName":"اتوماتیک"}]""") }
        assertNull(client.checkModelYear(spec.copy(trim = "tu5 اتوماتیک")))
    }

    @Test fun alternateCalendarYearsRequireConfirmation() = runBlocking {
        val client = PriceClient { path ->
            if ("year=[2020]" in path || "year=[2021]" in path) {
                val year = if ("year=[2020]" in path) 2020 else 2021
                response("""[{"carTypeId":2,"carYear":$year,"carTypeName":"اتوماتیک"}]""")
            } else response("[]")
        }
        val result = client.checkModelYear(spec.copy(year = 1399), requireTrimChoice = true)!!
        assertEquals(listOf("2020", "2021"), result.choices.map { it.value })
        assertTrue(result.choices.all { it.kind == "year" })
    }

    @Test fun gregorianYearCanOfferPersianAlternatives() = runBlocking {
        val client = PriceClient { path ->
            if ("year=[1398]" in path || "year=[1399]" in path) {
                val year = if ("year=[1398]" in path) 1398 else 1399
                response("""[{"carTypeId":2,"carYear":$year,"carTypeName":"اتوماتیک"}]""")
            } else response("[]")
        }
        val result = client.checkModelYear(spec.copy(year = 2020))!!
        assertEquals(setOf("1398", "1399"), result.choices.mapNotNull { it.value }.toSet())
    }

    @Test fun unavailableCalendarLookupIsNotReportedAsMissingYear() = runBlocking {
        val client = PriceClient { path ->
            if ("year=[1399]" in path) response("[]") else throw java.io.IOException()
        }
        assertEquals("unavailable", client.checkModelYear(spec.copy(year = 1399))!!.status)
    }
}
