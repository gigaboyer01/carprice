package ir.carprice.app.nlp

import ir.carprice.app.domain.BodyDamageResolver
import ir.carprice.app.domain.PartState
import ir.carprice.app.domain.VehicleSpec
import org.junit.Assert.*
import org.junit.Test

/**
 * Fresh end-to-end parser/domain checks across varied quantity, location,
 * multi-panel, negation and correction messages. No network dependency.
 */
class BodyDamageFollowUpRegressionTest {
    private val parser = PersianCarParser()

    @Test fun sixtyCountedUtterancesPreserveKindStateAndNumber() {
        val kinds = listOf("گلگیر", "درب", "در")
        val quantities = listOf("یک" to 1, "دو" to 2, "۳" to 3, "چهار" to 4)
        val states = listOf(
            "رنگ شده" to PartState.PAINTED,
            "تعویض شده" to PartState.REPLACED,
            "صافکاری شده" to PartState.REPAIRED,
            "ضربه خورده" to PartState.HIT,
            "صافکاری بدون رنگ" to PartState.PAINTLESS_REPAIRED
        )
        var tested = 0
        for (kind in kinds) for ((number, expectedNumber) in quantities)
            for ((damage, expectedState) in states) {
                // "در" and "درب" are both colloquial references to a door.
                val mention = kind
                val text = "$number $mention $damage"
                val parsed = parser.parse(text)
                val family = if (mention == "گلگیر") "گلگیر" else "درب"
                val expectedPanels = listOf("جلو چپ", "جلو راست", "عقب چپ", "عقب راست")
                    .map { "$family $it" }
                if (expectedNumber == 4) {
                    assertEquals("All four panels are fully identified: $text",
                        expectedPanels.associateWith { expectedState },
                        parsed.spec.parts.filterKeys { it in expectedPanels })
                    assertTrue("Do not ask location of all four panels: $text",
                        parsed.spec.pendingBodyGroups.none { it.remaining > 0 })
                    assertTrue(parsed.choices.none { it.kind == "count_part" })
                } else {
                    val group = parsed.spec.pendingBodyGroups.single { it.remaining > 0 }
                    assertEquals(text, expectedNumber, group.quantity)
                    assertEquals(text, family, group.kind)
                    assertEquals(text, expectedState, group.state)
                    assertEquals(text, expectedNumber, group.remaining)
                    assertTrue("Unresolved count requires choices: $text",
                        parsed.choices.any { it.kind == "count_part" })
                }
                assertTrue("No fabricated anonymous single panel: $text",
                    parsed.spec.parts.keys.none { "نامشخص" in it })
                tested++
            }
        assertEquals(60, tested)
    }

    @Test fun selectingOneAfterAnotherKeepsExactlyTwoLocations() {
        val initial = parser.parse("دو گلگیر رنگ شده").spec
        assertTrue(initial.parts.isEmpty())
        assertEquals(4, BodyDamageResolver.choices(initial).size)
        val first = BodyDamageResolver.select(initial,
            BodyDamageResolver.choices(initial).single { it.value == "گلگیر جلو چپ" })!!
        assertEquals(1, first.pendingBodyGroups.single().remaining)
        assertEquals(PartState.PAINTED, first.parts["گلگیر جلو چپ"])
        assertEquals(3, BodyDamageResolver.choices(first).size)
        val second = BodyDamageResolver.select(first,
            BodyDamageResolver.choices(first).single { it.value == "گلگیر عقب راست" })!!
        assertEquals(0, second.pendingBodyGroups.single().remaining)
        assertTrue(BodyDamageResolver.choices(second).isEmpty())
        assertEquals(2, second.parts.size)
        assertEquals(PartState.PAINTED, second.parts["گلگیر عقب راست"])
        assertNull("Must reject duplicate selection",
            BodyDamageResolver.select(second, BodyDamageResolver.choices(initial).first()))
    }

