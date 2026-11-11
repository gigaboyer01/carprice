package ir.carprice.app.nlp

import ir.carprice.app.domain.PartState
import ir.carprice.app.domain.VehicleSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyConditionClarificationTest {
    private val parser = PersianCarParser()
    private val parts = listOf(
        "کاپوت", "سقف", "صندوق", "گلگیر جلو چپ", "گلگیر جلو راست",
        "گلگیر عقب چپ", "گلگیر عقب راست", "درب جلو چپ", "درب عقب راست", "شاسی جلو"
    )
    private val damage = listOf(
        "رنگ شده" to PartState.PAINTED,
        "تعویض شده" to PartState.REPLACED,
        "ضربه خورده" to PartState.HIT,
        "صافکاری شده" to PartState.REPAIRED,
        "صافکاری بدون رنگ" to PartState.PAINTLESS_REPAIRED
    )
    private val clear = listOf("بدون رنگ", "بی رنگ", "رنگ نشده", "رنگ نداره", "فابریک")

    @Test fun globalNoPaintClearsOnlyPaintedParts() {
        val initial = parser.parse("کاپوت رنگ شده، سقف رنگ شده، صندوق تعویض شده، شاسی جلو ضربه خورده")
        for (answer in listOf("بی رنگ", "بی‌رنگ", "بدون رنگ")) {
            val revised = parser.parse(answer, initial.spec)
            assertFalse(answer, revised.spec.parts.values.contains(PartState.PAINTED))
            assertEquals(answer, PartState.REPLACED, revised.spec.parts["صندوق"])
            assertEquals(answer, PartState.HIT, revised.spec.parts["شاسی جلو"])
        }
    }

    @Test fun onePartNoPaintDoesNotClearOtherPaintedParts() {
        val initial = parser.parse("کاپوت رنگ شده، سقف رنگ شده")
        val revised = parser.parse("کاپوت بی رنگ", initial.spec)
        assertFalse(revised.spec.parts.containsKey("کاپوت"))
        assertEquals(PartState.PAINTED, revised.spec.parts["سقف"])
    }

    @Test fun oneHundredDistinctStateAndCorrectionCases() {
        var checked = 0
        for (part in parts) {
            for ((description, expected) in damage) {
                val parsed = parser.parse("$part $description")
                assertEquals("$part $description", expected, parsed.spec.parts[part])
                checked++
            }
            for (description in clear) {
                val initial = parser.parse("$part رنگ شده")
                val revised = parser.parse("$part $description", initial.spec)
                assertFalse("$part $description", revised.spec.parts.containsKey(part))
                checked++
            }
        }
        assertEquals(100, checked)
    }

    @Test fun cleanPartsAreNeverSavedAsPartItems() {
        for (part in parts) {
            val value = parser.parse("$part بدون رنگ")
            assertFalse(part, value.spec.parts.containsKey(part))
        }
        val initial = parser.parse("کاپوت رنگ شده، صندوق تعویض شده")
        val corrected = parser.parse("کاپوت بی رنگ", initial.spec)
        assertFalse(corrected.spec.parts.containsKey("کاپوت"))
        assertEquals(PartState.REPLACED, corrected.spec.parts["صندوق"])
    }

    @Test fun unresolvedLocationAsksForFrontBackAndSide() {
        val fender = parser.parse("گلگیر رنگ شده")
        assertEquals(PartState.PAINTED, fender.spec.parts["گلگیر (محل نامشخص)"])
        assertEquals(4, fender.choices.count { it.kind == "part" })
        val right = parser.parse("گلگیر راست رنگه")
        assertEquals(2, right.choices.count { it.kind == "part" })
        val chassis = parser.parse("شاسی ضربه خورده")
        assertEquals(2, chassis.choices.count { it.kind == "part" })
        val door = parser.parse("درب رنگ شده")
        assertEquals(4, door.choices.count { it.kind == "part" })
    }

    @Test fun shortAndFullFollowupsResolveTheCorrectPanel() {
        val pending = parser.parse("گلگیر رنگ شده")
        val short = parser.parse("جلو چپ", pending.spec)
        assertEquals(PartState.PAINTED, short.spec.parts["گلگیر جلو چپ"])
        assertFalse(short.spec.parts.containsKey("گلگیر (محل نامشخص)"))
        val full = parser.parse("گلگیر جلو راست", pending.spec)
        assertEquals(PartState.PAINTED, full.spec.parts["گلگیر جلو راست"])
    }

    @Test fun noDamageDoesNotEraseUnrelatedPaintOrReplacement() {
        val old = parser.parse("شاسی جلو رنگ شده")
        val changed = parser.parse("شاسی جلو ضربه ندارد", old.spec)
        assertEquals(PartState.PAINTED, changed.spec.parts["شاسی جلو"])
        val replaced = parser.parse("کاپوت رنگ شده")
        val answer = parser.parse("کاپوت تعویض نشده", replaced.spec)
        assertEquals(PartState.PAINTED, answer.spec.parts["کاپوت"])
    }

    @Test fun multipleClausesDoNotLeakPaintToOtherPanels() {
        val example = parser.parse("کاپوت سفید و گلگیر رنگ")
        assertFalse(example.spec.parts.containsKey("کاپوت"))
        assertEquals(PartState.PAINTED, example.spec.parts["گلگیر (محل نامشخص)"])
        val both = parser.parse("کاپوت و گلگیر جلو چپ رنگ شده")
        assertEquals(PartState.PAINTED, both.spec.parts["کاپوت"])
        assertEquals(PartState.PAINTED, both.spec.parts["گلگیر جلو چپ"])
    }

    @Test fun wholeBodyUnpaintedIsClearedBySubsequentRepaint() {
        val previous = parser.parse("بدنه بدون رنگ")
        val next = parser.parse("کاپوت رنگ شده", previous.spec)
        assertNull(next.spec.overall)
        assertEquals(PartState.PAINTED, next.spec.parts["کاپوت"])
    }

    @Test fun wholeCarPaintClaimsAreHandledConservatively() {
        assertEquals("بدنه بدون رنگ (طبق گفته کاربر)", parser.parse("ماشین فابریکه").spec.overall)
        assertEquals("بدنه بدون رنگ (طبق گفته کاربر)", parser.parse("هیچ جای ماشین رنگ نداره").spec.overall)
        assertEquals("بدنه تمام‌رنگ (طبق گفته کاربر)", parser.parse("بدنه کامل رنگ شده").spec.overall)
        assertNull(parser.parse("تمام بدنه سالم").spec.overall)
    }

    @Test fun pdrIsNotMisclassifiedAsRepaintedOrReplaced() {
        val body = parser.parse("کاپوت صافکاری بدون رنگ")
        assertEquals(PartState.PAINTLESS_REPAIRED, body.spec.parts["کاپوت"])
        assertFalse(body.spec.parts["کاپوت"] == PartState.PAINTED)
        assertFalse(body.spec.parts["کاپوت"] == PartState.REPLACED)
    }
}
