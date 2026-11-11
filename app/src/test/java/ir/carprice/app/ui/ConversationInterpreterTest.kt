package ir.carprice.app.ui

import ir.carprice.app.domain.*
import ir.carprice.app.nlp.PersianCarParser
import org.junit.Assert.*
import org.junit.Test

class ConversationInterpreterTest {
    private val interpreter = ConversationInterpreter(PersianCarParser())
    private val original = VehicleSpec(carKey = "peugeot_207", year = 1400, mileage = 50000, trim = "اتوماتیک")
    private fun session(detail: String) = ChatSession("test", original,
        listOf(ChatMessage("estimate", "نتیجه", result = PriceResult(status = "unavailable", detail = detail))))

    @Test fun mileageCorrectionAfterEstimateKeepsCarAndTrim() {
        val result = interpreter.parse("کارکردش ۶۰ هزار بود", session("تیپ خودرو مبهم است"))
        assertEquals(60000L, result.spec.mileage)
        assertEquals("اتوماتیک", result.spec.trim)
        assertEquals("peugeot_207", result.spec.carKey)
    }

    @Test fun exactTrimAnswerFillsPendingQuestion() {
        val result = interpreter.parse("اتوماتیک سقف شیشه ای", session("تیپ خودرو مبهم است"))
        assertEquals("اتوماتیک سقف شیشه ای", result.spec.trim)
        assertEquals(50000L, result.spec.mileage)
    }

    @Test fun unknownModelAnswerKeepsPreviouslyProvidedYear() {
        val pending = ChatSession("test", VehicleSpec(year = 1400),
            listOf(ChatMessage("assistant", "نام دقیق خودرو را بنویس؛ مثلاً پژو ۲۰۷")))
        val result = interpreter.parse("تویوتا کمری", pending)
        assertEquals("toyota_camry", result.spec.carKey)
        assertEquals(1400, result.spec.year)
    }

    @Test fun anEnglishBrandIsNotMisreadAsTrimAfterFailedPricing() {
        val current = ChatSession("waiting", VehicleSpec(carKey = "peugeot_207", year = 1400),
            listOf(ChatMessage("estimate", "نتیجه", result = PriceResult(
                status = "needs_choice", detail = "تیپ خودرو مبهم است"
            ))))
        val answer = interpreter.parse("MVM مدل ۱۴۰۲", current)
        assertNull(answer.spec.carKey)
        assertEquals(1402, answer.spec.year)
        assertTrue(answer.choices.size >= 3)
    }

    @Test fun answeringWithEnglishBrandKeepsClickableChoices() {
        val session = ChatSession("waiting", VehicleSpec(),
            listOf(ChatMessage("assistant", "نام دقیق خودرو را بنویس؛ مثلاً پژو ۲۰۷")))
        val result = interpreter.parse("MVM مدل ۱۴۰۲", session)
        assertNull(result.spec.carKey)
        assertEquals(1402, result.spec.year)
        assertEquals(setOf("mvm_x22", "mvm_x33", "mvm_x33_cross", "mvm_x33_s", "mvm_x55", "mvm_x55_pro"),
            result.choices.mapNotNull { it.value }.toSet())
    }

    @Test fun newConversationDoesNotInheritOldVehicle() {
        val result = interpreter.parse("پژو ۲۰۶ مدل ۱۳۹۸", ChatSession("new"))
        assertEquals("peugeot_206", result.spec.carKey)
        assertNull(result.spec.mileage)
    }
}
