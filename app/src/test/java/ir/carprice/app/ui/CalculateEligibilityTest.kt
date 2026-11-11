package ir.carprice.app.ui

import ir.carprice.app.domain.ChatSession
import ir.carprice.app.domain.VehicleSpec
import org.junit.Assert.*
import org.junit.Test

class CalculateEligibilityTest {
    @Test fun priceRequiresVerifiedCurrentModelAndYear() {
        val base = ChatUiState(session = ChatSession("test", VehicleSpec(carKey = "mvm_x55_pro", year = 1400)), loaded = true)
        YearCheck.entries.filter { it != YearCheck.VALID }.forEach { assertFalse(it.name, base.copy(yearCheck = it).canCalculate) }
        assertTrue(base.copy(yearCheck = YearCheck.VALID).canCalculate)
        assertFalse(base.copy(yearCheck = YearCheck.VALID, parsing = true).canCalculate)
        assertFalse(base.copy(yearCheck = YearCheck.VALID, calculating = true).canCalculate)
    }
}
