package ir.carprice.app.data

import ir.carprice.app.domain.*
import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Persistence and price safety for counted/contradictory body statements. */
class BodyDamagePersistenceSafetyTest {
    private val parser = PersianCarParser()

    @Test fun countedClaimsSurviveSerializedChatAndCanContinueFromSecondSelection() {
        val initial = parser.parse("دو گلگیر رنگ شده").spec
        val first = BodyDamageResolver.select(initial,
            BodyDamageResolver.choices(initial).single { it.value == "گلگیر جلو راست" })!!
        val restored = SessionJson.parseSpec(SessionJson.spec(first))
        assertEquals(4, org.json.JSONObject(SessionJson.spec(first)).optInt("version"))
        assertEquals(1, restored.pendingBodyGroups.single().remaining)
        assertEquals("گلگیر جلو راست", restored.pendingBodyGroups.single().selected.single())
        assertEquals(PartState.PAINTED, restored.parts["گلگیر جلو راست"])
        val completed = BodyDamageResolver.select(restored,
            BodyDamageResolver.choices(restored).single { it.value == "گلگیر عقب چپ" })!!
        assertEquals(0, completed.pendingBodyGroups.single().remaining)
        assertEquals(2, completed.parts.size)
        val reloaded = SessionJson.parseSpec(SessionJson.spec(completed))
        assertEquals(0, reloaded.pendingBodyGroups.single().remaining)
        assertEquals(2, reloaded.parts.size)
    }

    @Test fun contradictoryStateSurvivesSerializationAndCanBeCorrected() {
        val conflicting = parser.parse("کاپوت رنگ شده و تعویض شده").spec
        assertTrue("کاپوت" in conflicting.bodyConflicts)
        val restored = SessionJson.parseSpec(SessionJson.spec(conflicting))
        assertTrue("کاپوت" in restored.bodyConflicts)
        val resolved = parser.parse("کاپوت تعویض شده", restored).spec
        assertTrue(resolved.bodyConflicts.isEmpty())
        assertEquals(PartState.REPLACED, resolved.parts["کاپوت"])
    }

    @Test fun oldSnapshotsWithoutNewFieldsRemainReadable() {
        val legacy = """{"version":3,"carKey":"peugeot_206","year":1398,
            "mileage":90000,"parts":{"کاپوت":"PAINTED"},"notes":[]}"""
        val spec = SessionJson.parseSpec(legacy)
        assertEquals("peugeot_206", spec.carKey)
        assertEquals(1398, spec.year)
        assertEquals(PartState.PAINTED, spec.parts["کاپوت"])
        assertTrue(spec.pendingBodyGroups.isEmpty())
        assertTrue(spec.bodyConflicts.isEmpty())
    }

    @Test fun pendingQuantitiesPreventNetworkQueriesDuringValuation() = runBlocking {
        val spec = parser.parse("دو درب رنگ شده").spec.copy(
            carKey = "peugeot_206", year = 1398,
            mileage = 70000L, color = "سفید")
        var attempts = 0
        val client = PriceClient { _ -> attempts++; error("Must not call remote provider") }
        val estimate = client.getBasePrice(spec)
        assertEquals("needs_choice", estimate.status)
        assertTrue(estimate.choices.any { it.kind == "count_part" })
        assertEquals(0, attempts)
    }

    @Test fun contradictoryDamagePreventsNetworkQueriesDuringValuation() = runBlocking {
        val spec = parser.parse("کاپوت رنگ شده و تعویض شده").spec.copy(
            carKey = "peugeot_206", year = 1398,
            mileage = 70000L, color = "سفید")
        var attempts = 0
        val client = PriceClient { _ -> attempts++; error("Must not call remote provider") }
        val estimate = client.getBasePrice(spec)
        assertEquals("needs_choice", estimate.status)
        assertTrue(estimate.detail.contains("متناقض"))
        assertEquals(0, attempts)
    }

    @Test fun impossibleQuantityPreventsPriceAndDoesNotOfferFakeLocations() = runBlocking {
        val initial = parser.parse("سه درب جلو تعویض شده").spec
        val one = BodyDamageResolver.select(initial, BodyDamageResolver.choices(initial).first())!!
        val two = BodyDamageResolver.select(one, BodyDamageResolver.choices(one).first())!!
        assertTrue(BodyDamageResolver.choices(two).isEmpty())
        val spec = two.copy(carKey = "peugeot_206", year = 1398, mileage = 70000L, color = "سفید")
        val result = PriceClient { error("must not fetch") }.getBasePrice(spec)
        assertEquals("unavailable", result.status)
    }
}
