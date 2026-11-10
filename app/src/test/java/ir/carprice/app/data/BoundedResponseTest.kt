package ir.carprice.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.StringReader

class BoundedResponseTest {
    @Test fun acceptsEmptyAndExactLimit() {
        assertEquals("", readBounded(StringReader(""), 4))
        assertEquals("۱۲۳۴", readBounded(StringReader("۱۲۳۴"), 4))
    }

    @Test fun rejectsResponseOverLimit() {
        assertNull(readBounded(StringReader("12345"), 4))
    }
}
