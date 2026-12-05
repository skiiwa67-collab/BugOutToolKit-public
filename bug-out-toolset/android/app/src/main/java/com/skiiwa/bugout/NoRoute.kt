package com.skiiwa.bugout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 0.6.58 no-route sheet (Da Vinci + Saxon final; Chris 8:26 add-ons). Every offered option has ACTUALLY routed (offline engine,
 * offline data: saved places + bundled hotspots); anything that can't work is left out, never invented. Choosing an option goes
 * through the normal pin / mode / retry path (Helios b) so newest-result-wins and the new-destination clear still apply.
 */
object NoRoute {
    enum class Reason { NO_ROAD, OFFLINE, NO_DATA, UNKNOWN, OFF_MAP, AVOIDED, TIMEOUT }   // vc114 E4: OFF_MAP (171) / AVOIDED (442 with excludes)
    const val MAX_KM = 3.2187   // 2 mi: no road within 2 mi = no road option
    const val MAX_NEARBY = 3
    data class Spot(val name: String, val at: LatLon, val kmFromDest: Double)
    data class Options(val reason: Reason, val altMode: TravelMode?, val road: Spot?, val intersection: Spot?, val nearby: List<Spot>)
    fun reason(engineLoaded: Boolean, hasStart: Boolean, why: RouteErr.Kind? = null, tilesMissing: Boolean = Routing137.tilesMissing()) = when { !engineLoaded -> if (tilesMissing) Reason.NO_DATA else Reason.OFFLINE   // vc137: say WHY
        why == RouteErr.Kind.OFF_MAP -> Reason.OFF_MAP; why == RouteErr.Kind.AVOIDED -> Reason.AVOIDED; why == RouteErr.Kind.TIMEOUT -> Reason.TIMEOUT; hasStart -> Reason.NO_ROAD; else -> Reason.UNKNOWN }
    /** One subtitle map for the sheet and the pin notice (was duplicated). */
    fun subRes(r: Reason?) = when (r) { Reason.NO_ROAD -> R.string.noroute_sub_noroad; Reason.OFFLINE -> R.string.noroute_sub_offline; Reason.NO_DATA -> R.string.noroute_sub_nodata
        Reason.OFF_MAP -> R.string.noroute_sub_offmap; Reason.AVOIDED -> R.string.noroute_sub_avoided; Reason.TIMEOUT -> R.string.noroute_sub_timeout; else -> R.string.noroute_sub_default }
    fun ring(d: LatLon): List<LatLon> = listOf(0.05, 0.1, 0.2, 0.4, 0.8, 1.6, MAX_KM).flatMap { km -> (0 until 8).map { i -> offset(d, km, i * 45.0) } }
    fun offset(p: LatLon, km: Double, brgDeg: Double): LatLon { val b = Math.toRadians(brgDeg); val dLat = km / 111.32 * Math.cos(b)
        val dLng = km / (111.32 * Math.cos(Math.toRadians(p.lat))) * Math.sin(b); return LatLon(p.lat + dLat, p.lng + dLng) }
    /** The final turn of a road route = a real intersection (maneuvers happen at intersections). */
    fun lastIntersection(r: RoadRoute): LatLon? { if (!RoadOnly.isRoad(r) || r.steps.size < 3) return null
        return Nav.pointAtKm(r, Nav.startKm(r, r.steps.size - 2)) }
    fun plan(engine: RoadEngine, start: LatLon?, dest: LatLon, mode: TravelMode, ex: List<Hazard>, candidates: List<Pair<String, LatLon>>, engineLoaded: Boolean, why: RouteErr.Kind? = null): Options {
        val reason = reason(engineLoaded, start != null, why)
        if (start == null || !engineLoaded) return Options(reason, null, null, null, emptyList())
        fun road(to: LatLon, m: TravelMode = mode) = runCatching { engine.route(RouteReq(listOf(start, to), m, ex)) }.getOrNull()?.takeIf { RoadOnly.isRoad(it) }
        val alt = if (mode == TravelMode.FOOT) TravelMode.ENGINE else TravelMode.FOOT
        val altOk = road(dest, alt) != null
        val ring = ring(dest)
        val secs = runCatching { engine.matrix(listOf(start), ring, mode, ex) }.getOrNull()?.firstOrNull()
        var roadSpot: Spot? = null; var inter: Spot? = null
        if (secs != null) ring.indices.filter { secs.getOrNull(it) != null }.sortedBy { haversineKm(ring[it], dest) }.take(4).firstNotNullOfOrNull { i -> road(ring[i]) }?.let { r ->
            val end = r.path.last(); val k = haversineKm(end, dest)
            if (k <= MAX_KM) { roadSpot = Spot("road", end, k)
                lastIntersection(r)?.let { x -> val kx = haversineKm(x, dest); if (kx <= MAX_KM && haversineKm(x, end) > 0.02) inter = Spot("intersection", x, kx) } } }
        val near = candidates.map { (n, at) -> Spot(n, at, haversineKm(at, dest)) }.filter { it.kmFromDest in 0.02..MAX_KM }.sortedBy { it.kmFromDest }.distinctBy { it.name }.take(8)
        val nsecs = if (near.isEmpty()) null else runCatching { engine.matrix(listOf(start), near.map { it.at }, mode, ex) }.getOrNull()?.firstOrNull()
        val nearby = if (nsecs == null) emptyList() else near.filterIndexed { i, _ -> nsecs.getOrNull(i) != null }.take(MAX_NEARBY).filter { road(it.at) != null }
        return Options(reason, alt.takeIf { altOk }, roadSpot, inter, nearby)
    }
}

