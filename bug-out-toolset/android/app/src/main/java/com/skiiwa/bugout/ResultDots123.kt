package com.skiiwa.bugout

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.has
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** vc123 (3/4): the result-pin map layers, camera fit/restore and the card badges (Dots123 holds the rules + state). */
object ResultDots123 {
    const val SRC = "dots123"; const val PIN = "dots123-pin"; const val LABEL = "dots123-label"
    fun img(lk: Dots123.Look, letter: Char, sel: Boolean) = "dot123-${lk.fill}-$letter-${if (sel) 1 else 0}"

    /** Above the My Places pins and the destination, under YOU (added right before the "me" source). */
    fun addLayers(s: Style, fs: Float) {
        s.addSource(GeoJsonSource(SRC, FeatureCollection.fromFeatures(emptyList<Feature>())))
        s.addLayer(SymbolLayer(PIN, SRC).withProperties(iconImage(get("img")), iconAnchor("bottom"), iconAllowOverlap(true), iconIgnorePlacement(true), symbolSortKey(get("z"))))
        s.addLayer(SymbolLayer(LABEL, SRC).withFilter(has("label")).withProperties(textFont(arrayOf("Noto Sans Regular")), textField(get("label")), textSize(Dots123.LABEL_SP * fs),
            textAnchor("left"), textOffset(arrayOf(1.4f, -1.4f)), textColor("#F2F2F2"), textHaloColor("#000000"), textHaloWidth(MyPins.LABEL_HALO_DP), textAllowOverlap(true), textIgnorePlacement(true)))   // D1: the My Places halo
    }

    /** Teardrop: round head + point, outline drawn round the whole shape (≥2dp, D-3), bold centred letter. */
    fun bitmap(lk: Dots123.Look, letter: Char, sel: Boolean, dn: Float, fs: Float): Bitmap {
        val o = Dots123.outlineDp(sel) * dn; val w = Dots123.pinDp(sel) * dn; val h = w * Dots123.TIP
        val bmp = Bitmap.createBitmap((w + 2 * o).toInt() + 2, (h + 2 * o).toInt() + 2, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val r = w / 2; val cx = o + r + 1; val cy = o + r + 1
        val p = Path().apply { addCircle(cx, cy, r, Path.Direction.CW); moveTo(cx - r * 0.72f, cy + r * 0.69f); lineTo(cx, o + h + 1); lineTo(cx + r * 0.72f, cy + r * 0.69f); close() }
        c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2 * o; strokeJoin = Paint.Join.ROUND; color = Dots123.argb(lk.outline).toInt() })
        c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Dots123.argb(lk.fill).toInt() })
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Dots123.argb(lk.letter).toInt(); textSize = Dots123.letterSp(sel) * dn * fs; textAlign = Paint.Align.CENTER; isFakeBoldText = true
            typeface = android.graphics.Typeface.DEFAULT_BOLD }
        c.drawText(letter.toString(), cx, cy - (tp.descent() + tp.ascent()) / 2, tp); return bmp }

    fun render(s: Style, dots: List<Dots123.Dot>, sel: Int, nav: Boolean, dn: Float, fs: Float) { val lk = Dots123.look(Fam119.current(), nav); val n = Dots123.labelChars(fs)
        dots.forEachIndexed { i, d -> val on = i == sel; val id = img(lk, d.letter, on); if (s.getImage(id) == null) s.addImage(id, bitmap(lk, d.letter, on, dn, fs)) }
        s.getSourceAs<GeoJsonSource>(SRC)?.setGeoJson(FeatureCollection.fromFeatures(dots.mapIndexed { i, d -> val on = i == sel
            Feature.fromGeometry(Point.fromLngLat(d.at.lng, d.at.lat)).apply { addStringProperty("img", img(lk, d.letter, on)); addNumberProperty("z", if (on) 100 else 50 - i); addNumberProperty("i", i)
                if (on) addStringProperty("label", Dots123.ellipsize(Dots123.short(d.name), n)) } })) }

    /** A pin under the tap (48dp target): its index. */
    fun hit(m: MapLibreMap, x: Float, y: Float, dn: Float): Int? { val r = Dots123.TAP_DP / 2 * dn
        return runCatching { m.queryRenderedFeatures(android.graphics.RectF(x - r, y - r * 1.6f, x + r, y + r * 0.4f), PIN).firstOrNull()?.getNumberProperty("i")?.toInt() }.getOrNull() }

    private fun MapLibreMap.own(u: org.maplibre.android.camera.CameraUpdate) { CamOwn.pending = true; animateCamera(u, Dots123.EASE_MS) }
    private fun bounds(p: List<LatLon>): LatLngBounds = if (p.size == 1) p[0].let { LatLngBounds.from(it.lat + 1e-4, it.lng + 1e-4, it.lat - 1e-4, it.lng - 1e-4) }
        else LatLngBounds.Builder().apply { p.forEach { include(LatLng(it.lat, it.lng)) } }.build()

    /** D3 fit (once per query), card-tap ease (only if off-screen), D4 Close/Back restore (D-2: never in nav, the follow resumes). */
    @Composable fun MapEffects(map: MapLibreMap?, style: Style?, view: android.view.View, me: LatLon?, nav: Boolean) { val ctx = LocalContext.current; val dn = ctx.resources.displayMetrics.density
        val fs = LocalConfiguration.current.fontScale; val pre = remember { arrayOfNulls<CameraPosition>(1) }; val f = Fam119.current()
        LaunchedEffect(nav) { Dots123.navOn = nav }
        LaunchedEffect(style, Dots123.shown, Dots123.sel, nav, f) { style?.let { runCatching { render(it, Dots123.shown, Dots123.sel, nav, dn, fs) } } }
        LaunchedEffect(map, Dots123.fitRev) { val m = map ?: return@LaunchedEffect; val d = Dots123.shown; if (d.isEmpty()) return@LaunchedEffect
            if (pre[0] == null) pre[0] = m.cameraPosition
            val loc = IntArray(2).also { view.getLocationInWindow(it) }
            val rs = KeepOut.rects.values.map { Dots123.R(it.left - loc[0], it.top - loc[1], it.right - loc[0], it.bottom - loc[1]) }
            val p = Dots123.pad(view.width, view.height, rs, dn)
            runCatching { val cp = m.getCameraForLatLngBounds(bounds(Dots123.fitPoints(d, me)), intArrayOf(p.l, p.t, p.r, p.b)) ?: return@runCatching
                m.own(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(cp).zoom(Dots123.clampZoom(cp.zoom)).bearing(0.0).tilt(0.0).build())) } }
        LaunchedEffect(map, Dots123.selRev) { val m = map ?: return@LaunchedEffect; val d = Dots123.shown.getOrNull(Dots123.sel) ?: return@LaunchedEffect; if (Dots123.selRev == 0) return@LaunchedEffect
            val ll = LatLng(d.at.lat, d.at.lng); if (runCatching { m.projection.visibleRegion.latLngBounds.contains(ll) }.getOrDefault(true)) return@LaunchedEffect
            m.own(CameraUpdateFactory.newLatLng(ll)) }
        LaunchedEffect(map, Dots123.restoreRev) { val m = map ?: return@LaunchedEffect; if (Dots123.restoreRev == 0) return@LaunchedEffect; val p = pre[0]; pre[0] = null
            if (p != null && !nav) m.own(CameraUpdateFactory.newCameraPosition(p)) }
    }
}

