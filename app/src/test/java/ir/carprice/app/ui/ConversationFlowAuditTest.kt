package ir.carprice.app.ui

import ir.carprice.app.domain.ChatMessage
import ir.carprice.app.domain.ChatSession
import ir.carprice.app.domain.PartState
import ir.carprice.app.domain.PriceResult
import ir.carprice.app.domain.VehicleSpec
import ir.carprice.app.nlp.PersianCarParser
import org.junit.Assert.*
import org.junit.Test

class ConversationFlowAuditTest {
    private val interpreter = ConversationInterpreter(PersianCarParser())
    private val old = VehicleSpec(carKey = "peugeot_207", year = 1400, mileage = 75000,
        color = "سفید", parts = mapOf("کاپوت" to PartState.REPLACED))
    private fun session() = ChatSession("audit", old, listOf(
        ChatMessage("estimate", "نتیجه", spec = old,
            result = PriceResult(low = 1, high = 2, status = "estimate", detail = "تست"))
    ))

    @Test fun unrelatedReplyWhileAskingForTrimDoesNotBecomeTrim() {
        val waiting = ChatSession("waiting", VehicleSpec(carKey = "peugeot_pars"),
            listOf(ChatMessage("assistant", "ابتدا تیپ خودرو را بنویس (مثلاً «تیپ: LX»)؛ سپس سال ساخت را مشخص کن.")))
        val result = interpreter.parse("امروز هوا چطوره؟", waiting)
        assertNull(result.spec.trim)
        assertEquals("peugeot_pars", result.spec.carKey)
    }

    @Test fun explicitTrimReplyIsPreservedBeforeYear() {
        val waiting = ChatSession("waiting", VehicleSpec(carKey = "peugeot_pars"),
            listOf(ChatMessage("assistant", "ابتدا تیپ خودرو را بنویس (مثلاً «تیپ: LX»)؛ سپس سال ساخت را مشخص کن.")))
        val result = interpreter.parse("تیپ: LX", waiting)
        assertTrue(result.spec.trim.orEmpty().contains("lx", ignoreCase = true))
        assertNull(result.spec.year)
    }

    @Test fun mileageCorrectionPreservesVehicleAndDamage() {
        val result = interpreter.parse("کارکردش ۶۰ هزار بود", session())
        assertEquals(60000L, result.spec.mileage)
        assertEquals(old.carKey, result.spec.carKey)
        assertEquals(old.parts, result.spec.parts)
    }

    @Test fun partCorrectionPreservesOtherFields() {
        val result = interpreter.parse("کاپوت سالمه", session())
        assertFalse(result.spec.parts.containsKey("کاپوت"))
        assertEquals(old.mileage, result.spec.mileage)
        assertEquals(old.carKey, result.spec.carKey)
    }

    @Test fun unrelatedTextDoesNotChangeVehicle() {
        val result = interpreter.parse("امروز هوا چطوره؟", session())
        assertEquals(old, result.spec)
        assertTrue(result.changed.isEmpty())
    }

    @Test fun knownNewVehicleResetsPreviousDetails() {
        val result = interpreter.parse("پژو ۲۰۶ مدل ۱۳۹۸", session())
        assertEquals("peugeot_206", result.spec.carKey)
        assertEquals(1398, result.spec.year)
        assertNull(result.spec.mileage)
        assertTrue(result.spec.parts.isEmpty())
    }

    @Test fun unknownNewVehicleMustNotReusePreviousCar() {
        val result = interpreter.parse("پژو ۴۰۵ مدل ۱۳۹۸", session())
        println("unknown new car: ${result.spec}; changed=${result.changed}")
        assertNotEquals("Previous car must not silently survive a vehicle change", old.carKey, result.spec.carKey)
    }

    @Test fun comparisonWithAnotherCarMustNotSilentlySwitch() {
        val result = interpreter.parse("این ماشین از پراید بهتره؟", session())
        println("comparison: ${result.spec}; changed=${result.changed}")
        assertEquals("A comparison is not a request to replace the car", old.carKey, result.spec.carKey)
    }

    @Test fun twoCarsInOneMessageMustNotSilentlySelectOne() {
        val result = interpreter.parse("قیمت پژو ۲۰۶ و پراید مدل ۱۳۹۸", ChatSession("new"))
        println("two cars: ${result.spec}; changed=${result.changed}")
        assertNull("Ambiguous vehicle should require clarification", result.spec.carKey)
    }

    @Test fun unrelatedNumericTextMustNotBecomeYear() {
        val result = interpreter.parse("شماره سفارش ۱۳۹۸", session())
        println("unrelated number: ${result.spec}; changed=${result.changed}")
        assertEquals("An unrelated order number is not a model year", old.year, result.spec.year)
    }

    @Test fun explicitNewVehicleDoesNotKeepMileageFromOldOne() {
        val result = interpreter.parse("حالا پراید مدل ۱۳۹۵", session())
        assertEquals("pride", result.spec.carKey)
        assertNull(result.spec.mileage)
    }

    @Test fun ambiguousMessagePreservesCurrentSpecAndExplains() {
        val result = interpreter.parse("پراید و پژو ۲۰۶ مدل ۱۳۹۸", session())
        assertEquals(old, result.spec)
        assertTrue(result.warnings.any { it.contains("چند خودرو") })
    }

    @Test fun comparisonPreservesCurrentDetailsAndExplains() {
        val result = interpreter.parse("پراید نسبت به این خودرو چطوره؟", session())
        assertEquals(old, result.spec)
        assertTrue(result.warnings.any { it.contains("مقایسه") })
    }

    @Test fun explicitYearCorrectionWorksWithoutVehicleName() {
        val result = interpreter.parse("مدل ۱۳۹۸", session())
        assertEquals(1398, result.spec.year)
        assertEquals(old.carKey, result.spec.carKey)
        assertEquals(old.mileage, result.spec.mileage)
    }

    @Test fun yearByItselfCanCorrectCurrentCar() {
        val result = interpreter.parse("۱۳۹۸", session())
        assertEquals(1398, result.spec.year)
        assertEquals(old.carKey, result.spec.carKey)
    }

    @Test fun unknownNewVehicleDropsOldDamageAndMileage() {
        val result = interpreter.parse("تویوتا کمری مدل ۲۰۱۷ سفید", session())
        assertEquals("toyota_camry", result.spec.carKey)
        assertEquals(2017, result.spec.year)
        assertNull(result.spec.mileage)
        assertTrue(result.spec.parts.isEmpty())
    }

    @Test fun newVehicleWithConversationalPrefixDoesNotPolluteName() {
        val result = interpreter.parse("حالا قیمت پژو ۴۰۵ مدل ۱۳۹۸", session())
        assertEquals("peugeot_405", result.spec.carKey)
        assertEquals(1398, result.spec.year)
        assertNull(result.spec.mileage)
    }
}
