package ir.carprice.app.data

import ir.carprice.app.domain.PartState
import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in, read-only end-to-end tests against the current provider. */
class Peugeot405LiveTest {
    private val parser = PersianCarParser()

    @Test fun check405ModelTrimMileageAndBody() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val inputs = listOf(
            "پژو ۴۰۵ مدل ۱۳۹۸ GLX سفید، ۸۰ هزار کار، کاپوت رنگ شده",
            "پژو ۴۰۵ مدل ۱۳۹۸ GLX سفید، ۱۵۰ هزار کار، کاپوت تعویض شده",
            "پژو ۴۰۵ SLX مدل ۱۳۹۸ سفید، ۱۰۰ هزار کار، گلگیر جلو چپ رنگ شده"
        )
        inputs.forEachIndexed { index, input ->
            val spec = parser.parse(input).spec
            assertNotNull("case $index: model", spec.car)
            assertEquals("case $index: year", 1398, spec.year)
            assertEquals("case $index: mileage", listOf(80000L, 150000L, 100000L)[index], spec.mileage)
            assertEquals("case $index: part", if (index == 1) PartState.REPLACED else PartState.PAINTED,
                spec.parts[if (index == 2) "گلگیر جلو چپ" else "کاپوت"])
            val result = PriceClient().getBasePrice(spec, listOf(input))
            println("case ${index + 1}: $input => ${result.status} ${result.low}..${result.high} ${result.detail}")
            assertTrue("case $index: ${result.status}: ${result.detail}", result.available)
            assertTrue("case $index: wrong model", result.detail.contains(if (index == 2) "405 SLX" else "405"))
        }
    }

    @Test fun missingTrimNeverAutoselectsGlx() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val input = "پژو ۴۰۵ مدل ۱۳۹۸، ۱۰۰ هزار کار، سفید، بدنه بدون رنگ"
        val spec = parser.parse(input).spec
        val result = PriceClient().getBasePrice(spec, listOf(input))
        println("ambiguous: ${result.status} ${result.detail}")
        assertFalse(result.available)
        assertEquals("needs_choice", result.status)
        assertTrue(result.choices.any { it.kind == "trim" })
    }

    @Test fun dualFuelMustNotBeIdentifiedAsPetrol() = runBlocking {
        assumeTrue(System.getenv("CARPRICE_LIVE_TESTS") == "1")
        val input = "پژو ۴۰۵ مدل ۱۳۹۸ GLX دوگانه، ۱۰۰ هزار کار، سفید، بدنه بدون رنگ"
        val result = PriceClient().getBasePrice(parser.parse(input).spec, listOf(input))
        println("dual-fuel: ${result.status} ${result.detail}")
        assertTrue("نباید تیپ بنزینی به جای دوگانه انتخاب شود: ${result.detail}",
            !result.available || result.detail.contains("دوگانه"))
    }
}
