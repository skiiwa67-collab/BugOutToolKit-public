package com.skiiwa.bugout

/*
 * 0.6.28 (vc40): Da Vinci REVIEW v0627 #1-#7, Saxon Route/scale/MY PIN notes, and the first live slice of Perseus's
 * paths (crowd-report receiver -> CrowdIntake; photo share action -> PhotoOutbox). DEFENSIVE ONLY.
 * Every number is a Setting that WARNS, never clamps.
 */

/** Da Vinci #3: one height for the bottom nav, used by the nav itself and as bottom padding on every sheet. */
object NavBar {
    const val HEIGHT_DP = 48
    /** 0.6.77 P0: the tab bar's MEASURED height in dp (onSizeChanged), system navigation inset included, so nothing assumes
     *  48 dp. Falls back to HEIGHT_DP only before the first layout; 0 while the keyboard hides the bar. */
    private val live = androidx.compose.runtime.mutableFloatStateOf(HEIGHT_DP.toFloat())
    var liveDp: Float get() = live.floatValue; set(v) { live.floatValue = v }
    val HEIGHT get() = androidx.compose.ui.unit.Dp(liveDp)
}

/** Da Vinci #2: amber is hazard-only. Approved non-hazard colors for selection and disclaimer text. */
object UiInk {
    const val SELECTED_TAB = "#56B4E9"   // palette cyan (Okabe-Ito sky blue)
    const val DISCLAIMER = "#F2F2F2"     // palette off-white ink
    const val HAZARD_AMBER = "#FFB300"
}

/** Da Vinci #6: Legend badges are drawn on this sample base icon so they read as badges, not tiny shapes. */
object LegendBadges { const val SAMPLE_BASE = "plain circle" }   // 0.6.30 Da Vinci: neutral sample (was the radiation trefoil)

/** Da Vinci #5: captions are de-duplicated (case-insensitive, order kept), e.g. Radiation's repeated "Go deep". */
object CaptionDedup { fun join(parts: List<String>): String { val kept = mutableListOf<String>()
        // 0.6.29: a part already said by an earlier part (e.g. "Go deep" inside "Radiation: go deep") is dropped.
        for (p in parts.map { it.trim() }.filter { it.isNotEmpty() }) { val l = p.lowercase(); if (kept.none { it.lowercase().contains(l) }) kept += p }
        return kept.joinToString(" · ") } }

/** Saxon: Route sheet puts destinations first; the engine/tiles/closures line becomes a small footer. */
object RouteSheet {
    fun footer(engineStatus: String, verifiedClosures: Int) = "Engine: $engineStatus · offline · excludes: $verifiedClosures verified closures"
}

/** Saxon: 'Show route to MY PIN when idle'. Default OFF = 0.6.27 behavior (no route drawn while Plans is idle). */
object MyPinIdleRoute {
    const val PREF = "pinIdleRoute"
    const val COLOR = "#F2F2F2"   // neutral ink, dashed: not a route-rank color, not family pink, not hazard amber
    var show = false
    /** 0.6.66 (Helios): RoadOnly.isRoad, so never an estimated path. Plans is idle = no active plan route on the map. Only a real road route is drawn (never a straight line posing as one). */
    fun overlay(idle: Boolean, pin: LatLon?, road: RoadRoute?): Ov? =
        if (!show || !idle || pin == null || road == null || !RoadOnly.isRoad(road)) null else Ov(road.path, COLOR, dashed = true, label = "to MY PIN")
    fun load(p: android.content.SharedPreferences) { show = p.getBoolean(PREF, false) }
    fun save(p: android.content.SharedPreferences) = p.edit().putBoolean(PREF, show).apply()
    fun reset() { show = false }
}

/** Perseus #2, live slice: receives crowd ground reports from other phones and feeds the ONE intake (CrowdIntake).
 *  Trust comes only from LOCAL state: the wire can never set track record, history, authority level, verification,
 *  revocation or high-threat. No network/mesh transport is registered yet (transport = null), so today nothing arrives
 *  unless a transport is wired; the parsing, local state and intake path are real and tested. */
