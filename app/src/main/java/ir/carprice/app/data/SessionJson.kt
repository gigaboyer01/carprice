package ir.carprice.app.data

import ir.carprice.app.domain.*
import org.json.JSONArray
import org.json.JSONObject

/** Explicit, versioned local JSON for immutable history snapshots. */
object SessionJson {
    fun spec(value: VehicleSpec): String = JSONObject().apply {
        put("version", 5)
        put("carKey", value.carKey ?: JSONObject.NULL)
        put("year", value.year ?: JSONObject.NULL)
        put("mileage", value.mileage ?: JSONObject.NULL)
        put("mileageIsDefault", value.mileageIsDefault)
        put("color", value.color ?: JSONObject.NULL)
        put("trim", value.trim ?: JSONObject.NULL)
        put("overall", value.overall ?: JSONObject.NULL)
        put("parts", JSONObject().also { obj -> value.parts.forEach { (key, state) -> obj.put(key, state.name) } })
        put("chassisSeverities", JSONObject().also { obj -> value.chassisSeverities.forEach { (key, state) -> obj.put(key, state.name) } })
        put("notes", JSONArray(value.notes))
        put("bodyConflicts", JSONArray(value.bodyConflicts.sorted()))
        put("pendingBodyGroups", JSONArray().apply { value.pendingBodyGroups.forEach { group ->
            put(JSONObject().apply {
                put("id", group.id)
                put("kind", group.kind)
                put("area", group.area ?: JSONObject.NULL)
                put("side", group.side ?: JSONObject.NULL)
                put("state", group.state.name)
                put("quantity", group.quantity)
                put("selected", JSONArray(group.selected))
            })
        } })
        put("modelId", value.modelId ?: JSONObject.NULL)
        put("typeId", value.typeId ?: JSONObject.NULL)
        put("brandSlug", value.brandSlug ?: JSONObject.NULL)
        put("modelSlug", value.modelSlug ?: JSONObject.NULL)
        put("selectedModelName", value.selectedModelName ?: JSONObject.NULL)
        put("selectedBrandName", value.selectedBrandName ?: JSONObject.NULL)
    }.toString()

