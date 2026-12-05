package com.skiiwa.bugout

/**
 * 0.6.14 no-absolutes (Skippy): every former hard limit is a Settings starting value the user can change.
 * Snapshot state so the UI recomposes; persisted in the "general" prefs by [load]/[save].
 */
object Tunables {
    private fun <T> st(v: T) = androidx.compose.runtime.mutableStateOf(v)
    enum class LowMode { AUTO, ALWAYS, NEVER }
    /** Ranked "safe" categories (first = preferred). Users can add/remove; order = rank. */
    val ALL_SAFE = listOf("fire", "nss_shelter", "rec", "community", "hospital", "police", "shelter")
    val DEFAULT_SAFE = listOf("fire", "nss_shelter", "rec", "community", "hospital")
    private val schools = st(true); var schoolsWorship: Boolean get() = schools.value; set(v) { schools.value = v }
    private val maxM = st(120.0); var maxMin: Double get() = maxM.value; set(v) { maxM.value = v; warnRange("maxM", v.toDouble(), 15.0, 600.0) }
    private val low = st(LowMode.AUTO); var lowMode: LowMode get() = low.value; set(v) { low.value = v }
    private val lowP = st(20); var lowPct: Int get() = lowP.value; set(v) { lowP.value = v; warnRange("lowP", v.toDouble(), 5.0, 50.0) }
    private val lowC = st(60); var lowCap: Int get() = lowC.value; set(v) { lowC.value = v; warnRange("lowC", v.toDouble(), 10.0, 500.0) }
    private val safe = st(DEFAULT_SAFE); var safeCats: List<String> get() = safe.value; set(v) { safe.value = v.distinct() }
    private val walk = st(0.5); var walkMi: Double get() = walk.value; set(v) { walk.value = v; warnRange("walk", v.toDouble(), 0.1, 10.0) }
    private val all = st(false); var showAllNearby: Boolean get() = all.value; set(v) { all.value = v }
    private val pets = st(true); var petsAsTargets: Boolean get() = pets.value; set(v) { pets.value = v }
    // 0.6.15 items 13-16 + 6: former hardcodes are now settings (starting values below). Warn, never clamp.
    private val nearby = st(5.0); var allNearbyMi: Double get() = nearby.value; set(v) { nearby.value = v; warnRange("nearby", v, 0.5, 50.0) }
    val ALL_NEARBY_MI get() = allNearbyMi
    private val lowRank = st(setOf("school", "church")); var LOW_RANK: Set<String> get() = lowRank.value; set(v) { lowRank.value = v }
    private val tOp = st(0.5f); var trafficOpacity: Float get() = tOp.value; set(v) { tOp.value = v; warnRange("trafficOpacity", v.toDouble(), 0.1, 1.0) }
    private val mmi = st(6.0); var quakeMmi: Double get() = mmi.value; set(v) { mmi.value = v; warnRange("quakeMmi", v, 4.0, 9.0) }
    private val spdAge = st(10.0); var liveSpeedMaxAgeS: Double get() = spdAge.value; set(v) { spdAge.value = v; warnRange("liveSpeedAge", v, 2.0, 60.0) }
    private val shS = st(30.0); var shareMinS: Double get() = shS.value; set(v) { shS.value = v; warnRange("shareMinS", v, 5.0, 600.0) }
    private val shM = st(150.0); var shareMinM: Double get() = shM.value; set(v) { shM.value = v; warnRange("shareMinM", v, 10.0, 5000.0) }   // stored metric; shown in ft/mi
    private val shE = st(0.10); var shareEtaFrac: Double get() = shE.value; set(v) { shE.value = v; warnRange("shareEtaFrac", v, 0.02, 0.5) }
    /** Routing.kt Plan distances (km internally): near, family near, out of state, outside town. */
    private val rNear = st(2.0); var nearKm: Double get() = rNear.value; set(v) { rNear.value = v }
    private val rFam = st(80.0); var familyNearKm: Double get() = rFam.value; set(v) { rFam.value = v }
    private val rOos = st(300.0); var outOfStateKm: Double get() = rOos.value; set(v) { rOos.value = v }
    private val rOut = st(20.0); var outsideTownKm: Double get() = rOut.value; set(v) { rOut.value = v }
    private val noGoH = st(24.0); var noGoExpireH: Double get() = noGoH.value; set(v) { noGoH.value = v; warnRange("noGoExpireH", v, 1.0, 168.0) }
    private val meet = st(listOf("nss_shelter", "community", "fire", "police", "rec", "hospital", "bigbox")); var meetCats: List<String> get() = meet.value; set(v) { meet.value = v }
    private val meetN = st(12); var meetCandidates: Int get() = meetN.value; set(v) { meetN.value = v; warnRange("meetCandidates", v.toDouble(), 3.0, 50.0) }
    private val minC = st(8); var minCandidates: Int get() = minC.value; set(v) { minC.value = v; warnRange("minCandidates", v.toDouble(), 1.0, 50.0) }
    /** Advanced (Helios 7:37): straight-line ETA fallback assumes at least this travel speed (a parked phone reads ~0). Warns, never clamps. */
    // 0.6.20: per-mode straight-line floors (drive = assumedTravelMph).
    private val wF = st(3.0); var walkFloorMph: Double get() = wF.value; set(v) { wF.value = v; warnRange("walkFloorMph", v, 1.0, 5.0) }
    private val bF = st(10.0); var bikeFloorMph: Double get() = bF.value; set(v) { bF.value = v; warnRange("bikeFloorMph", v, 4.0, 20.0) }
    fun floorMph(m: TravelMode) = when (m) { TravelMode.FOOT -> walkFloorMph; TravelMode.BIKE -> bikeFloorMph; else -> assumedTravelMph }
    private val aTrav = st(45.0); var assumedTravelMph: Double get() = aTrav.value; set(v) { aTrav.value = v; warnRange("assumedTravelMph", v, 5.0, 80.0) }
    /** Item 12 (Skippy): reduced watch area is OPT-IN, default off. */
    private val redW = st(false); var reducedWatch: Boolean get() = redW.value; set(v) { redW.value = v }
    private val redMi = st(25.0); var reducedWatchMi: Double get() = redMi.value; set(v) { redMi.value = v }
    fun reducedWatchLabel() = "Watching only ${Us.approxMi(reducedWatchMi).removePrefix("~")} to save battery. Tap to widen."
    /** Out-of-range values are kept and listed here so the UI can show a warning (0.6.15 items 5/16). */
    val warnings = androidx.compose.runtime.mutableStateMapOf<String, String>()
    fun warnRange(name: String, v: Double, lo: Double, hi: Double) {
        if (v < lo || v > hi) warnings[name] = "$name = $v is outside the usual $lo-$hi (kept, not changed)" else warnings.remove(name) }
    const val CHECK_OPEN = "check if open"
    private val rNuke = st(75.0); var radNukeMi: Double get() = rNuke.value; set(v) { rNuke.value = v; warnRange("rNuke", v.toDouble(), 1.0, 150.0) }
    private val rDirty = st(15.0); var radDirtyMi: Double get() = rDirty.value; set(v) { rDirty.value = v; warnRange("rDirty", v.toDouble(), 0.5, 100.0) }
    fun overLimit(min: Double) = min > maxMin
    fun overLabel() = "over " + TripEta.dur(maxMin)
    fun safeRank(cat: String) = safeCats.indexOf(cat).let { if (it < 0) Int.MAX_VALUE else it }
    fun reset() { schoolsWorship = true; maxMin = 120.0; lowMode = LowMode.AUTO; lowPct = 20; lowCap = 60; safeCats = DEFAULT_SAFE; walkMi = 0.5; showAllNearby = false; petsAsTargets = true; radNukeMi = 75.0; radDirtyMi = 15.0 }
    fun load(p: android.content.SharedPreferences) { schoolsWorship = p.getBoolean("t_schools", true); maxMin = p.getFloat("t_maxMin", 120f).toDouble()
        lowMode = runCatching { LowMode.valueOf(p.getString("t_low", "AUTO")!!) }.getOrDefault(LowMode.AUTO); lowPct = p.getInt("t_lowPct", 20); lowCap = p.getInt("t_lowCap", 60)
        safeCats = p.getString("t_safe", null)?.split(",")?.filter { it in ALL_SAFE } ?: DEFAULT_SAFE; walkMi = p.getFloat("t_walkMi", 0.5f).toDouble()
        radNukeMi = p.getFloat("t_radNuke", 75f).toDouble(); radDirtyMi = p.getFloat("t_radDirty", 15f).toDouble()
        petsAsTargets = p.getBoolean("t_pets", true) }
    fun save(p: android.content.SharedPreferences) = p.edit().putBoolean("t_schools", schoolsWorship).putFloat("t_maxMin", maxMin.toFloat()).putString("t_low", lowMode.name)
        .putInt("t_lowPct", lowPct).putInt("t_lowCap", lowCap).putString("t_safe", safeCats.joinToString(",")).putFloat("t_walkMi", walkMi.toFloat()).putBoolean("t_pets", petsAsTargets).putFloat("t_radNuke", radNukeMi.toFloat()).putFloat("t_radDirty", radDirtyMi.toFloat()).apply()
}
