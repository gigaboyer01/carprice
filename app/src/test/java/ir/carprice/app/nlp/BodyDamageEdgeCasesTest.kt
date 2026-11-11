package ir.carprice.app.nlp

import ir.carprice.app.domain.BodyDamageResolver
import ir.carprice.app.domain.PartState
import ir.carprice.app.data.SessionJson
import org.junit.Assert.*
import org.junit.Test

/** Side-only quantities, impossible counts, and correction semantics. */
class BodyDamageEdgeCasesTest {
    private val parser = PersianCarParser()

    @Test fun driverAndPassengerCountsNeverBecomeAllFrontDoors() {
        val inputs = listOf(
            Triple("دو درب سمت راننده رنگ شده", "چپ", PartState.PAINTED),
            Triple("دو درب شاگرد تعویض شده", "راست", PartState.REPLACED),
            Triple("۲ در سمت شاکرد رنگ شده", "راست", PartState.PAINTED),
            Triple("دو گلگیر راننده رنگ شده", "چپ", PartState.PAINTED),
            Triple("دو گلگیر شاگرد تعویض شده", "راست", PartState.REPLACED),
            Triple("دو درب چپ رنگ شده", "چپ", PartState.PAINTED),
            Triple("دو گلگیر سمت راست رنگ شده", "راست", PartState.PAINTED)
        )
        for ((text, side, state) in inputs) {
            val parsed = parser.parse(text)
            val expected = listOf(
                "${if (text.contains("گلگیر")) "گلگیر" else "درب"} جلو $side",
                "${if (text.contains("گلگیر")) "گلگیر" else "درب"} عقب $side"
            )
            assertEquals(text, expected.associateWith { state },
                parsed.spec.parts.filterKeys { it in expected })
            assertTrue("Two same-side panels are fully specified: $text",
                parsed.spec.pendingBodyGroups.none { it.remaining > 0 })
            assertTrue("Do not ask left/right or front/back again: $text",
                parsed.choices.none { it.kind == "count_part" })
        }
    }

    @Test fun physicallyImpossibleCountsAreRejectedImmediately() {
        val texts = listOf(
            "دو درب جلو راننده رنگ شده",
            "سه درب سمت راننده رنگ شده",
            "دو گلگیر عقب شاگرد تعویض شده",
            "سه درب جلو رنگ شده",
            "پنج گلگیر رنگ شده",
            "۵ درب رنگ شده",
            "ده گلگیر رنگ شده"
        )
        for (text in texts) {
            val parsed = parser.parse(text)
            assertEquals(text, 1, parsed.spec.pendingBodyGroups.size)
            assertTrue(text, parsed.spec.pendingBodyGroups.single().remaining > 0)
            assertTrue("Must not suggest fake locations: $text", BodyDamageResolver.choices(parsed.spec).isEmpty())
            assertEquals(text, 0, parsed.spec.parts.size)
        }
    }

    @Test fun explicitCorrectionsReplaceOldCountedStates() {
        val initial = parser.parse("دو گلگیر رنگ شده").spec
        val one = BodyDamageResolver.select(initial,
            BodyDamageResolver.choices(initial).single { it.value == "گلگیر جلو چپ" })!!
        val corrected = parser.parse("نه دو گلگیر تعویض شده", one).spec
        assertEquals(1, corrected.pendingBodyGroups.size)
        assertEquals(PartState.REPLACED, corrected.pendingBodyGroups.single().state)
        assertEquals(1, corrected.pendingBodyGroups.single().remaining)
        assertEquals(PartState.REPLACED, corrected.parts["گلگیر جلو چپ"])
        assertFalse(corrected.parts.values.contains(PartState.PAINTED))
    }

    @Test fun explicitlyCorrectedQuantityReducesRemainingCount() {
        val initial = parser.parse("دو گلگیر رنگ شده").spec
        val chosen = BodyDamageResolver.select(initial,
            BodyDamageResolver.choices(initial).single { it.value == "گلگیر جلو چپ" })!!
        val corrected = parser.parse("نه یک گلگیر رنگ شده", chosen).spec
        assertEquals(1, corrected.pendingBodyGroups.single().quantity)
        assertEquals(0, corrected.pendingBodyGroups.single().remaining)
        assertTrue(BodyDamageResolver.choices(corrected).isEmpty())
        assertEquals(1, corrected.parts.size)
    }

