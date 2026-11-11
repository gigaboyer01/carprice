package ir.carprice.app.nlp

import ir.carprice.app.domain.PartState
import org.junit.Assert.*
import org.junit.Test

/**
 * 100 adversarial body-condition utterances.
 * Tests driver/passenger aliases, omitted sides, multiple conditions,
 * quantities without specified panels, hood ("درب موتور") and trunk ("درب صندوق"),
 * negations and follow-up revisions. No fabricated side is allowed.
 */
class BodyDamageAdversarial100Test {
    private data class Case(
        val category: String,
        val input: String,
        val expected: String,
        val countAware: Boolean = false,
        val requiresChoice: Boolean = false,
        val initial: String? = null
    )

    private val cases = listOf(
        Case("sides", "گلگیر جلو راننده رنگ شده", "گلگیر جلو چپ=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "گلگیر جلو شاگرد رنگ شده", "گلگیر جلو راست=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "گلگیر عقب راننده تعویض شده", "گلگیر عقب چپ=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "گلگیر عقب شاگرد تعویض شده", "گلگیر عقب راست=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "درب راننده رنگ شده", "درب جلو چپ=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "درب شاگرد رنگ شده", "درب جلو راست=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "درب عقب راننده رنگ شده", "درب عقب چپ=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "درب عقب شاگرد تعویض شده", "درب عقب راست=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "درب جلو راننده ضربه خورده", "درب جلو چپ=HIT", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "درب جلو شاگرد صافکاری شده", "درب جلو راست=REPAIRED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "گلگیر سمت راننده رنگ", "گلگیر چپ (محل نامشخص)=PAINTED", countAware = false, requiresChoice = true, initial = null),
        Case("sides", "گلگیر سمت شاگرد رنگ", "گلگیر راست (محل نامشخص)=PAINTED", countAware = false, requiresChoice = true, initial = null),
        Case("sides", "در سمت راننده تعویض شده", "درب جلو چپ=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "در سمت شاگرد رنگ", "درب جلو راست=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "گلگیر سمت چپ جلو رنگ", "گلگیر جلو چپ=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "گلگیر سمت راست عقب تعویض", "گلگیر عقب راست=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "درب شاگرد عقب رنگ شده", "درب عقب راست=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "درب راننده عقب رنگ شده", "درب عقب چپ=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "گلگیر جلو شاکرد رنگ شده", "گلگیر جلو راست=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("sides", "درب شاکرد تعویض شده", "درب جلو راست=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("unknown", "گلگیر رنگ شده", "گلگیر (محل نامشخص)=PAINTED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "گلگیر جلو رنگ شده", "گلگیر جلو (سمت نامشخص)=PAINTED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "گلگیر عقب تعویض شده", "گلگیر عقب (سمت نامشخص)=REPLACED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "گلگیر سمت چپ رنگ شده", "گلگیر چپ (محل نامشخص)=PAINTED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "گلگیر سمت راست تعویض شده", "گلگیر راست (محل نامشخص)=REPLACED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "درب رنگ شده", "درب (محل نامشخص)=PAINTED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "درب جلو تعویض شده", "درب جلو (سمت نامشخص)=REPLACED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "درب عقب صافکاری شده", "درب عقب (سمت نامشخص)=REPAIRED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "درب چپ رنگ", "درب چپ (محل نامشخص)=PAINTED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "درب راست ضربه خورده", "درب راست (محل نامشخص)=HIT", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "شاسی ضربه خورده", "شاسی (محل نامشخص)=HIT", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "سینی رنگ شده", "سینی (محل نامشخص)=PAINTED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "گلگیر جلو صافکاری بدون رنگ", "گلگیر جلو (سمت نامشخص)=PAINTLESS_REPAIRED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "گلگیر عقب ضربه خورده", "گلگیر عقب (سمت نامشخص)=HIT", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "درب عقب رنگ شده", "درب عقب (سمت نامشخص)=PAINTED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "درب جلو ضربه خورده", "درب جلو (سمت نامشخص)=HIT", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "گلگیر تعویض شده", "گلگیر (محل نامشخص)=REPLACED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "شاسی جوشکاری شده", "شاسی (محل نامشخص)=REPAIRED", countAware = false, requiresChoice = true, initial = null),
        Case("unknown", "سینی جلو ضربه خورده", "سینی جلو=HIT", countAware = false, requiresChoice = false, initial = null),
        Case("unknown", "سینی عقب رنگ شده", "سینی عقب=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("counts", "دو درب رنگ شده", "درب (محل نامشخص)=PAINTED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "۲ درب رنگ", "درب (محل نامشخص)=PAINTED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "دو تا در رنگ شده", "درب (محل نامشخص)=PAINTED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "سه درب تعویض شده", "درب (محل نامشخص)=REPLACED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "۳ در رنگ شده", "درب (محل نامشخص)=PAINTED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "چهار درب رنگ خورده", "درب (محل نامشخص)=PAINTED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "۴ تا درب رنگ شده", "درب (محل نامشخص)=PAINTED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "دو درب عقب رنگ شده", "درب عقب (سمت نامشخص)=PAINTED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "۲ درب جلو تعویض شده", "درب جلو (سمت نامشخص)=REPLACED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "دو گلگیر رنگ شده", "گلگیر (محل نامشخص)=PAINTED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "۲ گلگیر رنگ", "گلگیر (محل نامشخص)=PAINTED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "دو تا گلگیر تعویض شده", "گلگیر (محل نامشخص)=REPLACED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "۳ گلگیر رنگ شده", "گلگیر (محل نامشخص)=PAINTED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "چهار گلگیر رنگ خورده", "گلگیر (محل نامشخص)=PAINTED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "دو گلگیر جلو رنگ شده", "گلگیر جلو (سمت نامشخص)=PAINTED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "۲ گلگیر عقب تعویض شده", "گلگیر عقب (سمت نامشخص)=REPLACED", countAware = true, requiresChoice = false, initial = null),
        Case("counts", "درب جلو چپ و درب جلو راست رنگ شده", "درب جلو چپ=PAINTED;درب جلو راست=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("counts", "گلگیر جلو چپ و گلگیر جلو راست رنگ شده", "گلگیر جلو چپ=PAINTED;گلگیر جلو راست=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("counts", "درب عقب چپ و درب عقب راست تعویض شده", "درب عقب چپ=REPLACED;درب عقب راست=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("counts", "گلگیر عقب راننده و گلگیر عقب شاگرد رنگ", "گلگیر عقب چپ=PAINTED;گلگیر عقب راست=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "درب موتور رنگ شده", "کاپوت=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "درب موتور تعویض شده", "کاپوت=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "درب موتور ضربه خورده", "کاپوت=HIT", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "درب موتور صافکاری شده", "کاپوت=REPAIRED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "درب موتور صافکاری بدون رنگ", "کاپوت=PAINTLESS_REPAIRED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "کاپوت رنگ", "کاپوت=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "کاپوت تعویض", "کاپوت=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "کاپوت pdr", "کاپوت=PAINTLESS_REPAIRED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "در موتور رنگ شده", "کاپوت=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "در موتور عوض شده", "کاپوت=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "درب صندوق رنگ شده", "صندوق=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "درب صندوق تعویض شده", "صندوق=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "درب صندوق ضربه خورده", "صندوق=HIT", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "درب صندوق صافکاری شده", "صندوق=REPAIRED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "درب صندوق صافکاری بدون رنگ", "صندوق=PAINTLESS_REPAIRED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "صندوق رنگ", "صندوق=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "صندوق تعویض شده", "صندوق=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "در صندوق رنگ شده", "صندوق=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "درب صندوق عقب رنگ شده", "صندوق=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("hood_trunk", "درب صندوق pdr", "صندوق=PAINTLESS_REPAIRED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "کاپوت رنگ شده، صندوق تعویض شده", "کاپوت=PAINTED;صندوق=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "درب موتور تعویض شده، درب صندوق رنگ شده", "کاپوت=REPLACED;صندوق=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "گلگیر جلو راننده رنگ شده، درب عقب شاگرد تعویض شده", "گلگیر جلو چپ=PAINTED;درب عقب راست=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "گلگیر عقب راننده تعویض، گلگیر جلو شاگرد رنگ", "گلگیر عقب چپ=REPLACED;گلگیر جلو راست=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "کاپوت رنگ، صندوق تعویض، سقف صافکاری بدون رنگ", "کاپوت=PAINTED;صندوق=REPLACED;سقف=PAINTLESS_REPAIRED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "درب موتور رنگ شده و درب صندوق رنگ شده", "کاپوت=PAINTED;صندوق=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "شاسی جلو ضربه خفیف، کاپوت رنگ شده", "شاسی جلو=HIT;کاپوت=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "درب راننده رنگ، گلگیر شاگرد تعویض", "درب جلو چپ=PAINTED;گلگیر راست (محل نامشخص)=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "کاپوت تعویض شده و درب صندوق صافکاری شده", "کاپوت=REPLACED;صندوق=REPAIRED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "درب جلو شاگرد تعویض شده، گلگیر عقب راننده رنگ شده، کاپوت صافکاری بدون رنگ", "درب جلو راست=REPLACED;گلگیر عقب چپ=PAINTED;کاپوت=PAINTLESS_REPAIRED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "درب صندوق رنگ شده، سقف ضربه خورده، گلگیر جلو راست تعویض", "صندوق=PAINTED;سقف=HIT;گلگیر جلو راست=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "کاپوت رنگ شده و گلگیر جلو چپ رنگ شده", "کاپوت=PAINTED;گلگیر جلو چپ=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "کاپوت و صندوق رنگ شده", "کاپوت=PAINTED;صندوق=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "کاپوت سفید و صندوق رنگ شده", "صندوق=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "کاپوت سالمه، صندوق تعویض شده", "صندوق=REPLACED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "صندوق تعویض، گلگیر جلو چپ رنگ، شاسی عقب ضربه متوسط", "صندوق=REPLACED;گلگیر جلو چپ=PAINTED;شاسی عقب=HIT", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "گلگیر جلو راست تعویض، گلگیر عقب چپ رنگ، درب موتور رنگ شده", "گلگیر جلو راست=REPLACED;گلگیر عقب چپ=PAINTED;کاپوت=PAINTED", countAware = false, requiresChoice = false, initial = null),
        Case("multiple", "کاپوت سالمه", "صندوق=REPLACED", countAware = false, requiresChoice = false, initial = "کاپوت رنگ شده، صندوق تعویض شده"),
        Case("multiple", "نه، درب صندوق تعویض شده", "کاپوت=PAINTED;صندوق=REPLACED", countAware = false, requiresChoice = false, initial = "کاپوت رنگ شده، صندوق رنگ شده"),
        Case("multiple", "گلگیر جلو راننده تعویض شده", "گلگیر جلو چپ=REPLACED;صندوق=REPLACED", countAware = false, requiresChoice = false, initial = "گلگیر جلو راننده رنگ شده، صندوق تعویض شده")
    )

    private fun parseExpected(value: String): Map<String, PartState> =
        value.split(';').filter { it.isNotBlank() }.associate { element ->
            val key = element.substringBefore('=')
            key to PartState.valueOf(element.substringAfter('='))
        }

    @Test fun oneHundredDiverseBodyDamageSentences() {
        val parser = PersianCarParser()
        assertEquals("Total distinct scenario count", 100, cases.size)
        assertEquals("Repeated test phrase", 100, cases.map { it.input }.toSet().size)
        assertEquals(20, cases.count { it.category == "sides" })
        assertEquals(20, cases.count { it.category == "unknown" })
        assertEquals(20, cases.count { it.category == "counts" })
        assertEquals(20, cases.count { it.category == "hood_trunk" })
        assertEquals(20, cases.count { it.category == "multiple" })

        val failures = mutableListOf<String>()
        cases.forEachIndexed { index, scenario ->
            val before = scenario.initial?.let { parser.parse(it).spec }
            val result = if (before != null) parser.parse(scenario.input, before)
                else parser.parse(scenario.input)
            val expected = parseExpected(scenario.expected)
            if (scenario.countAware) {
                val (original, state) = expected.entries.single()
                val kind = original.substringBefore(' ')
                val area = when {
                    original.contains("جلو") -> "جلو"
                    original.contains("عقب") -> "عقب"
                    else -> null
                }
                val count = when {
                    scenario.input.contains("چهار") || scenario.input.contains("۴") -> 4
                    scenario.input.contains("سه") || scenario.input.contains("۳") -> 3
                    else -> 2
                }
                // When the count equals the physical set of matching panels,
                // there is no ambiguity and no prompt should be shown.
                val locations = (if (kind == "درب") listOf(
                    "درب جلو چپ", "درب جلو راست", "درب عقب چپ", "درب عقب راست"
                ) else listOf(
                    "گلگیر جلو چپ", "گلگیر جلو راست", "گلگیر عقب چپ", "گلگیر عقب راست"
                )).filter { area == null || it.contains(area) }
                if (count == locations.size) {
                    if (result.spec.parts.filterKeys { it in locations } !=
                        locations.associateWith { state }) {
                        failures += "#${index + 1} [counts] ${scenario.input}: " +
                            "full count must resolve all parts without guessing; actual=${result.spec.parts}"
                    }
                    if (result.spec.pendingBodyGroups.any { it.remaining > 0 } ||
                        result.choices.any { it.kind == "count_part" }) {
                        failures += "#${index + 1} [counts] ${scenario.input}: " +
                            "full physical set must not ask another location"
                    }
                } else {
                    val group = result.spec.pendingBodyGroups.singleOrNull { it.remaining > 0 }
                    if (group == null || group.kind != kind || group.area != area ||
                        group.state != state || group.quantity != count || group.selected.isNotEmpty()) {
                        failures += "#${index + 1} [counts] ${scenario.input}: " +
                            "expected count $count $kind $area $state, got ${result.spec.pendingBodyGroups}"
                    }
                    if (result.choices.none { it.kind == "count_part" }) {
                        failures += "#${index + 1} [counts] ${scenario.input}: " +
                            "unresolved location has no clarification"
                    }
                }
                if (result.spec.parts.keys.any { "نامشخص" in it }) {
                    failures += "#${index + 1} [counts] ${scenario.input}: " +
                        "counted claim must not collapse into one anonymous panel"
                }
            } else {
                for ((part, state) in expected) {
                    if (result.spec.parts[part] != state) {
                        failures += "#${index + 1} [${scenario.category}] ${scenario.input}: " +
                            "expected ${part}=${state}, got ${result.spec.parts}"
                        break
                    }
                }
                val unexpected = result.spec.parts.filterKeys { it !in expected }
                if (unexpected.isNotEmpty()) {
                    failures += "#${index + 1} [${scenario.category}] ${scenario.input}: " +
                        "unexpected extra body states ${unexpected}"
                }
                if (scenario.requiresChoice && result.choices.none { it.kind == "part" }) {
                    failures += "#${index + 1} [${scenario.category}] ${scenario.input}: " +
                        "missing location clarification choices"
                }
            }
        }
        assertTrue("Failures (${failures.size}):\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
