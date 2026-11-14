package ir.carprice.app.data

import ir.carprice.app.domain.BodyDamageResolver
import ir.carprice.app.domain.ChassisPricing
import ir.carprice.app.domain.ChassisDamageSeverity
import ir.carprice.app.domain.formatMoney
import ir.carprice.app.domain.CatalogCar
import ir.carprice.app.domain.PriceChoice
import ir.carprice.app.domain.PartState
import ir.carprice.app.domain.PriceResult
import ir.carprice.app.domain.VehicleSpec
import ir.carprice.app.nlp.PersianCarParser
import ir.carprice.app.nlp.VehicleTerms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.Reader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.URL

internal fun readBounded(reader: Reader, limit: Int): String? {
    val buffer = CharArray(4096)
    val result = StringBuilder()
    while (true) {
        val count = reader.read(buffer)
        if (count < 0) return result.toString()
        if (count > limit - result.length) return null
        result.append(buffer, 0, count)
    }
}

private class ServiceException(
    val status: String, override val message: String,
    val choices: List<PriceChoice> = emptyList()
) : Exception(message)

class PriceClient(private val testFetch: ((String) -> String)? = null) {
    private val base = "https://www.hamrah-mechanic.com"
    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
    private fun norm(value: String) = VehicleTerms.normalize(value)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().replace(Regex("\\s+"), " ")
    private fun normalizeTrim(value: String, carKey: String?): String {
        var normalized = norm(value)
            .replace(Regex("(?<![\\p{L}\\d])(?:اتو|auto|automatic|اتومات)(?![\\p{L}\\d])"), "اتوماتیک")
            .replace(Regex("(?<![\\p{L}\\d])(?:پانا|پاناروما|panorama|panoramic)(?![\\p{L}\\d])"), "پانوراما")
            .replace(Regex("(?<![\\p{L}\\d])(?:type|tip|تیب)\\s*(?=\\d)"), "تیپ ")
            .replace(Regex("(?<=تیپ)(?=\\d)"), " ")
        if (carKey == "peugeot_207") normalized = normalized.replace("پانوراما", "سقف شیشه ای")
        return normalized
    }

    private fun hasAllTrimFeatures(name: String, required: List<String>): Boolean = required.all { part ->
        Regex("(?<![\\p{L}\\d])${Regex.escape(part)}(?![\\p{L}\\d])").containsMatchIn(name)
    }

    private fun trimTokens(trim: String): List<String> =
        trim.split(" ").filter { it.isNotEmpty() && (it.length > 1 || it.all(Char::isDigit)) }

    private fun fetch(path: String, limit: Int = 2_000_000): String {
        testFetch?.let { return it(path) }
        // CI/test opt-in: fail closed BEFORE any outbound connection to the provider.
        if (System.getenv("CARPRICE_OFFLINE_TESTS") == "1") {
            throw ServiceException("offline_test", "استعلام اینترنتی در حالت تست آفلاین ممنوع است.")
        }
        val connection = URL(base + path).openConnection() as HttpURLConnection
        connection.connectTimeout = 12_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("Accept", "application/json, text/html")
        try {
            val code = connection.responseCode
            if (code != 200) throw ServiceException("http_error", when (code) {
                403 -> "دسترسی به سرویس قیمت‌گذاری محدود شده است (403)."
                404 -> "اطلاعات خودرو در سرویس پیدا نشد (404)."
                429 -> "تعداد درخواست‌ها زیاد است؛ بعداً دوباره تلاش کنید (429)."
                in 500..599 -> "سرویس قیمت‌گذاری موقتاً در دسترس نیست ($code)."
                else -> "سرویس درخواست را نپذیرفت ($code)."
            })
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { readBounded(it, limit) }
                ?: throw ServiceException("bad_response", "پاسخ سرویس بزرگ‌تر از حد انتظار بود.")
        } finally { connection.disconnect() }
    }

    private fun items(array: JSONArray?): List<JSONObject> =
        if (array == null) emptyList() else (0 until array.length()).mapNotNull { array.optJSONObject(it) }

