package ir.carprice.app.nlp

import ir.carprice.app.domain.*
import java.text.Normalizer
import java.util.Locale

/**
 * Offline, deterministic automotive semantic NLU. It models body panels,
 * quantities, aliases, scope of negations and multi-turn updates.
 * This is NOT a neural LLM; it does not download models or transmit text.
 */
internal object LocalBodySemanticEngine {
    data class Interpretation(val spec: VehicleSpec, val warnings: List<String> = emptyList())
    private val doors = listOf("درب جلو چپ", "درب جلو راست", "درب عقب چپ", "درب عقب راست")
    private val fenders = listOf("گلگیر جلو چپ", "گلگیر جلو راست", "گلگیر عقب چپ", "گلگیر عقب راست")
    private val perimeter = doors + fenders + listOf("کاپوت", "صندوق")
    private val named = (perimeter + "سقف").toSet()
    fun owns(name: String) = name in named || name.startsWith("درب ") ||
        name.startsWith("گلگیر ") || name.startsWith("کاپوت") || name.startsWith("صندوق")

    private val numbers = mapOf("یک" to 1, "یه" to 1, "1" to 1, "دو" to 2, "2" to 2,
        "جفت" to 2, "سه" to 3, "3" to 3, "چهار" to 4, "4" to 4,
        "پنج" to 5, "5" to 5, "شش" to 6, "6" to 6, "هفت" to 7, "7" to 7,
        "هشت" to 8, "8" to 8, "9" to 9, "ده" to 10, "10" to 10)

    private val noun = "درب\\s*موتور|در\\s*موتور|کاپوت|درب\\s*صندوق(?:\\s*عقب)?|در\\s*صندوق(?:\\s*عقب)?|صندوق(?:\\s*عقب)?|گلگیر|درب|در(?=\\s*(?:جلو|عقب|چپ|راست|سمت|راننده|شاگرد|رنگ|تعویض|صافکاری|ضربه|آسیب))|سقف"
    private val number = "(?:10|[1-9]|یک|یه|دو|سه|چهار|پنج|شش|هفت|هشت|ده|جفت|همه)"
    private val entities = Regex("(?<![\\p{L}\\d])(?:(?<n>$number)\\s*(?:تا\\s*)?)?(?<thing>$noun)(?<where>(?:\\s+(?:سمت|طرف|جلو|عقب|چپ|راست|راننده|شاگرد|شاکرد)){0,5})(?![\\p{L}])")
    private val states = Regex(
        "صافکاری\\s*(?:شده\\s*)?(?:بدون|بی)\\s*رنگ|صافکاری\\s*با\\s*رنگ|پی\\s*دی\\s*آر|pdr|" +
        "(?:بدون|بی)\\s*رنگ(?:\\s*شدگی)?|رنگ\\s*(?:نخورده|نداره|ندارد|نشده|نیست)|فابریک(?:ه)?|" +
        "تعویض\\s*نشده|عوض\\s*نشده|بدون\\s*ضربه|ضربه\\s*نخورده|" +
        "تعویض(?:ی|\\s*شده|ه)?|عوض\\s*شده|رنگ\\s*(?:شده|خورده|داره|ه)?|رنگه|" +
        "ضربه\\s*(?:خورده)?|آسیب\\s*(?:دیده|خورده)?|صافکاری(?:\\s*شده)?|سالم(?:ه)?"
    )
    private val globalClean = Regex("(?<![\\p{L}])(?:بدون\\s*رنگ|بی\\s*رنگ|فابریک(?:ه)?|(?:کل|تمام)\\s*بدنه\\s*بدون\\s*رنگ)(?![\\p{L}])")
    private val allPaint = Regex("(?<![\\p{L}])دور\\s*رنگ(?![\\p{L}])")

