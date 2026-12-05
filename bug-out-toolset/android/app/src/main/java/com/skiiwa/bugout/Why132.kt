package com.skiiwa.bugout

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * vc132 (4d001cf3; Saxon gate on disk): the reroute "Why?" prompt is a compact 48dp pill at the left edge under the banner.
 *  - Shows once per reroute, 10 min cooldown between pills; auto-dismisses after 12s (20s with TalkBack) and when the next turn is < 0.3 mi.
 *  - Alerts take precedence (no pill while an alert is up). Answering is optional, no nag; a dismiss = no re-show for that reroute.
 *  - Answers stay on the device (Why126 log: time, road, answer) and are never logged with coordinates.
 */
object Why132 {
    const val SHOW_MS = 12_000L; const val SHOW_A11Y_MS = 20_000L; const val COOLDOWN_MS = 10 * 60_000L; const val NEAR_KM = 0.3 * 1.609344
    const val PILL_DP = 48; const val LABEL = "Why the new route?"
    /** The reroute currently offered (id increments per reroute); null = none. */
    var reroute by mutableStateOf<Int?>(null); private set
    /** vc133 (Skippy 6): monotonic clock, immune to NTP / timezone / manual clock changes. Swappable for JVM tests. */
    var clock: () -> Long = { runCatching { android.os.SystemClock.elapsedRealtime() }.getOrElse { System.nanoTime() / 1_000_000 } }
    private var nextId = 0; private var shownAt = 0L; private var lastShown = Long.MIN_VALUE / 2; private var counted = false; private val done = HashSet<Int>()
    /** The live km to the next maneuver (set by the banner each frame it draws). */
    var nextKm by mutableStateOf<Double?>(null)
    @Synchronized fun onReroute(now: Long) { val id = ++nextId
        if (now - lastShown >= COOLDOWN_MS) { reroute = id; shownAt = now; counted = false } }
    /** true while the pill may show. No Compose-state writes (Skippy 5); the 10-min cooldown starts only once the pill was really
     *  visible (vc133: a pill suppressed under 0.3 mi or by an alert never starts the cooldown). */
    @Synchronized fun visible(now: Long, a11y: Boolean, alert: Boolean, km: Double?): Boolean { val id = reroute ?: return false
        if (id in done || alert || (km != null && km < NEAR_KM) || now - shownAt >= (if (a11y) SHOW_A11Y_MS else SHOW_MS)) return false
        if (!counted) { counted = true; lastShown = shownAt }
        return true }
    /** Called from the pill's ticker (not composition): expire the offer when it timed out or the next turn is under 0.3 mi. */
    @Synchronized fun tick(now: Long, a11y: Boolean, km: Double?) { reroute ?: return
        if ((km != null && km < NEAR_KM) || now - shownAt >= (if (a11y) SHOW_A11Y_MS else SHOW_MS)) dismiss() }
    @Synchronized fun dismiss() { reroute?.let { done += it }; reroute = null }
    /** vc133 (Skippy 5): one answer per reroute, checked under the lock, so a double tap never writes two lines. */
    @Synchronized fun answer(c: Context?, a: String, now: Long = System.currentTimeMillis()): Boolean { val id = reroute ?: return false
        if (id in done) return false
        done += id; Why126.answer(c, a, now); dismiss(); return true }
    /** The private log line never carries a coordinate (no lat/lng, no "12.3456,-97.1234" pairs). */
    private val COORD = Regex("""-?\d{1,3}\.\d{3,}""")
    fun hasCoord(line: String) = COORD.containsMatchIn(line)
    /** vc133 (Skippy 4): called from endNav (End and arrival) so nothing carries into the next trip. */
    @Synchronized fun reset() { reroute = null; nextId = 0; shownAt = 0L; lastShown = Long.MIN_VALUE / 2; counted = false; done.clear(); nextKm = null }
}

/** v1-e: weather chip placement in the right column, below zoom − (rail) and above the ETA card, >= 8dp clear, <= 72dp wide. */
object WxPlace132 {
    const val GAP_DP = 8f; const val MAX_W_DP = 72f; const val H_DP = 48f; const val ICON_ONLY_W_DP = 56f
    enum class Mode { RIGHT, RIGHT_ICON, STACK, HIDDEN }
    data class Spot(val mode: Mode, val topDp: Float)
    /** [railBottom]/[etaTop] in dp from the overlay top (null = not on screen); [pillBottom] the pill's bottom (null = no pill); [fullW] label width. */
    fun place(railBottom: Float?, etaTop: Float?, screenH: Float, fullW: Float, pillBottom: Float?, bannerBottom: Float): Spot {
        if (railBottom != null) { val top = railBottom + GAP_DP; val limit = (etaTop ?: screenH) - GAP_DP
            return if (limit - top >= H_DP) Spot(if (fullW <= MAX_W_DP) Mode.RIGHT else Mode.RIGHT_ICON, top) else Spot(Mode.HIDDEN, 0f) }
        return Spot(Mode.STACK, (pillBottom ?: bannerBottom) + GAP_DP) }   // can't move: stacked under the pill, never overlapping
}

@Composable fun WhyPill132(topDp: Float, modifier: Modifier = Modifier, onBottom: (Float) -> Unit = {}) {
    val c = LocalContext.current; var now by remember { mutableLongStateOf(Why132.clock()) }
    val a11y = remember { (c.getSystemService(Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)?.isTouchExplorationEnabled == true }
    LaunchedEffect(Why132.reroute) { while (Why132.reroute != null) { kotlinx.coroutines.delay(500); now = Why132.clock(); Why132.tick(now, a11y, Why132.nextKm) } }
    val alert = Weather127.last?.let { Weather127.alertAhead(it) } == true || KeepOut.rects.containsKey("notices")
    if (!Why126.ask || !Why132.visible(now, a11y, alert, Why132.nextKm)) { SideEffect { onBottom(-1f) }; return }
    var open by remember(Why132.reroute) { mutableStateOf(false) }; val d = LocalDensity.current.density
    Column(modifier.padding(start = 8.dp, top = topDp.dp).widthIn(max = 320.dp).onGloballyPositioned { onBottom(it.boundsInRoot().bottom / d) }) {
        Row(Modifier.heightIn(min = Why132.PILL_DP.dp).background(TC.panel, RoundedCornerShape(24.dp)).testTag("nav:whyPill"), verticalAlignment = Alignment.CenterVertically) {
            Text(Why132.LABEL, color = TC.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { open = !open }.padding(start = 14.dp, end = 6.dp))
            Box(Modifier.size(48.dp).clickable { Why132.dismiss() }.semantics { contentDescription = "Dismiss" }.testTag("why:dismiss"), contentAlignment = Alignment.Center) { Text("✕", color = TC.ink, fontSize = 18.sp) } }
        if (open) Column(Modifier.padding(top = 4.dp).background(TC.panel, RoundedCornerShape(16.dp)).padding(8.dp)) {
            Why126.CHIPS.forEach { a -> OutlinedButton({ Why132.answer(c, a) }, Modifier.heightIn(min = 48.dp).testTag("why:$a")) { Text(a, fontSize = 16.sp, color = TC.ink) } } } } }
