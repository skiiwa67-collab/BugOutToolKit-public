package com.skiiwa.bugout

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** DEBUG SOURCE SET ONLY (PiP v1 debug hook + Sentinel addendum 2:12 AM). Release compiles src/release/.../PipHooks.kt (no-op).
 *  - "Enter PiP now" (Settings > Developer) and the adb broadcast <applicationId>.debug.ENTER_PIP (receiver protected by DUMP).
 *  - "Allow gate screenshots": OFF at every app start, in memory only, never written anywhere. While on, an amber
 *    "SCREENSHOTS ON" badge (16sp, #E69F00) shows. Gate shots use the labeled debug location source (ShotOverride public spot). */
object PipHooks {
    const val KEY = "allowGateShots"
    const val BADGE = "SCREENSHOTS ON"
    var allowShots by mutableStateOf(false); private set
    private var act: java.lang.ref.WeakReference<Activity>? = null
    fun attach(a: Activity) { act = java.lang.ref.WeakReference(a) }
    /** 0.6.96 (Sentinel fix 1): never touches the window flag itself; ShotPolicy.decide() is the only place that does, and a
     *  Vault/History screen or hold always wins over this toggle. */
    fun setAllow(a: Activity?, on: Boolean) { allowShots = on; val w = a ?: act?.get() ?: return
        if (!on && PipFeed.inPip) SecureHold.c.hold(SecureHold.PIP); SecureHold.reapply(w) }
    fun onMode(a: Activity, inPip: Boolean) { if (inPip && allowShots) ShotPolicy.apply(a) }
    /** Enter PiP if the nav activity is in the foreground with an active trip; otherwise log why. */
    fun enterNow(why: String): String { val a = act?.get() ?: return "no activity".also { BLog.i("BugOutPip") { "debug enter: $it" } }
        val fg = (a as? androidx.lifecycle.LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) == true
        val r = when { !fg -> "not in foreground"; !PipFeed.active -> "Start a trip first"; !Pip.supported(a) -> "PiP not supported"; else -> if (Pip.enter(a, why)) "ok" else "enter failed" }
        BLog.i("BugOutPip") { "debug enter ($why): $r" }; return r }
    /** 0.6.91 #3 (Da Vinci): 4dp bottom margin inside the PiP bounds. */
    const val BADGE_BOTTOM_DP = 4
    @Composable fun Badge(m: Modifier = Modifier) { if (allowShots) Text(BADGE, color = Color(0xFFE69F00), fontSize = 16.sp, fontWeight = FontWeight.Bold,
        modifier = m.padding(bottom = BADGE_BOTTOM_DP.dp).background(Color(0xCC000000), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp).testTag("pip:shotsOn")) }
    @Composable fun DevRows() { val a = LocalContext.current as? Activity
        TextButton({ enterNow("menu") }, Modifier.heightIn(min = 48.dp), enabled = PipFeed.active) { Text(if (PipFeed.active) "Enter PiP now" else "Start a trip first", fontSize = 18.sp) }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) { Text("Allow gate screenshots", fontSize = 18.sp, modifier = Modifier.weight(1f))
            Switch(allowShots, { setAllow(a, it) }) } }
}

/** adb-only: exported but protected by android.permission.DUMP (adb shell holds it; third-party apps can't). Declared only in src/debug. */
class PipDebugReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { android.os.Handler(android.os.Looper.getMainLooper()).post {
        if (i.hasExtra(PipHooks.KEY)) PipHooks.setAllow(null, i.getBooleanExtra(PipHooks.KEY, false))
        if (i.action?.endsWith(".debug.ENTER_PIP") == true) PipHooks.enterNow("adb") } } }
