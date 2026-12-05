package com.skiiwa.bugout

import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * vc130 Da Vinci Layers theme toggle v1 (9a6a98b5), Saxon gate 63d65aea.
 * One compact Day/Night button at the far right of the Theme header (cycles Auto -> Day -> Night -> Auto), theme strip moved
 * above Map type, 56dp round swatches with 12sp captions that wrap (max 2 lines, never clipped). Theme applies instantly.
 */
object LayersTheme130 {
    const val CAPTION = "Day/Night"; const val HEADER = "Theme"; const val COLLECTION = "Themes"
    const val BTN_DP = 48; const val VIS_DP = 40; const val ICON_DP = 24; const val SWATCH_DP = 56; const val GAP_DP = 4; const val PEEK_DP = 24
    const val RING_DP = 3; const val CAPTION_SP = 12   /* spec §2/§5: captions backed by accessible names; V0675 exemption list (vc131: 8sp badge removed) */
    const val NAME_W_DP = 112   /* vc131: 1.5x worst case (Razr); was 96 at 1.3x; (Skippy 5, Da Vinci UI-4): caption box wide enough that every theme word fits one line at 1.3x */
    const val FADE_MS = 150; const val SHEET_DP = 420
    /** §4 height budget (Razr portrait): handle, header, brightness, theme header, swatch strip, divider, map type, bottom pad. */
    val BUDGET = listOf("handle" to 20, "header" to 52, "brightness" to 56, "themeHeader" to 56, "swatches" to 84, "divider" to 16, "mapType" to 84, "bottom" to 24)
    fun total() = BUDGET.sumOf { it.second }
    fun next(m: DayNight126.Mode) = when (m) { DayNight126.Mode.AUTO -> DayNight126.Mode.DAY; DayNight126.Mode.DAY -> DayNight126.Mode.NIGHT; DayNight126.Mode.NIGHT -> DayNight126.Mode.AUTO }
    fun cd(m: DayNight126.Mode) = "Day/Night: " + m.label + ", tap to cycle"   /* vc131 Da Vinci UI-1 */
    fun action(m: DayNight126.Mode) = "Switch to " + next(m).label
    fun themeSays(name: String, i: Int, total: Int, sel: Boolean) = "Theme, $name, ${i + 1} of $total, " + if (sel) "selected" else "not selected"
    /** Font scale above 1.3: the sheet may grow to fit, up to 60% of the screen; never below the 420dp default. */
    fun sheetMaxDp(screenDp: Float, fontScale: Float) = if (fontScale > 1.3f) maxOf(SHEET_DP.toFloat(), screenDp * 0.6f) else SHEET_DP.toFloat()
    /** vc131: greedy word wrap of a swatch name at [widthDp] (12sp × fontScale, ~0.6em per glyph, conservative). null = some single word cannot fit (would split mid-word). */
    fun wrap(name: String, fontScale: Float, widthDp: Int = NAME_W_DP): List<String>? { val per = (widthDp / (CAPTION_SP * fontScale * 0.6f)).toInt()
        val out = mutableListOf<String>(); for (w in name.split(' ')) { if (w.length > per) return null
            if (out.isNotEmpty() && out.last().length + 1 + w.length <= per) out[out.size - 1] = out.last() + " " + w else out.add(w) }; return out }
    const val DEBOUNCE_MS = 300L   /* vc131 Skippy 1: rapid Day/Night or swatch taps restyle once, with the last value */
    fun reduceMotion(ctx: android.content.Context) = runCatching { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
}

/** §2: 48dp target, 40dp round tonal visual, 24dp glyph, 12sp "Day/Night" caption beside it. Neutral on-surface tones only. */
@Composable fun DayNightToggle130(k: LayersSheet.Skin, modifier: Modifier = Modifier) { val ctx = LocalContext.current; val hap = LocalHapticFeedback.current
    var m by remember { mutableStateOf(DayNight126.mode) }; LaunchedEffect(DayNight126.mode) { m = DayNight126.mode }; val ink = Color(k.text); val tonal = Color(k.off)
    val deb = rememberDebounce131()
    fun cycle() { val n = LayersTheme130.next(m); m = n; hap.performHapticFeedback(HapticFeedbackType.TextHandleMove); deb.post { DayNight126.set(ctx, n) } }   // vc131: UI flips now, map restyles once after 300ms
    val dnOk = DayNight137.available(Themes.current?.file)   // vc137 Razr: dark-only themes (Night Ops) have no day pair
    Column(modifier.widthIn(min = LayersTheme130.BTN_DP.dp).alpha(if (dnOk) 1f else 0.38f).clickable(enabled = dnOk) { cycle() }
        .clearAndSetSemantics { if (!dnOk) { contentDescription = DayNight137.CD_OFF; role = Role.Button; disabled() } else { contentDescription = LayersTheme130.cd(m); role = Role.Button
            onClick(LayersTheme130.action(m)) { cycle(); true } } }.testTag("layers:auto"), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(LayersTheme130.BTN_DP.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(LayersTheme130.VIS_DP.dp).background(tonal, CircleShape), contentAlignment = Alignment.Center) {
                Crossfade(m, animationSpec = if (LayersTheme130.reduceMotion(ctx)) snap() else tween(LayersTheme130.FADE_MS), label = "dn") { s -> DnGlyph130(s, ink, tonal) } } }
        Text(if (dnOk) m.label else DayNight137.CAPTION_OFF, color = Color(k.sec), fontSize = LayersTheme130.CAPTION_SP.sp, lineHeight = 14.sp, maxLines = 1, softWrap = false, modifier = Modifier.testTag("layers:dn:caption")) } }   // vc131 UI-1: 12sp mode caption under the 48dp target

