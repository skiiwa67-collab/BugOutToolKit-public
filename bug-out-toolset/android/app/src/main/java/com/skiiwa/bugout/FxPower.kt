package com.skiiwa.bugout

/**
 * 0.6.66 (Helios audit SEV3): ONE step-down order and ONE kill switch shared by the 3D view and (later) route fx and buildings,
 * instead of each spec defining its own low power. Today only the 3D camera and the dial motion read it (no fx/buildings yet).
 * Order (first to go first): route-fx pulse slows → buildings flat → 2D. [kill] = everything still: 2D camera, dial frozen.
 */
object FxPower {
    enum class Step { FULL, PULSE_SLOW, BUILDINGS_FLAT, FLAT_2D }
    val ORDER = listOf(Step.FULL, Step.PULSE_SLOW, Step.BUILDINGS_FLAT, Step.FLAT_2D)
    /** fx3d_kill: set by the debug extra `--ez fx3dKill true` (release: never) or a future Settings switch. */
    @Volatile var kill = false
    /** Low power steps down one level; thermal/critical battery two; kill goes straight to 2D. */
    fun step(lowPower: Boolean, severe: Boolean = false): Step = when { kill -> Step.FLAT_2D; severe -> Step.BUILDINGS_FLAT; lowPower -> Step.PULSE_SLOW; else -> Step.FULL }
    fun allows3d(lowPower: Boolean, severe: Boolean = false) = step(lowPower, severe) != Step.FLAT_2D
    /** The dial is a still frame when killed (same as reduce motion / screenshot mode). */
    fun stillDial() = kill
}
