package ir.carprice.app.nlp

import ir.carprice.app.domain.PartState
import ir.carprice.app.domain.VehicleSpec
import org.junit.Assert.*
import org.junit.Test

/**
 * Pure Kotlin/JVM offline semantic corpus. No Retrofit, HttpURLConnection,
 * PriceClient or remote services; not even a mocked HTTP request is made.
 */
class LocalBodySemanticOfflineCorpusTest {
    private val doors = listOf("درب جلو چپ", "درب جلو راست", "درب عقب چپ", "درب عقب راست")
    private val fenders = listOf("گلگیر جلو چپ", "گلگیر جلو راست", "گلگیر عقب چپ", "گلگیر عقب راست")
    private val nouns = listOf(
        "درب جلو راننده" to "درب جلو چپ", "درب عقب شاگرد" to "درب عقب راست",
        "درب شاگرد عقب" to "درب عقب راست", "گلگیر جلو سمت راننده" to "گلگیر جلو چپ",
        "گلگیر عقب شاگرد" to "گلگیر عقب راست", "گلگیر چپ جلو" to "گلگیر جلو چپ",
        "گلگیر سمت راست عقب" to "گلگیر عقب راست", "در موتور" to "کاپوت",
        "درب صندوق" to "صندوق", "کاپوت" to "کاپوت",
        "صندوق عقب" to "صندوق", "سقف" to "سقف"
    )
    private val damage = listOf(
        "رنگ" to PartState.PAINTED, "رنگ شده" to PartState.PAINTED,
        "تعویض شده" to PartState.REPLACED, "صافکاری شده" to PartState.REPAIRED,
        "ضربه خورده" to PartState.HIT, "pdr" to PartState.PAINTLESS_REPAIRED
    )
    private val prefixes = listOf(
        "", "یه ماشین دارم ", "ببین ", "خودروی ۲۰۷ اتوماتیک، ",
        "لطفا تخمین بزن ", "سال ۱۴۰۱ و کارکرد ۲۳ هزار کیلومتر: ",
        "حالا ", "در مورد بدنه ", "ماشین من ", "با این شرایط ",
        "سؤال اول: ", "برای مشتری بررسی کن ", "خریدار میگه ",
        "مدل ۱۳۹۸ این وضعیتو داره: ", "لطفاً قیمت رو بگو، ",
        "توضیحات فروشنده: ", "یک پرسش در مورد خودرو: ",
        "در پرونده کارشناسی نوشته ", "ماشین سفید با این وضع: ",
        "مشخصات بدنه: "
    )
    private fun parse(text: String, before: VehicleSpec = VehicleSpec()): VehicleSpec =
        LocalBodySemanticEngine.interpret(text, before)?.spec
            ?: throw AssertionError("No body interpretation: $text")

