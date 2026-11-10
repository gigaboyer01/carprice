package ir.carprice.app.nlp

import org.junit.Assert.*
import org.junit.Test

class PersianCarParserTrimTest {
    private val parser = PersianCarParser()

    @Test fun parsesKiaOptimaRadarTrimWithoutGearboxMention() {
        val parsed = parser.parse("کیا اپتیما ۲۰۱۷ سه رادار جی تی لاین")
        assertEquals("kia_optima", parsed.spec.carKey)
        assertEquals(2017, parsed.spec.year)
        assertEquals("۳ رادار GT LINE", parsed.spec.trim)
    }

    @Test fun preservesGearAndOptionalStatus() {
        val parsed = parser.parse("سراتو سایپا مدل ۹۷ اتومات آپشنال")
        assertEquals("اتوماتیک آپشنال", parsed.spec.trim)
        assertEquals(1397, parsed.spec.year)
    }

    @Test fun recognizesPanoramicAndAutomaticAliases() {
        for (word in listOf("پانا", "پانوراما", "پاناروما")) {
            for (gear in listOf("اتو", "auto", "اتومات")) {
                val parsed = parser.parse("پژو ۲۰۷ مدل ۱۴۰۴ $word $gear")
                assertEquals("$word $gear", "اتوماتیک پانوراما", parsed.spec.trim)
            }
        }
    }

    @Test fun followupTrimFeaturesDoNotDiscardEarlierFeatures() {
        val first = parser.parse("پژو ۲۰۷ مدل ۱۴۰۴ پانا")
        val second = parser.parse("auto", first.spec)
        assertTrue(second.spec.trim!!.contains("پانوراما"))
        assertTrue(second.spec.trim!!.contains("اتوماتیک"))
    }

    @Test fun doesNotMatchAutoInsideUnrelatedWords() {
        assertNull(parser.parse("پژو ۲۰۷ مدل ۱۴۰۴ autobiography").spec.trim)
        assertNull(parser.parse("پژو ۲۰۷ مدل ۱۴۰۴ پاناسونیک").spec.trim)
    }

    @Test fun identifiesBareParsAndTu5WithoutConfusingTu5p() {
        val pars = parser.parse("پارس tu5 مدل ۱۴۰۰")
        assertEquals("peugeot_pars", pars.spec.carKey)
        assertEquals("TU5", pars.spec.trim)
        assertEquals(1400, pars.spec.year)
        assertEquals("TU5", parser.parse("پارس تی یو ۵ مدل ۱۴۰۰").spec.trim)
        assertEquals("TU5P", parser.parse("پارس tu5p مدل ۱۴۰۰").spec.trim)
    }
}