/** D1/D4 wiring for one search surface: new results replace the pins, a blank query removes them, leaving (Close / Back / Route) clears them. */
@Composable fun SearchDots123(q: String, hits: List<Places.Hit>?) {
    LaunchedEffect(hits) { hits?.let { h -> Dots123.show(h.map { Triple(it.place.name, it.place.at, it.meters) }) } }
    LaunchedEffect(q.isBlank()) { if (q.isBlank()) Dots123.clear() }
    DisposableEffect(Unit) { onDispose { Dots123.close() } } }

/** D2: a result card with its 24dp letter badge (same fill / letter colour, 16sp), selected = 2dp Results-accent border + double-alpha tint,
 *  scrolled into view when its pin is tapped; TalkBack "Result A, name, distance". [selectOnTap] = the whole card selects (else the badge does). */
@Composable fun ResultCard123(i: Int, h: Places.Hit, surf: Long, badgeStartDp: Int, selectOnTap: Boolean, content: @Composable BoxScope.() -> Unit) {
    val d = Dots123.shown.getOrNull(i); if (d == null) { Box(Modifier.fillMaxWidth(), content = content); return }
    val lk = Dots123.look(Fam119.current(), Dots123.navOn); val on = Dots123.sel == i; val acc = MyPins.accent(MyPins.Sec.RESULTS, surf)
    val tint = Search116.blend(Search116.raw(MyPins.Sec.RESULTS, surf), minOf(0.5, Search116.DARK_ALPHA * Dots123.SEL_ALPHA_X), surf)
    val bring = remember { BringIntoViewRequester() }; val sh = RoundedCornerShape(10.dp)
    LaunchedEffect(Dots123.pickRev) { if (Dots123.pickRev > 0 && Dots123.sel == i) runCatching { bring.bringIntoView() } }
    Box(Modifier.fillMaxWidth().bringIntoViewRequester(bring).then(if (on) Modifier.background(Color(tint), sh).border(2.dp, Color(acc), sh) else Modifier)
        .then(if (selectOnTap) Modifier.clickable { Dots123.select(i, false) } else Modifier).semantics(mergeDescendants = false) { contentDescription = Dots123.speak(d) }.testTag("result:card:${d.letter}")) {
        content()
        Box(Modifier.align(Alignment.CenterStart).padding(start = badgeStartDp.dp).size(48.dp).clickable { Dots123.select(i, false) }.testTag("result:badge:${d.letter}"), contentAlignment = Alignment.Center) {
            Box(Modifier.size(Dots123.BADGE_DP.dp).background(Color(Dots123.argb(lk.fill)), CircleShape).border(1.dp, Color(Dots123.argb(lk.outline)), CircleShape), contentAlignment = Alignment.Center) {
                Text(d.letter.toString(), color = Color(Dots123.argb(lk.letter)), fontSize = Dots123.BADGE_SP.sp, fontWeight = FontWeight.Bold, lineHeight = Dots123.BADGE_SP.sp) } } } }
