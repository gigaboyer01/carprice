package ir.carprice.app.nlp

/** Conservative correction of known input keywords; never rewrites numbers or negations. */
internal object KeyboardCorrection {
    private val words = setOf(
        "کارکرد", "کیلومتر", "کارکردش", "کیلومترش", "کاپوت", "گلگیر", "صندوق", "شاسی", "بدنه",
        "تعویض", "صافکاری", "ضربه", "آسیب", "سفید", "مشکی", "نقره", "خاکستری", "قرمز", "طلایی", "قهوه",
        "اتوماتیک", "اتومات", "پانوراما", "اکسلنت", "اکسنت", "اسپرت", "اسپورت", "توربو", "آپشنال",
        "excellent", "automatic", "panorama", "sport", "turbo", "optional"
    )
    private val known = mapOf("کارکزذ" to "کارکرد", "کارکزد" to "کارکرد", "کارکزذش" to "کارکردش", "کارکزدش" to "کارکردش",
        "شسی" to "شاسی", "شاصی" to "شاسی", "شاشی" to "شاسی", "شاسیی" to "شاسی",
        "ظربه" to "ضربه", "زربه" to "ضربه", "زبربه" to "ضربه")
    private val rows = listOf("ضصثقفغعهخحجچ", "شسیبلاتنمکگ", "ظطزرذدپو", "qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val word = Regex("[\\p{L}]+")

    private fun adjacent(a: Char, b: Char): Boolean {
        val positions = rows.mapIndexedNotNull { row, keys -> keys.indexOf(a).takeIf { it >= 0 }?.let { row to it } }
        val other = rows.mapIndexedNotNull { row, keys -> keys.indexOf(b).takeIf { it >= 0 }?.let { row to it } }
        return positions.any { p -> other.any { q -> kotlin.math.abs(p.first - q.first) <= 1 && kotlin.math.abs(p.second - q.second) <= 1 } }
    }

    private fun plausible(input: String, target: String): Boolean {
        if (kotlin.math.abs(input.length - target.length) > 1) return false
        if (input.length == target.length) {
            val changes = input.indices.filter { input[it] != target[it] }
            return (changes.size == 1 && adjacent(input[changes[0]], target[changes[0]])) ||
                (changes.size == 2 && changes[1] == changes[0] + 1 && input[changes[0]] == target[changes[1]] && input[changes[1]] == target[changes[0]])
        }
        return VehicleNameMatcher.levenshtein(input, target) == 1
    }

    fun correct(text: String): String = word.replace(text) { match ->
        val token = match.value
        known[token] ?: if (token in words || token.length < 5) token else {
            words.filter { plausible(token, it) }.singleOrNull() ?: token
        }
    }.replace(Regex("(?<![\\p{L}])بدوت(?=\\s+رنگ)"), "بدون")
        .replace(Regex("(?<![\\p{L}])((?:بدون|بی)\\s+)رنک(?=شدگی|\\s|$)"), "$1رنگ")
        .replace(Regex("(?<![\\p{L}])((?:بدون|بی)\\s+رنگ\\s*)شدکی(?![\\p{L}])"), "$1شدگی")
}
