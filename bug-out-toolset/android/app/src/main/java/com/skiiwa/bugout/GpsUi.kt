package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.85 Da Vinci #1/#6/r3: GPS age chip (bottom-start). Own 1 s ticker so the App screen doesn't recompose. Silent, never red. */
@Composable
fun GpsAgeChipUi(appFix: GpsFix?, modifier: Modifier = Modifier) {   // vc113 A1-MF6: the App fix (held / one-shot) is a parameter
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    if (!GpsHub.gpsOn && GpsHub.fix == null) return
    val chip = GpsAgeChip.of(GpsHub.ageMs(now).let { raw -> GpsAge.ms(appFix?.timeMs, raw, now) }.takeIf { !GpsHub.finding },
        now - GpsHub.startedAtMs, GpsHub.mode, appFix != null || GpsHub.fix != null) ?: return
    if (GpsLine.lineUp) return   // vc113 item 5: exactly one of the rose status line or this chip (v1-e-c §5.1 step 4)
    val amber = chip.tone == GpsAgeChip.Tone.AMBER
    // 0.6.89 #10 (real-nav shots): never under the speed cluster; lift above its keep-out box when they would overlap (cluster itself untouched)
    var lift by remember { mutableIntStateOf(0) }; val gapPx = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
    Text(chip.text, color = if (amber) Color.Black else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, softWrap = true,
        modifier = modifier.onGloballyPositioned { fun k(n: String) = KeepOut.rects[n]?.let { r -> androidx.compose.ui.geometry.Rect(r.left, r.top, r.right, r.bottom) }
            lift = GpsAgeChip.liftClear(it.boundsInRoot(), listOfNotNull(GpsAgeChip.clusterBox(k("speed"), k(CaveatOnce.WARN_KEY)), k("chips"), GpsChipRoom.road.value, k(MapAttr.KO_ATTRIB)), gapPx, (k("banner") ?: k("appbar"))?.bottom ?: 0f) }.offset { androidx.compose.ui.unit.IntOffset(0, -lift) }.widthIn(max = 280.dp).heightIn(min = 32.dp).background(if (amber) Color(0xFFE69F00) else Color(0xE62A2F38), RoundedCornerShape(16.dp))
            .semantics { liveRegion = LiveRegionMode.Polite }.wrapContentHeight(Alignment.CenterVertically).padding(horizontal = 10.dp, vertical = 5.dp))
}

/** 0.6.91 #1b: the nav road pill's bounds (not a map keep-out, so map labels are unchanged); the GPS age chip lifts past it. */
object GpsChipRoom { val road = androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

/** 0.6.85 Da Vinci #6 / r2: Fast / Medium (default, Recommended) / Battery Saver; 64dp rows, each with a plain sentence. User choice only. */
@Composable
fun GpsModeRows() {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        GpsMode.entries.forEach { m ->
            val sel = GpsHub.mode == m
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).selectable(sel, role = Role.RadioButton) { GpsHub.setMode(ctx, m) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                RadioButton(sel, null)
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(m.label + if (m == GpsMode.DEFAULT) " (default)" else "", color = Fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(m.sentence, color = Color.LightGray, fontSize = 16.sp) } } }
    }
}

/** 0.6.85 Da Vinci #7: ~28dp arrow (blue #56B4E9, white outline) pointing along the GPS course; drawn flat on the map.
 *  0.6.97 Y1-1: colour parameters only (Night Ops passes its youDot fill + ring); shape, size and the defaults are unchanged. */
object GpsArrow {
    fun bitmap(density: Float, fill: Int = 0xFF56B4E9.toInt(), edge: Int = android.graphics.Color.WHITE): android.graphics.Bitmap {
        val s = (28 * density).toInt().coerceAtLeast(8); val b = android.graphics.Bitmap.createBitmap(s, s, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b); val p = android.graphics.Path().apply {
            moveTo(s / 2f, s * 0.06f); lineTo(s * 0.88f, s * 0.92f); lineTo(s / 2f, s * 0.72f); lineTo(s * 0.12f, s * 0.92f); close() }
        c.drawPath(p, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = fill; style = android.graphics.Paint.Style.FILL })
        c.drawPath(p, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = edge; style = android.graphics.Paint.Style.STROKE; strokeWidth = 2 * density; strokeJoin = android.graphics.Paint.Join.ROUND })
        return b
    }
}
