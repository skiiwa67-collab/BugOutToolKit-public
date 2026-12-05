package com.skiiwa.bugout

/**
 * DEBUG SOURCE SET ONLY - screenshot override for posting shots on X (`am start ... --ez shotFakeHome true`).
 * 0.6.57 (review SEV1/SEV2): no longer real + offset. YOU and home are drawn at a FIXED PUBLIC SPOT (Fort Worth Water Gardens),
 * whatever the real fix or saved home is, including a home set by long-press while the override is on. Family pins are hidden
 * (0.6.96: directions text is no longer masked). In memory only: never written to prefs, never
 * touches the saved home, cleared on process death. Release builds compile src/release/.../ShotOverride.kt (pass-through).
 */
object ShotOverride {
    const val EXTRA = "shotFakeHome"
    const val LABEL = "Bart Simpson's house (TEST)"
    /** Public place, unrelated to the owner: Fort Worth Water Gardens. */
    val PUBLIC_SPOT = LatLon(32.7479, -97.3266)
    /** 0.6.64: the destination in screenshot mode, also public: Sundance Square, downtown Fort Worth (~1 km from PUBLIC_SPOT). */
    val PUBLIC_DEST = LatLon(32.7555, -97.3308)
    @Volatile var on = false
    fun fromIntent(i: android.content.Intent?) { if (i?.getBooleanExtra(EXTRA, false) == true) on = true
        // 0.6.59 debug-only shot/timing hooks (release ignores all of them)
        if (i?.hasExtra("forceNoRoute") == true) forceNoRoute = i.getBooleanExtra("forceNoRoute", false)
        if (i?.hasExtra("demoSpeedMph") == true) demoSet = i.getIntExtra("demoSpeedMph", 0).takeIf { it > 0 }?.toDouble()
        // 0.6.65: demo speed drops to 0 (stopped) after N s, to shoot the 3D stop-hold
        demoStopAtMs = if (i?.hasExtra("demoStopAfterS") == true) System.currentTimeMillis() + 1000L * i.getIntExtra("demoStopAfterS", 0) else null
        if (i?.hasExtra("frameStats") == true) FrameStats.on = i.getBooleanExtra("frameStats", false)
        if (i?.hasExtra("simPathMps") == true) simMps = i.getIntExtra("simPathMps", 0).takeIf { it > 0 }?.toDouble()
        if (i?.hasExtra("simFollowS") == true) simFollowS = i.getIntExtra("simFollowS", 8).coerceAtLeast(0)
        // 0.6.66: debug hazard switch for per-theme hazard-fill shots (off-route, south-east of the public spot); lethal = labelled SOS fill
        if (i?.hasExtra("shotHazard") == true) shotHazard = i.getBooleanExtra("shotHazard", false)
        if (i?.hasExtra("shotHazardLethal") == true) shotHazardLethal = i.getBooleanExtra("shotHazardLethal", false)
        if (i?.hasExtra("fx3dKill") == true) FxPower.kill = i.getBooleanExtra("fx3dKill", false)
        if (i?.hasExtra("outlinesOff") == true) Outline.debugOff = i.getBooleanExtra("outlinesOff", false)
        // 0.6.67: travel-history shots (fake TEST trips only; the real encrypted DB is never read in screenshot mode)
        if (i?.hasExtra("shotSizePrompt") == true) sizePrompt = i.getBooleanExtra("shotSizePrompt", false)
        if (i?.hasExtra("shotLocked") == true) locked = i.getBooleanExtra("shotLocked", false)
        if (i?.hasExtra("shotScreen") == true) openScreen = i.getStringExtra("shotScreen")
        if (i?.hasExtra("shotBugout") == true) shotBugout = i.getBooleanExtra("shotBugout", false)
        if (i?.hasExtra("shotDrill") == true) drill = i.getBooleanExtra("shotDrill", false) }
    /** 0.6.69: start in drill mode (no 911 tap needed) to shoot the DRILL-labelled sample hazards. */
    @Volatile var drill = false
    /** 0.6.68: three TEST bug-out routes (G/Y/R tiers) fanning out from the public spot, for route-style shots only. */
    @Volatile var shotBugout = false
    fun bugoutPaths(): List<List<LatLon>> = if (!on || !shotBugout) emptyList() else { val o = PUBLIC_SPOT
        listOf(listOf(o, LatLon(32.7520, -97.3266), LatLon(32.7560, -97.3240), LatLon(32.7610, -97.3235)),
            listOf(o, LatLon(32.7479, -97.3200), LatLon(32.7440, -97.3160), LatLon(32.7400, -97.3150)),
            listOf(o, LatLon(32.7479, -97.3330), LatLon(32.7445, -97.3370), LatLon(32.7420, -97.3420))) }
    @Volatile var sizePrompt = false; @Volatile var locked = false; @Volatile var openScreen: String? = null
    /** 0.6.67: TEST-only history fixture for screenshot mode. Null outside screenshot mode. Places sit downtown near PUBLIC_DEST. */
    fun historyFixture(nowMs: Long): Pair<List<HPlace>, List<HTrip>>? { if (!on) return null
        val z = "America/Chicago"; val n = clockMs(nowMs); val h = 3_600_000L; val d = 24 * h
        val ps = listOf(HPlace(1, "Terminal B (TEST)", "100 Main St (TEST)", 3275500, -9733200), HPlace(2, "Terminal A (TEST)", "200 Main St (TEST)", 3275600, -9733000, pinned = true, pinOrder = 0),
            HPlace(3, "Fuel Stop #3 (TEST)", "300 Main St (TEST)", 3275000, -9732800), HPlace(4, "Depot Yard (TEST)", "400 Main St (TEST)", 3274900, -9733500),
            HPlace(5, "Clinic (TEST)", "500 Main St (TEST)", 3275200, -9732600))
        val ts = listOf(HTrip(1, 1, n - 40 * 60_000, z, n - 14 * 60_000, 29_612, 26 * 60), HTrip(2, 2, n - 5 * h, z, n - 5 * h + 24 * 60_000, 29_129, 24 * 60),
            HTrip(3, 3, n - d + 4 * h, z, n - d + 4 * h + 120_000, 128, 120), HTrip(4, 1, n - d + h, z, n - d + h + 27 * 60_000, 29_612, 27 * 60),
            HTrip(5, 4, n - 2 * d - 3 * h, z, n - 2 * d - 3 * h + 15 * 60_000, 15_771, 15 * 60), HTrip(6, 5, n - 3 * 365 * d, z, n - 3 * 365 * d + 9 * 60_000, 6_598, 9 * 60))
        return ps to ts }
    @Volatile var forceNoRoute = false
    /** Displayed speed only; the posted limit still comes from TomTom. */
    @Volatile var demoSet: Double? = null
    @Volatile var demoStopAtMs: Long? = null
    val demoMph: Double? get() = demoSet?.let { v -> if (demoStopAtMs?.let { System.currentTimeMillis() >= it } == true) 0.0 else v }
    fun shift(p: LatLon?): LatLon? = if (on && p != null) PUBLIC_SPOT else p
    fun dest(p: LatLon?): LatLon? = if (on && p != null) PUBLIC_DEST else p
    fun fix(f: GpsFix): GpsFix = simLast?.let { f.copy(at = it) } ?: if (on) f.copy(at = PUBLIC_SPOT) else f
    /** 0.6.61 GPS-path sim: speed (m/s) or null = off. Follows the route for [simFollowS] s, then heads due north off it. */
    @Volatile var simMps: Double? = null
    @Volatile var simLast: LatLon? = null
    @Volatile var simFollowS = 8
    fun simAt(r: RoadRoute, t: Int): LatLon? { val v = simMps ?: return null
        val p = Nav.pointAtKm(r, v * minOf(t, simFollowS) / 1000.0) ?: return null
        return if (t <= simFollowS) p else LatLon(p.lat + v * (t - simFollowS) / 111_000.0, p.lng) }
    fun hideFamily(): Boolean = on
    @Volatile var shotHazard = false; @Volatile var shotHazardLethal = false
    val SHOT_HAZARD_AT = LatLon(32.7466, -97.3248)
    fun hazards(): List<Hazard> = if (!shotHazard) emptyList() else listOf(if (shotHazardLethal) Hazard(TestHazards.label("SOS", true), SHOT_HAZARD_AT, 0.12, lethal = true, isTest = true) else Hazard(TestHazards.label("Flood", true), SHOT_HAZARD_AT, 0.12, isTest = true))   // 0.6.95 Q8c: "TEST · …", flagged at the source
    /** 0.6.66 (Saxon): screenshot mode freezes the clock at 12:00 today so ETAs don't drift between shots. */
    fun clockMs(nowMs: Long): Long = if (!on) nowMs else java.util.Calendar.getInstance().apply { timeInMillis = nowMs; set(java.util.Calendar.HOUR_OF_DAY, 12); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
    /** 0.6.96 F47 (Saxon e6): street names are no longer masked; screenshot mode already uses fixed public places. Text passes through unchanged. */
    fun stepText(startKm: Double, text: String, kmLeft: Double = Double.MAX_VALUE): String = text
    /** 0.6.66 (Saxon/Skippy #14): short "TEST home" pin label (the long one clipped at the left edge) and plain "YOU". */
    const val SHORT_LABEL = "TEST home"
    fun homeLabel(real: String): String = if (on && real.isNotEmpty()) SHORT_LABEL else if (on) "YOU" else real
    fun youLabel(real: String): String = if (on && real.contains("HOME")) "YOU" else real
}