    private fun modelSearchTerms(car: CatalogCar): List<String> {
        val aliases = car.aliases + car.providerAliases
        val modelCode = aliases.asSequence().mapNotNull {
            Regex("(?i)(?<![a-z0-9])([a-z]{1,5}[- ]?\\d{1,3})(?!\\d)").find(it)?.value
        }.firstOrNull()?.replace(Regex("[- ]"), "")
        val providerSearch = if (car.key == "chery_arrizo5" || car.key == "chery_arrizo5_fl") listOf("آریزو 5") else emptyList()
        val fallbackTerms = if (car.key.startsWith("search:")) {
            val providerHint = when (norm(car.title)) {
                "vx qx" -> "vq"
                "کاپراb" -> "caprab"
                "تایرونl" -> "tayronl"
                "استارh" -> "starh"
                else -> null
            }
            listOfNotNull(providerHint) + Regex("[\\p{L}\\p{N}]+").findAll(car.title)
                .map { it.value }.filter { it.length >= 2 }.toList()
        } else emptyList()
        return (listOf(car.title) + providerSearch + listOfNotNull(modelCode) + aliases.sortedBy { it.length } + fallbackTerms)
            .filter { it.length >= 2 }.distinct().take(if (fallbackTerms.isEmpty()) 4 else 6)
    }

    private fun exactModels(car: CatalogCar, models: List<JSONObject>): List<JSONObject> {
        val names = (car.aliases + car.providerAliases + car.title).map(::norm).filter { it.isNotBlank() }.toSet()
        return preferCatalogBrand(car, models.filter { norm(it.optString("modelName")) in names })
    }

    private fun preferCatalogBrand(car: CatalogCar, models: List<JSONObject>): List<JSONObject> {
        val unique = models.distinctBy { it.optInt("modelId") }
        val brand = norm(car.brand)
        if (brand.isEmpty()) return unique
        val branded = unique.filter { norm(it.optString("brandName")) == brand }
        val sharedNames = setOf("saipa_cerato", "kia_cerato", "saipa_rio", "kia_rio", "jac_s5", "haima_s5", "bmw_x3", "bmw_x5", "kmc_x5")
        if (car.key in sharedNames && branded.isEmpty()) return emptyList()
        if (unique.size < 2) return unique
        return if (branded.size == 1) branded else unique
    }

