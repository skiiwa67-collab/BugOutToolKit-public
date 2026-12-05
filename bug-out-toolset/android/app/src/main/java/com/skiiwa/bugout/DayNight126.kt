package com.skiiwa.bugout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.*

/**
 * vc126c Da Vinci map day/night v1 (76a3ce26) + v1-a (2b60a453) + v1-b (6859078c), Saxon SOFT-PASS e6a97bdd / fafa0df8 / fbaa47d98.
 * Pref map_daynight AUTO|DAY|NIGHT (prefs "bugout"). Auto = NOAA sunrise/sunset (zenith 90.833) at the last fix; no fix in 6 h ->
 * system dark mode; neither -> Day 07:00-19:00. At most one flip per 10 min. [day] is the effective mode (null = not yet decided:
 * themes paint exactly as before). Token tables live here (not in the theme JSONs) so the shipped theme files stay byte-identical.
 */
object DayNight126 {
    enum class Mode(val label: String) { AUTO("Auto"), DAY("Day"), NIGHT("Night") }
    const val PREF = "map_daynight"; const val FLAP_MS = 10 * 60_000L; const val FIX_MAX_MS = 6 * 3_600_000L; const val TICK_MS = 60_000L
    var mode by mutableStateOf(Mode.AUTO)
    var day by mutableStateOf<Boolean?>(null)
    private var lastFlipMs = 0L

    fun load(ctx: android.content.Context) { mode = runCatching { Mode.valueOf(ctx.getSharedPreferences("bugout", 0).getString(PREF, "AUTO")!!) }.getOrDefault(Mode.AUTO) }
    fun set(ctx: android.content.Context, m: Mode) { mode = m; ctx.getSharedPreferences("bugout", 0).edit().putString(PREF, m.name).apply(); lastFlipMs = 0L; tick(ctx) }

