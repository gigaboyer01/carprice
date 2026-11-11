package ir.carprice.app.nlp

import ir.carprice.app.domain.CarCatalog
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogCoverageTest {
    @Test fun everyCatalogTitleIdentifiesItsOwnModel() {
        val parser = PersianCarParser()
        val failures = CarCatalog.cars.mapNotNull { car ->
            val result = parser.parse("${car.title} مدل ۱۴۰۲")
            if (result.spec.carKey == car.key) null else "${car.key}: ${result.spec.carKey}"
        }
        assertEquals(failures.joinToString("\n"), emptyList<String>(), failures)
    }

    @Test fun everyCatalogAliasIdentifiesModelOrOffersItAsAnAmbiguousChoice() {
        val parser = PersianCarParser()
        val failures = CarCatalog.cars.flatMap { car -> car.aliases.mapNotNull { alias ->
            val result = parser.parse("$alias مدل ۱۴۰۲")
            if (result.spec.carKey == car.key || result.choices.any { it.value == car.key }) null
            else "${car.key}: $alias -> ${result.spec.carKey} ${result.choices.map { it.value }}"
        } }
        assertEquals(failures.joinToString("\n"), emptyList<String>(), failures)
    }
}
