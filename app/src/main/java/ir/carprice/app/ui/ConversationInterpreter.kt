package ir.carprice.app.ui

import ir.carprice.app.domain.ChatSession
import ir.carprice.app.domain.ParseResult
import ir.carprice.app.domain.CarCatalog
import ir.carprice.app.domain.VehicleSpec
import ir.carprice.app.nlp.PersianCarParser
import ir.carprice.app.nlp.VehicleNameMatcher

/** Applies follow-up answers only to the question currently awaiting an answer. */
internal class ConversationInterpreter(private val parser: PersianCarParser) {
    fun parse(value: String, session: ChatSession): ParseResult {
        val text = PersianCarParser.normalize(value)
        val mentioned = CarCatalog.cars.filter { car -> car.aliases.any { alias ->
            val normalized = PersianCarParser.normalize(alias)
            Regex("(?<![\\p{L}\\d])${Regex.escape(normalized)}(?![\\p{L}\\d])").containsMatchIn(text)
        } }
        if (mentioned.size > 1 && VehicleNameMatcher.find(text).alternatives.isEmpty()) return ParseResult(session.spec, emptyList(),
            listOf("چند خودرو در پیام آمده است؛ لطفاً فقط خودروی مورد استعلام را مشخص کنید."))
        if (session.spec.car != null && Regex("مقایسه|بهتر(?:ه| است|هست)|بدتر(?:ه| است|هست)|نسبت به").containsMatchIn(text))
            return ParseResult(session.spec, emptyList(), listOf("برای مقایسه خودروها، ابتدا خودروی مورد استعلام را مشخص کنید."))
        val pending = session.messages.lastOrNull { it.role == "estimate" }?.result
        val sinceEstimate = session.messages.takeLastWhile { it.role != "estimate" }.any { it.role == "user" }
        val extracted = if (session.spec.car != null && mentioned.isEmpty() &&
            Regex("^.{2,80}\\s+(?:مدل|سال|ساخت)\\s*[:：]?\\s*\\d{2,4}").containsMatchIn(text)) {
            val fresh = parser.parse(value, VehicleSpec())
            if (fresh.spec.car != null) fresh else parser.parse(value, session.spec)
        } else parser.parse(value, session.spec)
        return when {
            session.spec.car == null && extracted.spec.car == null && extracted.changed.isEmpty() &&
                session.messages.lastOrNull()?.text?.startsWith("نام دقیق خودرو را بنویس") == true ->
                ParseResult(session.spec.copy(carKey = "search:$value"), listOf("خودرو"))
            !sinceEstimate && pending?.detail?.startsWith("تیپ خودرو مبهم") == true && extracted.changed.all { it == "تیپ" } ->
                ParseResult(session.spec.copy(trim = value), listOf("تیپ"))
            !sinceEstimate && (pending?.detail?.startsWith("مدل خودرو مبهم") == true ||
                pending?.detail?.startsWith("این خودرو در فهرست") == true) && extracted.changed.isEmpty() ->
                ParseResult(session.spec.copy(carKey = "search:$value", trim = null), listOf("خودرو"))
            else -> extracted
        }
    }
}