    @Test fun explicitFollowingMessagesFillCountedClaims() {
        val initial = parser.parse("دو درب تعویض شده").spec
        assertEquals(2, initial.pendingBodyGroups.single().remaining)
        val one = parser.parse("درب جلو راننده تعویض شده", initial).spec
        assertEquals(PartState.REPLACED, one.parts["درب جلو چپ"])
        assertEquals(1, one.pendingBodyGroups.single().remaining)
        val two = parser.parse("درب جلو شاگرد تعویض شده", one).spec
        assertEquals(PartState.REPLACED, two.parts["درب جلو راست"])
        assertEquals(0, two.pendingBodyGroups.single().remaining)
        assertEquals(2, two.parts.size)
    }

    @Test fun duplicateExplicitPanelDoesNotConsumeTwoCountSlots() {
        val initial = parser.parse("دو گلگیر رنگ شده").spec
        val once = parser.parse("گلگیر جلو چپ رنگ شده", initial).spec
        val repeated = parser.parse("گلگیر جلو چپ رنگ شده", once).spec
        assertEquals(1, repeated.pendingBodyGroups.single().remaining)
        assertEquals(1, repeated.pendingBodyGroups.single().selected.size)
    }

    @Test fun correctionsReopenPreviouslyCompletedQuantities() {
        val initial = parser.parse("دو گلگیر رنگ شده").spec
        val first = BodyDamageResolver.select(initial,
            BodyDamageResolver.choices(initial).single { it.value == "گلگیر جلو چپ" })!!
        val complete = BodyDamageResolver.select(first,
            BodyDamageResolver.choices(first).single { it.value == "گلگیر عقب راست" })!!
        assertEquals(0, complete.pendingBodyGroups.single().remaining)
        val corrected = parser.parse("گلگیر جلو چپ تعویض شده", complete).spec
        assertEquals(PartState.REPLACED, corrected.parts["گلگیر جلو چپ"])
        assertEquals(1, corrected.pendingBodyGroups.single().remaining)
        assertEquals(PartState.PAINTED, corrected.parts["گلگیر عقب راست"])
    }

    @Test fun shortRepliesResolveOnlyUnambiguousLocations() {
        val initial = parser.parse("یک گلگیر جلو رنگ شده")
        val first = parser.parse("چپ", initial.spec)
        assertEquals(PartState.PAINTED, first.spec.parts["گلگیر جلو چپ"])
        assertTrue(first.spec.pendingBodyGroups.none { it.remaining > 0 })
        val secondQuestion = parser.parse("یک گلگیر عقب رنگ شده", first.spec)
        val second = parser.parse("راست", secondQuestion.spec)
        assertEquals(PartState.PAINTED, second.spec.parts["گلگیر عقب راست"])
        assertTrue(second.spec.pendingBodyGroups.none { it.remaining > 0 })
        val twoDoors = parser.parse("دو درب رنگ شده")
        val located = parser.parse("جلو", twoDoors.spec)
        assertEquals(PartState.PAINTED, located.spec.parts["درب جلو چپ"])
        assertEquals(PartState.PAINTED, located.spec.parts["درب جلو راست"])
        assertTrue(located.spec.pendingBodyGroups.none { it.remaining > 0 })
        val unbounded = parser.parse("یک درب رنگ شده")
        val ambiguous = parser.parse("چپ", unbounded.spec)
        assertEquals(1, ambiguous.spec.pendingBodyGroups.single { it.remaining > 0 }.remaining)
        assertTrue(ambiguous.spec.parts.isEmpty())
    }

    @Test fun twoDifferentCountedKindsKeepTheirOwnDamageStates() {
        val text = "دو درب رنگ شده و یک گلگیر تعویض شده"
        val result = parser.parse(text)
        assertEquals(text, 2, result.spec.pendingBodyGroups.size)
        assertTrue(result.spec.pendingBodyGroups.any {
            it.kind == "درب" && it.quantity == 2 && it.state == PartState.PAINTED
        })
        assertTrue(result.spec.pendingBodyGroups.any {
            it.kind == "گلگیر" && it.quantity == 1 && it.state == PartState.REPLACED
        })
        assertTrue(result.spec.parts.isEmpty())
    }

    @Test fun twoConflictingCountedGroupsAreNotSilentlyMerged() {
        val text = "دو درب رنگ شده و یک درب تعویض شده"
        val result = parser.parse(text)
        assertEquals(text, 2, result.spec.pendingBodyGroups.size)
        assertTrue(result.spec.pendingBodyGroups.any { it.quantity == 2 && it.state == PartState.PAINTED })
        assertTrue(result.spec.pendingBodyGroups.any { it.quantity == 1 && it.state == PartState.REPLACED })
    }