    fun parseSpec(data: String): VehicleSpec = try {
        val obj = JSONObject(data)
        val p = obj.optJSONObject("parts") ?: JSONObject()
        val parts = buildMap {
            p.keys().forEach { key ->
                runCatching { PartState.valueOf(p.getString(key)) }.getOrNull()?.let { put(key, it) }
            }
        }
        val severityObject = obj.optJSONObject("chassisSeverities") ?: JSONObject()
        val chassisSeverities = buildMap {
            severityObject.keys().forEach { key ->
                runCatching { ChassisDamageSeverity.valueOf(severityObject.getString(key)) }
                    .getOrNull()?.takeIf { parts[key] == PartState.HIT }?.let { put(key, it) }
            }
        }
        val notes = obj.optJSONArray("notes")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
        val pending = obj.optJSONArray("pendingBodyGroups")?.let { arr ->
            (0 until arr.length()).mapNotNull { index ->
                val item = arr.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optInt("id")
                val kind = item.optString("kind")
                val state = runCatching { PartState.valueOf(item.optString("state")) }.getOrNull()
                val quantity = item.optInt("quantity")
                val area = item.optString("area").takeIf { it == "جلو" || it == "عقب" }
                val side = item.optString("side").takeIf { it == "چپ" || it == "راست" }
                if (id <= 0 || kind !in setOf("درب", "گلگیر") || state == null || quantity !in 1..10)
                    return@mapNotNull null
                val selections = item.optJSONArray("selected")?.let { selections ->
                    (0 until selections.length()).map { selections.optString(it) }
                }.orEmpty().distinct().filter { it.isNotBlank() }.take(quantity)
                PendingBodyGroup(id, kind, area, state, quantity, selections, side)
            }
        }.orEmpty()
        val bodyConflicts = obj.optJSONArray("bodyConflicts")?.let { arr ->
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }.toSet()
        }.orEmpty()
        VehicleSpec(
            carKey = obj.optString("carKey").takeIf { it.isNotBlank() && it != "null" },
            year = obj.optInt("year").takeIf { it != 0 },
            mileage = if (obj.isNull("mileage") || !obj.has("mileage")) null else obj.optLong("mileage"),
            mileageIsDefault = obj.optBoolean("mileageIsDefault", false),
            color = obj.optString("color").takeIf { it.isNotBlank() && it != "null" },
            trim = obj.optString("trim").takeIf { it.isNotBlank() && it != "null" },
            parts = parts,
            chassisSeverities = chassisSeverities,
            overall = obj.optString("overall").takeIf { it.isNotBlank() && it != "null" },
            notes = notes,
            pendingBodyGroups = pending,
            bodyConflicts = bodyConflicts,
            modelId = if (obj.isNull("modelId") || !obj.has("modelId")) null else obj.optInt("modelId"),
            typeId = if (obj.isNull("typeId") || !obj.has("typeId")) null else obj.optInt("typeId"),
            brandSlug = obj.optString("brandSlug").takeIf { it.isNotBlank() && it != "null" },
            modelSlug = obj.optString("modelSlug").takeIf { it.isNotBlank() && it != "null" },
            selectedModelName = obj.optString("selectedModelName").takeIf { it.isNotBlank() && it != "null" },
            selectedBrandName = obj.optString("selectedBrandName").takeIf { it.isNotBlank() && it != "null" }
        )
    } catch (_: Exception) { VehicleSpec() }

    fun messages(list: List<ChatMessage>): String = JSONArray().apply {
        list.forEach { m -> put(JSONObject().apply {
            put("role", m.role); put("text", m.text); put("at", m.at)
            m.spec?.let { put("spec", JSONObject(spec(it))) }
            m.result?.let { p -> put("result", JSONObject().apply {
                put("low", p.low ?: JSONObject.NULL)
                put("high", p.high ?: JSONObject.NULL)
                put("source", p.source)
                put("status", p.status)
                put("detail", p.detail)
                put("resolvedModel", p.resolvedModel ?: JSONObject.NULL)
                put("resolvedTrim", p.resolvedTrim ?: JSONObject.NULL)
                put("retrievedAt", p.retrievedAt)
                put("choices", JSONArray().apply { p.choices.forEach { choice ->
                    put(JSONObject().apply {
                        put("kind", choice.kind)
                        put("id", choice.id)
                        put("label", choice.label)
                        put("brand", choice.brand ?: JSONObject.NULL)
                        put("brandSlug", choice.brandSlug ?: JSONObject.NULL)
                        put("modelSlug", choice.modelSlug ?: JSONObject.NULL)
                        put("modelId", choice.modelId ?: JSONObject.NULL)
                        put("part", choice.part ?: JSONObject.NULL)
                        put("value", choice.value ?: JSONObject.NULL)
                    })
                } })
            }) }
        }) }
    }.toString()

    fun parseMessages(json: String): List<ChatMessage> = try {
        val array = JSONArray(json)
        (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            val r = item.optJSONObject("result")
            val result = r?.let {
                PriceResult(
                    low = if (it.isNull("low")) null else it.optLong("low"),
                    high = if (it.isNull("high")) null else it.optLong("high"),
                    source = it.optString("source", "hamrah-base"),
                    status = it.optString("status", "unavailable"),
                    detail = it.optString("detail"),
                    resolvedModel = it.optString("resolvedModel").takeIf { v -> v.isNotBlank() && v != "null" },
                    resolvedTrim = it.optString("resolvedTrim").takeIf { v -> v.isNotBlank() && v != "null" },
                    retrievedAt = it.optLong("retrievedAt"),
                    choices = it.optJSONArray("choices")?.let { arr ->
                        (0 until arr.length()).mapNotNull { index ->
                            arr.optJSONObject(index)?.let { choice ->
                                PriceChoice(
                                    kind = choice.optString("kind"),
                                    id = choice.optInt("id"),
                                    label = choice.optString("label"),
                                    brand = choice.optString("brand").takeIf { v -> v.isNotBlank() && v != "null" },
                                    brandSlug = choice.optString("brandSlug").takeIf { v -> v.isNotBlank() && v != "null" },
                                    modelSlug = choice.optString("modelSlug").takeIf { v -> v.isNotBlank() && v != "null" },
                                    modelId = if (choice.isNull("modelId")) null else choice.optInt("modelId"),
                                    part = choice.optString("part").takeIf { v -> v.isNotBlank() && v != "null" },
                                    value = choice.optString("value").takeIf { v -> v.isNotBlank() && v != "null" }
                                )
                            }
                        }
                    }.orEmpty()
                )
            }
            ChatMessage(
                role = item.optString("role", "assistant"),
                text = item.optString("text"),
                at = item.optLong("at"),
                spec = item.optJSONObject("spec")?.let { parseSpec(it.toString()) },
                result = result
            )
        }
    } catch (_: Exception) { emptyList() }
}
