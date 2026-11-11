package ir.carprice.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/** Configured market assumptions, not percentages supplied by Hamrah Mechanic. */
enum class ChassisDamageSeverity(val label: String, val minPercent: Int?, val maxPercent: Int?) {
    MINOR("آسیب جزئی", 2, 4),
    MODERATE("آسیب‌دیدگی", 6, 10),
    SEVERE("آسیب شدید؛ نیازمند کارشناسی", null, null)
}

/** Keeps provider reference ranges separate from the local chassis adjustment. */
object ChassisPricing {
    fun detect(raw: String): ChassisDamageSeverity? {
        val text = raw.lowercase(Locale.ROOT)
            .replace('ي', 'ی').replace('ك', 'ک').replace('آ', 'ا').replace('ئ', 'ی')
            .replace('\u200c', ' ').replace(Regex("\\s+"), " ").trim()
        if (Regex("شدید|کشیدگی|کشیده|جوش\\s*کاری|جوش\\s*(?:خورده|داره|دارد)|برش|تاب\\s*برداشته|تغییر\\s*هندسه|ترک\\s*خورده|دفرمه\\s*شدید").containsMatchIn(text)) {
            return ChassisDamageSeverity.SEVERE
        }
        if (Regex("ج[زذ]ی{1,3}|جزو[یئ]|خفیف|سطحی|مختصر|کوچک|کوچیک|کم\\s*عمق|(?<![\\p{L}])کم(?![\\p{L}])").containsMatchIn(text)) {
            return ChassisDamageSeverity.MINOR
        }
        if (Regex("متوسط|معمولی|قابل\\s*توجه|تغییر\\s*شکل|خمیدگی|خم\\s*شده|اسیب\\s*(?:دیده|دیدگی|خورده)|ضربه\\s*متوسط").containsMatchIn(text)) {
            return ChassisDamageSeverity.MODERATE
        }
        return null
    }

    /**
     * Apply the largest damage percent to the low bound, and the smallest to
     * the high bound. Round outward so arithmetic cannot narrow uncertainty.
     */
    fun adjust(low: Long, high: Long, severity: ChassisDamageSeverity): Pair<Long, Long>? {
        require(low > 0 && high >= low) { "Invalid reference price range" }
        val min = severity.minPercent ?: return null
        val max = severity.maxPercent ?: return null
        val hundred = BigDecimal.valueOf(100L)
        val lower = BigDecimal.valueOf(low).multiply(BigDecimal.valueOf((100 - max).toLong()))
            .divide(hundred, 0, RoundingMode.FLOOR).longValueExact()
        val upper = BigDecimal.valueOf(high).multiply(BigDecimal.valueOf((100 - min).toLong()))
            .divide(hundred, 0, RoundingMode.CEILING).longValueExact()
        return lower to upper
    }
}
