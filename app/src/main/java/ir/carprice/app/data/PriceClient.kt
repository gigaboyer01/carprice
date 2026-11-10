package ir.carprice.app.data

import ir.carprice.app.domain.PriceResult
import ir.carprice.app.domain.VehicleSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Requests ONLY the verified base-price endpoint. Mileage/paint/color MUST NOT be
 * interpreted as supported API parameters until their exact contracts are verified.
 */
class PriceClient {
    suspend fun getBasePrice(spec: VehicleSpec): PriceResult = withContext(Dispatchers.IO) {
        val carTypeId = when {
            spec.carKey == "saipa_cerato" && spec.year == 1397 &&
                spec.trim?.contains("اتوماتیک") == true &&
                spec.trim.contains("آپشنال") -> 1206
            spec.carKey == "kia_optima" && spec.year == 2017 &&
                spec.trim?.contains("۳ رادار") == true &&
                spec.trim.contains("GT LINE") -> 1075
            else -> null
        }
        if (carTypeId == null || spec.year == null) return@withContext PriceResult(
            status = "unavailable",
            detail = "برای این تیپ و سال، شناسه معتبر API هنوز ثبت نشده است؛ قیمتی ساخته نمی‌شود."
        )
        val url = URL("https://www.hamrah-mechanic.com/api/v1/price/newpricecalculation/raw-price?carTypeId=$carTypeId&year=${spec.year}")
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.requestMethod = "GET"
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Accept-Language", "fa-IR,fa;q=0.9")
        try {
            val http = connection.responseCode
            if (http != 200) return@withContext PriceResult(
                status = "http_error",
                detail = when (http) {
                    403 -> "دسترسی به سرویس قیمت‌گذاری محدود شده است (403)."
                    404 -> "تیپ یا سال موردنظر در سرویس یافت نشد (404)."
                    429 -> "تعداد درخواست‌ها زیاد است؛ بعداً دوباره تلاش کنید (429)."
                    in 500..599 -> "سرویس قیمت‌گذاری موقتاً در دسترس نیست ($http)."
                    else -> "سرویس درخواست را نپذیرفت ($http)."
                }
            )
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            if (text.length > 100_000) return@withContext PriceResult(
                status = "bad_response", detail = "پاسخ سرویس بزرگ‌تر از حد انتظار بود."
            )
            val body = JSONObject(text)
            val result = body.optJSONObject("data")?.optJSONObject("result")
            if (!body.optBoolean("isSuccess") || body.optInt("apiResultCode", -1) != 0 || result == null) {
                return@withContext PriceResult(
                    status = "api_error",
                    detail = body.optString("message", "سرویس درخواست را رد کرد.")
                )
            }
            val low = result.optLong("priceDown")
            val high = result.optLong("priceUp")
            if (low <= 0 || high < low) return@withContext PriceResult(
                status = "bad_response", detail = "بازه قیمت دریافتی معتبر نیست."
            )
            PriceResult(
                low = low, high = high, status = "base_only",
                detail = "بازه قیمت پایه همراه مکانیک؛ کارکرد، رنگ و آسیب قطعات در این درخواست لحاظ نشده‌اند."
            )
        } catch (e: java.io.IOException) {
            PriceResult(status = "network_error", detail = "ارتباط با همراه مکانیک برقرار نشد: ${e.javaClass.simpleName}")
        } catch (_: org.json.JSONException) {
            PriceResult(status = "bad_response", detail = "ساختار پاسخ سرویس قابل خواندن نیست.")
        } finally {
            connection.disconnect()
        }
    }
}
