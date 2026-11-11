package ir.carprice.app.nlp

import ir.carprice.app.domain.CarCatalog
import ir.carprice.app.domain.CatalogCar

/** Brand aliases in Persian/English; a brand alone never selects a default model. */
internal object CarBrandDictionary {
    data class Brand(
        val id: String,
        val title: String,
        val aliases: List<String>,
        val accepts: (CatalogCar) -> Boolean
    )

    private fun group(id: String, title: String, aliases: List<String>,
                      accepts: (CatalogCar) -> Boolean) =
        Brand(id, title, aliases, accepts)

    private val brands = listOf(
        group("mvm", "ام‌وی‌ام", listOf("ام وی ام", "mvm", "m.v.m", "m v m")) { it.key.startsWith("mvm_") },
        group("citroen", "سیتروئن", listOf("سیتروئن", "سیتروین", "citroen", "citroën")) { it.key.startsWith("citroen_") },
        group("peugeot", "پژو", listOf("پژو", "peugeot")) { it.key.startsWith("peugeot_") },
        group("kia", "کیا", listOf("کیا", "kia")) { it.key.startsWith("kia_") },
        group("hyundai", "هیوندای", listOf("هیوندای", "hyundai")) { it.key.startsWith("hyundai_") },
        group("toyota", "تویوتا", listOf("تویوتا", "toyota")) { it.key.startsWith("toyota_") },
        group("renault", "رنو", listOf("رنو", "renault")) { it.key.startsWith("renault_") },
        group("mazda", "مزدا", listOf("مزدا", "mazda")) { it.key.startsWith("mazda_") },
        group("nissan", "نیسان", listOf("نیسان", "nissan")) { it.key.startsWith("nissan_") },
        group("suzuki", "سوزوکی", listOf("سوزوکی", "suzuki")) { it.key.startsWith("suzuki_") },
        group("honda", "هوندا", listOf("هوندا", "honda")) { it.key.startsWith("honda_") },
        group("mitsubishi", "میتسوبیشی", listOf("میتسوبیشی", "mitsubishi")) { it.key.startsWith("mitsubishi_") },
        group("bmw", "بی‌ام‌و", listOf("بی ام و", "ب ام و", "bmw")) { it.key.startsWith("bmw_") },
        group("mercedes", "مرسدس‌بنز", listOf("مرسدس", "بنز", "mercedes", "benz", "mercedes benz", "mercedes-benz")) {
            it.key.startsWith("benz_")
        },
        group("saipa", "سایپا", listOf("سایپا", "saipa")) {
            it.key.startsWith("saipa_") || it.key in setOf("pride", "shahin", "quick")
        },
        group("ikco", "ایران‌خودرو", listOf("ایران خودرو", "iran khodro", "irankhodro", "ikco")) {
            it.brand == "ایران خودرو"
        },
        group("kmc", "کی‌ام‌سی", listOf("کی ام سی", "kmc", "کرمان موتور")) {
            it.key.startsWith("kmc_") || it.key.startsWith("jac_")
        },
        group("jac", "جک", listOf("جک", "jac")) {
            it.key.startsWith("jac_") || it.key == "kmc_j7"
        },
        group("chery", "چری", listOf("چری", "chery")) { it.key.startsWith("chery_") },
        group("fownix", "فونیکس", listOf("فونیکس", "fownix")) { it.key.startsWith("chery_tiggo") },
        group("lifan", "لیفان", listOf("لیفان", "lifan")) { it.key.startsWith("lifan_") },
        group("haima", "هایما", listOf("هایما", "haima")) { it.key.startsWith("haima_") },
        group("changan", "چانگان", listOf("چانگان", "changan")) { it.key.startsWith("changan_") },
        group("bmm", "بهمن‌موتور", listOf("بهمن موتور", "bahman motor")) { it.brand == "بهمن موتور" }
    )

    /** Handles dotted acronyms (M.V.M) and split English model codes (X-22). */
    fun normalizeName(value: String): String =
        VehicleTerms.normalize(value)
            .replace(Regex("(?<![a-z])m\\s*[.\\- ]\\s*v\\s*[.\\- ]\\s*m(?![a-z])"), "mvm")
            .replace(Regex("(?<![a-z0-9])([a-z])[-_ ]+(\\d{1,3})(?![0-9])"), "$1$2")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun recognized(text: String): List<Brand> {
        val normalized = normalizeName(text)
        return brands.filter { brand ->
            brand.aliases.any { alias ->
                val name = normalizeName(alias)
                Regex("(?<![\\p{L}\\d])" + Regex.escape(name) + "(?![\\p{L}\\d])")
                    .containsMatchIn(normalized)
            }
        }
    }

    fun modelsOf(brand: Brand): List<CatalogCar> =
        CarCatalog.cars.filter(brand.accepts)
}