    @Test fun sixThousandTwoLocalSemanticChallenges() {
        var checked = 0
        val errors = mutableListOf<String>()
        fun check(text: String, valid: Boolean, detail: Any?) {
            checked++
            if (!valid && errors.size < 80) errors += "$text -> $detail"
        }

        for ((n, key) in nouns) for ((stateText, state) in damage) for (prefix in prefixes) {
            val phrase = "$prefix$n $stateText"
            val result = parse(phrase)
            check(phrase, result.parts[key] == state, result.parts)
        }

        val pairs = listOf("کاپوت" to "کاپوت", "درب صندوق" to "صندوق",
            "گلگیر جلو راننده" to "گلگیر جلو چپ", "درب عقب شاگرد" to "درب عقب راست")
        val separators = listOf("، ", "؛ ", " و ", " \n", ". ", "  ")
        for (i in pairs.indices) for (j in pairs.indices) {
            if (i == j) continue
            val (first, firstKey) = pairs[i]
            val (second, secondKey) = pairs[j]
            for ((firstStatus, firstState) in damage)
                for ((secondStatus, secondState) in damage)
                    for ((separatorIndex, separator) in separators.withIndex()) {
                        val phrase = if (separatorIndex % 2 == 0)
                            "$first $firstStatus$separator$second $secondStatus"
                        else "$second $secondStatus$separator$first $firstStatus"
                        val result = parse(phrase)
                        check(phrase, result.parts[firstKey] == firstState &&
                            result.parts[secondKey] == secondState, result.parts)
                    }
        }

        for (prefix in prefixes) for (kind in listOf("درب", "گلگیر"))
            for (quantity in listOf("دو", "2", "۲", "چهار", "4", "۴"))
                for (direction in listOf("چپ", "راست", "جلو", "عقب")) {
                    val phrase = "$prefix$quantity $kind $direction رنگ شده"
                    val result = parse(phrase)
                    val n = if (quantity in listOf("دو", "2", "۲")) 2 else 4
                    if (n == 2) {
                        val chosen = (if (kind == "درب") doors else fenders)
                            .filter { direction in it }
                        check(phrase, result.parts.filterKeys { it in chosen } ==
                            chosen.associateWith { PartState.PAINTED } &&
                            result.pendingBodyGroups.none { it.remaining > 0 }, result)
                    } else {
                        check(phrase, result.pendingBodyGroups.any { it.remaining > 0 &&
                            it.quantity == 4 }, result)
                    }
                }

        for (i in 0 until 500) {
            val before = VehicleSpec(parts = mapOf(
                doors[i % 4] to PartState.PAINTED,
                fenders[i % 4] to PartState.PAINTED,
                "سقف" to PartState.HIT,
                "کاپوت" to PartState.REPLACED
            ))
            val phrase = if (i % 2 == 0) "بدون رنگ" else "بدنه بدون رنگ"
            val result = parse(phrase, before)
            check("$phrase / previous=$i", result.parts.values.none { it == PartState.PAINTED } &&
                result.parts["سقف"] == PartState.HIT &&
                result.parts["کاپوت"] == PartState.REPLACED, result.parts)
        }

        for (i in 0 until 500) {
            val before = VehicleSpec(parts = mapOf(
                "کاپوت" to PartState.PAINTED, "درب جلو چپ" to PartState.PAINTED
            ))
            val phrase = if (i % 2 == 0) "کاپوت بدون رنگ" else "درب موتور فابریکه"
            val result = parse(phrase, before)
            check("$phrase / previous=$i",
                "کاپوت" !in result.parts &&
                    result.parts["درب جلو چپ"] == PartState.PAINTED, result.parts)
        }

        val english = mapOf(
            "both driver doors painted" to mapOf(
                "درب جلو چپ" to PartState.PAINTED, "درب عقب چپ" to PartState.PAINTED),
            "both passenger doors replaced" to mapOf(
                "درب جلو راست" to PartState.REPLACED, "درب عقب راست" to PartState.REPLACED),
            "4 fenders painted" to fenders.associateWith { PartState.PAINTED },
            "2 front doors replaced" to doors.take(2).associateWith { PartState.REPLACED },
            "four doors painted" to doors.associateWith { PartState.PAINTED },
            "bonnet painted" to mapOf("کاپوت" to PartState.PAINTED),
            "boot replaced" to mapOf("صندوق" to PartState.REPLACED),
            "roof repaired" to mapOf("سقف" to PartState.REPAIRED),
            "hood painted trunk replaced" to mapOf(
                "کاپوت" to PartState.PAINTED, "صندوق" to PartState.REPLACED),
            "two rear fenders painted" to fenders.drop(2).associateWith { PartState.PAINTED })
        for ((phrase, expected) in english) {
            val result = parse(phrase)
            check(phrase, expected.all { (key, value) -> result.parts[key] == value }, result.parts)
        }

        assertEquals("Number of offline scenario executions must stay fixed", 6002, checked)
        assertTrue("Failures: ${errors.joinToString("\n")}", errors.isEmpty())
    }

    @Test fun perimeterPaintCoversExactlyTenNonStructuralPanels() {
        val before = VehicleSpec(parts = mapOf("سقف" to PartState.HIT,
            "ستون جلو چپ" to PartState.REPAIRED))
        val spec = parse("دور رنگ", before)
        val perimeter = doors + fenders + listOf("کاپوت", "صندوق")
        assertTrue(perimeter.all { spec.parts[it] == PartState.PAINTED })
        assertEquals(10, spec.parts.filterValues { it == PartState.PAINTED }.size)
        assertEquals(PartState.HIT, spec.parts["سقف"])
        assertEquals(PartState.REPAIRED, spec.parts["ستون جلو چپ"])
        assertTrue(spec.pendingBodyGroups.none { it.remaining > 0 })
    }

    @Test fun allDoorsAndAllFendersNeedNoQuestions() {
        for (phrase in listOf("دربها رنگ", "گلگیرها رنگ", "۴ درب رنگ",
            "چهار گلگیر رنگ", "دو درب راننده رنگ", "دو گلگیر شاگرد رنگ")) {
            val spec = parse(phrase)
            assertTrue(phrase, spec.pendingBodyGroups.none { it.remaining > 0 })
            assertTrue(phrase, spec.parts.keys.none { "نامشخص" in it })
        }
    }

    @Test fun clearingSinglePanelDoesNotClearOtherDamages() {
        val before = VehicleSpec(parts = mapOf(
            "درب جلو چپ" to PartState.PAINTED,
            "درب عقب چپ" to PartState.PAINTED,
            "صندوق" to PartState.REPLACED
        ))
        val after = parse("درب جلو راننده بدون رنگ", before)
        assertFalse("درب جلو چپ" in after.parts)
        assertEquals(PartState.PAINTED, after.parts["درب عقب چپ"])
        assertEquals(PartState.REPLACED, after.parts["صندوق"])
    }
}
