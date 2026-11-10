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
}
