package com.skiiwa.bugout

/** Release: no screenshot override exists. Pass-through only; ignores every intent. */
object ShotOverride {
    /** 0.6.66: always false; the no-op setter only lets shared unit tests compile for release (they skip via Assume DEBUG). */
    var on: Boolean
        get() = false
        @Suppress("UNUSED_PARAMETER") set(v) {}
    /** Release has no fake spot (null); present only so shared unit tests compile. */
    val PUBLIC_SPOT: LatLon? = null
    @Suppress("UNUSED_PARAMETER") fun fromIntent(i: android.content.Intent?) {}
    fun shift(p: LatLon?): LatLon? = p
    fun dest(p: LatLon?): LatLon? = p
    fun fix(f: GpsFix): GpsFix = f
    fun hideFamily(): Boolean = false
    const val forceNoRoute = false
    val demoMph: Double? = null
    val simMps: Double? = null
    var simLast: LatLon?
        get() = null
        @Suppress("UNUSED_PARAMETER") set(v) {}
    @Suppress("UNUSED_PARAMETER") fun simAt(r: RoadRoute, t: Int): LatLon? = null
    @Suppress("UNUSED_PARAMETER") fun stepText(startKm: Double, text: String, kmLeft: Double = Double.MAX_VALUE): String = text
    fun homeLabel(real: String): String = real
    fun hazards(): List<Hazard> = emptyList()
    fun clockMs(nowMs: Long): Long = nowMs
    fun youLabel(real: String): String = real
    const val sizePrompt = false
    const val locked = false
    val openScreen: String? = null
    @Suppress("UNUSED_PARAMETER") fun historyFixture(nowMs: Long): Pair<List<HPlace>, List<HTrip>>? = null
    fun bugoutPaths(): List<List<LatLon>> = emptyList()
    const val drill = false
}
