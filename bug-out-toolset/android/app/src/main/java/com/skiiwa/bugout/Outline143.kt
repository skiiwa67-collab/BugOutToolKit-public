package com.skiiwa.bugout

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.atan2

/**
 * vc143 item B: text-outline port. The decision logic is Alarm Pro's OutlinedTextRenderer, copied:
 *  - needsOutline: WCAG contrast < 4.5 (SMART_CONTRAST_THRESHOLD) => outline.
 *  - autoOutlineColor: whichever of black / white contrasts most with the TEXT colour.
 *  - stroke width: sizePx / 8, clamped 2..14 px; round join; stroke pass drawn under the fill pass.
 * BugOutToolKit change: the panel is see-through, so "background" is the panel at its Panels alpha composited
 * over BOTH the theme's darkest and lightest map-tile colour; Smart outlines if EITHER is under 4.5:1.
 * Drawn with Compose: the stroke pass via drawText(layout, drawStyle = Stroke) behind the text, plus a soft shadow.
 * Outline and its colour only: no layout, sizes or theme colours change.
 */
object Outline143 {
    enum class Mode(val label: String) { OFF("Off"), SMART("Smart"), AUTO("Always auto"), CUSTOM("Always custom") }
    const val SMART_CONTRAST_THRESHOLD = 4.5
    const val P = "outline143"
    val TILE_KEYS = listOf("bg", "bg2", "road", "road2", "water")
    val SWATCHES = listOf(0xFF000000L, 0xFFFFFFFFL, 0xFF0E1116L, 0xFF006B4FL, 0xFF7A3B1EL, 0xFFFFE082L)
    var mode by mutableStateOf(Mode.SMART)
    var custom by mutableLongStateOf(0xFF000000L)

    fun load(c: Context) { val p = c.getSharedPreferences(P, 0)
        mode = Mode.entries.firstOrNull { it.name == p.getString("mode", null) } ?: Mode.SMART; custom = p.getLong("custom", 0xFF000000L) }
    fun save(c: Context) { c.getSharedPreferences(P, 0).edit().putString("mode", mode.name).putLong("custom", custom).apply() }

    /** WCAG contrast (same formula as androidx ColorUtils.calculateContrast) on opaque colours. */
    fun cr(a: Color, b: Color): Double { val x = a.copy(alpha = 1f).luminance() + 0.05; val y = b.copy(alpha = 1f).luminance() + 0.05; return maxOf(x, y) / minOf(x, y) }
    /** Source-over: [top] at [alpha] onto an opaque [under]. */
    fun over(top: Color, alpha: Float, under: Color): Color { val a = alpha.coerceIn(0f, 1f)
        return Color(top.red * a + under.red * (1 - a), top.green * a + under.green * (1 - a), top.blue * a + under.blue * (1 - a)) }
    /** Darkest and lightest map-tile colours of a theme's colour map (falls back to black / white). */
    fun tiles(c: Map<String, String>?): Pair<Color, Color> {
        val cs = TILE_KEYS.mapNotNull { k -> c?.get(k)?.let { runCatching { Color(ThemeCheck.argb(it)) }.getOrNull() } }
        return if (cs.isEmpty()) Color.Black to Color.White else cs.minBy { it.luminance() } to cs.maxBy { it.luminance() } }
    private var tilesFor: Any? = null; private var tilesVal: Pair<Color, Color> = Color.Black to Color.White
    /** Cached per theme colour map (identity): recomputed only when the theme changes. */
    fun tiles(): Pair<Color, Color> { val c = Themes.current?.c; if (c !== tilesFor || tilesFor == null) { tilesFor = c; tilesVal = tiles(c) }; return tilesVal }
    /** vc143 (Chris 6:54): contrast results cached by (text, panel, see-through, mode, tiles, custom); never computed per frame. */
    private val cache = HashMap<List<Any>, Color?>(); @Volatile var computes = 0; private set
    fun cached(text: Color, panel: Color, alpha: Float): Color? { val m = mode; val t = tiles(); val k = listOf(text, panel, alpha, m, t, custom)
        return if (cache.containsKey(k)) cache[k] else color(text, panel, alpha, m, t, custom).also { computes++; if (cache.size > 512) cache.clear(); cache[k] = it } }

