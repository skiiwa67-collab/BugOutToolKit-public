package com.skiiwa.bugout

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * vc118 brightness slider (Da Vinci 94d2f86e + Saxon gate aaab5cea L1-L3). App-only: WindowManager.LayoutParams.screenBrightness on our
 * own window. The system brightness setting is never read or written (no write-settings permission, no system settings provider). Pure logic first (unit-tested).
 */
object Brightness {
    const val PREFS = "general"; const val KEY = "brightness"; const val LAST_KEY = "brightness_last"
    /** Stored value for Auto (B2): the window follows the system (BRIGHTNESS_OVERRIDE_NONE). */
    const val AUTO = -1f
    const val MIN = 0.05f; const val MAX = 1f
    /** L1: Auto shows a hollow thumb at the last manual value, or 50% on first run. No system read. */
    const val FIRST = 0.5f
    val TICKS = listOf(25, 50, 75); const val A11Y_STEP = 5
    const val LABEL = "Brightness"   // L3: no sun in the text (the end glyphs carry it)
    const val AUTO_TEXT = "Auto"

    fun auto(stored: Float) = stored < 0f
    fun clamp(v: Float) = v.coerceIn(MIN, MAX)
    fun pct(v: Float) = Math.round(clamp(v) * 100)
    /** B2: 5% to 100% in 1% steps from a 0..1 position along the track. */
    fun fromFraction(f: Float): Float = (5 + Math.round(f.coerceIn(0f, 1f) * 95)) / 100f
    fun fraction(v: Float) = (clamp(v) - MIN) / (MAX - MIN)
    /** AT B.1 / B.2: what goes into the window: Auto = BRIGHTNESS_OVERRIDE_NONE, otherwise never under the 0.05 floor. */
    fun window(stored: Float): Float = if (auto(stored)) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else clamp(stored)
    /** L1: where the thumb sits: the manual value, or in Auto the last manual value (50% on first run). */
    fun thumb(stored: Float, last: Float): Float = if (!auto(stored)) clamp(stored) else if (last >= MIN) clamp(last) else FIRST
    fun valueText(stored: Float) = if (auto(stored)) AUTO_TEXT else "${pct(stored)}%"
    /** B2 haptic ticks: true when a move crosses (or lands on) 25, 50 or 75 percent. */
    fun ticked(oldPct: Int, newPct: Int) = oldPct != newPct && TICKS.any { t -> (oldPct < t) != (newPct < t) }
    /** B4: one TalkBack swipe = 5%, from the thumb (so a swipe in Auto starts from the hollow thumb). */
    fun step(stored: Float, last: Float, up: Boolean): Float = clamp((pct(thumb(stored, last)) + if (up) A11Y_STEP else -A11Y_STEP) / 100f)
    fun says(stored: Float, last: Float) = "Screen brightness, " + (if (auto(stored)) AUTO_TEXT else "${pct(stored)} percent") + ". Swipe up or down to adjust."
    fun autoSays(on: Boolean) = "Auto brightness, follows phone setting, " + if (on) "on" else "off"
    /** vc139 (Skippy vc130/132 leftover): a touch tap on the dimmed slider in Auto does nothing (same as drags since vc131).
     *  Leaving Auto is the chip, or one deliberate TalkBack step (B4). */
    fun touchAllowed(stored: Float) = !auto(stored)
    fun announce(v: Float) = "Brightness ${pct(v)} percent"
    /** B3 + L2: routing blue for the track, thumb and Auto chip: #0072B2 on light skins, #56B4E9 on dark skins and Night Ops (vc116 T2 switch). */
    fun blue(surf: Long, night: Boolean): Long = if (!night && MyPins.lum(surf) > MyPins.LIGHT_LUM) 0xFF0072B2 else 0xFF56B4E9
    const val CHIP_ALPHA = 0.16f

    // ---- Android: prefs + our own window only ----
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun load(c: Context): Float = prefs(c).getFloat(KEY, AUTO).let { if (auto(it)) AUTO else clamp(it) }
    fun last(c: Context): Float = prefs(c).getFloat(LAST_KEY, AUTO)
    fun save(c: Context, stored: Float) { prefs(c).edit().putFloat(KEY, if (auto(stored)) AUTO else clamp(stored)).apply { if (!auto(stored)) putFloat(LAST_KEY, clamp(stored)) }.apply() }
    /** B2: restore on every onResume (one activity; PiP is the same window). */
    fun apply(a: Activity, stored: Float = load(a)) { val w = a.window ?: return; val lp = w.attributes; lp.screenBrightness = window(stored); w.attributes = lp }
    fun activity(c: Context): Activity? { var x: Context? = c; while (x is ContextWrapper) { if (x is Activity) return x; x = x.baseContext }; return null }
}

