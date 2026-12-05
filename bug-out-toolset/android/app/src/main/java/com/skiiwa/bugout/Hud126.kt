package com.skiiwa.bugout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect

/** vc126b HUD-vanish fix (Chris Oct 31): the portrait cluster/ETA are lifted above EndAnchor.live.barTopPx. Only the arrival bar
 *  (portrait) or the slim bar (compact / PiP window) writes it, but it was cleared only when the whole bottom-bar block left, so a
 *  closed arrival bar or a PiP-window reading stayed and pushed the HUD off screen until End nav. The anchor is now valid only while
 *  a bar is actually shown, and is re-cleared on every PiP change. */
object Hud126 {
    /** True when a stored bar top may be used. */
    fun anchorValid(barShown: Boolean) = barShown
    @Composable fun BarGuard(barShown: Boolean) {
        LaunchedEffect(barShown, PipFeed.inPip) { if (!anchorValid(barShown) || PipFeed.inPip) EndAnchor.live.barTopPx = Float.NaN }
        DisposableEffect(Unit) { onDispose { EndAnchor.live.barTopPx = Float.NaN } } }
    fun line(navActive: Boolean, route: Boolean, land: Boolean, stop: String, sheet: String, pip: Boolean) =
        "hud nav=$navActive navRoute=$route land89=$land stop=$stop sheet=$sheet inPip=$pip"
    /** BugOutHud: one tagged line each time the HUD-gating inputs change (evidence for the next occurrence). */
    @Composable fun Log(navActive: Boolean, route: Boolean, land: Boolean, stop: String, sheet: String) {
        val l = line(navActive, route, land, stop, sheet, PipFeed.inPip)
        LaunchedEffect(l) { BLog.i("BugOutHud") { l + " barTop=${EndAnchor.live.barTopPx}" } } }
    /** Chris 5:46: after a long PiP only an app restart brought the HUD back. A recreated / resumed activity may never get
     *  onPictureInPictureModeChanged(false), leaving the PipFeed.inPip object flag (and the PiP-window bar anchor) stale. The live
     *  activity state wins: not in PiP now -> run the normal PiP-exit path once and drop the anchor. */
    fun stale(storedInPip: Boolean, liveInPip: Boolean) = storedInPip && !liveInPip
    fun resync(a: android.app.Activity) { val live = android.os.Build.VERSION.SDK_INT >= 24 && a.isInPictureInPictureMode
        BLog.i("BugOutHud") { "resync stored=${PipFeed.inPip} live=$live barTop=${EndAnchor.live.barTopPx}" }
        if (stale(PipFeed.inPip, live)) Pip.onMode(a, false)
        if (!live) EndAnchor.live.barTopPx = Float.NaN }
    /** A destroyed activity can never deliver the PiP exit: close the PiP state so the next activity starts with the full HUD. */
    fun onDestroy(a: android.app.Activity) { if (PipFeed.inPip) { BLog.i("BugOutHud") { "onDestroy while inPip -> exit" }; Pip.onMode(a, false) }; EndAnchor.live.barTopPx = Float.NaN }
    /** Leaving PiP: the trim level that forced the text strip is per-PiP-session, and the PiP-window bar anchor is void. */
    fun onPipMode(inPip: Boolean) { if (!inPip) { PipMap.trimLevel = 0; EndAnchor.live.barTopPx = Float.NaN } }
}