object CrowdReceiver {
    fun interface Transport { fun start(onPayload: (String) -> Unit) }
    @Volatile var transport: Transport? = null
    /** Max payload size (bytes). Setting; warns outside 512..65536. Bigger payloads are rejected, never truncated. */
    var maxPayloadBytes = 8192; set(v) { field = v; Tunables.warnRange("crowd.maxPayloadBytes", v.toDouble(), 512.0, 65536.0) }
    enum class Rejected { MALFORMED, TOO_BIG }
    data class Result(val verdict: CrowdIntake.Verdict?, val rejected: Rejected? = null)
    val records = java.util.concurrent.ConcurrentHashMap<String, TrackRecord>()
    val history = java.util.concurrent.ConcurrentHashMap<String, List<AbuseGuard.Confirm>>()
    val revoked: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    val lastFix = java.util.concurrent.ConcurrentHashMap<String, Pair<LatLon, Long>>()
    data class Wire(val id: String, val reporter: String, val tsMs: Long, val severity: Int, val at: LatLon, val text: String,
                    val hazardKind: String, val tile: String, val newReporter: Boolean)
    fun parse(json: String): Wire? = runCatching {
        val o = org.json.JSONObject(json)
        val id = o.getString("id").trim(); val rep = o.getString("reporter").trim()
        val sev = o.getInt("severity"); val lat = o.getDouble("lat"); val lng = o.getDouble("lng")
        if (id.isEmpty() || rep.isEmpty() || sev !in 1..5 || lat !in -90.0..90.0 || lng !in -180.0..180.0) null
        else Wire(id, rep, o.getLong("tsMs"), sev, LatLon(lat, lng), o.optString("text", "").take(280), o.optString("hazardKind", "unknown"),
            o.optString("tile", ""), o.optBoolean("newReporter", false)) }.getOrNull()
    /** Ground report, no storm track: distance only. */
    private fun cone(me: LatLon?, at: LatLon) = ConePosition(false, false, null, null, 0.0, null, null, 0, StormTrack.NONE, TrackSource.NONE,
        if (me != null) haversineKm(me, at) * Us.MI_PER_KM else 0.0)
    fun receive(json: String, me: LatLon?, nowMs: Long = System.currentTimeMillis(), hub: AlertHub = AppAlerts.hub): Result {
        if (json.toByteArray(Charsets.UTF_8).size > maxPayloadBytes) return Result(null, Rejected.TOO_BIG)
        val w = parse(json) ?: return Result(null, Rejected.MALFORMED)
        val fix = lastFix[w.reporter]
        val r = CrowdIntake.Report(Signed(w.id, w.reporter, w.tsMs, w.severity, w.tile, w.newReporter), w.at, w.text, w.hazardKind, cone(me, w.at),
            record = records[w.reporter], revoked = w.reporter in revoked, history = history[w.reporter].orEmpty(),
            lastFix = fix?.first, lastFixMs = fix?.second)
        val v = CrowdIntake.intake(r, me, nowMs, hub)
        if (v != CrowdIntake.Verdict.REPLAY && v != CrowdIntake.Verdict.NOT_ALLOWED && v != CrowdIntake.Verdict.IMPLAUSIBLE_LOCATION &&
            v != CrowdIntake.Verdict.STALE && v != CrowdIntake.Verdict.FUTURE) lastFix[w.reporter] = w.at to w.tsMs
        return Result(v) }
    /** Starts the registered transport, if any. Returns false when none is wired (the 0.6.28 state). */
    fun start(me: () -> LatLon?): Boolean { val t = transport ?: return false; t.start { ReceiverTransports.route(it, me()) }; return true }   // 0.6.31: cyber payloads -> CyberLive
    fun reset() { transport = null; maxPayloadBytes = 8192; records.clear(); history.clear(); revoked.clear(); lastFix.clear() }
}

/** Perseus #3, live slice: the user-facing "Share a photo" action. It only ever calls PhotoOutbox.share, which runs
 *  PhotoShare.prepareAsync (EXIF strip, faces, hold/blur, consent) and sends only when canSend. No other path. */
object PhotoShareAction {
    suspend fun share(jpeg: ByteArray, at: LatLon?, perPhotoOff: Boolean, id: String = "p-" + java.util.UUID.randomUUID()): SharedPhoto =
        PhotoOutbox.share(id, jpeg, at, perPhotoOff)
    suspend fun fromUri(ctx: android.content.Context, uri: android.net.Uri, at: LatLon?, perPhotoOff: Boolean): SharedPhoto? {
        val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() } ?: return null
        return share(bytes, at, perPhotoOff) }
    fun status(p: SharedPhoto?): String = when (p?.state) {
        null -> "Could not read that photo."
        PhotoState.SENT -> if (PhotoOutbox.connected) "Passed the privacy checks. Sending to your photo server (rough area only, no location data in the photo)."
            else "Passed the privacy checks. No photo server is set (Settings), so it stayed on this phone."
        PhotoState.HELD -> "Held on this phone: people found. Nothing was shared."
        PhotoState.OFF -> "Not shared: photo sharing is off or consent not given."
        PhotoState.ASK, PhotoState.ASK_UNBLURRED -> "Waiting for your choice."
        PhotoState.READY -> "Ready, not sent." }
}

/** Saxon: scale bar inset from the map's left edge (dp). */
object ScaleBarInset { const val START_DP = 16 }
