package com.skiiwa.bugout

/*
 * 0.6.15 (Chris 7:32 AM CT; tinkabot §5.4 rev 97e74f7): hospital status on the map for everyone. Not cyber.
 * Pins: Open / Busy / Diverting, with source and age. Official sources first, ground reports second.
 * The "another hospital" hint ALWAYS comes with "Call 911". Never discourages emergency care. No triage, no diagnosis.
 * Never a crowd push (PushGate hospitalStatus), in any mode.
 * Stale: official > 60 min, ground reports > 90 min -> greyed "status from {age}, may have changed".
 * DEVIATION (Ada): tinkabot's "hidden after 6 h" is NOT applied: Chris's rule "nothing hidden"; old status stays greyed with its age.
 * TODO-CHRIS: crowd reports needed for a ground-report status (default 2; 1 = "possible, 1 ground report"); stale times;
 *   whether diversion can ever raise the alert level (default no).
 */
enum class HospStatus(val word: String) { OPEN("Open"), BUSY("Busy"), DIVERTING("Diverting") }
data class DiversionReport(val hospital: String, val status: HospStatus, val official: Boolean, val sourceLabel: String, val reporterKey: String, val timeMs: Long)

object HospitalDiversion {
    var crowdReportsForStatus = 2     // TODO-CHRIS
    var officialStaleMin = 60.0       // TODO-CHRIS (tinkabot hospStaleMin)
    var reportStaleMin = 90.0         // TODO-CHRIS (tinkabot hospReportHalfLifeMin)
    var raisesAlertLevel = false      // TODO-CHRIS
    var nearbyAdvisoryMi = 5.0
    const val EMERGENCY = "Call 911 for emergencies."
    const val HINT = "Consider another hospital if your injury is not critical."
    const val BADGE = "Diverting / backed up, expect a wait"

    data class Pin(val status: HospStatus, val text: String, val source: String, val age: String, val stale: Boolean, val official: Boolean) {
        /** The hint is never shown without the 911 line. */
        val hint: String? get() = if (status != HospStatus.OPEN) "$HINT $EMERGENCY" else null }
    fun pin(hospital: String, rs: List<DiversionReport>, nowMs: Long): Pin? {
        val mine = rs.filter { it.hospital == hospital }; if (mine.isEmpty()) return null
        mine.filter { it.official }.maxByOrNull { it.timeMs }?.let { o -> val st = nowMs - o.timeMs > officialStaleMin * 60_000
            return Pin(o.status, label(o.status), o.sourceLabel, DataAge.of(o.timeMs, nowMs), st, true) }
        val latest = mine.maxBy { it.timeMs }; val agree = mine.filter { it.status == latest.status }.distinctBy { it.reporterKey }.size
        val text = if (agree >= crowdReportsForStatus) "ground reports: ${latest.status.word.lowercase()}" else "${latest.status.word}? (possible, 1 ground report)"
        return Pin(latest.status, text, "${PushGate.CROWD_LABEL} ($agree)", DataAge.of(latest.timeMs, nowMs), nowMs - latest.timeMs > reportStaleMin * 60_000, false) }
    private fun label(s: HospStatus) = if (s == HospStatus.OPEN) "Open" else if (s == HospStatus.DIVERTING) BADGE else "Busy, expect a wait"
    fun shownText(p: Pin) = if (p.stale) "status from ${p.age}, may have changed: ${p.text}" else p.text
    /** Other hospitals by distance (miles by default). No triage. */
    fun others(hot: List<Hotspot>, at: LatLon, exclude: String, n: Int = 3) = hot.filter { it.cat == "hospital" && it.name != exclude }
        .sortedBy { haversineKm(at, it.at) }.take(n).map { "${it.name} · ${Us.dist(haversineKm(at, it.at))}" }
    /** Advisory notes near the user/route. Map/feed info only; never a push. */
    fun advisories(hot: List<Hotspot>, rs: List<DiversionReport>, near: List<LatLon>, nowMs: Long): List<String> =
        hot.filter { it.cat == "hospital" && near.any { p -> haversineKm(p, it.at) * Us.MI_PER_KM <= nearbyAdvisoryMi } }
            .mapNotNull { h -> pin(h.name, rs, nowMs)?.takeIf { it.status != HospStatus.OPEN }?.let { p -> "${h.name}: ${shownText(p)} · ${p.source} · ${p.age}. ${p.hint}" } }
    fun decision(p: Pin, name: String) = AlertDecision(AlertLevel.POSSIBLE, "$name: ${p.text}", setOf(if (p.official) SourceKind.OFFICIAL else SourceKind.CROWD), hospitalStatus = true)
}
