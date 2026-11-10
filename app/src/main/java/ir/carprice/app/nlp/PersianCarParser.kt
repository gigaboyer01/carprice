package ir.carprice.app.nlp

import ir.carprice.app.domain.*
import java.util.Locale

/**
 * Deterministic, local Persian NLP. Never assumes unspecified parts are healthy.
 * A later message patches only explicitly mentioned fields.
 */
class PersianCarParser {
    private data class PartRule(val name: String, val regex: Regex)
    private val parts = listOf(
        PartRule("درب جلو راست", Regex("(?:درب|در)\\s*جلو\\s*(?:سمت\\s*)?راست")),
        PartRule("درب جلو چپ", Regex("(?:درب|در)\\s*جلو\\s*(?:سمت\\s*)?چپ")),
        PartRule("درب عقب راست", Regex("(?:درب|در)\\s*عقب\\s*(?:سمت\\s*)?راست")),
        PartRule("درب عقب چپ", Regex("(?:درب|در)\\s*عقب\\s*(?:سمت\\s*)?چپ")),
        PartRule("گلگیر جلو راست", Regex("گلگیر\\s*جلو\\s*(?:سمت\\s*)?راست")),
        PartRule("گلگیر جلو چپ", Regex("گلگیر\\s*جلو\\s*(?:سمت\\s*)?چپ")),
        PartRule("گلگیر عقب راست", Regex("گلگیر\\s*عقب\\s*(?:سمت\\s*)?راست")),
        PartRule("گلگیر عقب چپ", Regex("گلگیر\\s*عقب\\s*(?:سمت\\s*)?چپ")),
        PartRule("شاسی جلو", Regex("شاسی\\s*جلو")),
        PartRule("شاسی عقب", Regex("شاسی\\s*عقب")),
        PartRule("سینی جلو", Regex("سینی\\s*جلو")),
        PartRule("سینی عقب", Regex("سینی\\s*عقب")),
        PartRule("کاپوت", Regex("کاپوت|درب\\s*موتور")),
        PartRule("صندوق", Regex("صندوق|درب\\s*صندوق")),
        PartRule("سقف", Regex("سقف")),
        PartRule("گلگیر چپ (محل نامشخص)", Regex("گلگیر\\s*چپ")),
        PartRule("گلگیر راست (محل نامشخص)", Regex("گلگیر\\s*راست")),
        PartRule("شاسی (محل نامشخص)", Regex("شاسی")),
        PartRule("گلگیر (محل نامشخص)", Regex("گلگیر"))
    )
    private data class Hit(val name: String, val start: Int, val end: Int)
    private data class StateHit(val state: PartState, val start: Int, val end: Int)
    private val stateTokens = Regex(
        "تعویض\\s*نشده|تعویض\\s*نیست|عوض\\s*نشده|رنگ\\s*نخورده|رنگ\\s*نداره|رنگ\\s*نیست|رنگ\\s*نشده|بدون\\s*رنگ|بی\\s*رنگ|فابریک|تعویض(?:ی|\\s*شده|ه)?|عوض\\s*شده|ضربه(?:\\s*خورده)?|صافکاری(?:\\s*شده)?|رنگ\\s*(?:شده|خورده|داره|ه)|رنگه|رنگ(?!\\s*خودرو)|سالم(?:ه)?"
    )
    private val colorAliases = listOf(
        "سفید صدفی" to listOf("سفید صدفی", "سفید مرواریدی"),
        "نوک‌مدادی" to listOf("نوک مدادی", "زغالی", "ذغالی"),
        "نقره‌ای" to listOf("نقره ای", "نقره ایی", "سیلور"),
        "خاکستری" to listOf("خاکستری", "طوسی"),
        "سفید" to listOf("سفید"),
        "مشکی" to listOf("مشکی", "سیاه"),
        "قرمز" to listOf("قرمز", "زرشکی"),
        "آبی" to listOf("آبی", "ابی"),
        "سبز" to listOf("سبز"),
        "قهوه‌ای" to listOf("قهوه ای"),
        "طلایی" to listOf("طلایی")
    )

