package ir.carprice.app.nlp

import ir.carprice.app.domain.CarCatalog
import ir.carprice.app.domain.CatalogCar
import kotlin.math.min

/**
 * Bilingual model recognition. Brand is supporting evidence, not a prerequisite.
 * A lone brand offers models; a conflicting brand never silently changes model.
 */
internal object VehicleNameMatcher {
    data class Match(
        val car: CatalogCar?,
        val alternatives: List<CatalogCar> = emptyList(),
        val mentionedBrand: String? = null,
        val brandConflict: Boolean = false,
        val multipleModels: Boolean = false
    )

    private data class Evidence(
        val car: CatalogCar,
        val score: Int,
        val first: Int = -1,
        val endExclusive: Int = -1
    )
    private data class Alias(val car: CatalogCar, val name: String, val pattern: Regex)
    private val aliases by lazy {
        CarCatalog.cars.flatMap { car ->
            (car.aliases + car.title).map(CarBrandDictionary::normalizeName).filter { it.isNotEmpty() }.distinct().map { name ->
                Alias(car, name, Regex("(?<![\\p{L}\\d])" + Regex.escape(name) + "(?![\\p{L}\\d])"))
            }
        }
    }
    private val providerNamePatterns by lazy {
        ProviderModelNames.names.map(CarBrandDictionary::normalizeName)
            .filter { it.length >= 3 }.distinct().map { name ->
                name to Regex("(?<![\\p{L}\\d])" + Regex.escape(name) + "(?![\\p{L}\\d])")
            }
    }

    private val nonModelWords = setOf(
        "قیمت", "تومان", "میلیون", "هزار", "هزارتا", "کیلومتر", "کارکرد",
        "ماشین", "خودرو", "حدود", "تخمین", "محاسبه", "بدنه", "سفید",
        "مشکی", "تعویض", "کاپوت", "گلگیر", "رنگشده", "رنگش", "دارم",
        "چه", "چند", "قیمتی", "چقدر", "please", "price", "car"
    )

    fun find(message: String): Match {
        val text = CarBrandDictionary.normalizeName(message)
        val brands = CarBrandDictionary.recognized(text)
        val brandName = brands.joinToString(" / ") { it.title }.takeIf { it.isNotBlank() }

        val allExact = aliases.flatMap { alias ->
                val normalized = alias.name
                alias.pattern.findAll(text).mapNotNull { match ->
                        val tail = text.substring(match.range.last + 1).trimStart()
                        if (normalized.all(Char::isDigit) && Regex(
                                "^(?:هزار|میلیون|تومان|ریال|کیلومتر|کارکرد|تا)(?![\\p{L}])"
                            ).containsMatchIn(tail)) null
                        else Evidence(alias.car, 400 + normalized.length * 5,
                            match.range.first, match.range.last + 1)
                    }.toList()
        }
        // "پراید 131" contains "پراید" and "131", but it is ONE model.
        // Ignore shorter aliases when a larger, explicit alias spans them.
        val exact = allExact.filterNot { hit ->
            allExact.any { covering ->
                covering.car.key != hit.car.key &&
                    covering.first <= hit.first && covering.endExclusive >= hit.endExclusive &&
                    (covering.endExclusive - covering.first > hit.endExclusive - hit.first)
            }
        }
        val multipleModels = exact.any { first ->
            exact.any { second ->
                first.car.key != second.car.key &&
                    (first.endExclusive <= second.first || second.endExclusive <= first.first)
            }
        }
        if (multipleModels) return Match(null, mentionedBrand = brandName, multipleModels = true)
        // A longer exact provider model name takes precedence over a partial or
        // fuzzy local match. Let the caller search that model explicitly.
        val providerHit = providerNamePatterns.flatMap { (_, pattern) -> pattern.findAll(text).toList() }
            .maxByOrNull { it.value.length }
        if (providerHit != null && exact.none {
                it.first <= providerHit.range.first && it.endExclusive >= providerHit.range.last + 1
            } && (exact.isEmpty() || exact.any {
                providerHit.range.first <= it.first && providerHit.range.last + 1 >= it.endExclusive
            })) return Match(null)
        val raw = if (exact.isNotEmpty()) exact else fuzzyEvidence(text)
        val ranked = raw.groupBy { it.car.key }.values.map { items ->
            items.maxBy { it.score }
        }.sortedWith(compareByDescending<Evidence> { it.score }.thenBy { it.car.key })

        if (brands.size > 1 && CarCatalog.cars.none { car -> brands.all { it.accepts(car) } }) {
            return Match(null, mentionedBrand = brandName, brandConflict = true)
        }
        val compatible = ranked.filter { evidence -> brands.all { it.accepts(evidence.car) } }

        if (ranked.isNotEmpty() && compatible.isEmpty() && brands.isNotEmpty()) {
            return Match(null, mentionedBrand = brandName, brandConflict = true)
        }
        if (compatible.isEmpty() && brands.isNotEmpty()) {
            // "MVM", "Citroen", "Toyota" etc. alone mean a brand, not a car.
            val options = CarCatalog.cars.filter { car -> brands.all { it.accepts(car) } }
                .take(12)
            return Match(null, alternatives = options, mentionedBrand = brandName)
        }

        val best = compatible.firstOrNull() ?: return Match(null)
        // Identical, shared names (X5, Cerato, Rio, S5) remain ambiguous.
        val threshold = if (best.score >= 400) 12 else 35
        val competing = compatible.filter { it.score >= best.score - threshold }
            .map { it.car }
        return if (competing.size > 1) {
            Match(null, alternatives = competing.take(8), mentionedBrand = brandName)
        } else {
            Match(best.car, mentionedBrand = brandName)
        }
    }

    private fun fuzzyEvidence(text: String): List<Evidence> {
        val marker = Regex("(?:مدل|سال|ساخت)\\s*\\d{2,4}")
            .find(text)?.range?.first
        val phrase = marker?.let { text.substring(0, it) } ?: text
        val tokens = phrase.split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 4 && it !in nonModelWords }.take(7)

        return CarCatalog.cars.mapNotNull { car ->
            val score = aliases.asSequence().filter { it.car.key == car.key }.maxOfOrNull { alias ->
                val normalized = alias.name
                if (normalized.contains(' ') || normalized.length < 5 || tokens.isEmpty()) 0
                else {
                    val distance = tokens.minOfOrNull { token ->
                        if (token.filter(Char::isDigit) != normalized.filter(Char::isDigit)) 99
                        else if (kotlin.math.abs(token.length - normalized.length) > 1) 99
                        else levenshtein(token, normalized)
                    } ?: 99
                    if (distance == 1) 180 + normalized.length * 4 else 0
                }
            } ?: 0
            if (score > 0) Evidence(car, score) else null
        }
    }

    internal fun levenshtein(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val next = IntArray(b.length + 1)
            next[0] = i + 1
            for (j in b.indices) {
                next[j + 1] = min(
                    min(next[j] + 1, previous[j + 1] + 1),
                    previous[j] + if (a[i] == b[j]) 0 else 1
                )
            }
            previous = next
        }
        return previous[b.length]
    }
}