    private val dictionary = linkedMapOf(
        "paintless dent repair" to "صافکاری بدون رنگ", "paintless" to "صافکاری بدون رنگ",
        "unpainted" to "بدون رنگ", "repainted" to "رنگ شده", "painted" to "رنگ شده",
        "replaced" to "تعویض شده", "replacement" to "تعویض", "repaired" to "صافکاری شده",
        "damaged" to "ضربه خورده", "passenger side" to "راست", "driver side" to "چپ",
        "passenger" to "راست", "driver" to "چپ", "front" to "جلو", "rear" to "عقب",
        "left" to "چپ", "right" to "راست", "doors" to "درب", "door" to "درب",
        "fenders" to "گلگیر", "fender" to "گلگیر", "hood" to "کاپوت",
        "bonnet" to "کاپوت", "trunk" to "صندوق", "boot" to "صندوق",
        "roof" to "سقف", "both" to "دو", "four" to "چهار", "three" to "سه",
        "two" to "دو", "one" to "یک", "paint" to "رنگ", "original" to "بدون رنگ"
    ).entries.sortedByDescending { it.key.length }

    private fun normalize(input: String): String {
        var s = Normalizer.normalize(input.lowercase(Locale.ROOT), Normalizer.Form.NFKC)
            .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
            .map { c -> when(c) {
                in '۰'..'۹' -> ('0'.code + c.code - '۰'.code).toChar()
                in '٠'..'٩' -> ('0'.code + c.code - '٠'.code).toChar()
                '\u200c', 'ـ' -> ' '
                else -> c
            }}.joinToString("")
        for ((a, b) in dictionary) s = s.replace(Regex("(?<![a-z])" + Regex.escape(a) + "(?![a-z])"), b)
        s = s.replace(Regex("(?<![\\p{L}])(?:گلیگر|گلیگیر|گلیگرا)(?![\\p{L}])"), "گلگیر")
            .replace(Regex("(?<![\\p{L}])شاکرد(?![\\p{L}])"), "شاگرد")
            .replace(Regex("(?<![\\p{L}])(?:درب|در)\\s*های?(?![\\p{L}])"), "همه درب")
            .replace(Regex("(?<![\\p{L}])(?:دربها|دربهای|درها|دربای)(?![\\p{L}])"), "همه درب")
            .replace(Regex("(?<![\\p{L}])(?:گلگیرها|گلگیرهای|گلگیرا|گلگیرای)(?![\\p{L}])"), "همه گلگیر")
            .replace(Regex("(?<![\\p{L}])گلگیر\\s*های?(?![\\p{L}])"), "همه گلگیر")
            .replace(Regex("(?<![\\p{L}])(?:همه|تمام|کل|هر\\s*چهار)\\s+(?:ی\\s*)?(4\\s*)?(درب|گلگیر)(?![\\p{L}])")) {
                "همه " + it.groupValues[2]
            }
            .replace(Regex("(?<![\\p{L}])(?:دوتا|دو\\s*تا|جفت)\\s*"), "دو ")
            .replace(Regex("(?<![\\p{L}])(?:چهارتا|چهار\\s*تا)\\s*"), "چهار ")
            .replace(Regex("(?<![\\p{L}])(دو|سه|چهار|[1-4])\\s+(چپ|راست|جلو|عقب)\\s+(درب|گلگیر)(?![\\p{L}])")) {
                it.groupValues[1] + " " + it.groupValues[3] + " " + it.groupValues[2]
            }
            .replace(Regex("(?<![\\p{L}])(?:راننده|شاگرد)\\s+(دو|سه|چهار|[1-4])\\s+(درب|گلگیر)(?![\\p{L}])")) {
                it.groupValues[2] + " " + it.groupValues[3] + " " +
                    if (it.groupValues[1] == "راننده") "چپ" else "راست"
            }
        return s.replace(Regex("\\s+"), " ").trim()
    }

    private fun classify(s: String): PartState = when {
        "صافکاری" in s && ("بدون" in s || "بی رنگ" in s) || "pdr" in s || "پی دی آر" in s ->
            PartState.PAINTLESS_REPAIRED
        Regex("(?:بدون|بی)\\s*رنگ").containsMatchIn(s) || "فابریک" in s || "سالم" in s ||
            ("رنگ" in s && listOf("نخورده", "نداره", "ندارد", "نشده", "نیست").any { it in s }) ->
            PartState.ORIGINAL
        "تعویض نشده" in s || "عوض نشده" in s -> PartState.NOT_REPLACED
        "تعویض" in s || "عوض" in s -> PartState.REPLACED
        "ضربه" in s || "آسیب" in s -> PartState.HIT
        "صافکاری" in s -> PartState.REPAIRED
        else -> PartState.PAINTED
    }