    @Test fun countedClaimsRetainSideConstraintThroughJsonAndCorrection() {
        val first = parser.parse("یک درب سمت راننده رنگ شده").spec
        assertEquals(1, first.pendingBodyGroups.single().remaining)
        val restored = SessionJson.parseSpec(SessionJson.spec(first))
        assertEquals("چپ", restored.pendingBodyGroups.single().side)
        assertEquals(1, restored.pendingBodyGroups.single().remaining)
        val revised = parser.parse("نه یک درب سمت راننده تعویض شده", restored).spec
        assertEquals(1, revised.pendingBodyGroups.single().quantity)
        assertEquals("چپ", revised.pendingBodyGroups.single().side)
        assertEquals(PartState.REPLACED, revised.pendingBodyGroups.single().state)
        assertEquals(1, revised.pendingBodyGroups.single().remaining)
    }

    @Test fun hoodAndTrunkSynonymsDoNotCreateExtraDoors() {
        val inputs = listOf(
            "در موتور رنگ شده، در صندوق تعویض شده",
            "درب موتور تعویض، درب صندوق رنگ",
            "کاپوت صافکاری بدون رنگ، صندوق ضربه خورده",
            "درب موتور ضربه خورده، صندوق صافکاری شده"
        )
        for (text in inputs) {
            val parsed = parser.parse(text)
            assertTrue(text, "کاپوت" in parsed.spec.parts)
            assertTrue(text, "صندوق" in parsed.spec.parts)
            assertTrue(text, parsed.spec.parts.keys.none { it.startsWith("درب") })
        }
    }

    @Test fun simultaneousCountedDamageWithDifferentStatesStaysSeparate() {
        val parsed = parser.parse("دو درب رنگ شده و یک درب تعویض شده")
        assertEquals(2, parsed.spec.pendingBodyGroups.size)
        assertEquals(setOf(PartState.REPLACED, PartState.PAINTED),
            parsed.spec.pendingBodyGroups.map { it.state }.toSet())
        assertEquals(3, parsed.spec.pendingBodyGroups.sumOf { it.remaining })
        assertTrue(parsed.spec.parts.isEmpty())
    }
    @Test fun anUnspecifiedOneOfThemReplacementBlocksPricingUntilClarified() {
        val initial = parser.parse("دو گلگیر رنگ شده").spec
        val left = BodyDamageResolver.select(initial,
            BodyDamageResolver.choices(initial).single { it.value == "گلگیر جلو چپ" })!!
        val complete = BodyDamageResolver.select(left,
            BodyDamageResolver.choices(left).single { it.value == "گلگیر عقب راست" })!!
        assertEquals(0, complete.pendingBodyGroups.single().remaining)
        val unclear = parser.parse("یکی شون هم تعویض شده", complete).spec
        assertTrue("Unidentified damaged panel must block valuation",
            "قطعه نامشخص" in unclear.bodyConflicts)
        val corrected = parser.parse("نه گلگیر عقب راست تعویض شده", unclear).spec
        assertFalse("Corrective location must clear the pronoun conflict",
            "قطعه نامشخص" in corrected.bodyConflicts)
        assertEquals(PartState.REPLACED, corrected.parts["گلگیر عقب راست"])
        assertEquals(1, corrected.pendingBodyGroups.single().remaining)
    }

    @Test fun unnamedContradictionCanBeClearedOnlyByAConcreteCorrection() {
        val unknown = parser.parse("گلگیر رنگ شده و تعویض شده").spec
        assertTrue("گلگیر (محل نامشخص)" in unknown.bodyConflicts)
        val corrected = parser.parse("نه گلگیر جلو راست تعویض شده", unknown).spec
        assertTrue(corrected.bodyConflicts.isEmpty())
        assertEquals(PartState.REPLACED, corrected.parts["گلگیر جلو راست"])
    }

    @Test fun persianNoIsNotMisreadAsNineDamagedDoors() {
        val input = parser.parse("نه درب رنگ شده")
        assertTrue(input.spec.pendingBodyGroups.isEmpty())
        assertEquals(PartState.PAINTED, input.spec.parts["درب (محل نامشخص)"])
    }

}
