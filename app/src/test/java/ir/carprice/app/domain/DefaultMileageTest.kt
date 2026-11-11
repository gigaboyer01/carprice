package ir.carprice.app.domain

import ir.carprice.app.data.SessionJson
import ir.carprice.app.nlp.PersianCarParser
import org.junit.Assert.*
import org.junit.Test

class DefaultMileageTest {
    private val spec = VehicleSpec(carKey = "mvm_x55_pro", year = 1400)
    private fun apply(value: VehicleSpec) = withDefaultMileage(value, persianYear = 1405, gregorianYear = 2026)

    @Test fun estimatesByModelYearInBothCalendars() {
        assertEquals(150000L, apply(spec).mileage)
        assertEquals(180000L, apply(spec.copy(year = 2020)).mileage)
        assertEquals(0L, apply(spec.copy(year = 1406)).mileage)
    }
    @Test fun preservesExplicitMileageAndUpdatesPreviousDefault() {
        assertEquals(0L, apply(spec.copy(mileage = 0)).mileage)
        val estimated = apply(spec)
        assertTrue(estimated.mileageIsDefault)
        assertEquals(90000L, apply(estimated.copy(year = 1402)).mileage)
        val changed = PersianCarParser().parse("کارکرد ۶۰ هزار", estimated).spec
        assertEquals(60000L, apply(changed).mileage)
        assertFalse(changed.mileageIsDefault)
    }
    @Test fun remembersWhetherMileageWasInferred() {
        val estimated = apply(spec)
        val restored = SessionJson.parseSpec(SessionJson.spec(estimated))
        assertEquals(estimated.mileage, restored.mileage)
        assertTrue(restored.mileageIsDefault)
        assertFalse(SessionJson.parseSpec("""{"mileage":60000}""").mileageIsDefault)
    }
    @Test fun needsARecognizedCarAndYear() {
        assertNull(apply(spec.copy(carKey = null)).mileage)
        assertNull(apply(spec.copy(year = null)).mileage)
        assertNull(apply(spec.copy(notes = listOf("کارکرد نامعتبر است؛ کارکرد دقیق را دوباره بنویس."))).mileage)
    }
}