    private data class Mention(val start: Int, val end: Int, val kind: String, val count: Int?,
        val area: String?, val side: String?, val exact: String?, val plural: Boolean)
    private data class Damage(val start: Int, val end: Int, val state: PartState)
    private fun mentions(text: String): List<Mention> = entities.findAll(text).mapNotNull { m ->
        val name = m.groups["thing"]!!.value.replace(Regex("\\s+"), " ").trim()
        val kind = when {
            "موتور" in name || name == "کاپوت" -> "کاپوت"
            "صندوق" in name -> "صندوق"
            name == "گلگیر" -> "گلگیر"
            name == "درب" || name == "در" -> "درب"
            name == "سقف" -> "سقف"
            else -> return@mapNotNull null
        }
        val plural = m.groups["n"]?.value == "همه"
        val qty = m.groups["n"]?.value?.let { numbers[it] }
        val mod = m.groups["where"]?.value.orEmpty()
        val area = if (Regex("(?<![\\p{L}])جلو(?![\\p{L}])").containsMatchIn(mod)) "جلو" else
            if (Regex("(?<![\\p{L}])عقب(?![\\p{L}])").containsMatchIn(mod)) "عقب" else null
        val side = if (Regex("(?<![\\p{L}])(?:چپ|راننده)(?![\\p{L}])").containsMatchIn(mod)) "چپ" else
            if (Regex("(?<![\\p{L}])(?:راست|شاگرد)(?![\\p{L}])").containsMatchIn(mod)) "راست" else null
        val ar = if (qty == null && !plural && kind == "درب" && area == null &&
            Regex("راننده|شاگرد").containsMatchIn(mod)) "جلو" else area
        val exact = when (kind) {
            "کاپوت", "صندوق", "سقف" -> kind
            else -> if (ar != null && side != null) kind + " " + ar + " " + side else null
        }
        Mention(m.range.first, m.range.last + 1, kind, qty, ar, side, exact, plural)
    }.toList()

    private fun locations(m: Mention): List<String> = when(m.kind) {
        "درب" -> doors
        "گلگیر" -> fenders
        else -> listOf(m.kind)
    }.filter { (m.area == null || it.contains(m.area)) && (m.side == null || it.endsWith(m.side)) }

