package ir.carprice.app.nlp

import ir.carprice.app.domain.CarCatalog
import ir.carprice.app.domain.CatalogCar
import kotlin.math.min

/**
 * Recognizes model names without requiring brand tokens. Strong exact aliases win;
 * a single-typo name is accepted only with a clear lead. Shared names stay ambiguous.
 */
internal object VehicleNameMatcher {
    data class Match(val car: CatalogCar?, val alternatives: List<CatalogCar> = emptyList())

    fun find(message: String): Match {
        val text = PersianCarParser.normalize(message)
        val yearMarker = Regex("(?:مدل|سال|ساخت)\\s*\\d{2,4}").find(text)?.range?.first
        val modelPhrase = yearMarker?.let { text.substring(0, it) } ?: text
        val nonModelWords = setOf(
            "قیمت", "تومان", "میلیون", "هزار", "هزارتا", "کیلومتر", "کارکرد",
            "ماشین", "خودرو", "حدود", "تخمین", "محاسبه", "بدنه", "سفید",
            "مشکی", "تعویض", "کاپوت", "گلگیر", "رنگشده", "رنگش", "دارم"
        )
        val tokens = modelPhrase.split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 4 && it !in nonModelWords }.take(7)
        val scores = CarCatalog.cars.mapNotNull { car ->
            val score = (car.aliases + car.title).maxOfOrNull { alias ->
                scoreAlias(text, tokens, PersianCarParser.normalize(alias), PersianCarParser.normalize(car.brand))
            } ?: 0
            if (score > 0) car to score else null
        }.sortedWith(compareByDescending<Pair<CatalogCar, Int>> { it.second }.thenBy { it.first.key })
        val top = scores.firstOrNull() ?: return Match(null)
        val threshold = if (top.second >= 400) 12 else 35
        val alternatives = scores.filter { it.second >= top.second - threshold }.map { it.first }
        if (alternatives.size > 1) return Match(null, alternatives.take(8))
        return Match(top.first)
    }

    private fun scoreAlias(text: String, tokens: List<String>, alias: String, brand: String): Int {
        if (alias.isBlank()) return 0
        val exactMatch = Regex("(?<![\\p{L}\\d])${Regex.escape(alias)}(?![\\p{L}\\d])").find(text)
        val isMoneyOrMileage = alias.all { it.isDigit() } && exactMatch?.let {
            Regex("^(?:هزار|میلیون|تومان|ریال|کیلومتر|کارکرد|تا)(?![\\p{L}])")
                .containsMatchIn(text.substring(it.range.last + 1).trimStart())
        } == true
        val explicit = exactMatch != null && !isMoneyOrMileage
        val brandMentioned = brand.isNotBlank() &&
            Regex("(?<![\\p{L}\\d])${Regex.escape(brand)}(?![\\p{L}\\d])").containsMatchIn(text)
        if (explicit) return 400 + alias.length * 5 + if (brandMentioned) 30 else 0
        // Fuzzy matching only on standalone model tokens BEFORE the year/specification.
        // Never fuzzy-match 1–3 character codes: they collide heavily between makers.
        if (alias.contains(' ') || alias.length < 5 || tokens.isEmpty()) return 0
        val distance = tokens.minOfOrNull { token ->
            if (kotlin.math.abs(token.length - alias.length) > 1) 99 else levenshtein(token, alias)
        } ?: 99
        return if (distance == 1) 180 + alias.length * 4 + if (brandMentioned) 20 else 0 else 0
    }

    internal fun levenshtein(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val next = IntArray(b.length + 1)
            next[0] = i + 1
            for (j in b.indices) {
                next[j + 1] = min(min(next[j] + 1, previous[j + 1] + 1),
                    previous[j] + if (a[i] == b[j]) 0 else 1)
            }
            previous = next
        }
        return previous[b.length]
    }
}