    /** Checks provider availability, not the actual production history of the vehicle. */
    suspend fun checkModelYear(spec: VehicleSpec, requireTrimChoice: Boolean = false): PriceResult? = withContext(Dispatchers.IO) {
        val car = spec.car ?: return@withContext null
        val year = spec.year ?: return@withContext null
        try {
            val id = spec.modelId ?: run {
                val found = mutableListOf<JSONObject>()
                for (term in modelSearchTerms(car)) {
                    val response = JSONObject(fetch("/api/v1/car/brand-model-search?search=" + encode(term)))
                    if (response.optInt("status", -1) != 0) return@withContext PriceResult(status = "unavailable", detail = "بررسی سال در سرویس ممکن نشد؛ بعداً دوباره تلاش کن.")
                    val models = response.optJSONObject("result")?.optJSONArray("models")
                        ?: return@withContext PriceResult(status = "unavailable", detail = "بررسی سال در سرویس ممکن نشد؛ پاسخ سرویس ناقص بود.")
                    found += items(models)
                }
                val exact = exactModels(car, found)
                val chosen = exact.singleOrNull()?.optInt("modelId")?.takeIf { it > 0 }
                if (chosen == null) {
                    val candidates = (exact.ifEmpty { found }).filter { it.optInt("modelId") > 0 }
                        .distinctBy { it.optInt("modelId") }.take(12)
                    val choices = candidates.map { item -> PriceChoice(
                        kind = "model", id = item.optInt("modelId"), modelId = item.optInt("modelId"),
                        label = (item.optString("brandName").trim() + " " + item.optString("modelName").trim()).trim(),
                        brand = item.optString("brandName"), brandSlug = item.optString("brandEnglishName"),
                        modelSlug = item.optString("modelEnglishName")
                    ) }
                    return@withContext PriceResult(status = if (choices.isEmpty()) "unavailable" else "needs_choice",
                        detail = if (choices.isEmpty()) "مدل دقیق در سرویس پیدا نشد؛ سال ساخت هنوز بررسی نشده است."
                        else "برای بررسی سال، مدل دقیق را انتخاب کن؛ اگر خودرویت در فهرست نیست نامش را اصلاح کن.",
                        choices = choices)
                }
                chosen
            }
            val response = JSONObject(fetch("/api/v1/common/carbrandsnew/getcartypenew/PriceFeature?modelId=[$id]&year=[$year]"))
            val rows = response.optJSONObject("data")?.optJSONArray("result")
            if (!response.optBoolean("isSuccess", false) || rows == null)
                return@withContext PriceResult(status = "unavailable", detail = "بررسی سال در سرویس ممکن نشد؛ بعداً دوباره تلاش کن.")
            if ((0 until rows.length()).any { i ->
                val row = rows.optJSONObject(i)
                row == null || !row.has("carTypeId") || !row.has("carYear")
            }) return@withContext PriceResult(status = "unavailable", detail = "بررسی سال در سرویس ممکن نشد؛ پاسخ سرویس ناقص بود.")
            val availableTypes = items(rows).filter {
                it.optInt("carTypeId") > 0 && (it.optInt("carYear") == year || it.optInt("carYear") == 0)
            }
            if (availableTypes.isEmpty()) {
                val alternatives = if (year < 1700) listOf(year + 621, year + 622) else listOf(year - 621, year - 622)
                var alternateUnavailable = false
                val availableYears = alternatives.filter { candidate ->
                    try {
                        val alternate = JSONObject(fetch("/api/v1/common/carbrandsnew/getcartypenew/PriceFeature?modelId=[$id]&year=[$candidate]"))
                        val result = alternate.optJSONObject("data")?.optJSONArray("result")
                        if (!alternate.optBoolean("isSuccess", false) || result == null) alternateUnavailable = true
                        alternate.optBoolean("isSuccess", false) && items(result)
                            .any { it.optInt("carTypeId") > 0 && it.optInt("carYear") == candidate }
                    } catch (e: CancellationException) { throw e } catch (_: Exception) { alternateUnavailable = true; false }
                }
                if (availableYears.isNotEmpty()) return@withContext PriceResult(
                    status = "needs_choice", detail = "سال واردشده در سرویس پیدا نشد. سال شمسی و میلادی دقیقاً یک‌به‌یک نیستند؛ سال صحیح را تأیید کن.",
                    choices = availableYears.map { PriceChoice(kind = "year", id = it, value = it.toString(), label = "مدل ${formatYear(it)}") }
                )
                if (alternateUnavailable) return@withContext PriceResult(status = "unavailable", detail = "بررسی سال معادل در سرویس ممکن نشد؛ دوباره تلاش کن.")
                return@withContext PriceResult(status = "model_year_missing", detail = "برای ${spec.title()} در سرویس تیپی پیدا نشد؛ سال یا مدل را بررسی کن.")
            }
            if (spec.typeId != null && availableTypes.none { it.optInt("carTypeId") == spec.typeId })
                return@withContext PriceResult(status = "model_year_missing", detail = "تیپ انتخاب‌شده برای این مدل و سال در سرویس موجود نیست.")
            val trim = normalizeTrim(spec.trim.orEmpty(), spec.carKey)
            val parts = trimTokens(trim)
            // TU5 is a known alternate name for the Pars LX, not a provider trim token.
            val required = if (spec.carKey == "peugeot_pars" && "tu5" in parts) {
                val rest = parts.filterNot { it == "tu5" || it == "دنده" || it == "ای" }
                if ("اتوماتیک" in rest) rest else rest + "lx"
            } else parts
            val relevantTypes = if (spec.typeId != null) availableTypes.filter { it.optInt("carTypeId") == spec.typeId } else availableTypes
            if (required.isNotEmpty() && relevantTypes.none { row ->
                    val name = normalizeTrim(row.optString("carTypeName"), spec.carKey)
                    hasAllTrimFeatures(name, required)
                }) {
                return@withContext PriceResult(status = "needs_choice", detail = "تیپ واردشده برای این مدل و سال در سرویس تأیید نشد؛ در صورت وجود، تیپ درست را انتخاب کن یا مشخصات را اصلاح کن.",
                    choices = availableTypes.take(12).map { PriceChoice(kind = "trim", id = it.optInt("carTypeId"), label = it.optString("carTypeName").trim()) })
            }
            if (requireTrimChoice && spec.typeId == null && trim.isEmpty()) return@withContext PriceResult(
                status = "needs_choice", detail = "ابتدا تیپ خودرو را انتخاب کن:",
                choices = availableTypes.take(15).map { PriceChoice(kind = "trim", id = it.optInt("carTypeId"), label = it.optString("carTypeName").trim()) }
            )
            null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            PriceResult(status = "unavailable", detail = "بررسی سال در سرویس ممکن نشد؛ اتصال را بررسی کن و دوباره تلاش کن.")
        }
    }

    private fun formatYear(year: Int): String = ir.carprice.app.domain.faDigits(year.toString())

