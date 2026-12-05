package com.skiiwa.bugout

/**
 * 0.6.13 live traffic (TomTom raster flow tiles, relative0). OFF by default, ONLINE ONLY, display only:
 * it never feeds Valhalla or any routing decision. 0.6.14: the key comes from TrafficKey (runtime entry, Keystore-encrypted; never in the APK)
 * and the tile URL is never logged.
 */
object Traffic {
    const val STALE_MS = 5 * 60_000L
    const val REFRESH_MS = 2 * 60_000L
    const val ATTRIBUTION = "© TomTom"
    const val PRIVACY_NOTE = "Shares the map area you view with TomTom."
    val OPACITY get() = Tunables.trafficOpacity   // 0.6.15 item 15
    /** Short top-bar form: icon + age. */
    fun icon(s: Status, loadedAtMs: Long?, now: Long) = "🚦" + when (s) { Status.LIVE -> " " + DataAge.compact(now - (loadedAtMs ?: now)); Status.STALE -> " " + DataAge.compact(now - (loadedAtMs ?: now)) + "!"; Status.LOADING -> " …"; Status.NO_KEY -> " ✕"; Status.OFFLINE, Status.OFFLINE_CACHED -> " ⌀"; Status.OFF -> "" }
    enum class Status { OFF, NO_KEY, OFFLINE, OFFLINE_CACHED, LOADING, LIVE, STALE }
    fun status(on: Boolean, hasKey: Boolean, online: Boolean, loadedAtMs: Long?, now: Long): Status = when {
        !on -> Status.OFF
        !hasKey -> Status.NO_KEY
        !online -> if (loadedAtMs != null) Status.OFFLINE_CACHED else Status.OFFLINE
        loadedAtMs == null -> Status.LOADING
        now - loadedAtMs > STALE_MS -> Status.STALE
        else -> Status.LIVE }
    /** Grey (not live) whenever offline, stale, or missing a key. */
    fun greyed(s: Status) = s == Status.OFFLINE || s == Status.OFFLINE_CACHED || s == Status.STALE || s == Status.NO_KEY
    /** Draw the layer only while it is on and we have a key; stale tiles stay drawn (greyed label), offline hides nothing new. */
    fun draw(s: Status) = s == Status.LIVE || s == Status.STALE || s == Status.LOADING || s == Status.OFFLINE_CACHED
    fun label(s: Status, loadedAtMs: Long?, now: Long): String = when (s) {
        Status.OFF -> "traffic off"
        Status.NO_KEY -> "traffic · no key"
        Status.OFFLINE -> "traffic offline"
        Status.OFFLINE_CACHED -> "offline (cached) · " + DataAge.of(loadedAtMs, now)
        Status.LOADING -> "traffic …"
        Status.LIVE -> "traffic " + DataAge.of(loadedAtMs, now)
        Status.STALE -> "traffic stale · " + DataAge.of(loadedAtMs, now) }
    /** Masks any "key=..." query value (MapLibre's own HTTP debug logs print tile URLs). */
    fun redact(msg: String?): String = (msg ?: "").replace(Regex("([?&](?:key|api_key)=)[^&\\s)]+"), "$1***")
    /** Tile template; contains the key, so callers must never log it. */
    fun tileUrl(key: String) = "https://api.tomtom.com/traffic/map/4/tile/flow/relative0/{z}/{x}/{y}.png?tileSize=256&key=$key"
}

/** Routes MapLibre's internal logging through [Traffic.redact] so the TomTom key never reaches logcat. */
object RedactingMapLog : org.maplibre.android.log.LoggerDefinition {
    private fun r(m: String) = Traffic.redact(m)
    override fun v(tag: String, msg: String) { android.util.Log.v(tag, r(msg)) }
    override fun v(tag: String, msg: String, tr: Throwable) { android.util.Log.v(tag, r(msg) + "\n" + r(android.util.Log.getStackTraceString(tr))) }
    override fun d(tag: String, msg: String) { android.util.Log.d(tag, r(msg)) }
    override fun d(tag: String, msg: String, tr: Throwable) { android.util.Log.d(tag, r(msg) + "\n" + r(android.util.Log.getStackTraceString(tr))) }
    override fun i(tag: String, msg: String) { android.util.Log.i(tag, r(msg)) }
    override fun i(tag: String, msg: String, tr: Throwable) { android.util.Log.i(tag, r(msg) + "\n" + r(android.util.Log.getStackTraceString(tr))) }
    override fun w(tag: String, msg: String) { android.util.Log.w(tag, r(msg)) }
    override fun w(tag: String, msg: String, tr: Throwable) { android.util.Log.w(tag, r(msg) + "\n" + r(android.util.Log.getStackTraceString(tr))) }
    override fun e(tag: String, msg: String) { android.util.Log.e(tag, r(msg)) }
    override fun e(tag: String, msg: String, tr: Throwable) { android.util.Log.e(tag, r(msg) + "\n" + r(android.util.Log.getStackTraceString(tr))) }
}
