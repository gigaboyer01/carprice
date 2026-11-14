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
        PartRule("کاپوت", Regex("کاپوت|(?:درب|در)\\s*موتور")),
        PartRule("صندوق", Regex("صندوق|درب\\s*صندوق")),
        PartRule("سقف", Regex("سقف")),
        PartRule("گلگیر جلو راست", Regex("گلگیر\\s*(?:سمت\\s*)?راست\\s*جلو|گلگیر\\s*سمت\\s*جلو\\s*راست")),
        PartRule("گلگیر جلو چپ", Regex("گلگیر\\s*(?:سمت\\s*)?چپ\\s*جلو|گلگیر\\s*سمت\\s*جلو\\s*چپ")),
        PartRule("درب جلو راست", Regex("(?:درب|در)\\s*(?:سمت\\s*)?راست\\s*جلو|(?:درب|در)\\s*سمت\\s*جلو\\s*راست")),
        PartRule("درب جلو چپ", Regex("(?:درب|در)\\s*(?:سمت\\s*)?چپ\\s*جلو|(?:درب|در)\\s*سمت\\s*جلو\\s*چپ")),
        PartRule("گلگیر عقب راست", Regex("گلگیر\\s*(?:سمت\\s*)?راست\\s*عقب")),
        PartRule("گلگیر عقب چپ", Regex("گلگیر\\s*(?:سمت\\s*)?چپ\\s*عقب")),
        PartRule("درب عقب راست", Regex("(?:درب|در)\\s*(?:سمت\\s*)?راست\\s*عقب")),
        PartRule("درب عقب چپ", Regex("(?:درب|در)\\s*(?:سمت\\s*)?چپ\\s*عقب")),
        PartRule("گلگیر جلو (سمت نامشخص)", Regex("گلگیر\\s*(?:سمت\\s*)?جلو")),
        PartRule("گلگیر عقب (سمت نامشخص)", Regex("گلگیر\\s*(?:سمت\\s*)?عقب")),
        PartRule("درب جلو (سمت نامشخص)", Regex("(?:درب|در)\\s*(?:سمت\\s*)?جلو")),
        PartRule("درب عقب (سمت نامشخص)", Regex("(?:درب|در)\\s*(?:سمت\\s*)?عقب")),
        PartRule("درب چپ (محل نامشخص)", Regex("(?:درب|در)\\s*(?:سمت\\s*)?چپ")),
        PartRule("درب راست (محل نامشخص)", Regex("(?:درب|در)\\s*(?:سمت\\s*)?راست")),
        PartRule("درب (محل نامشخص)", Regex("(?<![\\p{L}])(?:درب|در(?=\\s*(?:رنگ|تعویض|عوض|ضربه|آسیب|صافکاری|سمت|جلو|عقب|چپ|راست)))(?![\\p{L}])")),
        PartRule("سینی (محل نامشخص)", Regex("سینی")),
        PartRule("گلگیر چپ (محل نامشخص)", Regex("گلگیر\\s*(?:سمت\\s*)?چپ")),
        PartRule("گلگیر راست (محل نامشخص)", Regex("گلگیر\\s*(?:سمت\\s*)?راست")),
        PartRule("شاسی (محل نامشخص)", Regex("شاسی")),
        PartRule("گلگیر (محل نامشخص)", Regex("گلگیر")),
        PartRule("ستون (محل نامشخص)", Regex("ستون")),
        PartRule("اتاق", Regex("اتاق"))
    )
    private data class Hit(val name: String, val start: Int, val end: Int)
    private data class StateHit(val state: PartState?, val start: Int, val end: Int)
    private val stateTokens = Regex(
        "(?:آسیب|اسیب)\\s*(?:دیده|دیدگی|خورده|جزئی|جزیی+|جزی|خفیف|سطحی|متوسط|معمولی|شدید)|صافکاری\\s*(?:شده\\s*)?(?:بدون|بی)\\s*رنگ|صافکاری\\s*با\\s*رنگ|pdr|پی\\s*دی\\s*آر|ضربه\\s*(?:نداره|ندارد|نخورده|نیست)|بدون\\s*ضربه|کشیدگی(?:\\s*داره)?|جوشکاری(?:\\s*شده)?|تعویض\\s*نشده|تعویض\\s*نیست|عوض\\s*نشده|رنگ\\s*نخورده|رنگ\\s*(?:نداره|ندارد)|رنگ\\s*نیست|رنگ\\s*نشده|(?:بدون|بی)\\s*رنگ(?:\\s*شدگی)?\\s*(?:نیست|نبود)|بدون\\s*رنگ|بی\\s*رنگ|فابریک|تعویض(?:ی|\\s*شده|ه)?|عوض\\s*شده|ضربه(?:\\s*خورده)?|صافکاری(?:\\s*شده)?|رنگ\\s*(?:شده|خورده|داره|ه)|رنگه|رنگ(?!\\s*خودرو)|سالم(?:ه)?"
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
        // Independent offline semantic pass; the existing parser still owns
        // make/model, year, mileage, color, chassis and trim extraction.
        val bodySemantic = LocalBodySemanticEngine.interpret(message, previous)
        val t = KeyboardCorrection.correct(normalize(message))
            // A numbered door group on the driver/passenger side is NOT one
            // front door. Keep its side constraint for all numbered slots.
            // "یک درب سمت راننده" remains side-ambiguous (front or rear).
            .replace(Regex("(?<![\\p{L}\\d])(یک|1)\\s*(?:تا\\s*)?(?:درب|در)\\s*سمت\\s*(راننده|شاگرد|شاکرد)(?![\\p{L}])")) { hit ->
                hit.groupValues[1] + " درب " + if (hit.groupValues[2] == "راننده") "چپ" else "راست"
            }
            .replace(Regex("(?<![\\p{L}\\d])(دو|سه|چهار|پنج|شش|هفت|هشت|ده|10|[2-9])\\s*(?:تا\\s*)?(?:درب|در)\\s*(?:سمت\\s*)?(راننده|شاگرد|شاکرد)(?![\\p{L}])")) { hit ->
                hit.groupValues[1] + " درب " + if (hit.groupValues[2] == "راننده") "چپ" else "راست"
            }
            // Explicit rear/front after driver or passenger overrides the
            // front-door shorthand ("درب شاگرد عقب" must be rear right).
            .replace(Regex("(?<![\\p{L}])(?:درب|در)\\s*(?:سمت\\s*)?(راننده|شاگرد|شاکرد)\\s*(جلو|عقب)(?![\\p{L}])")) { hit ->
                "درب ${hit.groupValues[2]} " + if (hit.groupValues[1] == "راننده") "چپ" else "راست"
            }
            .replace(Regex("(?<![\\p{L}])(?:درب|در)\\s*(?:سمت\\s*)?راننده(?![\\p{L}])"), "درب جلو چپ")
            .replace(Regex("(?<![\\p{L}])(?:درب|در)\\s*(?:سمت\\s*)?(?:شاگرد|شاکرد)(?![\\p{L}])"), "درب جلو راست")
            .replace(Regex("(?<![\\p{L}])راننده(?![\\p{L}])"), "چپ")
            .replace(Regex("(?<![\\p{L}])(?:شاگرد|شاکرد)(?![\\p{L}])"), "راست")
        if (previous.notes.any { it.startsWith("برای حذف وضعیت قبلی") } &&
            Regex("^(?:(?:سمت|طرف)\\s*)?(?:(?:جلو|عقب)\\s*)?(?:چپ|راست)(?:\\s*(?:جلو|عقب))?$").matches(t)) {
            val matching = previous.parts.keys.filter { name ->
                (!t.contains("جلو") || name.contains("جلو")) &&
                    (!t.contains("عقب") || name.contains("عقب")) &&
                    (!t.contains("راست") || name.contains("راست")) &&
                    (!t.contains("چپ") || name.contains("چپ"))
            }
            if (matching.size == 1) return ParseResult(
                previous.copy(parts = previous.parts - matching.single(),
                    notes = previous.notes.filterNot { it.startsWith("برای حذف وضعیت قبلی") }),
                listOf("وضعیت بدنه")
            )
        }
        val severityFollowup = ChassisPricing.detect(t)
        val chassisTargets = previous.parts.filter { (key, state) ->
            key.startsWith("شاسی") && state == PartState.HIT
        }.keys
        val correctsSeverity = Regex("^(?:نه\\s+)?(?:جزیی+|جزئی|جزی|خفیف|سطحی|مختصر|متوسط|معمولی|شدید)(?:\\s+بود)?$").matches(t) ||
            Regex("اشتباه|در واقع|اصلاح").containsMatchIn(t)
        if (chassisTargets.size == 1 && severityFollowup != null &&
            (chassisTargets.single() !in previous.chassisSeverities || correctsSeverity) &&
            !Regex("کاپوت|گلگیر|سقف|درب|صندوق|سینی|ستون|اتاق").containsMatchIn(t) &&
            (!t.contains("شاسی") || t.contains(chassisTargets.single()))) {
            val target = chassisTargets.single()
            return ParseResult(
                previous.copy(chassisSeverities = previous.chassisSeverities + (target to severityFollowup)),
                listOf("شدت آسیب شاسی")
            )
        }
        BodyDamageResolver.chooseShortReply(previous, t)?.let { chosen ->
            return ParseResult(chosen, listOf("وضعیت بدنه"),
                choices = BodyDamageResolver.choices(chosen))
        }
        val pendingLocation = previous.parts.keys.filter { "نامشخص" in it }
        if (pendingLocation.size == 1 && (Regex("^(?:(?:سمت|طرف)\\s*)?(?:(?:جلو|عقب)\\s*)?(?:چپ|راست)(?:\\s*(?:جلو|عقب))?$|^(?:جلو|عقب)$").matches(t) ||
            partOptions(pendingLocation.single()).any { normalize(it) == t })) {
            val old = pendingLocation.single()
            val options = partOptions(old)
            val directlyNamed = options.singleOrNull { normalize(it) == t }
            val frontOrBack = t.contains("جلو") || t.contains("عقب")
            val side = t.contains("چپ") || t.contains("راست")
            val chosen = directlyNamed ?: options.filter {
                (!frontOrBack || it.contains(if (t.contains("جلو")) "جلو" else "عقب")) &&
                    (!side || it.contains(if (t.contains("چپ")) "چپ" else "راست"))
            }.singleOrNull()
            if (chosen != null) return ParseResult(
                previous.copy(parts = (previous.parts - old) + (chosen to previous.parts.getValue(old)),
                    chassisSeverities = (previous.chassisSeverities - old) + listOfNotNull(previous.chassisSeverities[old]?.let { chosen to it }),
                    notes = previous.notes.filterNot { it.startsWith("محل دقیق") }),
                listOf("وضعیت بدنه")
            )
        }
        val changed = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val pendingBodyChoices = mutableListOf<PriceChoice>()
        if (Regex("بیمه|موتور معیوب|گیربکس معیوب|آب خوردگی|آبخور|آتش سوزی|چپ کرده").containsMatchIn(t)) {
            warnings += "این وضعیت در محاسبه خودکار معادل تأییدشده ندارد."
        }
        val vehicleText = normalize(message)
        val vehicleMatch = VehicleNameMatcher.find(vehicleText)
        // Selecting a new brand/model must not inherit damage, trim or mileage
        // from an already identified, different vehicle.
        var result = if (vehicleMatch.alternatives.isNotEmpty() && previous.carKey != null)
            VehicleSpec() else previous
        if (vehicleMatch.multipleModels) return ParseResult(
            previous, emptyList(), listOf("چند مدل مختلف در پیام آمده است؛ فقط یک خودرو را مشخص کن.")
        )
        if (vehicleMatch.brandConflict) return ParseResult(
            previous, emptyList(), listOf("نام برند و مدل با هم مطابقت ندارند؛ برند یا مدل را اصلاح کن.")
        )
        val matchedCar = vehicleMatch.car
        if (matchedCar != null) {
            val normalizedInput = VehicleTerms.normalize(t)
            val modelName = VehicleTerms.normalize(matchedCar.title)
            val unexplainedVariant = listOf("کراس", "پرو", "پلاس", "صندوقدار", "mc").firstOrNull { variant ->
                val mentioned = Regex("(?<![\\p{L}\\d])${Regex.escape(variant)}(?![\\p{L}\\d])").containsMatchIn(normalizedInput)
                val inModel = Regex("(?<![\\p{L}\\d])${Regex.escape(variant)}(?![\\p{L}\\d])").containsMatchIn(modelName)
                mentioned && !inModel && !(variant == "پرو" && matchedCar.key == "mvm_x22")
            }
            if (unexplainedVariant != null) return ParseResult(VehicleSpec(), emptyList(),
                listOf("نسخهٔ «$unexplainedVariant» برای این مدل تأیید نشده؛ نام دقیق خودرو را دوباره بنویس."))
        }
        if (vehicleMatch.alternatives.isNotEmpty()) {
            warnings += when {
                vehicleMatch.mentionedBrand != null && vehicleMatch.alternatives.size == 1 ->
                    "برند «" + vehicleMatch.mentionedBrand + "» شناسایی شد؛ مدل خودرو را تأیید کن."
                vehicleMatch.mentionedBrand != null ->
                    "از برند «" + vehicleMatch.mentionedBrand + "» چند مدل وجود دارد؛ مدل دقیق را انتخاب کن."
                else -> "نام خودرو مشترک است؛ مدل موردنظر را از گزینه‌ها انتخاب کن."
            }
        }
        if (matchedCar != null) {
            if (result.carKey != matchedCar.key) {
                // The user may be answering "which car?" after already giving year/kilometers.
                // Preserve those details only when no vehicle was selected before.
                result = if (previous.carKey == null) previous.copy(carKey = matchedCar.key)
                else VehicleSpec(carKey = matchedCar.key)
            }
            changed += "خودرو"
        } else if (previous.carKey == null && vehicleMatch.alternatives.isEmpty() && vehicleMatch.mentionedBrand == null) {
            val name = Regex("^(.+?)\\s+(?:مدل|سال|ساخت)\\s*[:：]?\\s*\\d{2,4}").find(vehicleText)
                ?.groupValues?.get(1)?.trim(' ', '،', ',')
            val candidate = name?.replace(Regex("^(?:(?:حالا|قیمت|ماشین|خودرو|لطفا|لطفاً|استعلام)\\s+)+"), "")
            if (!candidate.isNullOrBlank() && candidate.length in 2..80) {
                result = VehicleSpec(carKey = "search:$candidate")
                changed += "خودرو"
            }
        }

        val explicitYear = Regex("(?:مدل|سال|ساخت)\\s*[:：]?\\s*(\\d{2,4})").find(t)?.groupValues?.get(1)
        val yearContext = explicitYear != null || matchedCar != null || vehicleMatch.mentionedBrand != null || Regex("^\\d{2,4}$").matches(t)
        val fullYear = if (yearContext) Regex("(?<!\\d)(13[89]\\d|140[0-6]|19\\d{2}|20[0-2]\\d)(?!\\d)")
            .findAll(t).firstOrNull { match ->
                !Regex("^\\s*(?:هزار|میلیون|کیلومتر|کار|تا)(?![\\p{L}])").containsMatchIn(t.substring(match.range.last + 1)) &&
                    !Regex("(?:کارکرد|کیلومتر)\\s*[:=]?\\s*$").containsMatchIn(t.substring(0, match.range.first))
            }?.value else null
        val shortYear = if (Regex("^(9\\d|0[0-6])$").matches(t)) t else null
        val y = (explicitYear ?: fullYear ?: shortYear)?.toIntOrNull()?.let {
            when {
                it in 80..99 -> it + 1300
                it in 0..6 -> it + 1400
                else -> it
            }
        }
        if (y != null && (y in 1380..1406 || y in 1990..2027)) {
            result = result.copy(year = y, typeId = if (result.year == y) result.typeId else null)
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
        if (kmMatch != null && km == null) warnings += "کارکرد نامعتبر است؛ کارکرد دقیق را دوباره بنویس."
        if (km != null) {
            result = result.copy(mileage = km, mileageIsDefault = false, notes = result.notes.filterNot { it.startsWith("کارکرد نامعتبر") })
            changed += "کارکرد"
        }

        // Prefer the LAST asserted color. "سفید نیست، مشکیه" must become black,
        // never white simply because "سفید" appears first in the dictionary.
        data class ColorHit(val canonical: String, val index: Int, val length: Int, val negated: Boolean)
        val colorHits = colorAliases.flatMap { (canonical, aliases) ->
            aliases.flatMap { alias ->
                val pattern = Regex("(?<![\\p{L}])${Regex.escape(normalize(alias))}(?:ه)?(?![\\p{L}])")
                pattern.findAll(t).map { match ->
                    val tail = t.substring(match.range.last + 1).trimStart()
                    ColorHit(canonical, match.range.first, match.value.length,
                        Regex("^(?:نیست|نبود|نه|نباشه|نمیباشد|نمی باشد)(?![\\p{L}])").containsMatchIn(tail))
                }.toList()
            }
        }.sortedWith(compareByDescending<ColorHit> { it.index }.thenByDescending { it.length })
        val assertedColor = colorHits.firstOrNull { !it.negated }?.canonical
        if (assertedColor != null) {
            result = result.copy(color = assertedColor)
            changed += "رنگ"
        } else if (colorHits.any { it.negated && it.canonical == result.color }) {
            result = result.copy(color = null)
            changed += "رنگ"
        }

        // A trim is a combination of independent features; a gearbox word is not required.
        val searchModel = result.carKey?.takeIf { it.startsWith("search:") }?.removePrefix("search:")
        val knownProviderModel = searchModel?.takeIf { name ->
            ProviderModelNames.names.any { normalize(it) == normalize(name) }
        }
        val trimInput = if (knownProviderModel == null) t else t.replaceFirst(normalize(knownProviderModel), "")
        val featureText = VehicleTerms.normalize(trimInput)
        val numberWords = mapOf("یک" to "1", "اول" to "1", "دو" to "2", "دوم" to "2", "سه" to "3", "سوم" to "3", "چهار" to "4", "پنجم" to "5", "پنج" to "5", "شش" to "6", "هفت" to "7", "هشت" to "8", "نه" to "9", "ده" to "10")
        val numberedTrims = Regex("(?<![\\p{L}\\d])(?:تیپ|تیب|type|tip)\\s*[:：-]?\\s*(\\d{1,2}|یک|اول|دو|دوم|سه|سوم|چهار|پنج|پنجم|شش|هفت|هشت|ده)(?![\\p{L}\\d])")
            .findAll(featureText).filterNot { hit ->
                Regex("^\\s*(?:نیست|نبود|نه)(?![\\p{L}])").containsMatchIn(featureText.substring(hit.range.last + 1))
            }.map { numberWords[it.groupValues[1]] ?: it.groupValues[1] }.distinct().toList()
        if (numberedTrims.size > 1) {
            warnings += "چند تیپ ذکر شده؛ فقط تیپ موردنظر را مشخص کن."
            result = result.copy(trim = null, typeId = null)
            changed += "تیپ"
        }
        val trimParts = buildList {
            if (numberedTrims.size == 1) add("تیپ ${numberedTrims.single()}")
            if ("اتومات" in trimInput || "خودکار" in trimInput || Regex("(?<![\\p{L}\\d])(?:اتو|auto|automatic)(?![\\p{L}\\d])").containsMatchIn(trimInput)) add("اتوماتیک")
            else if ("دنده ای" in featureText || "دستی" in trimInput) add("دنده‌ای")
            if (Regex("(?<![\\p{L}\\d])(?:پانا|پانوراما|پاناروما|panorama|panoramic)(?![\\p{L}\\d])").containsMatchIn(trimInput)) add("پانوراما")
            if ("آپشنال" in featureText) add("آپشنال")
            if ("توربو" in featureText) add("توربو")
            if ("اسپرت" in featureText) add("اسپرت")
            // The provider represents X22 Pro as a trim, unlike X55 Pro as a separate model.
            if (result.carKey == "mvm_x22" && Regex("(?<![\\p{L}\\d])پرو(?![\\p{L}\\d])").containsMatchIn(featureText)) add("پرو")
            if ("نیمه فول" in featureText) add("نیمه فول")
            else if (Regex("(?<![\\p{L}])فول(?![\\p{L}])").containsMatchIn(featureText)) add("فول")
            if ("3رادار" in trimInput || "3 رادار" in trimInput || "سه رادار" in trimInput) add("۳ رادار")
            if ("gt line" in trimInput || "جی تی لاین" in trimInput) add("GT LINE")
            if (Regex("(?<![a-z])glx(?![a-z])").containsMatchIn(featureText)) add("GLX")
            if (Regex("(?<![\\p{L}\\d])lx(?![\\p{L}\\d])").containsMatchIn(featureText)) add("LX")
            if (Regex("(?<![\\p{L}\\d])ie(?![\\p{L}\\d])").containsMatchIn(featureText)) add("IE")
            if (Regex("(?<![\\p{L}\\d])اکسلنت(?![\\p{L}\\d])").containsMatchIn(featureText)) add("اکسلنت")
            if (Regex("(?<![a-z0-9])tu5p(?![a-z0-9])").containsMatchIn(trimInput)) add("TU5P")
            if (Regex("(?<![a-z0-9])tu5(?![a-z0-9])|(?<![\\p{L}])تی\\s*یو\\s*5(?!\\d)").containsMatchIn(trimInput)) add("TU5")
            if (Regex("(?<![a-z0-9])esp(?![a-z0-9])").containsMatchIn(trimInput)) add("ESP")
            if ("دوگانه" in trimInput || "گازسوز" in trimInput || "گاز سوز" in trimInput) add("دوگانه سوز")
        }
        if (trimParts.isNotEmpty()) {
            var previousTrim = result.trim.orEmpty()
            if (numberedTrims.size == 1) {
                previousTrim = previousTrim.replace(Regex("(?:تیپ|type|tip)\\s*\\d{1,2}(?!\\d)"), " ")
                result = result.copy(notes = result.notes.filterNot { it.startsWith("چند تیپ ذکر شده") })
            }
            if (trimParts.any { it == "اتوماتیک" || it == "دنده‌ای" }) {
                previousTrim = previousTrim.replace(Regex("اتوماتیک|دنده[‌ ]?ای"), " ")
            }
            val merged = buildList {
                previousTrim.trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                trimParts.filter { !previousTrim.contains(it) }.forEach { add(it) }
            }.joinToString(" ").replace(Regex("\\s+"), " ").trim()
            result = result.copy(trim = merged, typeId = if (result.trim == merged) result.typeId else null)
            changed += "تیپ"
        }
        val nextParts = result.parts.toMutableMap()
        val nextChassisSeverities = result.chassisSeverities.toMutableMap()
        var pendingGroups = result.pendingBodyGroups
        val bodyConflicts = result.bodyConflicts.toMutableSet()
        val mentionedStates = mutableMapOf<String, MutableSet<PartState>>()
        val explicitlyLocated = mutableSetOf<String>()
        val messageIsCorrection = Regex("(?<![\\p{L}])(?:نه|اشتباه|اصلاح|منظورم|در واقع)(?![\\p{L}])")
            .containsMatchIn(t)
        if (Regex("^(?:بی|بدون)\\s*رنگ[.!؟?]*$").matches(t)) {
            if (nextParts.entries.removeAll { it.value == PartState.PAINTED }) changed += "وضعیت بدنه"
        }
        for (clause in t.split(Regex("[،,؛;\\n]")).map { it.trim() }) {
            if (clause.isEmpty()) continue
            if (Regex("دور\\s*رنگ").containsMatchIn(clause)) {
                result = result.copy(overall = "دوررنگ (طبق گفته کاربر)")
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
            val explicitWholeBody = Regex("(?:کل|تمام)?\\s*بدنه\\s*(?:بی\\s*رنگ|بدون\\s*رنگ(?:\\s*شدگی)?)(?![\\p{L}])").containsMatchIn(clause)
            val noPaint = Regex("(?<![\\p{L}])(?:(?:بدون|بی)\\s*رنگ(?:\\s*شدگی)?(?:ه)?|رنگ\\s*(?:نداره|ندارد|نخورده|نشده))(?![\\p{L}])")
                .findAll(clause).any { hit ->
                    !Regex("^\\s*(?:نیست|نبود|نه)(?![\\p{L}])").containsMatchIn(clause.substring(hit.range.last + 1))
                }
            // "فابریک نیست" negates factory paint; a literal "فابریک"
            // match is insufficient to assert an original-paint body.
            val globalFactoryPaint = ordered.isEmpty() &&
                Regex("(?<![\\p{L}])فابریک(?:ه|هست|است)?(?![\\p{L}])")
                    .findAll(clause).any { hit ->
                        !Regex("^\\s*(?:نیست|نبود|نه|نباشد|نباشه|نمی\\s*باشد|نمی\\s*شه|نشد)(?![\\p{L}])")
                            .containsMatchIn(clause.substring(hit.range.last + 1))
                    }
            val globalAllPaint = ordered.isEmpty() &&
                Regex("(?:بدنه|ماشین|خودرو)\\s*(?:کامل\\s*)?رنگ\\s*(?:شده|خورده)|(?:تمام|همه)\\s*(?:بدنه|ماشین|خودرو)\\s*رنگ").containsMatchIn(clause)
            if (globalAllPaint) {
                result = result.copy(overall = "بدنه تمام‌رنگ (طبق گفته کاربر)")
                changed += "وضعیت کلی"
            }
            if ((explicitWholeBody || globalFactoryPaint || (noPaint && ordered.isEmpty())) && !globalAllPaint &&
                !Regex("(?:بدون|بی)\\s*رنگ(?:\\s*شدگی)?\\s*(?:نیست|نبود)(?![\\p{L}])").containsMatchIn(clause)) {
                result = result.copy(overall = "بدنه بدون رنگ (طبق گفته کاربر)")
                changed += "وضعیت کلی"
            }
            val statuses = stateTokens.findAll(clause).map {
                StateHit(classify(it.value), it.range.first, it.range.last + 1)
            }.toList()
            val assignedStates = mutableMapOf<Int, PartState>()
            if (ordered.isEmpty() && statuses.any { it.state in setOf(
                    PartState.PAINTED, PartState.REPLACED, PartState.HIT, PartState.REPAIRED,
                    PartState.PAINTLESS_REPAIRED) } &&
                Regex("(?<![\\p{L}])یکی(?:\\s*(?:شون|شان|ش|از))?(?![\\p{L}])")
                    .containsMatchIn(clause)) {
                bodyConflicts += "قطعه نامشخص"
                changed += "وضعیت بدنه"
                warnings += "«یکی از قطعات» آسیب‌دیده ذکر شد، اما قطعه و محل دقیق روشن نیست؛ مشخص کن."
            }
            for ((index, hit) in ordered.withIndex()) {
                val nextStart = ordered.getOrNull(index + 1)?.start ?: clause.length + 1
                val localCandidates = statuses.filter { it.start >= hit.end && it.start < nextStart }
                val local = localCandidates.firstOrNull()
                val shared = statuses.singleOrNull()?.takeIf { candidate ->
                    ordered.size > 1 && index < ordered.lastIndex && candidate.start >= ordered.last().end &&
                        Regex("(?<![\\p{L}])و(?![\\p{L}])").containsMatchIn(clause.substring(hit.end, ordered[index + 1].start)) &&
                        !Regex("سفید|مشکی|سیاه|قرمز|نقره|طوسی|آبی|سبز").containsMatchIn(clause.substring(hit.end, ordered[index + 1].start))
                }
                val prefixState = if (index == 0) statuses.lastOrNull { it.end <= hit.start && hit.start - it.end <= 3 } else null
                val status = local ?: shared ?: prefixState
                val panelStates = localCandidates.mapNotNull { it.state }.distinct()
                if (panelStates.size > 1 && !messageIsCorrection) {
                    bodyConflicts += hit.name
                    warnings += "برای «${hit.name}» چند وضعیت متفاوت گفته شد؛ نوع آسیب را جداگانه اصلاح کن."
                    continue
                }
                val isChassis = hit.name.startsWith("شاسی")
                val chassisSection = if (ordered.count { it.name.startsWith("شاسی") } == 1)
                    clause else clause.substring(hit.start, (nextStart - 1).coerceAtMost(clause.length))
                val severity = if (isChassis) ChassisPricing.detect(chassisSection) else null
                val partState = if (isChassis && "نامشخص" !in hit.name && severity == ChassisDamageSeverity.SEVERE &&
                    status?.state != PartState.HEALTHY) PartState.HIT
                else status?.state ?: if (severity != null && isChassis) PartState.HIT else null
                if (partState != null) {
                    assignedStates[hit.start] = partState
                    if ("نامشخص" !in hit.name) {
                        explicitlyLocated += hit.name
                        val priorStates = mentionedStates.getOrPut(hit.name) { mutableSetOf() }
                        if (partState !in setOf(PartState.ORIGINAL, PartState.HEALTHY, PartState.NOT_REPLACED))
                            priorStates += partState
                        if (priorStates.size > 1 && !messageIsCorrection) {
                            bodyConflicts += hit.name
                            warnings += "وضعیت «${hit.name}» در یک پیام متناقض است؛ آن را اصلاح کن."
                            nextParts.remove(hit.name)
                            continue
                        }
                        if (priorStates.size <= 1) bodyConflicts.remove(hit.name)
                        // Resolve a previous location-free conflict only with
                        // an explicit corrective reply naming one concrete panel.
                        if (messageIsCorrection) {
                            val unknown = bodyConflicts.singleOrNull()?.takeIf {
                                it.contains("نامشخص") && it.substringBefore(' ') == hit.name.substringBefore(' ')
                            }
                            if (unknown != null) bodyConflicts.remove(unknown)
                            bodyConflicts.remove("قطعه نامشخص")
                        }
                    }
                    if (hit.name.startsWith("گلگیر") && "نامشخص" !in hit.name) {
                        nextParts.remove("گلگیر (محل نامشخص)")
                        if (hit.name.endsWith("چپ")) nextParts.remove("گلگیر چپ (محل نامشخص)")
                        if (hit.name.endsWith("راست")) nextParts.remove("گلگیر راست (محل نامشخص)")
                    }
                    if (isChassis && "نامشخص" !in hit.name) {
                        nextParts.remove("شاسی (محل نامشخص)")
                        nextChassisSeverities.remove("شاسی (محل نامشخص)")
                    }
                    if (partState in setOf(PartState.ORIGINAL, PartState.HEALTHY, PartState.NOT_REPLACED)) {
                        val removable: (PartState) -> Boolean = when (partState) {
                            PartState.HEALTHY -> { previousState -> previousState == PartState.HIT }
                            PartState.NOT_REPLACED -> { previousState -> previousState == PartState.REPLACED }
                            else -> { _ -> true }
                        }
                        if ("نامشخص" !in hit.name) {
                            if (nextParts[hit.name]?.let(removable) == true) nextParts.remove(hit.name)
                        } else {
                            val options = partOptions(hit.name).filter { nextParts[it]?.let(removable) == true }
                            if (options.size == 1) nextParts.remove(options.single())
                            else if (options.size > 1) {
                                warnings += "برای حذف وضعیت قبلی، محل دقیق «${hit.name}» را مشخص کن."
                                pendingBodyChoices += options.map { PriceChoice(kind = "clearpart", label = it, part = it) }
                            }
                            if (nextParts[hit.name]?.let(removable) == true) nextParts.remove(hit.name)
                        }
                    } else nextParts[hit.name] = partState
                    if (isChassis) {
                        if (partState == PartState.HIT) {
                            if (severity != null) nextChassisSeverities[hit.name] = severity
                            else if (nextParts[hit.name] == PartState.HIT && previous.parts[hit.name] != PartState.HIT)
                                nextChassisSeverities.remove(hit.name)
                        } else if (hit.name !in nextParts) {
                            nextChassisSeverities.remove(hit.name)
                        }
                    }
                    changed += "وضعیت بدنه"
                    if ("نامشخص" in hit.name && hit.name in nextParts) warnings += "محل دقیق «${hit.name.substringBefore(" (") }» روشن نیست."
                    if (hit.name.startsWith("ستون") || hit.name == "اتاق")
                        warnings += "آسیب سازه‌ای ستون یا اتاق نیازمند کارشناسی جداگانه است؛ معادل تأییدشده برای قیمت‌گذاری ندارد."
                }
            }
            // Recognize every explicitly counted panel group in the clause.
            // Quantity is structured state, not merely a note: each selected
            // panel consumes precisely one slot, in a subsequent explicit reply.
            val countPattern = Regex("(?<![\\p{L}\\d])(یک|دو|سه|چهار|پنج|شش|هفت|هشت|ده|10|[1-9])\\s*(?:تا\\s*)?(درب|در|گلگیر)(?![\\p{L}])")
            val counts = countPattern.findAll(clause).toList()
            for ((i, quantityMention) in counts.withIndex()) {
                val quantity = when (quantityMention.groupValues[1]) {
                    "یک", "1" -> 1
                    "دو", "2" -> 2
                    "سه", "3" -> 3
                    "چهار", "4" -> 4
                    "پنج", "5" -> 5
                    "شش", "6" -> 6
                    "هفت", "7" -> 7
                    "هشت", "8" -> 8
                    "نه", "9" -> 9
                    else -> 10
                }
                val kind = if (quantityMention.groupValues[2] == "گلگیر") "گلگیر" else "درب"
                val following = clause.substring(quantityMention.range.last + 1)
                if (kind == "درب" && Regex("^\\s*(?:موتور|صندوق)(?![\\p{L}])").containsMatchIn(following)) continue
                val modifiers = Regex("^\\s*(?:(?:سمت|جلو|عقب|چپ|راست)\\s*){1,4}")
                    .find(following)?.value.orEmpty()
                val area = Regex("(?<![\\p{L}])(?:جلو|عقب)(?![\\p{L}])").find(modifiers)?.value
                val side = Regex("(?<![\\p{L}])(?:چپ|راست)(?![\\p{L}])").find(modifiers)?.value
                val mentionedHit = ordered.firstOrNull { it.start >= quantityMention.range.first &&
                    it.start < (counts.getOrNull(i + 1)?.range?.first ?: clause.length) &&
                    it.name.startsWith(kind) }
                val matching = mentionedHit?.takeIf { "نامشخص" in it.name }
                val groupState = mentionedHit?.let { assignedStates[it.start] }
                    ?: statuses.singleOrNull()?.state?.takeIf { ordered.size <= 1 }
                if (groupState == null || groupState in setOf(PartState.ORIGINAL, PartState.HEALTHY, PartState.NOT_REPLACED)) {
                    warnings += "تعداد $quantity $kind ذکر شده، اما نوع آسیب به‌روشنی مشخص نیست."
                    continue
                }
                if (matching != null) {
                    nextParts.remove(matching.name)
                    nextChassisSeverities.remove(matching.name)
                }
                // An explicit correction of a counted claim replaces the old
                // claim, rather than creating a second incompatible group.
                val correctedGroup = if (messageIsCorrection)
                    pendingGroups.filter { it.kind == kind && it.area == area && it.side == side }.singleOrNull()
                else null
                if (correctedGroup != null && correctedGroup.state != groupState) {
                    correctedGroup.selected.forEach { part ->
                        if (nextParts[part] == correctedGroup.state) nextParts[part] = groupState
                    }
                    pendingGroups = pendingGroups.map { group ->
                        if (group.id == correctedGroup.id) group.copy(
                            state = groupState, quantity = quantity,
                            selected = group.selected.take(quantity)
                        ) else group
                    }
                } else {
                    pendingGroups = BodyDamageResolver.groupFor(pendingGroups, kind, area, groupState, quantity, side)
                }
                changed += "وضعیت بدنه"
                val capacity = when {
                    area != null && side != null -> 1
                    area != null || side != null -> 2
                    else -> 4
                }
                if (quantity > capacity) {
                    warnings += "تعداد $quantity $kind ${area.orEmpty()} از تعداد قطعات ممکن بیشتر است؛ اطلاعات را اصلاح کن."
                } else {
                    warnings += "تعداد $quantity $kind ${area.orEmpty()} ثبت شد؛ محل تک‌تک قطعات باید مشخص شود."
                }
            }
        }
        if (result.overall?.contains("بدنه بدون رنگ") == true &&
            (nextParts.values.any { it == PartState.PAINTED || it == PartState.REPLACED ||
                it == PartState.REPAIRED } || pendingGroups.any { it.remaining > 0 })) {
            result = result.copy(overall = null)
            changed += "وضعیت کلی"
        }
        nextChassisSeverities.keys.retainAll(nextParts.filterValues { it == PartState.HIT }.keys)
        if (nextParts != result.parts || nextChassisSeverities != result.chassisSeverities ||
            pendingGroups != result.pendingBodyGroups || bodyConflicts != result.bodyConflicts)
            result = result.copy(parts = nextParts, chassisSeverities = nextChassisSeverities,
                pendingBodyGroups = pendingGroups, bodyConflicts = bodyConflicts)
        result = BodyDamageResolver.reconcile(result, explicitlyLocated)
        val remainingNotes = result.notes.filterNot { note ->
            note.startsWith("محل دقیق") && nextParts.keys.none { it.contains("نامشخص") }
        }
        result = result.copy(notes = (remainingNotes + warnings).distinct().filterNot {
            it.startsWith("تعداد ") ||
                it.contains("چند وضعیت متفاوت") || it.contains("در یک پیام متناقض") ||
                it.startsWith("«یکی از قطعات»") ||
                (it.startsWith("محل دقیق") &&
                    result.pendingBodyGroups.none { it.remaining > 0 } &&
                    result.parts.keys.none { name -> "نامشخص" in name })
        }.takeLast(10))
        if (bodySemantic != null) {
            // Only overwrite the body ontology. Legacy non-body damage (e.g.
            // chassis/sill), car, year, mileage and trim are not affected.
            val nonBody = result.parts.filterKeys { !LocalBodySemanticEngine.owns(it) }
            val body = bodySemantic.spec.parts.filterKeys { LocalBodySemanticEngine.owns(it) }
            val nonBodyConflicts = result.bodyConflicts.filterNot { LocalBodySemanticEngine.owns(it) }
            val legacyNotes = result.notes.filterNot { note ->
                note.startsWith("تعداد ") ||
                    (note.contains("متناقض") && listOf("درب", "گلگیر", "کاپوت", "صندوق").any { note.contains(it) }) ||
                    (note.startsWith("محل دقیق") &&
                        listOf("درب", "گلگیر", "کاپوت", "صندوق").any { note.contains(it) })
            }
            result = result.copy(
                parts = nonBody + body,
                overall = bodySemantic.spec.overall,
                pendingBodyGroups = bodySemantic.spec.pendingBodyGroups,
                bodyConflicts = (nonBodyConflicts + bodySemantic.spec.bodyConflicts).toSet(),
                notes = (legacyNotes + bodySemantic.spec.notes).distinct().takeLast(10)
            )
            changed += "وضعیت بدنه"
            warnings.removeAll { it.startsWith("تعداد ") ||
                (it.startsWith("محل دقیق") && listOf("درب", "گلگیر", "کاپوت", "صندوق")
                    .any { bodyName -> bodyName in it }) }
            warnings += bodySemantic.warnings
        }
        val choices = vehicleMatch.alternatives.map { car ->
            PriceChoice(kind = "catalog", label = car.title, value = car.key)
        }.toMutableList()
        val unresolved = result.parts.keys.firstOrNull { "نامشخص" in it }
        if (unresolved != null) choices += partOptions(unresolved).map {
            PriceChoice(kind = "part", label = it, part = unresolved, value = it)
        }
        choices += if (bodySemantic == null) pendingBodyChoices else
            pendingBodyChoices.filterNot { it.part != null && LocalBodySemanticEngine.owns(it.part) }
        choices += BodyDamageResolver.choices(result)
        return ParseResult(result, changed.distinct(), warnings.distinct(), choices)
    }

    private fun classify(raw: String): PartState? {
        val compact = raw.replace(Regex("\\s+"), "")
        return when {
            Regex("^(?:بی|بدون)رنگ(?:شدگی)?(?:نیست|نبود)$").matches(compact) -> null
            ("صافکاری" in compact && ("بدونرنگ" in compact || "بیرنگ" in compact)) ||
                "pdr" in compact || "پیدیآر" in compact -> PartState.PAINTLESS_REPAIRED
            "ضربهنداره" in compact || "ضربهندارد" in compact || "ضربهنخورده" in compact ||
                "ضربهنیست" in compact || "بدونضربه" in compact -> PartState.HEALTHY
            "صافکاریبارنگ" in compact -> PartState.PAINTED
            "کشیدگی" in compact -> PartState.HIT
            "جوشکاری" in compact -> PartState.REPAIRED
            "تعویضنشده" in compact || "تعویضنیست" in compact || "عوضنشده" in compact -> PartState.NOT_REPLACED
            "رنگنیست" in compact || "رنگنخورده" in compact || "رنگنداره" in compact || "رنگندارد" in compact ||
                "رنگنشده" in compact || "بیرنگ" in compact || "بدونرنگ" in compact || "فابریک" in compact -> PartState.ORIGINAL
            "تعویض" in compact || "عوض" in compact -> PartState.REPLACED
            "ضربه" in compact || "آسیب" in compact || "اسیب" in compact -> PartState.HIT
            "صافکاری" in compact -> PartState.REPAIRED
            "رنگ" in compact -> PartState.PAINTED
            "سالم" in compact -> PartState.ORIGINAL // A healthy correction clears prior damage; no item is stored.
            else -> null
        }
    }

    companion object {
        fun partOptions(name: String): List<String> {
            val base = name.substringBefore(' ')
            return when {
                base == "شاسی" || base == "سینی" -> listOf("$base جلو", "$base عقب")
                base == "ستون" -> listOf("ستون جلو چپ", "ستون جلو راست", "ستون وسط چپ", "ستون وسط راست", "ستون عقب چپ", "ستون عقب راست")
                name.contains("جلو") -> listOf("$base جلو چپ", "$base جلو راست")
                name.contains("عقب") -> listOf("$base عقب چپ", "$base عقب راست")
                name.contains("چپ") -> listOf("$base جلو چپ", "$base عقب چپ")
                name.contains("راست") -> listOf("$base جلو راست", "$base عقب راست")
                else -> listOf("$base جلو چپ", "$base جلو راست", "$base عقب چپ", "$base عقب راست")
            }
        }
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