    /** Sunrise/sunset in UTC minutes of the day for [dayMs] (NOAA). Null = polar day/night. */
    fun sun(lat: Double, lon: Double, dayMs: Long): Pair<Double, Double>? {
        val c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = dayMs }
        val n = c.get(java.util.Calendar.DAY_OF_YEAR); val g = 2 * PI / 365 * (n - 1 + 0.5)
        val eq = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) - 0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
        val d = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) + 0.000907 * sin(2 * g) - 0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
        val la = Math.toRadians(lat); val x = cos(Math.toRadians(90.833)) / (cos(la) * cos(d)) - tan(la) * tan(d)
        if (x < -1 || x > 1) return null
        val ha = Math.toDegrees(acos(x)); val noon = 720 - 4 * lon - eq
        return (noon - 4 * ha) to (noon + 4 * ha) }

    /** Pure decision (B.2/B.3). sysDark null = unknown. */
    fun isDay(nowMs: Long, fix: GpsFix?, sysDark: Boolean?, localMin: Int): Boolean {
        if (fix != null && nowMs - fix.timeMs <= FIX_MAX_MS) { val s = sun(fix.at.lat, fix.at.lng, nowMs)
            if (s == null) return abs(fix.at.lat) < 66 || (fix.at.lat > 0) == (java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = nowMs }.get(java.util.Calendar.MONTH) in 3..8)
            val m = ((nowMs / 60_000L) % 1440).toDouble(); val (r, st) = s
            fun inside(v: Double, a: Double, b: Double) = ((v - a) % 1440 + 1440) % 1440 < ((b - a) % 1440 + 1440) % 1440
            return inside(m, r, st) }
        if (sysDark != null) return !sysDark
        return localMin in 7 * 60 until 19 * 60 }

    /** Anti-flap gate: a change in Auto is applied at most once per [FLAP_MS]. Manual Day/Night always applies at once. */
    fun next(cur: Boolean?, want: Boolean, nowMs: Long, auto: Boolean): Boolean {
        if (cur == null || !auto || cur == want) { if (cur != want) lastFlipMs = nowMs; return want }
        if (nowMs - lastFlipMs < FLAP_MS) return cur
        lastFlipMs = nowMs; return want }

    fun tick(ctx: android.content.Context, nowMs: Long = System.currentTimeMillis()) {
        val want = when (mode) { Mode.DAY -> true; Mode.NIGHT -> false; Mode.AUTO -> {
            val ui = ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
            val sys = when (ui) { android.content.res.Configuration.UI_MODE_NIGHT_YES -> true; android.content.res.Configuration.UI_MODE_NIGHT_NO -> false; else -> null }
            val cal = java.util.Calendar.getInstance(); isDay(nowMs, GpsHub.fix ?: GpsHub.held, sys, cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)) } }
        day = next(day, want, nowMs, mode == Mode.AUTO) }

    /** Restyle key (MapView): theme file + effective mode. */
    fun key(file: Any?) = file to day

    // ---- token tables (§3a / §3b; v1-a day core navy #0D1B6B replaces #0072B2; Field Map keeps #005A8C) ----
    const val NAVY = "#0D1B6B"
    val KEYS = listOf("bg", "bg2", "water", "road", "road2", "street_casing", "hwy_casing", "motorway", "trunk", "map_label", "building", "building_line", "route_core", "route_casing", "route_rim")
    private fun row(vararg v: String?) = KEYS.zip(v.toList()).filter { it.second != null }.associate { it.first to it.second!! }
    val DAY: Map<String, Map<String, String>> = mapOf(
        "light.json" to row("#E2E7EE", "#CFE3C9", "#A3C3CF", "#FFFFFF", "#FFFFFF", "#808285", "#696B6D", "#5A55E0", "#8D6608", "#2E343C", "#C1C3C7", "#8A8C8F", NAVY, "#FFFFFF", "#0E1116"),
        "da-vinci.json" to row("#F1DFB8", "#D9D6A4", "#AFC4BA", "#FDF4DF", "#FFFBF0", "#847D6E", "#6C665A", "#5A55E0", "#88762A", "#3B2A1A", "#C2BDB3", "#8B8780", NAVY, "#FFFFFF", "#0E1116"),
        "field-map.json" to row("#DCE3C8", "#C3D3A2", "#9CC2BC", "#FFFFFF", "#FFFFFF", "#7C7E74", "#65675F", "#5A55E0", "#9C6716", "#232A18", "#BBBEAF", "#86887E", "#005A8C", "#FFFFFF", "#0E1116"),
        "dark.json" to row("#E4E4E2", "#CCDCC8", "#A9B8C6", "#FFFFFF", "#FFFFFF", "#808080", "#696969", "#5A55E0", "#986D00", "#252525", "#C0C0BF", "#8A8A8A", NAVY, "#FFFFFF", "#0E1116"),
        "helios.json" to row("#ECE8DE", "#D2DCC4", "#A9BED0", "#FFFFFF", "#FFFFFF", "#84837F", "#6D6B68", "#5A55E0", "#8C6700", "#10131A", "#C7C4BF", "#8F8D89", NAVY, "#FFFFFF", "#0E1116"),
        "saxon-theme.json" to row("#E3E8F0", "#C9DCCD", "#8FB2D9", "#FFFFFF", "#FFFFFF", "#808286", "#6A6B6E", "#148B84", "#916800", "#081838", "#C1C4C8", "#8B8D91", NAVY, "#FFFFFF", "#0E1116"),
        "ada-theme.json" to row("#E1ECEC", "#C6DDCC", "#9CC7CE", "#FFFFFF", "#FFFFFF", "#808585", "#6A6D6D", "#5A55E0", "#A07834", "#0F1A1C", "#C0C6C6", "#8B8F8F", NAVY, "#FFFFFF", "#0E1116"))
    private val DARK_N = row("#252525", "#2C2C2C", "#3A3D40", "#545454", "#6E6E6E", "#252525", "#0B0B0B", "#7D7CFD", "#986D00", "#EDEDED", "#393939", "#4B4B4B", null, null, null)
    val NIGHT: Map<String, Map<String, String>> = mapOf(
        "light.json" to DARK_N + row(null, null, null, null, null, null, null, null, null, null, null, null, "#FFF6C4", "#0E1116", "#E6E1E5"),
        "da-vinci.json" to row("#14110D", "#1C1813", "#202A2A", "#4E453B", "#685F55", "#14110D", "#14110D", "#6D5FFD", "#88762A", "#E9DCC0", "#2E2B27", "#413E3A", "#FFF6C4", "#0E1116", "#E6E1E5"),
        "field-map.json" to row("#171C12", "#1E2518", "#1A2826", "#474F3B", "#616955", "#171C12", "#0B0E08", "#7C74FF", "#9C6716", "#D8DDC4", "#2E3329", "#40453B", "#FFF6C4", "#0E1116", "#E6E1E5"),
        "dark.json" to DARK_N,
        "helios.json" to row("#10131A", "#161A22", "#1B2A36", "#444852", "#5E626C", "#10131A", "#10131A", "#6459FB", "#8C6700", "#F4EEDF", "#292C33", "#3C3F46", null, null, null),
        "saxon-theme.json" to row("#081838", "#0D2148", "#1D4C80", "#384C67", "#536782", "#081838", "#030A1C", "#148B84", "#916800", "#F2F5F8", "#203050", "#334363", null, null, null),
        "ada-theme.json" to row("#0F1A1C", "#132225", "#0C2A30", "#3D4D51", "#57676B", "#0F1A1C", "#0F1A1C", "#7D7CFD", "#A07834", "#E8F1F2", "#263133", "#394446", null, null, null),
        // Night Ops: buildings only (night-only theme; NightRoads lift + everything else unchanged).
        "night-ops.json" to row(null, null, null, null, null, null, null, null, null, null, "#271C0F", "#3A2B17", null, null, null))

    fun block(file: String, day: Boolean?): Map<String, String>? = when (day) { null -> null; true -> DAY[file]; false -> NIGHT[file] }

    /** Themes.now(): the theme with the mode block merged over its colours. Missing block = theme as is. Panels untouched. */
    fun merge(t: AppTheme, d: Boolean? = day): AppTheme { val b = block(t.file, d) ?: return t
        val roadK = setOf("motorway", "trunk", "hwy_casing", "street_casing")
        val cols = t.c + b.filterKeys { it !in setOf("map_label", "route_core", "route_casing", "route_rim") }
        val nav = if (b["route_core"] != null) t.nav.copy(color = b["route_core"]!!, casing = b["route_casing"] ?: t.nav.casing, rim = b["route_rim"] ?: t.nav.rim) else t.routeNav
        return t.copy(c = cols, roads = t.roads + b.filterKeys { it in roadK }, mapLabel = b["map_label"] ?: t.mapLabel, routeNav = nav) }
}
