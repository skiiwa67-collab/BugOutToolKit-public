package com.skiiwa.bugout

/** DATA AGE (Chris core requirement): every layer shows a compact per-item age and its oldest data. */
object DataAge {
    /** Snapshot date of the on-phone hotspot DB (OSM/EIA/FEMA extract, built 2026-10-13). */
    const val HOTSPOT_DB_MS = 1_791_849_600_000L   // 2026-10-13 00:00 UTC
    fun compact(ageMs: Long): String { val m = (ageMs / 60000).coerceAtLeast(0)
        return when { m < 1 -> "now"; m < 60 -> "${m}m"; m < 48 * 60 -> "${m / 60}h"; else -> "${m / 1440}d" } }
    fun of(timeMs: Long?, now: Long = System.currentTimeMillis()) = timeMs?.let { compact(now - it) } ?: "—"
    fun oldest(times: List<Long?>, now: Long = System.currentTimeMillis()) = times.filterNotNull().minOrNull()?.let { compact(now - it) } ?: "—"
}
data class LayerAge(val layer: String, val oldest: String, val items: Int)

/** Map layer ranking: immediate threats on top, then first aid, then water, then everything else. */
object LayerRank {
    val FIRST_AID = setOf("hospital", "fire")
    val WATER = setOf("water", "lake")
    fun of(cat: String) = when (cat) { in FIRST_AID -> 1; in WATER -> 2; else -> 3 }   // 0 = threats (hazards)
    fun rank(hot: List<Hotspot>) = hot.sortedBy { of(it.cat) }
}

/** Low-battery mode: slower GPS, fewer redraws, fewer hotspots. */
data class PowerPlan(val gpsIntervalMs: Long, val tickMs: Long, val maxFps: Int, val maxHotspots: Int) {
    companion object {
        const val LOW_BATTERY_PCT = 20
        val NORMAL = PowerPlan(60_000, 30_000, 60, Int.MAX_VALUE)
        val LOW = PowerPlan(300_000, 120_000, 15, 60)
        fun of(low: Boolean) = if (low) LOW else NORMAL
        /** 0.6.14: Auto (at/below the adjustable %), Always, or Never; the old manual switch maps to Always. */
        fun auto(batteryPct: Int?, manual: Boolean, mode: Tunables.LowMode = Tunables.lowMode, pct: Int = Tunables.lowPct) = when (mode) {
            Tunables.LowMode.ALWAYS -> true; Tunables.LowMode.NEVER -> manual
            Tunables.LowMode.AUTO -> manual || (batteryPct != null && batteryPct <= pct) }
        fun ofCap(low: Boolean, cap: Int = Tunables.lowCap) = if (low) LOW.copy(maxHotspots = cap) else NORMAL
        fun shownLabel(shown: Int, total: Int) = if (shown < total) "$shown of $total shown" else "$total shown"
    }
    fun cap(hot: List<Hotspot>) = LayerRank.rank(hot).take(maxHotspots)
}

/** Plant-ID safety labels (DFW). Shown only behind a toggle, only after the initial danger passes. Not medical advice. */
data class Plant(val name: String, val label: String, val note: String)
object Plants {
    val DFW = listOf(
        Plant("Poison ivy", "DO NOT TOUCH", "Leaves of three; vine or shrub. Wash skin with soap and water."),
        Plant("Pokeweed", "TOXIC — DO NOT EAT", "Purple berries, red stems. All parts poisonous."),
        Plant("Oleander", "TOXIC — DO NOT EAT/BURN", "Common landscaping shrub. Smoke is toxic too."),
        Plant("Jimsonweed", "TOXIC — DO NOT EAT", "Trumpet flowers, spiny seed pods."),
        Plant("Bull nettle", "DO NOT TOUCH", "Stinging hairs, white flowers."),
        Plant("Prickly pear", "EDIBLE WITH CARE", "Remove all spines/glochids; peel pads and fruit."),
        Plant("Dandelion", "EDIBLE", "Leaves and flowers; avoid roadside or sprayed areas."),
        Plant("Pecan", "EDIBLE", "Nuts in fall. Tree is the Texas state tree."),
    )
    const val DISCLAIMER = "Never eat a plant unless 100% sure. When in doubt, don't."
}