@Composable fun NoRouteSheet(o: NoRoute.Options?, mode: TravelMode, canKeepLast: Boolean, onRetry: () -> Unit, onKeepLast: () -> Unit, onMode: (TravelMode) -> Unit,
                             onGo: (String, LatLon) -> Unit, onPick: () -> Unit, onCancel: () -> Unit,
                             blocked: List<String> = emptyList(), onAnyway: () -> Unit = {}) {   // vc114 MF3: a lethal area at the pin / start is named, never dropped silently
    BackHandler(onBack = onCancel)
    if (MeshSettings128.xferOpen) androidx.compose.ui.window.Dialog({ MeshSettings128.xferOpen = false }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) { XferScreen128 { MeshSettings128.xferOpen = false } }
    val ink = TC.ink; val muted = TC.ink2; val lav = TC.accent; val div = TC.rule   // 0.6.59 themed
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onCancel).testTag("noroute:scrim"), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).background(TC.panel, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .clickable(enabled = false) {}.navigationBarsPadding().testTag("noroute:sheet")) {
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(36.dp, 4.dp).background(Color(0xFF8A8D96), RoundedCornerShape(2.dp))) }
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("⚠", color = Color(0xFFE69F00), fontSize = 18.sp); Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.noroute_title), color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            Text(stringResource(NoRoute.subRes(o?.reason)),
                color = muted, fontSize = 18.sp, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp))
                // 0.6.60 (Ada #10): monochrome theme-coloured glyphs; optional second line (distance) so names don't truncate.
                @Composable fun Row64(icon: String, label: String, tag: String, sub: String? = null, f: () -> Unit) { Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = f).padding(horizontal = 20.dp, vertical = 8.dp).testTag(tag),
                    verticalAlignment = Alignment.CenterVertically) { Text(icon, color = lav, fontSize = 20.sp, modifier = Modifier.width(36.dp))
                    Column { Text(label, color = ink, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis); sub?.let { Text(it, color = muted, fontSize = 18.sp, maxLines = 1) } } }
                    HorizontalDivider(thickness = 1.dp, color = div) }
            // 0.6.61 (#7): options + full Nearby rows scroll; "Pick a spot nearby" and Cancel are pinned below, never hidden.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).testTag("noroute:scroll")) {
                if (blocked.isNotEmpty()) { Text(Exclude.blockText(blocked), color = ink, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp).testTag("noroute:blocked"))
                    Row64("⚠", Exclude.ANYWAY, "noroute:anyway", f = onAnyway) }
                if (o?.reason == NoRoute.Reason.NO_DATA) Row64("⇩", stringResource(R.string.noroute_getdata), "noroute:getdata") { MeshSettings128.xferOpen = true }   // vc137: the one real action
                Row64("↻", stringResource(R.string.noroute_retry), "noroute:retry", f = onRetry)
                if (canKeepLast) Row64("⤺", stringResource(R.string.noroute_keep), "noroute:keep", f = onKeepLast)
                o?.altMode?.let { m -> Row64(if (m == TravelMode.FOOT) "⇢" else "⇉", stringResource(if (m == TravelMode.FOOT) R.string.noroute_walk else R.string.noroute_drive), "noroute:mode") { onMode(m) } }
                o?.road?.let { s -> Row64("⛙", stringResource(R.string.noroute_road), "noroute:road") { onGo("Nearest road", s.at) } }
                o?.intersection?.let { s -> Row64("✚", stringResource(R.string.noroute_intersection), "noroute:intersection") { onGo("Nearest intersection", s.at) } }
                if (!o?.nearby.isNullOrEmpty()) { Text(stringResource(R.string.noroute_nearby), color = muted, fontSize = 16.sp, modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 2.dp))
                    o!!.nearby.forEachIndexed { i, s -> Row64("◉", s.name, "noroute:near:$i", stringResource(R.string.noroute_dist_from_dest, Us.dist(s.kmFromDest))) { onGo(s.name, s.at) } } }
            }
            HorizontalDivider(thickness = 1.dp, color = div)
            Row64("⌖", stringResource(R.string.noroute_pick), "noroute:pick", f = onPick)
            TextButton(onCancel, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("noroute:cancel")) { Text(stringResource(R.string.noroute_cancel), color = lav, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
