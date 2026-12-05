package com.skiiwa.bugout

import android.app.Activity
import android.content.Context
import android.view.WindowManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy

/** 0.6.94 (Chris 8:05 AM, Sentinel GO-WITH-FIXES): Settings > Privacy "Allow screenshots" switch, and the ONE place that decides
 *  FLAG_SECURE for the current window. SecureHold (pip/vault/history holds) and Pip only record state and call [apply].
 *  - Off by default; a missing or corrupt saved value means off.
 *  - Allowed (flag cleared) only when the switch is on AND the window shows map/nav, drill or the PiP window.
 *  - Documents (Vault) and History are ALWAYS secure, in every build, whatever the switch says.
 *  - Only the Settings switch writes the value: nothing here reads an intent, deep link, remote config or debug override. */
object ShotPolicy {
    /** MAP covers the map, live nav and the on-map drill (all one screen); DRILL is the drill list screen. */
    enum class Kind { MAP, DRILL, PIP, VAULT, HISTORY, OTHER }
    val ALLOWABLE = setOf(Kind.MAP, Kind.DRILL, Kind.PIP)
    val ALWAYS_SECURE = setOf(Kind.VAULT, Kind.HISTORY)
    const val PREFS = "privacy"; const val KEY = "allowScreenshots"
    const val LABEL = "Allow screenshots"; const val HINT = "Screenshots allowed"
    const val SUB = "Map, navigation, drill and picture-in-picture only. Documents and History always stay blocked."

    var allowed by mutableStateOf(false); private set
    var kind = Kind.OTHER; private set

    /** Pure: true = FLAG_SECURE on. Today only PiP, Vault and History are secure; the switch can lift PiP only. */
    fun secure(allow: Boolean, kind: Kind, sensitiveHeld: Boolean): Boolean = when {
        sensitiveHeld || kind in ALWAYS_SECURE -> true
        kind == Kind.PIP -> !(allow && kind in ALLOWABLE)
        else -> false }
    /** Pure: only a real saved boolean true counts; missing, wrong type or garbage = off. */
    fun parse(raw: Any?): Boolean = raw == true
    fun kindOf(s: Screen): Kind = when (s) { Screen.MAP -> Kind.MAP; Screen.DRILL -> Kind.DRILL; Screen.VAULT -> Kind.VAULT; Screen.HISTORY -> Kind.HISTORY; else -> Kind.OTHER }
    /** Pure (0.6.96 Sentinel fix 2): in PiP the window kind is PIP, but the screen underneath still counts. Vault/History stay
     *  secure whether or not their hold exists. The debug gate-shot toggle ([PipHooks.allowShots], always false in release) can
     *  only lift PiP, and only through here, so it can never un-secure Vault or History. */
    fun decide(allow: Boolean, gateShots: Boolean, inPip: Boolean, screen: Kind, held: Boolean): Boolean {
        val k = if (inPip) Kind.PIP else screen
        return secure(allow || (gateShots && k == Kind.PIP), k, held || screen in ALWAYS_SECURE) }
    /** What the window should be right now (PiP state, live holds, current screen, switch). */
    fun decide(): Boolean = decide(allowed, PipHooks.allowShots, PipFeed.inPip || SecureHold.c.has(SecureHold.PIP), kind, SecureHold.sensitive)

    fun apply(write: (Boolean) -> Unit) = write(decide())
    /** Screen change: set before the new screen's content composes (called from App()'s body, not an effect). */
    fun onScreen(k: Kind, write: (Boolean) -> Unit) { kind = k; apply(write) }
    /** Settings switch only (see [AllowScreenshotsRow]); applies at once to the current window. */
    fun setAllowed(on: Boolean, write: (Boolean) -> Unit) { allowed = on; apply(write) }
    fun setFromSettings(ctx: Context, a: Activity?, on: Boolean) { save(ctx, on); if (a != null) setAllowed(on, win(a)) else allowed = on }

    fun apply(a: Activity) = apply(win(a))
    fun onScreen(a: Activity, k: Kind) = onScreen(k, win(a))
    fun load(ctx: Context) { allowed = runCatching { parse(ctx.getSharedPreferences(PREFS, 0).all[KEY]) }.getOrDefault(false) }
    private fun save(ctx: Context, on: Boolean) = runCatching { ctx.getSharedPreferences(PREFS, 0).edit().putBoolean(KEY, on).apply() }
    /** Writes only on a change (App() recomposes often; an unchanged flag never touches the window). */
    private fun win(a: Activity): (Boolean) -> Unit = { s -> val w = a.window; val on = (w.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        if (s && !on) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else if (!s && on) w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }

    /** Dialogs/sheets/popups are separate windows: every one shown from Vault or History sets its own FLAG_SECURE. */
    val SECURE_DIALOG = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)
    fun summary() = if (allowed) " · $HINT" else ""
}

/** Settings > Privacy row. The whole row toggles (48dp+ target). */
@Composable fun AllowScreenshotsRow() { val ctx = LocalContext.current; val a = ctx as? Activity
    fun set(on: Boolean) = ShotPolicy.setFromSettings(ctx, a, on)
    Column(Modifier.fillMaxWidth().toggleable(ShotPolicy.allowed, role = Role.Switch, onValueChange = { set(it) }).heightIn(min = 56.dp).padding(vertical = 4.dp).testTag("settings:allowShots")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ShotPolicy.LABEL, color = Fg, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Switch(ShotPolicy.allowed, null) }
        Text(ShotPolicy.SUB, color = Color.Gray, fontSize = 16.sp)
        if (ShotPolicy.allowed) Text(ShotPolicy.HINT, color = Color(0xFFE69F00), fontSize = 16.sp, modifier = Modifier.testTag("settings:shotsAllowedHint")) } }
