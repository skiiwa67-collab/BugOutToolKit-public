package com.skiiwa.bugout

import android.app.Activity

/** 0.6.90 #9 (Saxon): one owner for the secure window flag. Each screen/state holds it by id (pip, vault, history);
 *  it is cleared only when the last hold is released, so leaving PiP with the Vault open keeps the Vault secure. */
class SecureCount { private val ids = LinkedHashSet<String>()
    @Synchronized fun hold(id: String): Boolean { val first = ids.isEmpty(); ids += id; return first }
    /** True when this release dropped the count to zero (the only time the flag may be cleared). */
    @Synchronized fun release(id: String): Boolean = ids.remove(id) && ids.isEmpty()
    @Synchronized fun count() = ids.size
    @Synchronized fun has(id: String) = id in ids
}

object SecureHold {
    const val PIP = "pip"; const val VAULT = "vault"; const val HISTORY = "history"
    val c = SecureCount()
    /** Vault or History open: never auto-enter PiP (PiP would show them in a small, unlocked window). */
    val sensitive get() = c.has(VAULT) || c.has(HISTORY)
    // 0.6.94: holds only record state; ShotPolicy.apply is the one place that sets or clears the flag (a live Vault/History hold always wins).
    fun hold(a: Activity, id: String) { c.hold(id); ShotPolicy.apply(a); if (id != PIP) Pip.update(a) }
    fun release(a: Activity, id: String) { c.release(id); ShotPolicy.apply(a); if (id != PIP) Pip.update(a) }
    /** onCreate/onResume: a recreated window starts without the flag; recompute it from the live holds + current screen. */
    fun reapply(a: Activity) = ShotPolicy.apply(a)
}