    fun parse(message: String, previous: VehicleSpec = VehicleSpec()): ParseResult {
        val t = normalize(message)
        val changed = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        var result = previous

        val matchedCar = CarCatalog.cars
            .flatMap { c -> c.aliases.map { alias -> c to normalize(alias) } }
            .filter { (_, alias) -> Regex("(?<![\\p{L}\\d])${Regex.escape(alias)}(?![\\p{L}\\d])").containsMatchIn(t) }
            .maxByOrNull { (_, alias) -> alias.length }?.first
        if (matchedCar != null) {
            if (result.carKey != matchedCar.key) {
                result = VehicleSpec(carKey = matchedCar.key)
            }
            changed += "خودرو"
        }

        val explicitYear = Regex("(?:مدل|سال|ساخت)\\s*[:：]?\\s*(\\d{2,4})").find(t)?.groupValues?.get(1)
        val fullYear = Regex("(?<!\\d)(13[89]\\d|140[0-6]|19\\d{2}|20[0-2]\\d)(?!\\d)").find(t)?.value
        val shortYear = Regex("(?<!\\d)(9\\d|0[0-6])(?!\\d)").find(t)?.value
        val y = (explicitYear ?: fullYear ?: shortYear)?.toIntOrNull()?.let {
            when {
                it in 80..99 -> it + 1300
                it in 0..6 -> it + 1400
                else -> it
            }
        }
        if (y != null && (y in 1380..1406 || y in 1990..2027)) {
            result = result.copy(year = y)
            changed += "سال"
        }

        val kmPatterns = listOf(
            Regex("(?:کارکرد(?:ش)?|کیلومتر(?:ش)?|کار\\s*کرد(?:ش)?)\\s*(?:ش|رو|حدود|تقریبا|:|=)?\\s*(\\d[\\d,٬]*)\\s*(هزار|میلیون)?"),
            Regex("(\\d[\\d,٬]*)\\s*(هزار|میلیون)?\\s*(?:تا\\s*کار|تا\\s*رفته|تا|کیلومتر|کارکرد|کار)(?![\\p{L}])")
        )
        val kmMatch = kmPatterns.firstNotNullOfOrNull { it.find(t) }
        val km = kmMatch?.let {
            val base = it.groupValues[1].replace(",", "").replace("٬", "").toLongOrNull()
            val factor = when (it.groupValues[2]) { "هزار" -> 1_000L; "میلیون" -> 1_000_000L; else -> 1L }
            base?.takeIf { n -> n <= 2_000_000L / factor }?.times(factor)
        }
        if (km != null) {
            result = result.copy(mileage = km)
            changed += "کارکرد"
        }

        val color = colorAliases.firstOrNull { (_, aliases) ->
            aliases.any { alias ->
                Regex("(?<![\\p{L}])${Regex.escape(normalize(alias))}(?![\\p{L}])").containsMatchIn(t)
            }
        }?.first
        if (color != null) {
            result = result.copy(color = color)
            changed += "رنگ"
        }

        val trim = when {
            t.contains("اتومات") || t.contains("خودکار") -> "اتوماتیک"
            t.contains("دنده ای") || t.contains("دستی") -> "دنده‌ای"
            else -> null
        }?.let { gear ->
            buildString {
                append(gear)
                if ("آپشنال" in t) append(" آپشنال")
                if ("توربو" in t) append(" توربو")
                if ("3رادار" in t || "3 رادار" in t || "سه رادار" in t) append(" ۳ رادار")
                if ("gt line" in t || "جی تی لاین" in t) append(" GT LINE")
            }
        } ?: if ("gt line" in t || "جی تی لاین" in t) "GT LINE" else null
        if (trim != null) {
            result = result.copy(trim = trim)
            changed += "تیپ"
        }
        val nextParts = result.parts.toMutableMap()
        for (clause in t.split(Regex("[،,؛;\\n]")).map { it.trim() }) {
            if (clause.isEmpty()) continue
            if (Regex("دور\\s*رنگ").containsMatchIn(clause)) {
                result = result.copy(overall = "دوررنگ (طبق گفته کاربر)")
                changed += "وضعیت کلی"
            }
            if (Regex("(?:کل|تمام)?\\s*بدنه\\s*(?:سالم|بی\\s*رنگ|بدون\\s*رنگ)").containsMatchIn(clause)) {
                result = result.copy(overall = "بدنه بدون رنگ (طبق گفته کاربر)")
                changed += "وضعیت کلی"
            }
            val hits = mutableListOf<Hit>()
            for (rule in parts) for (match in rule.regex.findAll(clause)) {
                val h = Hit(rule.name, match.range.first, match.range.last + 1)
                if (hits.any { h.start >= it.start && h.end <= it.end }) continue
                hits.removeAll { it.start >= h.start && it.end <= h.end }
                hits += h
            }
            val ordered = hits.sortedBy { it.start }
            val statuses = stateTokens.findAll(clause).mapNotNull {
                classify(it.value)?.let { state -> StateHit(state, it.range.first, it.range.last + 1) }
            }.toList()
            for ((index, hit) in ordered.withIndex()) {
                val nextStart = ordered.getOrNull(index + 1)?.start ?: clause.length + 1
                val local = statuses.firstOrNull { it.start >= hit.end && it.start < nextStart }
                val status = local ?: statuses.singleOrNull()
                if (status != null) {
                    nextParts[hit.name] = status.state
                    changed += "وضعیت بدنه"
                    if ("نامشخص" in hit.name) warnings += "محل دقیق «${hit.name.substringBefore(" (") }» روشن نیست."
                }
            }
            if (Regex("(?:دو|2|سه|3|چهار|4)\\s*(?:تا\\s*)?(?:درب|در)\\s*رنگ").containsMatchIn(clause) && ordered.isEmpty()) {
                warnings += "تعداد درهای رنگ‌شده مشخص است؛ محل آن‌ها را تعیین کن."
            }
        }
        if (nextParts != previous.parts) result = result.copy(parts = nextParts)
        if (warnings.isNotEmpty()) result = result.copy(notes = (result.notes + warnings).distinct().takeLast(10))
        return ParseResult(result, changed.distinct(), warnings.distinct())
    }

    private fun classify(raw: String): PartState? = when {
        "تعویض نشده" in raw || "تعویض نیست" in raw || "عوض نشده" in raw -> PartState.NOT_REPLACED
        "رنگ نیست" in raw || "رنگ نخورده" in raw || "رنگ نداره" in raw ||
            "رنگ نشده" in raw || "بی رنگ" in raw || "بدون رنگ" in raw || "فابریک" in raw -> PartState.ORIGINAL
        "تعویض" in raw || "عوض" in raw -> PartState.REPLACED
        "ضربه" in raw -> PartState.HIT
        "صافکاری" in raw -> PartState.REPAIRED
        "رنگ" in raw -> PartState.PAINTED
        "سالم" in raw -> PartState.HEALTHY
        else -> null
    }

    companion object {
        fun normalize(value: String): String = value.lowercase(Locale.ROOT)
            .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
            .map { c -> when (c) {
                in '۰'..'۹' -> ('0'.code + c.code - '۰'.code).toChar()
                in '٠'..'٩' -> ('0'.code + c.code - '٠'.code).toChar()
                '\u200c', 'ـ' -> ' '
                else -> c
            } }.joinToString("")
            .replace(Regex("\\s+"), " ").trim()
    }
}