    suspend fun getBasePrice(spec: VehicleSpec, messages: List<String> = emptyList()): PriceResult = withContext(Dispatchers.IO) {
        try {
            val car = spec.car ?: throw ServiceException("unavailable", "نام خودرو را مشخص کنید.")
            if (spec.color != null && !colorNames.containsKey(spec.color)) {
                throw ServiceException(
                    "needs_choice",
                    "رنگ «${spec.color}» در فهرست رنگ‌های تأییدشده سرویس نیست. یکی از رنگ‌های دقیق زیر را انتخاب کنید یا نام رنگ را اصلاح کنید.",
                    colorNames.keys.map { PriceChoice(kind = "color", label = it, value = it) }
                )
            }
            val year = spec.year ?: throw ServiceException("unavailable", "سال ساخت خودرو را مشخص کنید.")
            if (spec.mileage == null) throw ServiceException(
                "needs_choice", "کارکرد خودرو هنوز مشخص نیست. برای ادامه بنویس: «کارکرد ۶۰ هزار کیلومتر»."
            )
            if (spec.color == null) throw ServiceException(
                "needs_choice", "رنگ خودرو را انتخاب کن:",
                colorNames.keys.map { PriceChoice(kind = "color", label = it, value = it) }
            )
            if (spec.bodyConflicts.isNotEmpty()) throw ServiceException(
                "needs_choice",
                "برای قطعات زیر چند وضعیت متناقض ثبت شده است؛ در پیام بعدی وضعیت درست هر قطعه را مشخص کن: " +
                    spec.bodyConflicts.joinToString("، ")
            )
            if (spec.pendingBodyGroups.any { it.remaining > 0 }) {
                val group = spec.pendingBodyGroups.first { it.remaining > 0 }
                val options = BodyDamageResolver.choices(spec)
                if (options.isEmpty()) throw ServiceException(
                    "unavailable", "تعداد یا محل قطعات با هم ناسازگار است؛ مقدار «${BodyDamageResolver.description(group)}» را اصلاح کن."
                )
                throw ServiceException(
                    "needs_choice", "برای «${BodyDamageResolver.description(group)}» محل قطعه بعدی را مشخص کن:",
                    options
                )
            }
            if (spec.parts.isEmpty() && spec.overall == null) throw ServiceException(
                "needs_choice", "وضعیت بدنه را مشخص کن؛ اگر رنگ‌شدگی دارد، قطعاتش را در چت بنویس.",
                listOf(
                    PriceChoice(kind = "overall", label = "بدنه بدون رنگ", value = "بدنه بدون رنگ (طبق گفته کاربر)"),
                    PriceChoice(kind = "overall", label = "وضعیت بدنه را نمی‌دانم", value = "نامشخص")
                )
            )
            if (spec.parts.values.any { it == PartState.PAINTLESS_REPAIRED }) {
                throw ServiceException("unavailable",
                    "صافکاری بدون رنگ (PDR) جدا ثبت شده، اما در API فعلی همراه مکانیک پارامتر تأییدشده‌ای برای آن نداریم؛ قیمت نهایی نمایش داده نمی‌شود.")
            }
            val chassisHitParts = spec.parts.filter { (name, state) ->
                name.startsWith("شاسی") && state == PartState.HIT
            }.keys
            if (chassisHitParts.size > 1) throw ServiceException(
                "unavailable",
                "آسیب هم‌زمان چند قسمت شاسی با جمع درصدهای مستقل قابل قیمت‌گذاری نیست و باید کارشناسی شود."
            )
            val unsupported = spec.parts.filter { (name, state) ->
                (state == PartState.PAINTED || state == PartState.REPLACED) && !partNames.containsKey(name) ||
                    (state == PartState.HIT && !name.startsWith("شاسی")) || state == PartState.REPAIRED
            }
            val ambiguous = spec.parts.keys.firstOrNull { "نامشخص" in it }
            if (ambiguous != null) {
                val options = PersianCarParser.partOptions(ambiguous)
                if (options.isNotEmpty()) throw ServiceException(
                    "needs_choice", "محل دقیق «${ambiguous.substringBefore(" (")}» مشخص نیست. انتخاب کن:",
                    options.map { PriceChoice(kind = "part", label = it, part = ambiguous, value = it) }
                )
            }
            val chassisPart = chassisHitParts.singleOrNull()
            val chassisSeverity = chassisPart?.let { spec.chassisSeverities[it] }
            if (chassisPart != null && chassisSeverity == null) {
                throw ServiceException(
                    "needs_choice",
                    "شدت آسیب «${chassisPart}» را مشخص کن. درصد افت بدون تعیین شدت انتخاب نمی‌شود.",
                    ChassisDamageSeverity.entries.map { severity ->
                        PriceChoice(kind = "chassis_severity", label = severity.label, part = chassisPart, value = severity.name)
                    }
                )
            }
            if (chassisSeverity == ChassisDamageSeverity.SEVERE) throw ServiceException(
                "unavailable",
                "برای آسیب شدید، کشیدگی، جوشکاری یا برش شاسی، ضریب ۲–۴ یا ۶–۱۰ درصد قابل اتکا نیست؛ کارشناسی ضروری است."
            )
            if (chassisPart != null && spec.overall == "نامشخص" &&
                spec.parts.values.none { it == PartState.PAINTED || it == PartState.REPLACED }) {
                throw ServiceException(
                    "unavailable",
                    "وضعیت رنگ سایر قطعات مشخص نیست؛ نمی‌توان افت شاسی را نسبت به قیمت خودروی بدون رنگ محاسبه کرد."
                )
            }
            if (chassisPart != null && spec.overall == null &&
                spec.parts.values.none { it == PartState.PAINTED || it == PartState.REPLACED }) {
                throw ServiceException(
                    "needs_choice",
                    "برای محاسبه افت شاسی نسبت به نمونه بدون رنگ، وضعیت رنگ سایر قطعات بدنه را تأیید کن.",
                    listOf(
                        PriceChoice(kind = "overall", label = "سایر قطعات بدنه بدون رنگ هستند",
                            value = "بدنه بدون رنگ (طبق گفته کاربر)"),
                        PriceChoice(kind = "overall", label = "وضعیت رنگ سایر قطعات را نمی‌دانم", value = "نامشخص")
                    )
                )
            }
            if (spec.overall?.contains("دوررنگ") == true) {
                // Perimeter-only paint: four doors + four fenders + hood + trunk.
                // Roof and structural pillars are intentionally excluded.
                val perimeter = listOf("کاپوت", "صندوق",
                    "درب جلو چپ", "درب جلو راست", "درب عقب چپ", "درب عقب راست",
                    "گلگیر جلو چپ", "گلگیر جلو راست", "گلگیر عقب چپ", "گلگیر عقب راست")
                if (perimeter.any { spec.parts[it] != PartState.PAINTED }) throw ServiceException(
                    "needs_choice", "دوررنگ ثبت شده اما وضعیت همه قطعات محیطی یکسان نیست؛ مشخصات را اصلاح کن."
                )
            }
            if (unsupported.isNotEmpty() || spec.overall?.contains("تمام‌رنگ") == true) {
                throw ServiceException("unavailable", "سرویس برای این وضعیت‌ها پارامتر تأییدشده ندارد: " +
                    (unsupported.keys + listOfNotNull(spec.overall?.takeIf { it.contains("تمام‌رنگ") })).joinToString("، ") +
                    ". وضعیت دقیق قطعات را به صورت رنگ‌شده یا تعویض‌شده مشخص کنید.")
            }
            if (spec.notes.isNotEmpty()) throw ServiceException(
                "unavailable", "جزئیات خودرو نیاز به بررسی دارد: " + spec.notes.joinToString(" ")
            )
            val query = when (spec.carKey) {
                "kmc_j7" -> "J7"
                "kmc_x5" -> "X5"
                "kmc_t9" -> "T9"
                "kmc_t8" -> "T8"
                "jac_s5" -> "S5"
                "jac_s3" -> "S3"
                else -> car.title
            }
            val normalizedQuery = norm(spec.selectedModelName ?: query)
            val modelMention = messages.asReversed().firstOrNull { norm(it).contains(normalizedQuery) }.orEmpty()
            val contextBeforeModel = norm(modelMention).substringBefore(normalizedQuery, "").trim()
                .takeIf { it.length in 2..40 }
            val searchTerms = (modelSearchTerms(car) + listOfNotNull(spec.selectedModelName) + listOf(query) +
                normalizedQuery.split(" ").filter { it.length >= 2 }.reversed() + listOfNotNull(contextBeforeModel))
                .distinct().take(6)
            var models = emptyList<JSONObject>()
            for (term in searchTerms) {
                val search = JSONObject(fetch("/api/v1/car/brand-model-search?search=" + encode(term)))
                if (search.optInt("status", 0) != 0) throw ServiceException(
                    "api_error", search.optString("message", "جستجوی خودرو ناموفق بود.")
                )
                models = (models + items(search.optJSONObject("result")?.optJSONArray("models")))
                    .distinctBy { it.optInt("modelId") }
            }
            fun modelChoices(list: List<JSONObject>): List<PriceChoice> =
                list.take(12).map { item ->
                    PriceChoice(
                        kind = "model", id = item.optInt("modelId"),
                        modelId = item.optInt("modelId"),
                        label = (item.optString("brandName").trim() + " " + item.optString("modelName").trim()).trim(),
                        brand = item.optString("brandName"),
                        brandSlug = item.optString("brandEnglishName"),
                        modelSlug = item.optString("modelEnglishName")
                    )
                }
            val exact = preferCatalogBrand(car, exactModels(car, models) + models.filter { item ->
                val modelName = norm(item.optString("modelName"))
                val brandName = norm(item.optString("brandName"))
                modelName.isNotBlank() && (
                    modelName == normalizedQuery ||
                    normalizedQuery.endsWith(" $modelName") ||
                    (brandName.isNotBlank() && "$brandName $modelName" == normalizedQuery)
                )
            })
            var candidates = if (spec.modelId != null) models.filter { it.optInt("modelId") == spec.modelId }
                else exact.ifEmpty { models }
            if (spec.modelId == null && candidates.size > 1) {
                // Do not assume a brand the user did not provide; brandless names
                // with multiple possible models must ask for clarification.
                val context = norm(modelMention)
                val explicitBrand = candidates.filter {
                    val brandName = norm(it.optString("brandName"))
                    brandName.length >= 2 && Regex("(?<![\\p{L}\\d])${Regex.escape(brandName)}(?![\\p{L}\\d])")
                        .containsMatchIn(context)
                }
                if (explicitBrand.size == 1) candidates = explicitBrand
                else if (spec.selectedBrandName != null) {
                    val selected = candidates.filter { norm(it.optString("brandName")) == norm(spec.selectedBrandName) }
                    if (selected.size == 1) candidates = selected
                }
            }
            if (candidates.isEmpty()) throw ServiceException(
                "unavailable", "این خودرو در فهرست سرویس پیدا نشد؛ نام دقیق مدل را بنویسید."
            )
            if (candidates.size != 1 || (spec.modelId == null && exact.isEmpty())) {
                throw ServiceException(
                    "needs_choice",
                    if (candidates.size == 1) "یک مدل نزدیک پیدا شد؛ برای جلوگیری از خطا آن را تأیید کنید."
                    else "مدل خودرو بین چند گزینه مبهم است. مورد صحیح را انتخاب کن:",
                    modelChoices(candidates)
                )
            }
            val model = candidates.single()
            val id = model.optInt("modelId")
            if (id <= 0) throw ServiceException("bad_response", "شناسه مدل در پاسخ سرویس معتبر نیست.")
            val typesResponse = JSONObject(fetch("/api/v1/common/carbrandsnew/getcartypenew/PriceFeature?modelId=[$id]&year=[$year]"))
            if (!typesResponse.optBoolean("isSuccess", false)) throw ServiceException("api_error", typesResponse.optString("message", "دریافت تیپ‌ها ناموفق بود."))
            val types = items(typesResponse.optJSONObject("data")?.optJSONArray("result")).filter {
                it.optInt("carTypeId") > 0 && (it.optInt("carYear") == year || it.optInt("carYear") == 0)
            }
            if (types.isEmpty()) throw ServiceException("unavailable", "برای این مدل و سال تیپی در سرویس پیدا نشد.")
            var trim = normalizeTrim(spec.trim.orEmpty(), spec.carKey)
            val parsTu5 = spec.carKey == "peugeot_pars" && Regex("(?<![a-z0-9])tu5(?![a-z0-9])").containsMatchIn(trim)
            if (parsTu5) {
                trim = trim.replace(Regex("(?<![a-z0-9])tu5(?![a-z0-9])"), " ")
                    .replace("دنده ای", "lx").replace(Regex("\\s+"), " ").trim()
            }
            val lastMessage = normalizeTrim(messages.lastOrNull().orEmpty(), spec.carKey)
            val modelNameInMessage = normalizeTrim(car.title, spec.carKey)
            val featureMessage = if (spec.carKey?.startsWith("search:") == true && modelNameInMessage.isNotEmpty())
                lastMessage.replaceFirst(modelNameInMessage, "") else lastMessage
            val featureText = "$featureMessage $trim"
            val modifiers = listOf("سقف شیشه ای", "پانوراما", "صندوقدار", "نیمه فول", "فول", "توربو", "آپشنال", "اسپرت", "پرو", "دوگانه", "tu5p", "esp")
                .filter { featureText.contains(it) && !(it == "فول" && featureText.contains("نیمه فول")) && (it != "پرو" || spec.carKey == "mvm_x22") }
            fun typeName(type: JSONObject) = normalizeTrim(type.optString("carTypeName"), spec.carKey)
            val eligible = types.filter { type ->
                val name = typeName(type)
                modifiers.all { name.contains(it) } && (!parsTu5 || name == "اتوماتیک" || name == "lx" || name.startsWith("lx "))
            }
            val exactType = eligible.filter { trim.isNotEmpty() && typeName(it) == trim }
            val literal = eligible.filter {
                val n = typeName(it)
                val trimTokens = trimTokens(trim)
                n.isNotEmpty() && Regex("(?<![\\p{L}\\d])${Regex.escape(n)}(?![\\p{L}\\d])").containsMatchIn(lastMessage) &&
                    (trim.isEmpty() || hasAllTrimFeatures(n, trimTokens))
            }
            val features = eligible.filter { type ->
                trim.isNotEmpty() && hasAllTrimFeatures(typeName(type), trimTokens(trim))
            }
            val matched = when {
                exactType.isNotEmpty() -> exactType
                literal.isNotEmpty() -> literal.filter { typeName(it).length == literal.maxOf { t -> typeName(t).length } }
                else -> features
            }
            val type = if (spec.typeId != null) {
                eligible.singleOrNull { it.optInt("carTypeId") == spec.typeId &&
                    (trim.isEmpty() || hasAllTrimFeatures(typeName(it), trimTokens(trim))) }
                    ?: throw ServiceException("unavailable", "تیپ انتخاب‌شده دیگر برای این خودرو و سال وجود ندارد؛ دوباره انتخاب کن.")
            } else when {
                types.size == 1 && trim.isEmpty() -> types.single()
                eligible.size == 1 && (parsTu5 || modifiers.isNotEmpty()) && (trim.isEmpty() || matched.isNotEmpty()) -> eligible.single()
                matched.size == 1 -> matched.single()
                else -> {
                    val suggestions = (matched.ifEmpty { eligible.ifEmpty { types } }).distinctBy { it.optInt("carTypeId") }
                    throw ServiceException(
                        "needs_choice", "تیپ خودرو مبهم است؛ تیپ دقیق را انتخاب کن:",
                        suggestions.take(15).map {
                            PriceChoice(kind = "trim", id = it.optInt("carTypeId"), label = it.optString("carTypeName").trim())
                        }
                    )
                }
            }
            val brand = model.optString("brandEnglishName")
            val modelSlug = model.optString("modelEnglishName")
            if (brand.isBlank() || modelSlug.isBlank()) throw ServiceException("bad_response", "نشانی مدل در پاسخ سرویس ناقص است.")
            val colored = spec.parts.filterValues { it == PartState.PAINTED }.keys.mapNotNull { partNames[it] }
            val replaced = spec.parts.filterValues { it == PartState.REPLACED }.keys.mapNotNull { partNames[it] }
            val params = mutableListOf<String>()
            spec.mileage?.let { params += "kilometer=$it" }
            spec.color?.let { colorNames[it]?.let { color -> params += "clr=$color" } }
            if (colored.isNotEmpty()) params += "bodycondition=" + colored.joinToString(",")
            if (replaced.isNotEmpty()) params += "replacedparts=" + replaced.joinToString(",")
            if (colored.isEmpty() && replaced.isEmpty() && spec.overall?.contains("بدنه بدون رنگ") == true) params += "bodycondition=WithoutColor"
            val path = "/carprice/${encode(brand)}/${encode(modelSlug)}/$year/${type.optInt("carTypeId")}/" +
                if (params.isEmpty()) "" else "?" + params.joinToString("&")
            val html = fetch(path)
            val json = Regex("<script[^>]*id=[\"']__NEXT_DATA__[\"'][^>]*>(.*?)</script>", setOf(RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.get(1) ?: throw ServiceException("bad_response", "پاسخ محاسبهٔ سرویس قابل خواندن نیست.")
            val page = JSONObject(json).optJSONObject("props")?.optJSONObject("pageProps")
                ?: throw ServiceException("bad_response", "اطلاعات محاسبه در پاسخ سرویس وجود ندارد.")
            if (page.optString("typeId") != type.optInt("carTypeId").toString() ||
                (spec.mileage != null && page.optString("kilometer") != spec.mileage.toString()) ||
                (spec.color != null && colorNames[spec.color] != null && page.optString("color") != colorNames[spec.color]) ||
                (colored.isNotEmpty() && !itemsAsStrings(page.optJSONArray("coloredBodyTypes")).containsAll(colored)) ||
                (replaced.isNotEmpty() && !itemsAsStrings(page.optJSONArray("changedBodyTypes")).containsAll(replaced)))
                throw ServiceException("bad_response", "سرویس مشخصات ارسال‌شده را تأیید نکرد؛ قیمت نمایش داده نمی‌شود.")
            val price = page.optJSONObject("price") ?: throw ServiceException("unavailable", "سرویس برای این مشخصات قیمت برنگرداند.")
            val low = price.optLong("priceDown")
            val high = price.optLong("priceUp")
            if (low <= 0 || high < low || price.optInt("year") != year || price.optInt("carModelId") != id)
                throw ServiceException("bad_response", "قیمت یا مشخصات دریافتی از سرویس معتبر نیست.")
            val adjustedChassisRange = chassisSeverity?.let { ChassisPricing.adjust(low, high, it) }
            val notes = mutableListOf("خودرو: ${model.optString("brandName").trim()} ${model.optString("modelName").trim()}، تیپ: ${type.optString("carTypeName")}، سال: $year.")

            if (adjustedChassisRange != null) {
                val appliedSeverity = chassisSeverity ?: error("Missing validated chassis severity")
                notes += "قیمت مرجع همراه مکانیک: ${formatMoney(low)} تا ${formatMoney(high)} تومان؛ افت تخمینی مستقل شاسی ${appliedSeverity.minPercent} تا ${appliedSeverity.maxPercent}٪ روی بازه اعمال شد (درصد بیشتر از حداقل قیمت و درصد کمتر از حداکثر قیمت کسر شد)."
                notes += "ضرایب شاسی فرض‌های محاسباتی اتوما هستند، نه پارامترهای تأییدشده همراه مکانیک؛ خسارت سازه‌ای نیازمند کارشناسی است."
            }
            if (spec.mileageIsDefault) notes += "کارکرد پیش‌فرض ${spec.mileage} کیلومتر بر اساس سالانه ۳۰ هزار کیلومتر در نظر گرفته شد."
            if (spec.color == null) notes += "رنگ مشخص نشده و مقدار پیش‌فرض سرویس استفاده شده است."

            if (spec.overall == "نامشخص") notes += "وضعیت بدنه نامشخص است؛ قیمت صرفاً اولیه و مبتنی بر پیش‌فرض سرویس است."
            else if (spec.parts.isNotEmpty() && spec.overall == null) notes +=
                "فقط وضعیت قطعات ذکرشده ارسال شد؛ برای سایر قطعات از پیش‌فرض سرویس استفاده شده است."
            PriceResult(low = adjustedChassisRange?.first ?: low, high = adjustedChassisRange?.second ?: high,
                source = if (adjustedChassisRange == null) "hamrah-calculator" else "hamrah-calculator+local-chassis",
                status = if (spec.overall == "نامشخص") "base_only" else "estimate",
                detail = notes.joinToString(" "),
                resolvedModel = "${model.optString("brandName").trim()} ${model.optString("modelName").trim()}".trim(),
                resolvedTrim = type.optString("carTypeName").trim().takeIf { it.isNotEmpty() })
        } catch (e: ServiceException) {
            PriceResult(status = e.status, detail = e.message, choices = e.choices)
        } catch (_: SocketTimeoutException) {
            PriceResult(status = "network_error", detail = "زمان پاسخ سرویس تمام شد؛ اتصال اینترنت را بررسی و دوباره تلاش کنید.")
        } catch (e: IOException) {
            PriceResult(status = "network_error", detail = "ارتباط با همراه مکانیک برقرار نشد: ${e.javaClass.simpleName}")
        } catch (_: org.json.JSONException) {
            PriceResult(status = "bad_response", detail = "ساختار پاسخ سرویس قابل خواندن نیست.")
        }
    }

    private companion object {
        fun itemsAsStrings(array: JSONArray?): List<String> =
            if (array == null) emptyList() else (0 until array.length()).map { array.optString(it) }
        val partNames = mapOf(
            "کاپوت" to "Hood", "صندوق" to "Trunk", "سقف" to "Roof",
            "درب جلو چپ" to "DoorFrontLeft", "درب عقب چپ" to "DoorBackLeft",
            "درب جلو راست" to "DoorFrontRight", "درب عقب راست" to "DoorBackRight",
            "گلگیر جلو چپ" to "FenderFrontLeft", "گلگیر عقب چپ" to "FenderBackLeft",
            "گلگیر جلو راست" to "FenderFrontRight", "گلگیر عقب راست" to "FenderBackRight"
        )
        val colorNames = mapOf("سفید" to "ColorWhite", "مشکی" to "ColorBlack", "قرمز" to "ColorRed",
            "نقره‌ای" to "ColorSilver", "نوک‌مدادی" to "ColorGray")
    }
}
