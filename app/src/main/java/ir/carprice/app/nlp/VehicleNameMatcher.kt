package ir.carprice.app.nlp

import ir.carprice.app.domain.CarCatalog
import ir.carprice.app.domain.CatalogCar

/**
 * Recognition of brandless model mentions. Returns a candidate only when it is unique and
 * confidently matched. Similar names and collisions (e.g. X5, Cerato, Rio) remain ambiguous.
 */
internal object VehicleNameMatcher {
    data class Match(val car: CatalogCar?, val alternatives: List<CatalogCar> = emptyList())

    fun find(message: String): Match {
        val text = PersianCarParser.normalize(message)
        val scores = CarCatalog.cars.mapNotNull { car ->
            val score = (car.aliases + car.title).maxOfOrNull { alias ->
                scoreAlias(text, PersianCarParser.normalize(alias), PersianCarParser.normalize(car.brand))
            } ?: 0
            if (score > 0) car to score else null
        }.sortedWith(compareByDescending<Pair<CatalogCar, Int>> { it.second }.thenBy { it.first.key })
        val top = scores.firstOrNull() ?: return Match(null)
        // The score gap distinguishes explicit full names from bare shared model names.
        val others = scores.filter { it.second >= top.second - 24 }.map { it.first }
        if (others.size > 1) return Match(null, others.take(6))
        return Match(top.first)
    }

    private fun scoreAlias(text: String, alias: String, brand: String): Int {
        if (alias.isBlank()) return 0
        val exact = Regex("(?<![\\p{L}\\d])${Regex.escape(alias)}(?![\\p{L}\\d])").containsMatchIn(text)
        if (!exact) return 0
        val brandMentioned = brand.isNotBlank() && Regex("(?<![\\p{L}\\d])${Regex.escape(brand)}(?![\\p{L}\\d])").containsMatchIn(text)
        // Prefer longer full car aliases; missing brands are not a penalty.
        return 400 + alias.length * 5 + if (brandMentioned) 30 else 0
    }
}
