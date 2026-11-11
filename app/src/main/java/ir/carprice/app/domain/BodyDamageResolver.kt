package ir.carprice.app.domain

/**
 * A counted damage claim with still-unidentified panels. Selected locations
 * are recorded in parts only after user confirmation; remaining locations
 * must never be invented. Completed groups remain as provenance so later
 * corrections can reopen invalidated slots. IDs remain stable in JSON.
 */
data class PendingBodyGroup(
    val id: Int,
    val kind: String,
    val area: String? = null,
    val state: PartState,
    val quantity: Int,
    val selected: List<String> = emptyList(),
    val side: String? = null
) {
    val remaining get() = quantity - selected.size
}

object BodyDamageResolver {
    private fun options(group: PendingBodyGroup): List<String> {
        val positions = if (group.area == null) listOf("جلو چپ", "جلو راست", "عقب چپ", "عقب راست")
            else listOf("${group.area} چپ", "${group.area} راست")
        return positions.filter { group.side == null || it.endsWith(group.side) }
            .map { "${group.kind} $it" }
    }

    /** First incomplete group is the current question. Existing parts are not selectable twice. */
    fun choices(spec: VehicleSpec): List<PriceChoice> {
        val group = spec.pendingBodyGroups.firstOrNull { it.remaining > 0 } ?: return emptyList()
        val available = options(group).filter { it !in group.selected && it !in spec.parts }
        if (available.size < group.remaining) return emptyList()
        return available.map {
            PriceChoice(kind = "count_part", label = it, part = group.id.toString(), value = it)
        }
    }

    fun description(group: PendingBodyGroup): String {
        val where = listOfNotNull(group.area, group.side).joinToString(" ", prefix = " ").trimEnd()
        return "${group.quantity} ${group.kind}$where ${group.state.label} " +
            "(${group.remaining} محل باقی مانده)"
    }

    /**
     * Select one concrete panel; the same panel cannot satisfy multiple slots.
     * A completed group is retained with remaining=0 for correction history.
     */
    fun select(spec: VehicleSpec, choice: PriceChoice): VehicleSpec? {
        if (choice.kind != "count_part") return null
        val groupId = choice.part?.toIntOrNull() ?: return null
        val group = spec.pendingBodyGroups.firstOrNull { it.id == groupId && it.remaining > 0 } ?: return null
        val name = choice.value ?: return null
        if (name !in options(group) || name in spec.parts || name in group.selected || group.remaining <= 0 ||
            choices(spec).none { it.part == choice.part && it.value == name }) return null
        val updated = group.copy(selected = group.selected + name)
        val pending = spec.pendingBodyGroups.map { if (it.id == groupId) updated else it }
        val next = spec.copy(parts = spec.parts + (name to group.state), pendingBodyGroups = pending)
        return cleanCountNotes(next)
    }

    /**
     * Explicitly identified parts in subsequent messages can fill an existing
     * count claim, but only if one matching group can receive that exact panel.
     */
    fun reconcile(spec: VehicleSpec, explicitlyNamed: Set<String>): VehicleSpec {
        // Keep completed claims as provenance so later corrections reopen slots.
        var pending = spec.pendingBodyGroups.map { group ->
            group.copy(selected = group.selected.filter { spec.parts[it] == group.state })
        }
        for (part in explicitlyNamed) {
            val state = spec.parts[part] ?: continue
            val candidates = pending.filter { it.state == state && it.remaining > 0 &&
                part in options(it) && part !in it.selected }
            if (candidates.size != 1) continue
            val group = candidates.single()
            pending = pending.map { if (it.id == group.id) it.copy(selected = it.selected + part) else it }
        }
        return cleanCountNotes(spec.copy(pendingBodyGroups = pending))
    }

    /** Short user replies can identify a panel without repeating the damage status. */
    fun chooseShortReply(spec: VehicleSpec, message: String): VehicleSpec? {
        if (spec.pendingBodyGroups.none { it.remaining > 0 }) return null
        val normalized = message.trim().replace(Regex("\\s+"), " ")
        val possibilities = choices(spec)
        val matching = possibilities.filter { choice ->
            val full = choice.value.orEmpty()
            normalized == full || normalized == full.substringAfter(' ') ||
                normalized == full.substringAfterLast(' ') ||
                (normalized in setOf("جلو", "عقب") &&
                    spec.pendingBodyGroups.firstOrNull { it.remaining > 0 }?.side != null &&
                    full.contains(normalized))
        }
        return matching.singleOrNull()?.let { select(spec, it) }
    }

    fun groupFor(
        previous: List<PendingBodyGroup>,
        kind: String,
        area: String?,
        state: PartState,
        quantity: Int,
        side: String? = null
    ): List<PendingBodyGroup> {
        val old = previous.firstOrNull { it.kind == kind && it.area == area && it.side == side &&
            it.state == state }
        if (old != null) return previous.map { if (it.id == old.id) it.copy(quantity = quantity,
            selected = it.selected.take(quantity)) else it }
        val nextId = (previous.maxOfOrNull { it.id } ?: 0) + 1
        return previous + PendingBodyGroup(nextId, kind, area, state, quantity, side = side)
    }

    fun cleanCountNotes(spec: VehicleSpec): VehicleSpec {
        // Count claims are authoritative in the structured list; never keep a
        // stale warning after the last pending location has been confirmed.
        val hasUnresolved = spec.pendingBodyGroups.any { it.remaining > 0 } ||
            spec.parts.keys.any { "نامشخص" in it }
        return spec.copy(notes = spec.notes.filterNot {
            it.startsWith("تعداد ") ||
                (!hasUnresolved && it.startsWith("محل دقیق")) ||
                it.contains("چند وضعیت متفاوت") ||
                it.contains("در یک پیام متناقض")
        })
    }
}