    @Test fun numberedFrontPanelsHaveNoUnnecessaryChoices() {
        val result = parser.parse("دو درب جلو رنگ شده")
        assertEquals(PartState.PAINTED, result.spec.parts["درب جلو چپ"])
        assertEquals(PartState.PAINTED, result.spec.parts["درب جلو راست"])
        assertTrue(result.spec.pendingBodyGroups.none { it.remaining > 0 })
        assertTrue(result.choices.none { it.kind == "count_part" })
    }

    @Test fun excessiveCountCannotBeSilentlyCompleted() {
        val initial = parser.parse("سه درب جلو رنگ شده").spec
        assertEquals(3, initial.pendingBodyGroups.single().quantity)
        assertEquals("جلو", initial.pendingBodyGroups.single().area)
        assertTrue(BodyDamageResolver.choices(initial).isEmpty())
        assertNull(BodyDamageResolver.select(initial,
            ir.carprice.app.domain.PriceChoice(kind = "count_part", label = "درب جلو راست",
                part = initial.pendingBodyGroups.single().id.toString(), value = "درب جلو راست")))
    }

    @Test fun doubleMentionedSamePanelIsMarkedConflicting() {
        val cases = listOf(
            "کاپوت رنگ شده و تعویض شده" to "کاپوت",
            "درب صندوق رنگ شده و تعویض شده" to "صندوق",
            "گلگیر جلو راست رنگ شده و تعویض شده" to "گلگیر جلو راست",
            "کاپوت رنگ شده، کاپوت تعویض شده" to "کاپوت"
        )
        for ((message, name) in cases) {
            val result = parser.parse(message)
            assertTrue(message, name in result.spec.bodyConflicts)
            assertFalse(message, result.spec.parts.containsKey(name))
        }
    }

    @Test fun nextMessageResolvesPriorConflict() {
        val wrong = parser.parse("درب صندوق رنگ شده و تعویض شده")
        assertTrue(wrong.spec.bodyConflicts.contains("صندوق"))
        val corrected = parser.parse("درب صندوق تعویض شده", wrong.spec)
        assertTrue(corrected.spec.bodyConflicts.isEmpty())
        assertEquals(PartState.REPLACED, corrected.spec.parts["صندوق"])
        assertTrue(corrected.spec.notes.none { it.contains("متناقض") })
    }

    @Test fun simultaneousHoodTrunkAndOtherDamageAreIndependent() {
        val result = parser.parse(
            "درب موتور تعویض شده، در صندوق رنگ شده، گلگیر جلو راننده صافکاری بدون رنگ")
        assertEquals(PartState.REPLACED, result.spec.parts["کاپوت"])
        assertEquals(PartState.PAINTED, result.spec.parts["صندوق"])
        assertEquals(PartState.PAINTLESS_REPAIRED, result.spec.parts["گلگیر جلو چپ"])
    }

    @Test fun noHallucinatedSideForMissingPartLocation() {
        val result = parser.parse("درب موتور رنگ، صندوق تعویض، دو گلگیر رنگ")
        assertEquals(PartState.PAINTED, result.spec.parts["کاپوت"])
        assertEquals(PartState.REPLACED, result.spec.parts["صندوق"])
        assertEquals(1, result.spec.pendingBodyGroups.count { it.remaining > 0 })
        assertFalse(result.spec.parts.containsKey("گلگیر جلو چپ"))
        assertFalse(result.spec.parts.containsKey("گلگیر جلو راست"))
    }

    @Test fun countedClaimsPreserveCarAndMileageAcrossMessages() {
        val prev = VehicleSpec(carKey = "peugeot_206", year = 1398, mileage = 120000L)
        val first = parser.parse("دو درب رنگ شده", prev).spec
        val second = BodyDamageResolver.select(first, BodyDamageResolver.choices(first).first())!!
        assertEquals("peugeot_206", second.carKey)
        assertEquals(1398, second.year)
        assertEquals(120000L, second.mileage)
    }
}
