package ir.carprice.app.nlp

/** Shared spellings for model variants and trims, used for both user and provider text. */
internal object VehicleTerms {
    private val variants = linkedMapOf(
        "pro" to "پرو", "پرو" to "پرو", "prro" to "پرو",
        "plus" to "پلاس", "پلاس" to "پلاس",
        "cross" to "کراس", "کراس" to "کراس", "sd" to "صندوقدار", "sedan" to "صندوقدار", "صندوق دار" to "صندوقدار",
        "lx" to "lx", "ال ایکس" to "lx", "الایکس" to "lx",
        "excellent" to "اکسلنت", "اکسلنت" to "اکسلنت",
        "sport" to "اسپرت", "اسپورت" to "اسپرت", "اسپرت" to "اسپرت",
        "turbo" to "توربو", "optional" to "آپشنال", "full" to "فول",
        "manual" to "دنده ای", "glx" to "glx", "جی ال ایکس" to "glx",
        "ie" to "ie", "آی ای" to "ie", "ای ای" to "ie"
    )
    private val token = Regex("[\\p{L}\\d]+")

    fun normalize(value: String): String {
        var text = PersianCarParser.normalize(value)
        // Replace multi-word spellings first, then individual words with boundaries.
        variants.entries.filter { ' ' in it.key }.forEach { (name, canonical) ->
            text = text.replace(Regex("(?<![\\p{L}\\d])${Regex.escape(name)}(?![\\p{L}\\d])"), canonical)
        }
        return token.replace(text) { match ->
            val word = match.value
            variants[word] ?: run {
                // Only long, unambiguous terms are corrected; short codes remain exact.
                if (word.length < 5) word else {
                    val candidates = variants.filterKeys { it.length >= 5 && ' ' !in it }
                        .filterKeys { kotlin.math.abs(it.length - word.length) <= 1 && VehicleNameMatcher.levenshtein(word, it) == 1 }
                        .values.distinct()
                    candidates.singleOrNull() ?: word
                }
            }
        }
    }
}
