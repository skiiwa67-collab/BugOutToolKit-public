package com.skiiwa.bugout

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Release: no PiP debug hook and no gate-screenshot setting. The secure window flag is owned by SecureHold (counted per
 *  pip/vault/history hold, lifted only at zero); this stub never touches it. */
object PipHooks {
    val allowShots: Boolean get() = false
    fun attach(a: Activity) {}
    fun onMode(a: Activity, inPip: Boolean) {}
    @Composable fun Badge(m: Modifier = Modifier) {}
    @Composable fun DevRows() {}
}
