package ir.carprice.app.data

import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ArrizoPricingTest {
    private val parser = PersianCarParser()
    private val models = """{"status":0,"result":{"models":[{"modelId":377,"modelName":"چری آریزو 5","brandName":"مدیران خودرو","brandEnglishName":"modirankhodro","modelEnglishName":"cheryarizo5"},{"modelId":554,"modelName":"چری آریزو 5 FL","brandName":"مدیران خودرو","brandEnglishName":"modirankhodro","modelEnglishName":"arrizo 5fl"}]}}"""

    @Test fun namesAndVariantsDoNotCollide() {
        for (name in listOf("آریزو ۵", "اریزو 5", "chery arrizo 5"))
            assertEquals(name, "chery_arrizo5", parser.parse("$name مدل ۱۳۹۹").spec.carKey)
        for (name in listOf("آریزو ۵ FL", "اریزو 5 اف ال", "arrizo 5fl"))
            assertEquals(name, "chery_arrizo5_fl", parser.parse("$name مدل ۱۴۰۳").spec.carKey)
    }

    @Test fun differentModelNumberCannotBecomeArrizoFive() {
        val result = parser.parse("آریزو ۶ مدل ۱۴۰۳ سفید ۳۰ هزار کار")
        assertNotEquals("chery_arrizo5", result.spec.carKey)
        assertNotEquals("chery_arrizo5_fl", result.spec.carKey)
    }

    @Test fun accentNameIsNotRewrittenAsExcellentTrim() {
        val result = parser.parse("اکسنت مدل ۲۰۱۷ سفید ۳۰ هزار کار")
        assertEquals("search:اکسنت", result.spec.carKey)
    }

    @Test fun letterOnlyProviderModelsRequireTheBrand() {
        assertEquals("benz_c_class", parser.parse("بنز کلاس C مدل ۲۰۱۸").spec.carKey)
        assertEquals("benz_a_class", parser.parse("بنز کلاس A مدل ۲۰۱۸").spec.carKey)
        assertNull(parser.parse("C مدل ۲۰۱۸").spec.carKey)
    }

    @Test fun longerProviderModelsAreNeverGuessedAsShorterKnownCars() {
        val cases = listOf("شاین مکس", "تیسان", "بیجینگ X55", "J7 EV", "پراید 151", "آریزو 8(Z8)", "گرند کولیوس", "مزدا 3 وارداتی", "راو4 - هیبرید", "پارس نوا")
        for (name in cases) {
            val result = parser.parse("$name مدل ۱۴۰۳ سفید ۳۰ هزار کار")
            assertTrue("$name unexpectedly matched ${result.spec.carKey}", result.spec.carKey?.startsWith("search:") == true)
        }
    }

    @Test fun aFeatureInProviderModelNameIsNotAssumedToBeTrim() {
        val result = parser.parse("S7 توربو مدل ۱۴۰۴ سفید ۳۰ هزار کار")
        assertEquals("search:s7 توربو", result.spec.carKey)
        assertNull(result.spec.trim)
    }

    @Test fun providerModelIdsAndTypeChoicesAreCorrect() = runBlocking {
        val requested = mutableListOf<String>()
        val client = PriceClient { path ->
            requested += path
            if ("brand-model-search" in path) models else {
                val id = if ("modelId=[554]" in path) 2681 else if ("modelId=[377]" in path) 1290 else error(path)
                """{"isSuccess":true,"data":{"result":[{"carTypeId":$id,"carYear":0,"carTypeName":"اسپرت اکسلنت"}]}}"""
            }
        }
        for ((input, expected) in listOf("آریزو ۵ مدل ۱۳۹۹" to 377, "آریزو ۵ FL مدل ۱۴۰۳" to 554)) {
            requested.clear()
            val result = client.checkModelYear(parser.parse(input).spec, requireTrimChoice = true)!!
            assertEquals(input, "needs_choice", result.status)
            assertTrue(input, requested.any { "modelId=[$expected]" in it })
        }
    }
}