/** B1: first row of the Layers sheet: label + value, then Auto chip, small sun, slider, full sun (48dp targets). */
@Composable fun BrightnessRow(k: LayersSheet.Skin, modifier: Modifier = Modifier) { val ctx = LocalContext.current; val view = LocalView.current; val hap = LocalHapticFeedback.current
    val night = Themes.current?.let { ThemeMap.nightOps(it) } == true; val blue = Color(Brightness.blue(k.surf, night)); val ink = Color(k.text)
    var stored by remember { mutableFloatStateOf(Brightness.load(ctx)) }; var last by remember { mutableFloatStateOf(Brightness.last(ctx)) }
    fun set(v: Float) { val old = Brightness.pct(Brightness.thumb(stored, last)); val n = Brightness.clamp(v); stored = n; last = n
        Brightness.save(ctx, n); Brightness.activity(ctx)?.let { Brightness.apply(it, n) }
        if (Brightness.ticked(old, Brightness.pct(n))) hap.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    fun setAuto(on: Boolean) { stored = if (on) Brightness.AUTO else Brightness.thumb(Brightness.AUTO, last); Brightness.save(ctx, stored); Brightness.activity(ctx)?.let { Brightness.apply(it, stored) } }
    @Suppress("DEPRECATION") fun say(v: Float) = view.announceForAccessibility(Brightness.announce(v))
    Column(modifier.fillMaxWidth().testTag("layers:brightness")) {
        // vc126c Layers: one compact row (Auto chip, slider, value); the separate label row is gone. Behaviour and colours unchanged.
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val on = Brightness.auto(stored); val sh = RoundedCornerShape(24.dp)
            Sun(false, ink)
            Box(Modifier.weight(1f).height(48.dp).alpha(if (on) 0.38f else 1f).testTag("brightness:slider")
                .pointerInput(Unit) { val pad = 10.dp.toPx(); detectTapGestures { o -> if (!Brightness.touchAllowed(stored)) return@detectTapGestures; set(Brightness.fromFraction((o.x - pad) / (size.width - 2 * pad))); say(Brightness.clamp(stored)) } }
                .pointerInput(on) { if (on) return@pointerInput /* vc131 Skippy 7: dimmed in Auto = no drags */; val pad = 10.dp.toPx(); detectHorizontalDragGestures(onDragEnd = { say(Brightness.clamp(stored)) }) { c, _ -> c.consume(); set(Brightness.fromFraction((c.position.x - pad) / (size.width - 2 * pad))) } }
                .clearAndSetSemantics { contentDescription = Brightness.LABEL; if (on) stateDescription = "Automatic"
                    progressBarRangeInfo = ProgressBarRangeInfo(Brightness.thumb(stored, last), Brightness.MIN..Brightness.MAX, steps = 18)   // 0.95 / 19 = 5% per swipe
                    setProgress { t -> val up = t > Brightness.thumb(stored, last); set(Brightness.step(stored, last, up)); say(stored); true } }) {
                Canvas(Modifier.matchParentSize()) { val pad = 10.dp.toPx(); val y = size.height / 2; val x0 = pad; val x1 = size.width - pad; val tw = 4.dp.toPx()
                    val tx = x0 + (x1 - x0) * Brightness.fraction(Brightness.thumb(stored, last))
                    drawLine(Color(k.off), Offset(x0, y), Offset(x1, y), tw, androidx.compose.ui.graphics.StrokeCap.Round)
                    if (!on) drawLine(blue, Offset(x0, y), Offset(tx, y), tw, androidx.compose.ui.graphics.StrokeCap.Round)
                    if (on) { drawCircle(Color(k.surf), 10.dp.toPx(), Offset(tx, y)); drawCircle(blue, 9.dp.toPx(), Offset(tx, y), style = Stroke(2.dp.toPx())) }   // L1 hollow
                    else { drawCircle(blue, 10.dp.toPx(), Offset(tx, y)); drawCircle(ink, 9.5.dp.toPx(), Offset(tx, y), style = Stroke(1.dp.toPx())) } } }
            Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).then(if (on) Modifier.background(blue.copy(alpha = Brightness.CHIP_ALPHA), sh).border(1.dp, blue, sh) else Modifier.border(1.dp, Color(k.off), sh))
                .clickable { setAuto(!on) }.clearAndSetSemantics { contentDescription = Brightness.autoSays(on); role = Role.Switch; onClick { setAuto(!on); true } }
                .padding(horizontal = 14.dp).testTag("brightness:auto"), contentAlignment = Alignment.Center) { Text(Brightness.AUTO_TEXT, color = ink, fontSize = 16.sp) } } } }   // vc130 §4: one line [sun] [slider] [Auto chip]; no duplicate "Auto" value text

/** B1 end glyphs: 24dp sun outline (dim end) and full sun (bright end); silent for TalkBack (L3). */
@Composable private fun Sun(full: Boolean, ink: Color) = Canvas(Modifier.size(24.dp).clearAndSetSemantics { }) { val c = Offset(size.width / 2, size.height / 2); val s = size.width
    val r = s * (if (full) 0.22f else 0.16f); if (full) drawCircle(ink, r, c) else drawCircle(ink, r, c, style = Stroke(1.5.dp.toPx()))
    val n = 8; val r0 = r + s * 0.08f; val r1 = r0 + s * (if (full) 0.14f else 0.08f)
    for (i in 0 until n) { val a = Math.toRadians(i * 360.0 / n); val dx = Math.cos(a).toFloat(); val dy = Math.sin(a).toFloat()
        drawLine(ink, Offset(c.x + dx * r0, c.y + dy * r0), Offset(c.x + dx * r1, c.y + dy * r1), 1.5.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round) } }
