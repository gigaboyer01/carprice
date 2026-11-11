package ir.carprice.app.nlp

import ir.carprice.app.domain.PartState
import org.junit.Assert.*
import org.junit.Test

/** Brand names may be English, Persian or mixed, and need not be present at all. */
class BilingualCarRecognitionTest {
    private val parser = PersianCarParser()
    private val examples = listOf(
        "MVM X22" to "mvm_x22",
        "MVM X-22" to "mvm_x22",
        "M.V.M X22" to "mvm_x22",
        "mvm ایکس ۲۲" to "mvm_x22",
        "ام وی ام X22" to "mvm_x22",
        "X22" to "mvm_x22",
        "MVM X33" to "mvm_x33",
        "ام وی ام X33" to "mvm_x33",
        "m.v.m x-55" to "mvm_x55",
        "X55" to "mvm_x55",
        "X55 Pro" to "mvm_x55_pro",
        "MVM X-55 Pro" to "mvm_x55_pro",
        "ایکس ۵۵ پرو" to "mvm_x55_pro",
        "x55 prro" to "mvm_x55_pro",
        "Citroen Xantia" to "citroen_xantia",
        "CITROËN XANTIA" to "citroen_xantia",
        "زانتیا" to "citroen_xantia",
        "سیتروئن Xantia" to "citroen_xantia",
        "XANTIA" to "citroen_xantia",
        "Peugeot Pars" to "peugeot_pars",
        "پژو Pars" to "peugeot_pars",
        "Pars" to "peugeot_pars",
        "پارس" to "peugeot_pars",
        "Persia" to "peugeot_pars",
        "Peugeot Persia" to "peugeot_pars",
        "Peugeot 207" to "peugeot_207",
        "پژو ۲۰۷" to "peugeot_207",
        "Peugeot 206" to "peugeot_206",
        "peugeot 405" to "peugeot_405",
        "Dena Plus" to "dena",
        "شاهین" to "shahin",
        "Shahin" to "shahin",
        "Kia Cerato" to "kia_cerato",
        "KIA سراتو" to "kia_cerato",
        "سراتو KIA" to "kia_cerato",
        "Saipa Cerato" to "saipa_cerato",
        "سایپا سراتو" to "saipa_cerato",
        "Kia Rio" to "kia_rio",
        "Rio Kia" to "kia_rio",
        "Saipa Rio" to "saipa_rio",
        "ریو سایپا" to "saipa_rio",
        "Toyota Camry" to "toyota_camry",
        "Toyota کمری" to "toyota_camry",
        "Camry" to "toyota_camry",
        "Hyundai Sonata" to "hyundai_sonata",
        "Hyundai سوناتا" to "hyundai_sonata",
        "Renault Sandero" to "renault_sandero",
        "Renault تالیسمان" to "renault_talisman",
        "Nissan X-Trail" to "nissan_xtrail",
        "Honda Civic" to "honda_civic",
        "Mitsubishi Outlander" to "mitsubishi_outlander",
        "BMW X5" to "bmw_x5",
        "KMC X5" to "kmc_x5",
        "JAC J7" to "kmc_j7",
        "KMC J7" to "kmc_j7",
        "BMW 320i" to "bmw_320",
        "Mercedes C200" to "benz_c200",
        "Mercedes Benz C200" to "benz_c200",
        "Chery Tiggo 7" to "chery_tiggo7",
        "Haima S7" to "haima_s7",
        "Saipa Pride 131" to "saipa_131",
        "Pride 111" to "saipa_111"
    )

    @Test fun bilingualModelNamesExtractFullSpecifications() {
        assertTrue("At least fifty diverse examples", examples.size >= 50)
        examples.forEachIndexed { index, (mention, expected) ->
            val text = "$mention مدل ۱۴۰۲، سفید، ۱۵ هزار کار، کاپوت رنگ شده"
            val actual = parser.parse(text)
            assertEquals("vehicle ${index + 1}: $text", expected, actual.spec.carKey)
            assertEquals("year: $text", 1402, actual.spec.year)
            assertEquals("mileage: $text", 15000L, actual.spec.mileage)
            assertEquals("color: $text", "سفید", actual.spec.color)
            assertEquals("hood: $text", PartState.PAINTED, actual.spec.parts["کاپوت"])
        }
    }

    @Test fun brandOnlyMustAskForModelInsteadOfGuessing() {
        listOf("MVM", "m.v.m", "ام وی ام", "Citroen", "Toyota", "Peugeot", "KIA").forEach { brand ->
            val actual = parser.parse("$brand مدل ۱۴۰۲")
            assertNull("Brand-only prompt must not invent car: $brand", actual.spec.carKey)
            assertTrue("Expected clickable choices for $brand", actual.choices.isNotEmpty())
            assertTrue(actual.choices.all { it.kind == "catalog" })
            assertEquals(1402, actual.spec.year)
        }
    }

    @Test fun conflictingBrandAndModelNeverProduceAFalseCar() {
        listOf("Toyota Xantia", "KIA X22", "MVM Camry").forEach { text ->
            val actual = parser.parse("$text مدل ۱۴۰۲")
            assertNull("Conflicting names must not be merged: $text", actual.spec.carKey)
            assertTrue("Expected an explanatory warning: $text", actual.warnings.isNotEmpty())
        }
    }

    @Test fun sharedModelsStillRequireUserChoice() {
        listOf("Cerato", "Rio", "X5", "S5").forEach { name ->
            val actual = parser.parse("$name مدل ۱۴۰۲")
            assertNull(name, actual.spec.carKey)
            assertTrue(name, actual.choices.size >= 2)
        }
    }

    @Test fun brandOnlySwitchDoesNotInheritAnotherCarsMileageOrDamage() {
        val old = ir.carprice.app.domain.VehicleSpec(
            carKey = "toyota_camry", year = 2017, mileage = 80000L, color = "مشکی",
            parts = mapOf("کاپوت" to PartState.REPLACED)
        )
        val next = parser.parse("MVM مدل ۱۴۰۲", old)
        assertNull(next.spec.carKey)
        assertEquals(1402, next.spec.year)
        assertNull(next.spec.mileage)
        assertNull(next.spec.color)
        assertTrue(next.spec.parts.isEmpty())
        assertTrue(next.choices.size >= 3)
    }

    @Test fun separateCarsInOneMessageAreNotCollapsedIntoOne() {
        listOf("Peugeot 206 و 207", "MVM X22 یا X55", "پراید ۱۳۱ و پژو پارس").forEach { text ->
            val actual = parser.parse("$text مدل ۱۴۰۲")
            assertNull(text, actual.spec.carKey)
            assertTrue(text, actual.warnings.any { it.contains("چند مدل") })
        }
    }
}
