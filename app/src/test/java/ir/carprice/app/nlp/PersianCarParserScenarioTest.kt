package ir.carprice.app.nlp

import ir.carprice.app.domain.PartState
import org.junit.Assert.*
import org.junit.Test

class PersianCarParserScenarioTest {
    private val parser = PersianCarParser()

    @Test fun fiftyDifferentCarsWithMileageAndDamage() {
        val cars = listOf(
            "تویوتا کمری", "تویوتا کرولا", "تویوتا راو4", "تویوتا پرادو", "تویوتا لندکروزر",
            "هیوندای النترا", "هیوندای سوناتا", "هیوندای توسان", "هیوندای سانتافه", "هیوندای آزرا",
            "کیا اسپورتیج", "کیا سورنتو", "کیا ریو", "کیا پیکانتو", "کیا موهاوی",
            "رنو تالیسمان", "رنو مگان", "رنو ساندرو", "رنو داستر", "رنو کولیوس",
            "مزدا سه", "مزدا شش", "نیسان جوک", "نیسان ایکس تریل", "نیسان ماکسیما",
            "میتسوبیشی لنسر", "میتسوبیشی اوتلندر", "سوزوکی ویتارا", "سوزوکی بالنو", "هوندا سیویک",
            "هوندا آکورد", "ب ام و 320", "ب ام و 520", "ب ام و X1", "ب ام و X3",
            "بنز C200", "بنز E200", "بنز E250", "بنز S500", "بنز CLA",
            "چری تیگو 7", "چری تیگو 8", "ام وی ام X22", "ام وی ام X33", "ام وی ام X55",
            "لیفان X60", "لیفان 820", "هایما S7", "هایما S5", "چانگان CS35"
        )
        assertEquals(50, cars.size)
        cars.forEachIndexed { index, car ->
            val km = (index + 1) * 1000L
            val condition = if (index % 2 == 0) "کاپوت رنگ شده" else "کاپوت تعویض شده"
            val parsed = parser.parse("$car مدل ۲۰۱۷، سفید، ${index + 1} هزار کار، $condition")
            assertNotNull("model #$index: $car", parsed.spec.car)
            assertEquals("year #$index", 2017, parsed.spec.year)
            assertEquals("mileage #$index", km, parsed.spec.mileage)
            assertEquals("color #$index", "سفید", parsed.spec.color)
            assertEquals("part #$index", if (index % 2 == 0) PartState.PAINTED else PartState.REPLACED, parsed.spec.parts["کاپوت"])
        }
    }

    @Test fun missingAndAmbiguousInputsStayUnknown() {
        val missingModel = parser.parse("مدل ۱۴۰۰، ۵۰ هزار کار")
        assertNull(missingModel.spec.car)
        val missingMileage = parser.parse("پژو ۲۰۷ مدل ۱۴۰۰")
        assertNull(missingMileage.spec.mileage)
        val mileageIsNotYear = parser.parse("پراید ۹۷ هزار کار")
        assertNull(mileageIsNotYear.spec.year)
        assertEquals(97000L, mileageIsNotYear.spec.mileage)
        assertNull(parser.parse("پراید ۱۴۰۰ کیلومتر").spec.year)
        val ambiguousPart = parser.parse("پژو ۲۰۷ مدل ۱۴۰۰، گلگیر رنگ")
        assertTrue(ambiguousPart.warnings.isNotEmpty())
        assertTrue(ambiguousPart.spec.parts.keys.any { it.contains("نامشخص") })
        val clarified = parser.parse("گلگیر جلو چپ رنگ", ambiguousPart.spec)
        assertFalse(clarified.spec.parts.keys.any { it.contains("نامشخص") })
        assertTrue(clarified.spec.notes.isEmpty())
        val invalidMileage = parser.parse("پژو ۲۰۷ مدل ۱۴۰۰، ۳ میلیون کار")
        assertNull(invalidMileage.spec.mileage)
        assertTrue(invalidMileage.spec.notes.any { it.startsWith("کارکرد نامعتبر") })
        val correctedMileage = parser.parse("کارکرد ۸۰ هزار", invalidMileage.spec)
        assertEquals(80000L, correctedMileage.spec.mileage)
        assertTrue(correctedMileage.spec.notes.none { it.startsWith("کارکرد نامعتبر") })
    }
}
