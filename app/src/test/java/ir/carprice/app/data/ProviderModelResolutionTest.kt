package ir.carprice.app.data

import ir.carprice.app.domain.VehicleSpec
import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ProviderModelResolutionTest {
    private fun client(models: String, expectedModel: Int, type: Int = 2622): Pair<PriceClient, MutableList<String>> {
        val paths = mutableListOf<String>()
        return PriceClient { path ->
            paths += path
            when {
                path.contains("brand-model-search") -> """{"status":0,"result":{"models":$models}}"""
                path.contains("getcartypenew") -> """{"isSuccess":true,"data":{"result":[{"carTypeId":$type,"carYear":1402,"carTypeName":"اکسلنت"}]}}"""
                else -> """<script id="__NEXT_DATA__">{"props":{"pageProps":{"typeId":"$type","kilometer":"10000","color":"ColorWhite","price":{"priceDown":100,"priceUp":200,"year":1402,"carModelId":$expectedModel}}}}</script>"""
            }
        } to paths
    }

    @Test fun tiggoProSuffixMatchesInYearCheckAndPrice() = runBlocking {
        val models = """[{"modelId":530,"modelName":"تیگو 7 پرو (F7)","brandName":"فونیکس","brandEnglishName":"fownix","modelEnglishName":"tiggo7pro"},{"modelId":421,"modelName":"چری تیگو 7","brandName":"چری","brandEnglishName":"chery","modelEnglishName":"tiggo7"}]"""
        val (client, paths) = client(models, 530)
        val spec = PersianCarParser().parse("تیگو ۷ پرو مدل ۱۴۰۲ سفید ۱۰ هزار کار بدنه بدون رنگ").spec
        assertEquals("chery_tiggo7_pro", spec.carKey)
        assertNull("Unexpected parsed trim: ${spec.trim}", spec.trim)
        assertNull(client.checkModelYear(spec))
        val price = client.getBasePrice(spec)
        assertTrue(price.detail, price.available)
        assertTrue(paths.any { it.contains("modelId=[530]") })
        assertTrue(paths.any { it.contains("/1402/2622/") })
    }

    @Test fun providerPersianAliasForRav4ResolvesWithoutGuessing() = runBlocking {
        val models = """[{"modelId":152,"modelName":"راو 4","brandName":"تویوتا","brandEnglishName":"toyota","modelEnglishName":"rav4"}]"""
        val (client, paths) = client(models, 152)
        val spec = VehicleSpec(carKey = "toyota_rav4", year = 1402, mileage = 10000, color = "سفید", overall = "بدنه بدون رنگ")
        assertNull(client.checkModelYear(spec))
        val price = client.getBasePrice(spec)
        assertTrue(price.detail, price.available)
        assertTrue(paths.any { it.contains("modelId=[152]") })
    }

    @Test fun tiggoProIsFoundWhenProviderOnlyReturnsItForF7() = runBlocking {
        val paths = mutableListOf<String>()
        val client = PriceClient { path ->
            paths += path
            when {
                path.contains("brand-model-search") -> {
                    val query = java.net.URLDecoder.decode(path.substringAfter("search="), "UTF-8")
                    val models = when (query.lowercase()) {
                        "f7" -> """[{"modelId":530,"modelName":"تیگو 7 پرو (F7)","brandName":"فونیکس","brandEnglishName":"fownix","modelEnglishName":"tiggo7pro"}]"""
                        "tiggo7" -> """[{"modelId":421,"modelName":"چری تیگو 7","brandName":"چری","brandEnglishName":"chery","modelEnglishName":"tiggo7"}]"""
                        else -> "[]"
                    }
                    """{"status":0,"result":{"models":$models}}"""
                }
                path.contains("getcartypenew") -> """{"isSuccess":true,"data":{"result":[{"carTypeId":2622,"carYear":1402,"carTypeName":"اکسلنت"}]}}"""
                else -> """<script id="__NEXT_DATA__">{"props":{"pageProps":{"typeId":"2622","kilometer":"10000","color":"ColorWhite","price":{"priceDown":100,"priceUp":200,"year":1402,"carModelId":530}}}}</script>"""
            }
        }
        val spec = VehicleSpec(carKey = "chery_tiggo7_pro", year = 1402, mileage = 10000, color = "سفید", overall = "بدنه بدون رنگ")
        assertNull(client.checkModelYear(spec))
        val result = client.getBasePrice(spec)
        assertTrue(result.detail, result.available)
        assertTrue(paths.any { it.contains("search=f7") })
    }

    @Test fun duplicateExactAliasesStillRequireUserChoice() = runBlocking {
        val models = """[{"modelId":1,"modelName":"راو 4","brandName":"تویوتا"},{"modelId":2,"modelName":"راو 4","brandName":"تویوتا"}]"""
        val (client, paths) = client(models, 1)
        val spec = VehicleSpec(carKey = "toyota_rav4", year = 1402, mileage = 10000, color = "سفید", overall = "بدنه بدون رنگ")
        assertEquals("needs_choice", client.checkModelYear(spec)!!.status)
        val result = client.getBasePrice(spec)
        assertEquals("needs_choice", result.status)
        assertEquals(setOf(1, 2), result.choices.map { it.id }.toSet())
        assertFalse(paths.any { it.contains("getcartypenew") })
    }

    @Test fun knownBrandDisambiguatesSharedModelNames() = runBlocking {
        val models = """[{"modelId":243,"modelName":"S5","brandName":"جک","brandEnglishName":"jac","modelEnglishName":"s5"},{"modelId":426,"modelName":"S5","brandName":"هایما","brandEnglishName":"haima","modelEnglishName":"s5"}]"""
        val (client, paths) = client(models, 243)
        val spec = VehicleSpec(carKey = "jac_s5", year = 1402, mileage = 10000, color = "سفید", overall = "بدنه بدون رنگ")
        assertNull(client.checkModelYear(spec))
        val price = client.getBasePrice(spec)
        assertTrue(price.detail, price.available)
        assertTrue(paths.any { it.contains("modelId=[243]") })
    }

    @Test fun sharedNameFromWrongBrandIsNotAutomaticallySelected() = runBlocking {
        val models = """[{"modelId":426,"modelName":"S5","brandName":"هایما","brandEnglishName":"haima","modelEnglishName":"s5"}]"""
        val (client, paths) = client(models, 426)
        val spec = VehicleSpec(carKey = "jac_s5", year = 1402, mileage = 10000, color = "سفید", overall = "بدنه بدون رنگ")
        assertEquals("needs_choice", client.checkModelYear(spec)!!.status)
        assertEquals("needs_choice", client.getBasePrice(spec).status)
        assertFalse(paths.any { it.contains("getcartypenew") })
    }

    @Test fun providerSpecificNamesResolveForOtherModels() = runBlocking {
        val cases = listOf(
            Triple("jac_s3", 418, "جک" to "S3"),
            Triple("saipa_rio", 228, "سایپا" to "کیا ریو مونتاژ"),
            Triple("toyota_landcruiser", 221, "تویوتا" to "لندکروز"),
            Triple("renault_talisman", 391, "رنو" to "تلیسمان")
        )
        for ((key, id, names) in cases) {
            val (brand, model) = names
            val models = """[{"modelId":$id,"modelName":"$model","brandName":"$brand","brandEnglishName":"brand","modelEnglishName":"model"}]"""
            val (client, _) = client(models, id)
            val spec = VehicleSpec(carKey = key, year = 1402, mileage = 10000, color = "سفید", overall = "بدنه بدون رنگ")
            assertNull(key, client.checkModelYear(spec))
            val price = client.getBasePrice(spec)
            assertTrue("$key: ${price.detail}", price.available)
        }
    }
}
