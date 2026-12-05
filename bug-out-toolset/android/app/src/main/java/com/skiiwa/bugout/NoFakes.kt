package com.skiiwa.bugout

/**
 * 0.6.87 no-fakes audit (Chris 2:01/2:13 AM: GATE, DON'T DELETE). Every sample/stand-in that could reach a driver runs only when
 * BOTH this is a debug build AND Demo mode is on. Release (BuildConfig.DEBUG = false) with Demo off never runs any of them.
 */
object Fakes {
    fun on(debug: Boolean = BuildConfig.DEBUG, demo: Boolean = DemoMode.on) = debug && demo
    const val HOME_UNSET = "Home not set · long-press the map, then Set Home"
    const val FAMILY_KEY_UNSET = "Family backup key: not set up yet. It appears once a family member shares their real key."
}
