package ir.carprice.app.nlp

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Optional read-only audit of a captured provider listing; no network is used by this test. */
class ProviderCatalogAuditTest {
    @Test fun auditEveryListedModel() {
        val path = System.getenv("AUTOMA_PROVIDER_AUDIT_FILE")
        assumeTrue(path != null && File(path).isFile)
        val input = JSONArray(File(path!!).readText(Charsets.UTF_8).trimStart('\uFEFF'))
        val parser = PersianCarParser()
        val outcomes = linkedMapOf<String, Int>()
        val examples = linkedMapOf<String, MutableList<String>>()
        for (i in 0 until input.length()) {
            val row = input.getJSONObject(i)
            val name = row.getString("modelName")
            val year = row.optInt("carYear")
            val result = parser.parse("$name مدل $year سفید ۶۰ هزار کار بدنه بدون رنگ")
            val key = result.spec.carKey
            val kind = when {
                key == null -> "unresolved"
                key.startsWith("search:") -> "provider_search"
                else -> {
                    val car = result.spec.car!!
                    val expected = VehicleTerms.normalize(name).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
                    val aliases = (car.aliases + car.providerAliases + car.title).map {
                        VehicleTerms.normalize(it).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
                    }
                    if (expected in aliases) "catalog_exact" else "review_match"
                }
            }
            outcomes[kind] = (outcomes[kind] ?: 0) + 1
            examples.getOrPut(kind) { mutableListOf() }.add("$name -> ${key ?: result.warnings.joinToString()}")
        }
        println("Provider listing audit: $outcomes")
        examples.forEach { (kind, names) -> println("$kind examples: ${names.take(20).joinToString(" | ")}") }
        assertEquals(input.length(), outcomes.values.sum())
    }
}
