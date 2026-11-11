package ir.carprice.app.nlp

import ir.carprice.app.domain.PartState
import org.junit.Assert.assertEquals
import org.junit.Test

class MultipleBodyPartsTest {
    private val parser = PersianCarParser()

    @Test fun recognizesDriverPassengerAndDifferentDamage() {
        val parts = parser.parse("درب راننده رنگ شده، درب شاگرد تعویض شده، گلگیر راست عقب ضربه خورده").spec.parts
        assertEquals(PartState.PAINTED, parts["درب جلو چپ"])
        assertEquals(PartState.REPLACED, parts["درب جلو راست"])
        assertEquals(PartState.HIT, parts["گلگیر عقب راست"])
    }

    @Test fun recognizesSharedDamageAndRearSideOrder() {
        val parts = parser.parse("درب چپ عقب و گلگیر راست عقب رنگ شده").spec.parts
        assertEquals(PartState.PAINTED, parts["درب عقب چپ"])
        assertEquals(PartState.PAINTED, parts["گلگیر عقب راست"])
    }

    @Test fun resolvesPassengerSideWithoutAssumingFrontForFenders() {
        val parts = parser.parse("گلگیر عقب سمت شاگرد رنگ شده و گلگیر جلو سمت راننده تعویض شده").spec.parts
        assertEquals(PartState.PAINTED, parts["گلگیر عقب راست"])
        assertEquals(PartState.REPLACED, parts["گلگیر جلو چپ"])
    }
}
