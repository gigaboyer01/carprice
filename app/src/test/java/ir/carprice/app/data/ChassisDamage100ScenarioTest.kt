package ir.carprice.app.data

import ir.carprice.app.domain.*
import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** 100 real parser + mocked Hamrah Mechanic flow scenarios (not live market quotes). */
@RunWith(Parameterized::class)
class ChassisDamage100ScenarioTest(
    private val caseNumber: Int,
    private val phrase: String,
    private val location: String,
    private val severity: ChassisDamageSeverity
) {
    companion object {
        private val minor = listOf(
            "ضربه جزئی", "ضربه جزیی", "ضربه جزییی", "ضربه جزی",
            "ضربه خفیف", "ضربه سطحی", "ضربه مختصر", "ضربه کوچیک",
            "آسیب کم", "آسیب کوچک"
        )
        private val moderate = listOf(
            "آسیب دیدگی", "اسیب دیدگی", "آسیب دیده", "اسیب دیده",
            "آسیب خورده", "اسیب خورده", "ضربه متوسط",
            "تغییر شکل", "خمیدگی", "ضربه معمولی"
        )
        @JvmStatic
        @Parameterized.Parameters(name = "{index}: {1}")
        fun scenarios(): Collection<Array<Any>> {
            val cases = mutableListOf<Array<Any>>()
            for (description in minor + moderate) for (form in 0 until 5) {
                val id = cases.size
                val side = if (id % 2 == 0) "جلو" else "عقب"
                val location = "شاسی $side"
                val phrase = when (form) {
                    0 -> "$location $description"
                    1 -> "$description برای $location"
                    2 -> "$location و $description"
                    3 -> "ماشین شسی $side داره و $description"
                    else -> "وضعیت شاصی $side: $description"
                }
                val severity = if (description in minor) ChassisDamageSeverity.MINOR else ChassisDamageSeverity.MODERATE
                cases += arrayOf(id, phrase, location, severity)
            }
            check(cases.size == 100)
            return cases
        }
    }

    @Test fun parsesAndPricesFullMockProviderFlow() = runBlocking {
        val parsed = PersianCarParser().parse(phrase)
        assertEquals(phrase, PartState.HIT, parsed.spec.parts[location])
        assertEquals(phrase, severity, parsed.spec.chassisSeverities[location])

        val low = 2_000_000_000L + caseNumber * 1_370_000L
        val high = low + 200_000_000L + caseNumber * 100_000L
        val priceCalls = mutableListOf<String>()
        val client = PriceClient { url ->
            when {
                url.contains("brand-model-search") ->
                    """{"status":0,"result":{"models":[{"modelId":72,"modelName":"پژو 206","brandName":"پژو","brandEnglishName":"peugeot","modelEnglishName":"206"}]}}"""
                url.contains("getcartypenew") ->
                    """{"isSuccess":true,"data":{"result":[{"carTypeId":11,"carYear":1398,"carTypeName":"تیپ 2 فول"}]}}"""
                else -> {
                    priceCalls += url
                    """<script id="__NEXT_DATA__">{"props":{"pageProps":{"typeId":"11","kilometer":"10000","color":"ColorWhite","price":{"priceDown":$low,"priceUp":$high,"year":1398,"carModelId":72}}}}</script>"""
                }
            }
        }
        val spec = parsed.spec.copy(
            carKey = "peugeot_206", modelId = 72, typeId = 11, trim = "تیپ 2",
            year = 1398, mileage = 10000, color = "سفید",
            overall = "بدنه بدون رنگ (طبق گفته کاربر)"
        )
        val result = client.getBasePrice(spec)
        assertTrue(phrase + ": " + result.detail, result.available)
        assertEquals(phrase, "hamrah-calculator+local-chassis", result.source)
        val expected = ChassisPricing.adjust(low, high, severity)!!
        assertEquals(phrase, expected.first, result.low)
        assertEquals(phrase, expected.second, result.high)
        assertEquals(phrase, 1, priceCalls.size)
        assertTrue(priceCalls.single(), priceCalls.single().contains("bodycondition=WithoutColor"))
        assertFalse(priceCalls.single(), priceCalls.single().contains("Chassis"))
        assertTrue(result.detail, result.detail.contains("قیمت مرجع همراه مکانیک"))
    }
}
