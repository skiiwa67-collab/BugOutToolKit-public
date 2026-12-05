package com.skiiwa.bugout

/**
 * 0.6.88 voice fix (Chris's 0.6.85 drive: spoken roads that were not on his route nor in the step list). Pure, no Android.
 * Root cause: voice kept speaking from the route on screen BEFORE the reroute while the driver was already off it (the old route
 * stays active through the 4 s off-route hold + routing time), projected onto that stale route's nearest segment; an utterance
 * already queued/speaking was never cancelled when the new route arrived; and a one-fix projection jump (overpass / cross street
 * near a later part of the route) could fire a "near" prompt for a different maneuver.
 * Rules now: prompts come only from the ACTIVE route's maneuver list; the text is exactly the on-screen step text (NavText.step);
 * nothing is spoken while off route; a new route (reroute or picked alternate) cancels anything pending and restarts the plan;
 * a jump of more than one maneuver (or backwards) must hold for [JUMP_CONFIRM] fixes before it can speak.
 */
object VoicePlan {
    const val FAR_KM = 0.8; const val NEAR_KM = 0.15; const val JUMP_CONFIRM = 3
    data class State(val key: Int = 0, val step: Int = -2, val far: Boolean = false, val near: Boolean = false,
                     val pendStep: Int = -1, val pendN: Int = 0, val off: Boolean = false)
    data class Out(val state: State, val say: String? = null, val cancel: Boolean = false)
    /** Route identity: a new route object (reroute, alternate swap) is a new plan. */
    fun key(r: RoadRoute) = System.identityHashCode(r).let { if (it == 0) 1 else it }
    /** Exactly the step-list text for maneuver [i] of [r] (NavText.step without number and distance). */
    fun text(r: RoadRoute, i: Int): String? = r.steps.getOrNull(i)?.let { ShotOverride.stepText(Nav.startKm(r, i), it.text, NavDest.kmLeft(r, i)) }
    /** 0 = nothing to say, 1 = far prompt, 2 = near prompt. Turns-only never gives the far prompt. */
    fun due(toNextKm: Double, saidFar: Boolean, saidNear: Boolean, m: VoiceMode = VoiceMode.FULL): Int = when {
        m == VoiceMode.OFF -> 0
        toNextKm <= NEAR_KM && !saidNear -> 2; m == VoiceMode.FULL && toNextKm in NEAR_KM..FAR_KM && !saidFar && !saidNear -> 1; else -> 0 }
    fun phrase(dist: String, step: String, near: Boolean) = if (near) step else "In $dist, $step"
    fun next(s: State, r: RoadRoute?, p: Nav.Progress?, off: Boolean, m: VoiceMode): Out {
        if (r == null || m == VoiceMode.OFF) return Out(State(), cancel = s.key != 0)
        val k = key(r); var st = s; var cancel = false
        if (k != s.key) { st = State(key = k); cancel = s.key != 0 }            // reroute / alternate: drop old-route prompts
        if (p == null || off) return Out(st.copy(pendStep = -1, pendN = 0, off = true), cancel = cancel || (off && !st.off))
        st = st.copy(off = false)
        if (p.stepIndex != st.step) {
            val jump = st.step >= 0 && (p.stepIndex > st.step + 1 || p.stepIndex < st.step)
            if (jump) { val n = if (st.pendStep == p.stepIndex) st.pendN + 1 else 1
                if (n < JUMP_CONFIRM) return Out(st.copy(pendStep = p.stepIndex, pendN = n), cancel = cancel) }
            st = st.copy(step = p.stepIndex, far = false, near = false, pendStep = -1, pendN = 0) }
        else st = st.copy(pendStep = -1, pendN = 0)
        val t = text(r, p.stepIndex + 1) ?: return Out(st, cancel = cancel)
        return when (due(p.toNextKm, st.far, st.near, m)) {
            1 -> Out(st.copy(far = true), phrase(Us.dist(p.toNextKm), t, false), cancel)
            2 -> Out(st.copy(far = true, near = true), phrase(Us.dist(p.toNextKm), t, true), cancel)
            else -> Out(st, null, cancel) }
    }
}