@Composable private fun DnGlyph130(m: DayNight126.Mode, ink: Color, bg: Color) = Box(Modifier.size(LayersTheme130.ICON_DP.dp).testTag("layers:dn:${m.name}")) {
    Canvas(Modifier.matchParentSize()) { val c = Offset(size.width / 2, size.height / 2); val r = size.width * 0.28f; val sw = 2.dp.toPx()
        when (m) {
            DayNight126.Mode.DAY -> { drawCircle(ink, r, c, style = Stroke(sw))   // full sun, on-surface tone (no amber/yellow fill)
                for (i in 0 until 8) { val a = Math.PI * i / 4; val dx = Math.cos(a).toFloat(); val dy = Math.sin(a).toFloat()
                    drawLine(ink, Offset(c.x + dx * r * 1.35f, c.y + dy * r * 1.35f), Offset(c.x + dx * r * 1.75f, c.y + dy * r * 1.75f), sw) } }
            DayNight126.Mode.NIGHT -> { drawCircle(ink, r * 1.4f, c); drawCircle(bg, r * 1.2f, Offset(c.x + r * 0.8f, c.y - r * 0.5f)) }   // crescent
            DayNight126.Mode.AUTO -> { val o = Offset(c.x - r * 1.3f, c.y - r * 1.3f); val z = androidx.compose.ui.geometry.Size(r * 2.6f, r * 2.6f)
                drawArc(ink, 90f, 180f, true, o, z); drawArc(ink, -90f, 180f, false, o, z, style = Stroke(sw)) } } }   // half sun / half moon
}   // vc131: 8sp "A" badge removed (mode caption under the button)

/** §3: horizontal strip only; 56dp circles, 8dp gap, last swatch peeks ~24dp; selection = 3dp on-surface ring + check (not colour alone). */
@OptIn(ExperimentalLayoutApi::class) @Composable fun ThemeStrip130(themes: List<String>, theme: String, k: LayersSheet.Skin, onTheme: (String) -> Unit, swatch: (String) -> Pair<Long, Long>, modifier: Modifier = Modifier) {
    var picked by remember { mutableStateOf(theme) }; LaunchedEffect(theme) { picked = theme }; val deb = rememberDebounce131()
    val ink = Color(k.text); // vc136 item 8 (Chris, vc135 Razr): the strip only showed 3 themes and would not scroll; it now wraps so every theme is reachable via the body's vertical scroll.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(LayersTheme130.GAP_DP.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp).semantics { contentDescription = LayersTheme130.COLLECTION; collectionInfo = CollectionInfo(1, themes.size) }.testTag("layers:themes")) {
        themes.forEachIndexed { i, t -> val sel = t == picked; val (bg, ac) = swatch(t)
            Column(Modifier.width(LayersTheme130.NAME_W_DP.dp).heightIn(min = 48.dp).clickable { picked = t; deb.post { onTheme(t) } }   // ring moves now; one restyle after 300ms (vc131 Skippy 1)
                .clearAndSetSemantics { contentDescription = LayersTheme130.themeSays(t, i, themes.size, sel); selected = sel; role = Role.RadioButton; collectionItemInfo = CollectionItemInfo(0, 1, i, 1) }
                .testTag("layers:theme:$t"), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(LayersTheme130.SWATCH_DP.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.matchParentSize()) { val w = size.width; drawCircle(Color(bg)); drawLine(Color(ac), Offset(w * .2f, w * .65f), Offset(w * .8f, w * .38f), 5.dp.toPx()) }
                    if (sel) { Box(Modifier.matchParentSize().border(LayersTheme130.RING_DP.dp, ink, CircleShape))
                        Box(Modifier.size(20.dp).align(Alignment.TopEnd).background(ink, CircleShape), contentAlignment = Alignment.Center) { Text("✓", color = Color(k.surf), fontSize = LayersTheme130.CAPTION_SP.sp, lineHeight = LayersTheme130.CAPTION_SP.sp) } }
                    else Box(Modifier.matchParentSize().border(1.dp, Color(k.off), CircleShape)) }
                Text(t, color = ink, fontSize = LayersTheme130.CAPTION_SP.sp, lineHeight = 14.sp, maxLines = 2, softWrap = true, overflow = TextOverflow.Visible, textAlign = TextAlign.Center,
                    style = androidx.compose.ui.text.TextStyle(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading, hyphens = androidx.compose.ui.text.style.Hyphens.None),   // vc131: word-boundary wrap only
                    modifier = Modifier.padding(top = 4.dp).testTag("layers:themeName")) } } } }

/** vc131 Skippy 1: keeps only the last pending action and runs it after [LayersTheme130.DEBOUNCE_MS]. */
class Debounce131(private val scope: kotlinx.coroutines.CoroutineScope, private val ms: Long = LayersTheme130.DEBOUNCE_MS) {
    private var job: kotlinx.coroutines.Job? = null; private var pending: (() -> Unit)? = null
    fun post(action: () -> Unit) { job?.cancel(); pending = action; job = scope.launch { kotlinx.coroutines.delay(ms); pending = null; action() } }
    /** vc139 (Skippy leftover): the sheet closing inside the window runs the last pick now instead of dropping it. */
    fun flush() { job?.cancel(); job = null; pending?.also { pending = null }?.invoke() } }
@Composable fun rememberDebounce131(): Debounce131 { val sc = rememberCoroutineScope(); val d = remember(sc) { Debounce131(sc) }
    androidx.compose.runtime.DisposableEffect(d) { onDispose { d.flush() } }; return d }