    /** Port of OutlinedTextRenderer.needsOutline, against the see-through panel over the darkest AND lightest tile. */
    fun needsOutline(text: Color, panel: Color, alpha: Float, tiles: Pair<Color, Color>): Boolean =
        listOf(tiles.first, tiles.second).any { cr(text, over(panel, alpha, it)) < SMART_CONTRAST_THRESHOLD }
    /** Port of OutlinedTextRenderer.autoOutlineColor. */
    fun autoOutlineColor(text: Color): Color = if (cr(Color.Black, text) >= cr(Color.White, text)) Color.Black else Color.White
    /** Outline colour to draw, or null for none. */
    fun color(text: Color, panel: Color, alpha: Float, m: Mode = mode, tiles: Pair<Color, Color> = tiles(), customArgb: Long = custom): Color? = when (m) {
        Mode.OFF -> null
        Mode.SMART -> if (needsOutline(text, panel, alpha, tiles)) autoOutlineColor(text) else null
        Mode.AUTO -> autoOutlineColor(text)
        Mode.CUSTOM -> Color(customArgb) }
    /** Port of the renderer's stroke width (sizePx / 8, 2..14 px). */
    fun strokePx(sizePx: Float) = (sizePx / 8f).coerceIn(2f, 14f)
    fun shadow(c: Color, px: Float) = Shadow(c.copy(alpha = 0.8f), Offset(0f, 1f), px)

    class Ol(val color: Color?, val px: Float) {
        private var layout by mutableStateOf<TextLayoutResult?>(null)
        val onLayout: (TextLayoutResult) -> Unit = { layout = it }
        val modifier: Modifier get() = if (color == null) Modifier else Modifier.drawBehind {
            layout?.let { drawText(it, color = color, drawStyle = Stroke(px, join = StrokeJoin.Round)) } }
        val style: TextStyle get() = if (color == null) TextStyle.Default else TextStyle(shadow = shadow(color, px))
    }
    @Composable fun remember(text: Color, panel: Color, alpha: Float, size: TextUnit): Ol {
        val px = with(LocalDensity.current) { strokePx(size.toPx()) }
        val c = cached(text, panel, alpha)
        return androidx.compose.runtime.remember(c, px) { Ol(c, px) } }

    /** Per-call-site opt-in shadow-only style (TextField), cached contrast. */
    @Composable fun shadowStyle(text: Color, panel: Color, alpha: Float, size: TextUnit): TextStyle { val c = cached(text, panel, alpha)
        val px = with(LocalDensity.current) { strokePx(size.toPx()) }; return if (c == null) TextStyle.Default else TextStyle(shadow = shadow(c, px)) }
    /** Trip sheet: every Text inside gets the outline colour as a tight shadow (no layout change). */
    @Composable fun Sheet(text: Color, panel: Color, alpha: Float, content: @Composable () -> Unit) {
        val c = cached(text, panel, alpha)
        if (c == null) content() else { val px = with(LocalDensity.current) { strokePx(16.sp.toPx()) }
            CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.merge(TextStyle(shadow = shadow(c, px))), content = content) } }
}

/** Settings row under the Panels slider: Off / Smart / Always auto / Always custom (+ swatches and a colour wheel). */
@Composable fun OutlineRow143(ink: Color) { val ctx = LocalContext.current; LaunchedEffect(Unit) { Outline143.load(ctx) }
    Column(Modifier.fillMaxWidth().testTag("layers:outline")) {
        Text("Text outline", color = ink, fontSize = 16.sp)
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Outline143.Mode.entries.forEach { m -> val on = Outline143.mode == m
                Box(Modifier.weight(1f).heightIn(min = 48.dp).clickable { Outline143.mode = m; Outline143.save(ctx) }.semantics { selected = on }.testTag("layers:outline:" + m.name), contentAlignment = Alignment.Center) {
                    Text(m.label, color = if (on) Color(LayersSheet.BLUE) else ink, fontSize = 16.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } } }
        if (Outline143.mode == Outline143.Mode.CUSTOM) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Outline143.SWATCHES.forEach { s -> Box(Modifier.size(32.dp).background(Color(s), CircleShape).border(2.dp, if (Outline143.custom == s) Color(LayersSheet.BLUE) else ink, CircleShape)
                .clickable { Outline143.custom = s; Outline143.save(ctx) }.semantics { contentDescription = "Outline colour" }) }
            val hues = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
            Canvas(Modifier.size(44.dp).testTag("layers:outline:wheel").pointerInput(Unit) { detectTapHue { h -> Outline143.custom = android.graphics.Color.HSVToColor(floatArrayOf(h, 1f, 1f)).toLong() and 0xFFFFFFFFL; Outline143.save(ctx) } }) {
                drawCircle(Brush.sweepGradient(hues)); drawCircle(Color(Outline143.custom), radius = size.minDimension / 5) } }
    }
}
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectTapHue(on: (Float) -> Unit) =
    detectTapGestures { p -> val d = (Math.toDegrees(atan2((p.y - size.height / 2f).toDouble(), (p.x - size.width / 2f).toDouble())).toFloat() + 360f) % 360f; on(d) }
