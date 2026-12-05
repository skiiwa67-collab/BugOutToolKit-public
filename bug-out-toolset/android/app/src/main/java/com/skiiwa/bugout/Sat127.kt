package com.skiiwa.bugout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * vc126c item 7: satellite imagery, ONLINE only (specs 7f0f9019 + 6ae126c9, gate f1d5bf2d; Saxon R-3 cleared: Legal GO + FDS CONFIRM).
 *  - US: USGS The National Map USGSImageryOnly (no key). REST tile order is {z}/{y}/{x}; raster maxzoom 16, overzoom past it (z17 404s).
 *  - Outside the US: EOX Sentinel-2 cloudless 2016 (CC BY 4.0 per cloudless.eox.at licence + FAQ; 2018+ vintages are NC and never used).
 *  - TomTom satellite stays debug-only. The offline pmtiles pack is never loaded for imagery.
 *  - Chosen by Layers › Map type. Auto-switch only in trucker mode (SEMI): 0.5 mi out, once per destination, one 400 ms crossfade,
 *    no camera/zoom/tilt change; arrival switches back; a manual Layers choice overrides until the next route.
 */
object Sat127 {
    const val US_URL = "https://basemap.nationalmap.gov/arcgis/rest/services/USGSImageryOnly/MapServer/tile/{z}/{y}/{x}"
    const val US_CREDIT = "Imagery: USDA, USGS The National Map: Orthoimagery"
    const val US_MAXZOOM = 16
    const val EOX_URL = "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless_3857/default/g/{z}/{y}/{x}.jpg"
    /** Legal's exact EOX attribution (Saxon E-1), linked to CC BY 4.0. */
    const val EOX_CREDIT = "EOxCloudless https://cloudless.eox.at by EOX IT Services GmbH (Contains modified Copernicus Sentinel data 2016 & 2017)"
    const val EOX_LICENSE_URL = "https://creativecommons.org/licenses/by/4.0/"
    const val EOX_LICENSE = "CC BY 4.0"
    const val EOX_MAXZOOM = 14
    const val FADE_MS = 400L
    const val AUTO_MI = 0.5
    enum class Src(val url: String, val credit: String, val maxZoom: Int) { USGS(US_URL, US_CREDIT, US_MAXZOOM), EOX(EOX_URL, EOX_CREDIT, EOX_MAXZOOM) }

    /** CONUS, Alaska, Hawaii, Puerto Rico boxes (coarse; border areas fall back to EOX which is also global). */
    fun inUs(p: LatLon): Boolean = (p.lat in 24.4..49.5 && p.lng in -125.0..-66.8) || (p.lat in 51.0..71.6 && p.lng in -180.0..-129.9) ||
        (p.lat in 18.8..22.4 && p.lng in -160.5..-154.6) || (p.lat in 17.8..18.6 && p.lng in -67.5..-65.2)
    fun src(at: LatLon?): Src = if (at == null || inUs(at)) Src.USGS else Src.EOX

    var on by mutableStateOf(false); private set
    var auto by mutableStateOf(false); private set
    var autoPref = true
    private var manual = false; private var firedFor: LatLon? = null

    /** Layers › Map type (manual: overrides auto until the next route). */
    fun pick(t: LayersSheet.MapType) { manual = true; auto = false; on = t == LayersSheet.MapType.SATELLITE }
    /** Called each frame; returns true when it auto-switched. */
    fun tick(trucker: Boolean, me: LatLon?, dest: LatLon?, navActive: Boolean, arrived: Boolean): Boolean {
        if (arrived && auto) { auto = false; on = false; return false }
        if (dest == null) { manual = false; firedFor = null; return false }
        if (!trucker || !autoPref || manual || !navActive || me == null || firedFor == dest) return false
        if (haversineKm(me, dest) * Us.MI_PER_KM > AUTO_MI) return false
        firedFor = dest; if (on) return false; on = true; auto = true; return true
    }
    fun newRoute() { manual = false }
    /** Crossfade opacity at elapsed ms (linear, one pass, 0..1). */
    fun fade(elapsedMs: Long) = (elapsedMs.toDouble() / FADE_MS).coerceIn(0.0, 1.0).toFloat()
}

/** Visible imagery credit while satellite is on (bottom-start, legible, near the imagery).
 * vc130: only non-USGS sources (EOX CC BY) still draw here; it sits ABOVE the measured bottom chrome (tab bar, Layers sheet, nav sheet with End) and the MapLibre logo/(i) stack, never over them (was a fixed 88dp). */
@Composable
fun SatCredit127(at: LatLon?, bottom: androidx.compose.ui.unit.Dp = MapAttr.overlayBottom()) { if (!Sat127.on) return
    val src = Sat127.src(at)
    if (!SatCredit130.onMap(src)) return   // vc133: never on the map (Chris); credit is in the pop-out only
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val lic = src == Sat127.Src.EOX
    Box(Modifier.fillMaxSize()) { Text(if (lic) src.credit + " · " + Sat127.EOX_LICENSE else src.credit, color = Color.White, fontSize = 16.sp,
        modifier = Modifier.align(Alignment.BottomStart).then(if (lic) Modifier.clickable { runCatching { uri.openUri(Sat127.EOX_LICENSE_URL) } } else Modifier).padding(start = 8.dp, end = 72.dp, bottom = bottom).background(Color(0x99000000)).padding(horizontal = 4.dp).testTag("satCredit")) } }
