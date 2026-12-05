package com.skiiwa.bugout.mesh

/** MESH-PLAN §9 LOCKED pop-up rule. Transfers resume silently. ONE pop-up only after every radio has been down for
 *  [debounceSec] (default 10 s, adjustable; values outside 3..120 warn, never clamp), once per outage, auto-cleared when any
 *  radio comes back. During drills it shows only with a clear DRILL label. */
class MeshOutageNotice(var debounceSec: Int = 10) {
    var visible = false; private set
    var text = ""; private set
    var shownCount = 0; private set
    private var downSince: Long? = null; private var shownThisOutage = false
    fun warnings(): Set<String> = buildSet { if (debounceSec < 3) add("mesh.outageDebounce_low"); if (debounceSec > 120) add("mesh.outageDebounce_high") }
    /** Feed the live radio state; returns whether the pop-up is showing. */
    fun update(anyRadioUp: Boolean, nowMs: Long, drill: Boolean = false): Boolean {
        if (anyRadioUp) { downSince = null; shownThisOutage = false; visible = false; return false }   // resume: auto-clear, silent
        val since = downSince ?: nowMs.also { downSince = it }
        if (!shownThisOutage && nowMs - since >= debounceSec * 1000L) {
            shownThisOutage = true; visible = true; shownCount++
            text = (if (drill) "DRILL: " else "") + BODY
        }
        return visible
    }
    fun dismiss() { visible = false }
    companion object { const val BODY = "Your data was cut off: no radio is reachable right now. Nothing is lost. It will keep sending automatically when a connection comes back." }
}
