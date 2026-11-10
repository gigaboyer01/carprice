package ir.carprice.app.nlp

import org.junit.Assert.*
import org.junit.Test

class CarNameMoneyCollisionTest {
    @Test fun priceAmountsMustNotBeMisclassifiedAsNumericModelCodes() {
        val parser = PersianCarParser()
        assertNull(parser.parse("قیمت ۸۲۰ میلیون تومان").spec.carKey)
        assertNull(parser.parse("۲۰۷ هزار تومان").spec.carKey)
    }

    @Test fun realNumericCarModelStillWorks() {
        val parser = PersianCarParser()
        assertEquals("peugeot_207", parser.parse("۲۰۷ مدل ۱۴۰۰").spec.carKey)
        assertEquals("lifan_820", parser.parse("لیفان ۸۲۰ مدل ۱۳۹۷").spec.carKey)
    }
}
