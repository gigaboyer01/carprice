package ir.carprice.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PriceResultMidpointTest {
    @Test fun computesMidpointWithoutOverflow() {
        assertEquals(150L, PriceResult(low = 100L, high = 200L, status = "estimate", detail = "").midpoint)
        assertEquals(Long.MAX_VALUE - 1, PriceResult(low = Long.MAX_VALUE - 2, high = Long.MAX_VALUE, status = "estimate", detail = "").midpoint)
    }

    @Test fun failuresHaveNoPrice() {
        assertNull(PriceResult(status = "network_error", detail = "").midpoint)
    }
}
