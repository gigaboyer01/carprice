package ir.carprice.app.nlp

import org.junit.Assert.*
import org.junit.Test

/**
 * Focused offline bug probes, intentionally run against the unmodified production parser.
 * Every assertion checks a safety-relevant expected outcome; no transport is used.
 */
class OfflineAdversarialRegressionAuditTest {
    private val parser = PersianCarParser()

    @Test fun negativeWithoutPaintDoesNotMeanOriginal() {
        val spec = parser.parse("بدنه بدون رنگ نیست").spec
        assertFalse("Negating no-paint must not mark the car as original: $spec",
            spec.overall.orEmpty().contains("بدنه بدون رنگ"))
    }

    @Test fun negativeBeRangDoesNotMeanOriginal() {
        val spec = parser.parse("ماشین بی رنگ نیست").spec
        assertFalse("Negating بی رنگ must not mark the car as original: $spec",
            spec.overall.orEmpty().contains("بدنه بدون رنگ"))
    }

    @Test fun negativeBeRangNabudDoesNotMeanOriginal() {
        val spec = parser.parse("بدنه بی رنگ نبود").spec
        assertFalse("A negated paint history is not proof of original paint: $spec",
            spec.overall.orEmpty().contains("بدنه بدون رنگ"))
    }

    @Test fun notFactoryPaintMustNotBecomeOriginal() {
        val spec = parser.parse("ماشین فابریک نیست").spec
        assertFalse("Not factory paint must not become paint-free: $spec",
            spec.overall.orEmpty().contains("بدنه بدون رنگ"))
    }

    @Test fun x33CrossWithPersianPronunciationMustResolve() {
        val input = "ام وی ام ایکس ۳۳ کراس اتوماتیک مدل ۱۴۰۳ سفید کارکرد 1000 کیلومتر بدنه بدون رنگ"
        val actual = parser.parse(input)
        assertEquals("Ambiguity choices=" + actual.choices + " warnings=" + actual.warnings,
            "mvm_x33_cross", actual.spec.carKey)
    }

    @Test fun x33CrossPersianShortNameMustResolve() {
        val input = "ایکس ۳۳ کراس مدل ۱۴۰۳"
        val actual = parser.parse(input)
        assertEquals("choices=" + actual.choices + " warnings=" + actual.warnings,
            "mvm_x33_cross", actual.spec.carKey)
    }

    @Test fun x33CrossLatinCodePersianSuffixMustResolve() {
        val input = "ام وی ام X33 کراس مدل ۱۴۰۳"
        val actual = parser.parse(input)
        assertEquals("choices=" + actual.choices + " warnings=" + actual.warnings,
            "mvm_x33_cross", actual.spec.carKey)
    }

    @Test fun x33CrossEnglishModelMustResolve() {
        val input = "MVM X33 Cross مدل ۱۴۰۳"
        val actual = parser.parse(input)
        assertEquals("choices=" + actual.choices + " warnings=" + actual.warnings,
            "mvm_x33_cross", actual.spec.carKey)
    }

    @Test fun plainMvmX33MustNotBecomeCross() {
        val actual = parser.parse("ام وی ام X33 مدل ۱۴۰۳")
        assertEquals("mvm_x33", actual.spec.carKey)
    }
    @Test fun fullPersianX55ProMustSelectVariantNotBase() {
        val actual = parser.parse("ام وی ام ایکس ۵۵ پرو مدل ۱۴۰۳")
        assertEquals("mvm_x55_pro", actual.spec.carKey)
    }

    @Test fun fullPersianX33SMustSelectVariantNotBase() {
        val actual = parser.parse("ام وی ام ایکس ۳۳ اس مدل ۱۴۰۰")
        assertEquals("mvm_x33_s", actual.spec.carKey)
    }

    @Test fun negatedGlobalPaintNeverClearsKnownPanelDamage() {
        val before = parser.parse("پژو ۲۰۷ مدل ۱۴۰۰ کاپوت رنگ شده").spec
        val after = parser.parse("نه، ماشین بی رنگ نیست", before).spec
        assertEquals("Negated global statement must not clear local part damage",
            ir.carprice.app.domain.PartState.PAINTED, after.parts["کاپوت"])
        assertFalse(after.overall.orEmpty().contains("بدنه بدون رنگ"))
    }

}