    fun interpret(message: String, previous: VehicleSpec): Interpretation? {
        val text = normalize(message)
        val painted = previous.parts.toMutableMap()
        val groups = previous.pendingBodyGroups.toMutableList()
        val conflicts = previous.bodyConflicts.toMutableSet()
        val warnings = mutableListOf<String>()
        val explicit = mutableSetOf<String>()
        val sameMessageStates = mutableMapOf<String, MutableSet<PartState>>()
        var overall = previous.overall
        var understood = false
        val correction = Regex("(?<![\\p{L}])(?:نه|اشتباه|اصلاح|منظورم|در\\s*واقع)(?![\\p{L}])")
            .containsMatchIn(text)

        if (allPaint.containsMatchIn(text)) {
            perimeter.forEach { painted[it] = PartState.PAINTED }
            groups.removeAll { it.kind in setOf("درب", "گلگیر") && it.state == PartState.PAINTED }
            conflicts.removeAll { owns(it) || it == "قطعه نامشخص" }
            overall = "دوررنگ (طبق گفته کاربر)"
            understood = true
        }
        // Negation belongs to the exact clean synonym that matched.
        // "بی رنگ نیست" and "فابریک نبود" are NOT original-paint assertions.
        val assertedClean = mentions(text).isEmpty() && globalClean.findAll(text).any { match ->
            val after = text.substring(match.range.last + 1).trimStart()
            !Regex("^(?:نیست|نبود|نباشد|نباشه|نمی\\s*باشد|نمی\\s*شه|نشد|نه)(?![\\p{L}])")
                .containsMatchIn(after)
        }
        if (assertedClean) {
            painted.entries.removeAll { it.value == PartState.PAINTED }
            groups.removeAll { it.state == PartState.PAINTED }
            conflicts.removeAll { owns(it) || it == "قطعه نامشخص" }
            overall = "بدنه بدون رنگ (طبق گفته کاربر)"
            understood = true
        }

        if (groups.count { it.remaining > 0 } == 1) {
            val pending = groups.single { it.remaining > 0 }
            val position = when(text) {
                "راننده", "چپ", "سمت راننده", "سمت چپ" -> "چپ"
                "شاگرد", "راست", "سمت شاگرد", "سمت راست" -> "راست"
                "جلو" -> "جلو"
                "عقب" -> "عقب"
                else -> null
            }
            if (position != null && pending.remaining == pending.quantity) {
                val available = if (pending.kind == "درب") doors else fenders
                val selected = available.filter { position in it }
                if (selected.size == pending.quantity && selected.none { it in painted }) {
                    selected.forEach { painted[it] = pending.state; explicit += it }
                    groups.remove(pending)
                    understood = true
                }
            }
        }

        for (clause in text.split(Regex("[،,؛;\\n.!؟?]+"))) {
            val found = mentions(clause)
            if (found.isEmpty()) continue
            val damage = states.findAll(clause).filterNot {
                Regex("^(?:\\s*)(?:نیست|نبود)(?![\\p{L}])").containsMatchIn(clause.substring(it.range.last + 1)) &&
                    Regex("^(?:بدون|بی)\\s*رنگ").containsMatchIn(it.value)
            }.map {
                Damage(it.range.first, it.range.last+1, classify(it.value))
            }.toList()
            for ((index, entity) in found.withIndex()) {
                val next = found.getOrNull(index+1)?.start ?: clause.length
                val local = damage.filter { it.start >= entity.end && it.start < next }
                val assignment = when {
                    local.isNotEmpty() -> local
                    damage.size == 1 && found.size > 1 && damage[0].start >= found.last().end &&
                        Regex("و|،|,").containsMatchIn(clause.substring(entity.end, next)) &&
                        !Regex("(?:بی|بدون)\\s*رنگ\\s*(?:نیست|نبود)").containsMatchIn(clause.substring(entity.end, next)) &&
                        !Regex("سفید|مشکی|سیاه|قرمز|نقره|طوسی|آبی|سبز")
                            .containsMatchIn(clause.substring(entity.end, next)) -> damage
                    index == 0 && damage.size == 1 && damage[0].end <= entity.start -> damage
                    else -> emptyList()
                }
                val options = locations(entity)
                if (assignment.isEmpty()) {
                    val qty = if (entity.plural) options.size else entity.count
                    val prev = groups.filter { it.remaining > 0 && it.kind == entity.kind &&
                        (qty == null || it.quantity == qty) }
                    if (prev.size == 1 && qty != null && qty == options.size &&
                        options.none { it in painted }) {
                        options.forEach { painted[it] = prev.single().state; explicit += it }
                        groups.remove(prev.single())
                        understood = true
                    }
                    continue
                }
                understood = true
                val observed = assignment.map { it.state }.distinct()
                val name = entity.exact ?: when {
                    entity.area != null -> "${entity.kind} ${entity.area} (سمت نامشخص)"
                    entity.side != null -> "${entity.kind} ${entity.side} (محل نامشخص)"
                    else -> "${entity.kind} (محل نامشخص)"
                }
                if (observed.size > 1 && !correction) {
                    conflicts += name
                    options.forEach { painted.remove(it) }
                    warnings += "وضعیت " + name + " متناقض است؛ آن را مشخص کن."
                    continue
                }
                val condition = observed.last()
                if (entity.exact != null) {
                    val seen = sameMessageStates.getOrPut(entity.exact) { mutableSetOf() }
                    if (condition !in setOf(PartState.ORIGINAL, PartState.HEALTHY, PartState.NOT_REPLACED))
                        seen += condition
                    if (seen.size > 1 && !correction) {
                        conflicts += entity.exact
                        painted.remove(entity.exact)
                        warnings += "وضعیت ${entity.exact} در یک پیام متناقض است؛ آن را اصلاح کن."
                        continue
                    }
                    conflicts.remove(entity.exact)
                    if (correction) {
                        conflicts.remove("قطعه نامشخص")
                        conflicts.removeAll { it.contains("نامشخص") &&
                            it.substringBefore(' ') == entity.kind }
                    }
                }
                if (condition in setOf(PartState.ORIGINAL, PartState.HEALTHY, PartState.NOT_REPLACED)) {
                    fun clearMatching(name: String) {
                        val old = painted[name]
                        val clear = when (condition) {
                            PartState.NOT_REPLACED -> old == PartState.REPLACED
                            PartState.HEALTHY -> old == PartState.HIT
                            else -> if (assignment.any { "سالم" in clause.substring(it.start, it.end) }) true else old == PartState.PAINTED
                        }
                        if (clear) painted.remove(name)
                    }
                    if (entity.exact != null) {
                        clearMatching(entity.exact)
                        conflicts.remove(entity.exact)
                    } else if (entity.plural || entity.count == options.size || options.size == 1) {
                        options.forEach { clearMatching(it); conflicts.remove(it) }
                    } else {
                        val existing = options.filter { it in painted }
                        if (existing.size == 1) painted.remove(existing.single())
                        else if (existing.size > 1) conflicts += name
                    }
                    if (entity.plural || entity.count == options.size)
                        groups.removeAll { it.kind == entity.kind && it.state == PartState.PAINTED }
                    continue
                }

                if (entity.count == null && !entity.plural && entity.exact == null && options.size > 1) {
                    painted[name] = condition
                    warnings += "محل دقیق " + name + " را مشخص کن."
                    continue
                }
                painted.keys.filter { it.startsWith(entity.kind+" ") && "نامشخص" in it }
                    .forEach { painted.remove(it) }
                val quantity = if (entity.plural) options.size else entity.count ?: 1
                if (quantity > options.size) {
                    val nextGroups = BodyDamageResolver.groupFor(groups, entity.kind,
                        entity.area, condition, quantity, entity.side)
                    groups.clear(); groups.addAll(nextGroups)
                    warnings += "تعداد " + quantity + " " + entity.kind + " از ظرفیت ممکن بیشتر است."
                } else if (quantity == options.size) {
                    options.forEach { painted[it] = condition; conflicts.remove(it); explicit += it }
                    groups.removeAll { it.kind == entity.kind &&
                        (entity.area == null || it.area == entity.area) &&
                        (entity.side == null || it.side == entity.side) }
                } else {
                    val oldGroup = if (correction) groups.filter {
                        it.kind == entity.kind && it.area == entity.area && it.side == entity.side
                    }.singleOrNull() else null
                    if (oldGroup != null) {
                        oldGroup.selected.forEach { selected ->
                            if (painted[selected] == oldGroup.state) painted[selected] = condition
                        }
                        val updated = oldGroup.copy(state = condition, quantity = quantity,
                            selected = oldGroup.selected.take(quantity))
                        val index = groups.indexOf(oldGroup)
                        groups[index] = updated
                    } else {
                        val nextGroups = BodyDamageResolver.groupFor(groups, entity.kind,
                            entity.area, condition, quantity, entity.side)
                        groups.clear(); groups.addAll(nextGroups)
                    }
                }
            }
        }
        if (!understood) return null
        var updated = previous.copy(parts = painted, pendingBodyGroups = groups,
            bodyConflicts = conflicts, overall = overall)
        updated = BodyDamageResolver.reconcile(updated, explicit)
        if (updated.overall?.contains("دوررنگ") == true &&
            perimeter.any { updated.parts[it] != PartState.PAINTED })
            updated = updated.copy(overall = null)
        if (updated.overall?.contains("بدنه بدون رنگ") == true &&
            updated.parts.values.any { it in setOf(PartState.PAINTED, PartState.REPLACED, PartState.REPAIRED) })
            updated = updated.copy(overall = null)
        // Body conflicts and unresolved counts are represented structurally.
        // Do not leave their old wording as a permanent pricing blocker once fixed.
        val oldNotes = previous.notes.filterNot {
            it.startsWith("تعداد ") || it.startsWith("محل دقیق") ||
                it.contains("وضعیت «") || it.contains("متناقض") ||
                it.contains("چند وضعیت متفاوت") || it.contains("نوع آسیب را")
        }
        return Interpretation(updated.copy(notes = (oldNotes + warnings).distinct().takeLast(10)),
            warnings.distinct())
    }
}
