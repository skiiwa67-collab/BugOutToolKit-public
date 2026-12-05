package com.skiiwa.bugout

import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import com.skiiwa.bugout.mesh.PairLog
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.*
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.*
import kotlin.math.cos
import kotlin.math.sin

// OpenFreeMap vector style (OSM data; attribution rendered by MapLibre's attribution control).
// Satellite: vc126c item 7 wires the online USGS (US) / EOX 2016 (elsewhere) base via Sat127 (no offline pack).
/** 0.6.58: dark is the app style. Debug builds only: `--ez mapLight true` loads the normal (light) style to check shields. */
/** 0.6.58: one-shot camera command (n makes repeats distinct). */
/** 0.6.64 nav-3d camera: target, zoom, pitch, bearing (heading-up). */
data class Cam3d(val at: LatLon, val zoom: Double, val pitch: Double, val bearing: Double, val padTopDp: Float = 0f, val padBottomDp: Float = 0f, val tick: Long = 0, val padStartDp: Float = 0f)   // tick: re-assert once a second (a route fit can move the camera)
data class CamCmd(val kind: Int, val at: LatLon? = null, val n: Long = System.nanoTime()) { companion object { const val FOCUS = 0; const val ZOOM_IN = 1; const val ZOOM_OUT = 2; /** 0.6.80: explicit user Fit (no button yet; Da Vinci) */ const val FIT = 3 } }
object MapStyleAsset { @Volatile var light = false; val name get() = if (light || DayNight126.day == true) "dfw-style.json" else "dfw-style-dark.json" }   // vc126c: day loads the light base; debug mapLight still forces it
const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

/** DFW demo extract (PMTiles, adb-pushed or downloaded) if present on device; else online OpenFreeMap. */
const val PMTILES_NAME = "dfw.pmtiles"
/** 0.6.40: which base map this phone can draw. Razr first install had no dfw.pmtiles and no saved online area -> roads were blank. */
enum class BaseMap { FULL_LOCAL, STARTER, ONLINE_SAVED, BUILTIN_LOW }
/** Built-in low-detail base: z0-10 cut of the DFW extract (~2.4 MB, highways/major roads/water/cities) shipped in assets. */
const val BUILTIN_BASE = "dfw-base-z10.pmtiles"
/** vc140 (Chris, ArtPad): the roads banner showed whenever base == STARTER, so the vc139 starter auto-load (starter beats a saved area in
 *  [MapTiles.pure]) kept it up even after "Saved area: map roads (complete)", and it had no close. Needed only when the phone has no full map
 *  and no saved area (or the style fell back to built-in); a close/back hides it until the map state changes. */
object RoadsBanner140 {
    const val HIDDEN_KEY = "roadsBannerHidden140"; const val CLOSE = "Hide"; const val CLOSE_TAG = "map:roadsBannerClose"; const val SAVED_PREFIX = "Saved area:"
    fun needed(base: BaseMap, hasSaved: Boolean, usingBuiltin: Boolean) = usingBuiltin || base == BaseMap.BUILTIN_LOW || (base == BaseMap.STARTER && !hasSaved)
    fun hideKey(base: BaseMap, usingBuiltin: Boolean) = base.name + if (usingBuiltin) ":fallback" else ""
    fun show(base: BaseMap, hasSaved: Boolean, usingBuiltin: Boolean, hidden: String?) = needed(base, hasSaved, usingBuiltin) && hidden != hideKey(base, usingBuiltin)
}
object MapTiles {
    fun pure(hasLocal: Boolean, hasSavedOnline: Boolean, hasStarter: Boolean = false) = when { hasLocal -> BaseMap.FULL_LOCAL; hasStarter -> BaseMap.STARTER
        hasSavedOnline -> BaseMap.ONLINE_SAVED; else -> BaseMap.BUILTIN_LOW }
    fun starterFile(ctx: android.content.Context) = java.io.File(ctx.filesDir, StarterTiles.FILE)
    fun state(ctx: android.content.Context) = pure(java.io.File(ctx.getExternalFilesDir(null), PMTILES_NAME).exists(),
        ctx.getSharedPreferences("bugout", android.content.Context.MODE_PRIVATE).getString("offline_key", null) != null, starterFile(ctx).let { it.exists() && it.length() > 0 })
    const val STARTER_SUB = "Showing starter roads from the phone that sent the app (its local area) over built-in low-detail roads."
    fun pmStyle(ctx: android.content.Context, f: java.io.File): Style.Builder = Style.Builder().fromJson(
        ThemeMap.styleJson(ctx).replace("PMTILES_URL", "file://" + f.absolutePath))
    /** Sender side: the best OFFLINE source this phone has (never online). */
    fun bestLocalSource(ctx: android.content.Context): java.io.File = java.io.File(ctx.getExternalFilesDir(null), PMTILES_NAME).takeIf { it.exists() }
        ?: starterFile(ctx).takeIf { it.exists() && it.length() > 0 } ?: builtinFile(ctx)
    /** Receiver: unzip starter-tiles.zip, merge over the built-in base -> filesDir/starter.pmtiles. Returns a status line. */
    /** 0.6.43: offline-roads status, always shown (online or not). */
    object Status {
        data class Pack(val present: Boolean, val bytes: Long, val atMs: Long?)
        data class S(val full: Pack, val starter: Pack, val builtin: Pack)
        fun of(ctx: android.content.Context): S { val f = java.io.File(ctx.getExternalFilesDir(null), PMTILES_NAME); val st = starterFile(ctx)
            val imp = ctx.getSharedPreferences("bugout", android.content.Context.MODE_PRIVATE).getLong("starterImportedMs", 0L).takeIf { it > 0 } ?: st.lastModified().takeIf { st.exists() }
            val builtinBytes = runCatching { ctx.assets.openFd(BUILTIN_BASE).use { it.length } }.getOrElse { runCatching { ctx.assets.open(BUILTIN_BASE).use { it.available().toLong() } }.getOrDefault(0L) }
            return S(Pack(f.exists(), f.length(), f.lastModified().takeIf { f.exists() }), Pack(st.exists() && st.length() > 0, st.length(), imp), Pack(builtinBytes > 0, builtinBytes, null)) }
        fun mb(b: Long) = "%.1f MB".format(b / 1_000_000.0)
        private val fmt = java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("America/Chicago") }
        fun lines(s: S): List<String> = listOf(
            "Full DFW map: " + if (s.full.present) "on this device (${mb(s.full.bytes)})" else "not on this device",
            "Starter roads: " + if (s.starter.present) "installed (${mb(s.starter.bytes)}, imported ${s.starter.atMs?.let { fmt.format(java.util.Date(it)) + " CT" } ?: "time unknown"})" else "not imported",
            "Built-in roads: " + if (s.builtin.present) "in the app (${mb(s.builtin.bytes)}, low detail)" else "missing")
        fun summary(s: S) = "Offline roads: full ${if (s.full.present) "✓" else "✗"} · starter ${if (s.starter.present) "✓" else "✗"} · built-in ${if (s.builtin.present) "✓" else "✗"}"
        const val FADE_MS = 3000L
        fun line(ctx: android.content.Context): String? = runCatching { summary(of(ctx)) }.getOrNull()
    }
    fun importStarter(ctx: android.content.Context, uri: android.net.Uri): String = runCatching {
        val tmp = java.io.File(ctx.cacheDir, "starter-in.pmtiles")
        var found = false
        ctx.contentResolver.openInputStream(uri)!!.use { ins -> java.util.zip.ZipInputStream(ins).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (e.name.endsWith(".pmtiles")) { tmp.outputStream().use { o -> StarterTiles.copyCapped(z, o) }; found = true; break } } } }
        if (!found) return "No map tiles inside that file (pick starter-tiles.zip)."
        if (!Manifest139.allows("starter.pmtiles", tmp)) { tmp.delete(); return Manifest139.REFUSED }   // vc139 Sentinel M1
        val out = java.io.File(ctx.filesDir, StarterTiles.FILE + ".new")
        StarterTiles.merge(builtinFile(ctx), tmp, out); tmp.delete()   // own cache temp only
        if (!StarterTiles.commit(out, starterFile(ctx))) return "Import failed: could not save the roads file (storage full?). Old roads kept."   // own cache temp only
        ctx.getSharedPreferences("bugout", android.content.Context.MODE_PRIVATE).edit().putLong("starterImportedMs", System.currentTimeMillis()).apply()
        "Starter roads imported (${starterFile(ctx).length() / 1000} KB)." }.getOrElse { "Import failed: ${it.javaClass.simpleName}" }
    const val BANNER = "Map roads not downloaded yet"
    const val BANNER_SUB = "Showing built-in low-detail roads (DFW major roads only)."
    const val NEARBY_SOON = "Get from a nearby phone (coming soon)"
    /** How packs could be shared later: the 75 MB dfw.pmtiles is one file, so it can go phone-to-phone like the app (Bluetooth .zip, Quick Share, Wi-Fi Direct) into this app's files folder. */
    const val SHARE_NOTE = "Map packs are single files, so a phone that has them will be able to share them like the app (Quick Share / Wi-Fi Direct). Coming soon."
    fun builtinFile(ctx: android.content.Context): java.io.File { val f = java.io.File(ctx.filesDir, BUILTIN_BASE)
        if (!f.exists() || f.length() == 0L) ctx.assets.open(BUILTIN_BASE).use { i -> java.io.FileOutputStream(f).use { o -> i.copyTo(o) } }
        return f }
    fun builtinStyle(ctx: android.content.Context): Style.Builder = Style.Builder().fromJson(
        ThemeMap.styleJson(ctx).replace("PMTILES_URL", "file://" + builtinFile(ctx).absolutePath))
}
fun styleBuilder(ctx: android.content.Context): Style.Builder {
    val f = java.io.File(ctx.getExternalFilesDir(null), PMTILES_NAME)
    if (!f.exists()) return when (MapTiles.state(ctx)) { BaseMap.STARTER -> MapTiles.pmStyle(ctx, MapTiles.starterFile(ctx))
        BaseMap.ONLINE_SAVED -> Style.Builder().fromUri(StyleSwap137.url(DayNight126.day, StyleSwap137.online(ctx), StyleSwap137.darkTheme(Themes.now()))); else -> MapTiles.builtinStyle(ctx) }
    val json = ThemeMap.styleJson(ctx).replace("PMTILES_URL", "file://" + f.absolutePath)
    return Style.Builder().fromJson(json)
}

/** 0.6.60 (Saxon sev3): auto-fit keeps pins clear of the floating controls (speed/Places chips top-right, zoom column right edge). */
object MapPad {
    const val LEFT_DP = 64f; const val CONTROLS_RIGHT_DP = 150f
    /** Extra room under the fit for the YOU/home label (~2 lines) and the cluster bubble, above the speed cluster/sheet. */
    const val LABEL_DP = 48f
    fun fitPx(density: Float, topDp: Float, bottomDp: Float): IntArray =
        intArrayOf((LEFT_DP * density).toInt(), (topDp * density).toInt(), (CONTROLS_RIGHT_DP * density).toInt(), ((bottomDp + LABEL_DP + speedClearDp(density)) * density).toInt())
    /** 0.6.61 (#9): the speed cluster's keep-out height (already +8dp each side) so MY PIN fits ≥8dp clear of the speed button. */
    fun speedClearDp(density: Float) = KeepOut.rects["speed"]?.let { it.height() / density } ?: 0f
    fun fit(pts: List<LatLon>, density: Float, topDp: Float, bottomDp: Float) = fitPx(density, topDp, bottomDp).let { (l, t, r, b) ->
        CameraUpdateFactory.newLatLngBounds(org.maplibre.android.geometry.LatLngBounds.fromLatLngs(pts.map { LatLng(it.lat, it.lng) }), l, t, r, b) }
}
/** 0.6.63: locked YOU cyan (functional-locked you_outgoing). */
const val YOU_CYAN = "#56B4E9"
private fun pt(l: LatLon) = Point.fromLngLat(l.lng, l.lat)
private fun circle(c: LatLon, km: Double): Polygon {
    val ring = (0..48).map { i -> val a = 2 * Math.PI * i / 48
        Point.fromLngLat(c.lng + km / (111.0 * cos(Math.toRadians(c.lat))) * cos(a), c.lat + km / 111.0 * sin(a)) }
    return Polygon.fromLngLats(listOf(ring))
}
private fun pointFc(l: LatLon?) = FeatureCollection.fromFeatures(listOfNotNull(l?.let { Feature.fromGeometry(pt(it)) }))
/** vc115 D: the pin point with its label as data (the label layer reads "label"). */
private fun labelFc(l: LatLon?, label: String) = FeatureCollection.fromFeatures(listOfNotNull(l?.let { Feature.fromGeometry(pt(it)).apply { addStringProperty("label", label) } }))
private fun labeledFc(l: LatLon?, label: String) = FeatureCollection.fromFeatures(listOfNotNull(l?.let { Feature.fromGeometry(pt(it)).apply { addStringProperty("label", label) } }))

/** 0.6.93 (grouping v1.2 §1b/§1d): plate size (12·fs at z13 → 16·fs at z17, capped per feature by szCap), the 13 → 13.5 fade,
 *  the width cap in ems, priority plates at 16·fs, and the "⚠ N" cluster at 16·fs. Numbers live in [HazardLabels]. */
private fun hazardSizes(s: Style, fs: Float, capDp: Float) { val H = HazardLabels
    val size = interpolate(linear(), zoom(), stop(H.SIZE_ZOOM_LO, Expression.min(literal(H.SIZE_ON_SP * fs), get("szCap"))),
        stop(H.SIZE_ZOOM_HI, Expression.min(literal(H.SIZE_FULL_SP * fs), get("szCap"))))
    val wrap = interpolate(linear(), zoom(), stop(H.SIZE_ZOOM_LO, H.maxWidthEmLo(fs, capDp)), stop(H.SIZE_ZOOM_HI, H.maxWidthEmHi(fs, capDp)))
    val fade = interpolate(linear(), zoom(), stop(H.hazLabelOnZoom, 0f), stop(H.hazLabelFullZoom, 1f))
    s.getLayer("hazard-label")?.setProperties(textSize(size), textMaxWidth(wrap), textOpacity(fade), iconOpacity(fade))
    s.getLayer("hazard-pri")?.setProperties(textSize(Expression.min(literal(H.prioritySize(fs)), get("szCap"))), textMaxWidth(H.maxWidthEmHi(fs, capDp)))
    s.getLayer("hazard-cluster")?.setProperties(textSize(H.clusterSize(fs))) }

@Composable
fun BugOutMap(repo: BugOutRepository, me: LatLon?, home: LatLon?, tier: TravelMode, suggestion: List<LatLon>?, shownHot: List<Hotspot>, familyPaths: List<Ov>, extraHazards: List<Hazard>, onFeatureMenu: (FeatureMenu) -> Unit, onLongPress: (LatLon) -> Unit, modifier: Modifier = Modifier,
              routes: List<RouteInfo> = repo.routes(), meStale: Boolean = false, hotAge: (Hotspot) -> String = { "" }, nowMs: Long = 0L,
              maxFps: Int = 60, ageOn: Boolean = false, plan: List<Ov> = emptyList(), soft: List<Hazard> = emptyList(),
              dest: Pair<LatLon, String>? = null, planPin: LatLon? = null, traffic: Boolean = false, trafficKey: String = "", onTrafficLoaded: (Long) -> Unit = {},
              nav: List<LatLon>? = null, ctxLines: List<Ov> = emptyList(), cam: CamCmd? = null, padTopDp: Float = 0f, padBottomDp: Float = 0f, padStartDp: Float = 0f, navDim: Boolean = false, cam3d: Cam3d? = null, onUserZoom3d: (Double) -> Unit = {}, browse3d: Boolean? = null,
              /** 0.6.87 alt-routes v1.2: router alternates (preview only), drawn under the main route with collision-placed callouts. */
              alts: List<AltRoutes.MapAlt> = emptyList(), altFastest: Boolean = false, altBottomDp: Float = 0f, onAltPick: (String) -> Unit = {},
              /** vc113 item 1: the route pick, hoisted (Layers › Routes drives it; null callback = map-local state). */
              routeSel: String? = null, onRouteSel: ((String?) -> Unit)? = null,
              /** vc113 item 3: dashed straight road-end -> pin tail (PinReach.tail), the MY PIN card's Navigate here (held pin only) and the gap text. */
              pinTail: List<LatLon>? = null, onPinNavigate: (() -> Unit)? = null, pinTailText: String? = null,
              /** vc115 E: every kept pin (MyPins store) drawn, clustered and tappable; [pinRevExt] bumps on store changes, [onPinSaved] on a rename here. */
              pinRevExt: Int = 0, onPinSaved: () -> Unit = {}, onPinPick: (LatLon) -> Unit = {},
              /** vc116 (a): the routed destination's title (navLabel); a plain search-result pin shows it instead of MY PIN. */
              pinTitle: String? = null) {
    @Suppress("NAME_SHADOWING") val alts = Alt120.draw(alts)   // vc120 Alt Routes: its results replace the preview alternates while shown
    val ctx = LocalContext.current
    // 0.6.93 (grouping v1.2 §1b/§1d): MapLibre ignores the font scale, so it is applied in code; the map is full width.
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current; val fs = cfg.fontScale; val mapWdp = cfg.screenWidthDp.toFloat()
    var hazList by remember { mutableStateOf<List<String>?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember { RoseTapMapView(ctx).apply { onCreate(null) } }   // 0.6.97 F53': rose taps decided before MapLibre
    var style by remember { mutableStateOf<Style?>(null) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    // 0.6.58 (Helios B6): the full style setup, kept so later style swaps (starter import, offline area) re-add routes/pins/shields.
    val onStyleRef = remember { arrayOfNulls<Style.OnStyleLoaded>(1) }
    val gate = remember { StyleGate139() }   // vc139 Skippy P2-4: every setStyle goes through one gate; a stale OnStyleLoaded is ignored
    // 0.6.59: switching theme restyles the map (same full onStyle setup, so routes/pins/shields come back).
    val themeFile = DayNight126.key(Themes.current)   // file, low-power variant or vc126c day/night mode change → restyle
    LaunchedEffect(DayNight126.mode, androidx.compose.ui.platform.LocalConfiguration.current.uiMode) { while (true) { DayNight126.tick(ctx); kotlinx.coroutines.delay(DayNight126.TICK_MS) } }   // vc126c Auto: re-evaluate every 60 s
    var styledWith by remember { mutableStateOf(themeFile) }
    LaunchedEffect(themeFile, map) { val m = map ?: return@LaunchedEffect
        if (themeFile != styledWith) { kotlinx.coroutines.delay(StyleSwap137.DEBOUNCE_MS)   // vc137 ArtPad crash: rapid Day/Night/Auto = last wins
            styledWith = themeFile; onStyleRef[0]?.let { style = null; gate.swap(m, styleBuilder(ctx), it) } } }   // drop the old Style first: effects never touch a replaced one
    // 0.6.79: the camera is the user's (MapCam.kt). Opens where it was left; no in-memory 'centered' flag, no Home fallback.
    val camVm = remember { MapCamVm.of(ctx) }
    val savedCam = remember { CamPolicy.load(ctx) }
    val camReal = remember { booleanArrayOf(camVm?.cam != null || savedCam != null) }   // false = still the neutral default (nothing to save yet)
    val camGesture = remember { booleanArrayOf(false) }; val camAuto = remember { booleanArrayOf(false) }; val camStart = remember { arrayOfNulls<LatLng>(1) }
    val pinPickNow = rememberUpdatedState(onPinPick); val pinFlyNext = remember { booleanArrayOf(false) }   // vc115 E
    val selIn = rememberUpdatedState(routeSel); val selCb = rememberUpdatedState(onRouteSel)
    var selRid by remember { RouteKey.Sel(selIn, selCb) }            // 0.6.57: selected route (rises within its own class); vc113: hoisted to MainActivity (Layers › Routes)
    var chooser by remember { mutableStateOf<List<RouteHit>?>(null) }   // 0.6.57: "Which route?" on overlapping taps
    var usingBuiltin by remember { mutableStateOf(false) }
    var base by remember { mutableStateOf(MapTiles.state(ctx)) }
    androidx.compose.runtime.SideEffect { MapLive139.onlineBase = base == BaseMap.ONLINE_SAVED && !usingBuiltin }   // vc139 item 10: 3D buildings chip
    var dlStatus by remember { mutableStateOf<String?>(null) }
    val lp by rememberUpdatedState(onLongPress)
    val meLp by rememberUpdatedState(me)   // vc113 MF3.4
    val fm by rememberUpdatedState(onFeatureMenu)
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart(); Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause(); Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs); mapView.onStart(); mapView.onResume()
        onDispose { lifecycle.removeObserver(obs); mapView.onPause(); mapView.onStop(); mapView.onDestroy() }
    }
    LaunchedEffect(Unit) {
        // 0.6.14 startup: the style JSON (assets) is read off the main thread.
        val sb = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { styleBuilder(ctx) }
        mapView.addOnSourceChangedListener { id -> if (id == "traffic") onTrafficLoaded(System.currentTimeMillis()) }   // first/refreshed tiles, not layer add
        // Raster tile loads don't always raise source-changed: also mark loaded when the map goes idle (all visible tiles rendered) with the traffic source present.
        mapView.addOnDidBecomeIdleListener { if (map?.style?.getSource("traffic") != null) onTrafficLoaded(System.currentTimeMillis()) }
        mapView.getMapAsync { m ->
            Fix126.camStart(Places.mapCam, camVm?.cam, savedCam).let { c -> m.cameraPosition = org.maplibre.android.camera.CameraPosition.Builder()
                .target(LatLng(c.lat, c.lng)).zoom(c.zoom).bearing(c.bearing).tilt(c.tilt).build()
                BLog.i("BugOutCam") { "restore src=${if (camVm?.cam != null) "session" else if (savedCam != null) "saved" else "neutral"} z=%.2f".format(c.zoom) } }
            map = m
            m.uiSettings.isAttributionEnabled = true; m.uiSettings.isLogoEnabled = true
            m.uiSettings.isCompassEnabled = false   // 0.6.84 (Da Vinci): MapLibre's top-end compass off; our 3D/2D toggle does that job
            // 0.6.54 (tinkabot): lift the © attribution + logo above the bottom tab bar so they are never hidden
            MapAttr.apply(m, ctx.resources.displayMetrics.density)
            mapView.viewTreeObserver.addOnGlobalLayoutListener { MapAttr.measure(mapView, ctx.resources.displayMetrics.density) }   // every layout pass (margins move the badges)
            m.addOnMapLongClickListener { ll -> LongPressMenu.lastYou = meLp?.let { y -> runCatching { val a = m.projection.toScreenLocation(ll); val b = m.projection.toScreenLocation(LatLng(y.lat, y.lng))
                    LongPressMenu.isYou(a.x - b.x, a.y - b.y, ctx.resources.displayMetrics.density) }.getOrNull() } == true
                lp(LatLon(ll.latitude, ll.longitude)); true }
            m.addOnMapClickListener { ll ->
                val sp = m.projection.toScreenLocation(ll); val r = 24f
                // 0.6.61: "⚠ N" hazard badge, 48dp tap target → list of the merged hazards.
                val hr = MapLabelKit.HAZARD_TAP_DP / 2 * ctx.resources.displayMetrics.density
                m.queryRenderedFeatures(android.graphics.RectF(sp.x - hr, sp.y - hr, sp.x + hr, sp.y + hr), "hazard-cluster").firstOrNull()?.let { cf ->
                    m.style?.getSourceAs<GeoJsonSource>("hazard-pts")?.getClusterLeaves(cf, 50, 0)?.features()?.mapNotNull { it.getStringProperty("label") }?.let { hazList = it }
                    return@addOnMapClickListener true }
                ResultDots123.hit(m, sp.x, sp.y, ctx.resources.displayMetrics.density)?.let { Dots123.select(it, true); return@addOnMapClickListener true }   // vc123 (3/4) D2: a result pin selects its card
                // vc115 E: a kept pin (48dp target) opens as the pin; a cluster count zooms in.
                val pr = MyPins.TAP_DP / 2 * ctx.resources.displayMetrics.density
                m.queryRenderedFeatures(android.graphics.RectF(sp.x - pr, sp.y - pr, sp.x + pr, sp.y + pr), "mypins-dot", "mypins-count", "mypins-label").firstOrNull()?.let { f ->
                    val g = f.geometry() as? org.maplibre.geojson.Point ?: return@let null; val n = f.getNumberProperty("n")?.toInt() ?: 1
                    if (n > 1) m.ownAnimate(CameraUpdateFactory.newLatLngZoom(LatLng(g.latitude(), g.longitude()), MyPins.tapZoom(m.cameraPosition.zoom)), NavSpec.ANIM_MS)
                    else { pinFlyNext[0] = true; pinPickNow.value(LatLon(g.latitude(), g.longitude())) }; true }?.let { return@addOnMapClickListener true }
                // 0.6.97 HOME v1-c-c A2-H2: the HOME leader and true dot are never tap targets (a tap there is a plain map tap).
                val clickIds = m.style?.layers?.map { it.id }?.filterNot { it in HomeTap.NO_HIT }?.toTypedArray() ?: emptyArray()
                val feats = m.queryRenderedFeatures(android.graphics.RectF(sp.x - r, sp.y - r, sp.x + r, sp.y + r), *clickIds).mapNotNull { it.properties() }
                feats.firstOrNull { it.has("fr") }?.let { android.widget.Toast.makeText(ctx, it.get("fr").asString, android.widget.Toast.LENGTH_LONG).show(); return@addOnMapClickListener true }   // 0.6.80 #4
                // 0.6.57 v2.1: route tap buffers (48 dp) never open feature menus; 1 hit selects, 2+ open "Which route?" (never auto-picks).
                FeatureMenus.match(feats.filter { !it.has("rid") }, LatLon(ll.latitude, ll.longitude))?.let { fm(it); true } ?: run {
                    val hits = m.queryRenderedFeatures(android.graphics.PointF(sp.x, sp.y), *RouteLayers.HIT_LAYERS).mapNotNull { it.properties()?.let(RouteLayers::hitOf) }.distinctBy { it.rid }
                    when { hits.size >= 2 -> { chooser = hits; true }; hits.size == 1 -> { selRid = if (selRid == hits[0].rid) null else hits[0].rid; true }
                        else -> { val had = selRid != null; selRid = null; had } } }
            }
            val onStyle = Style.OnStyleLoaded { s ->
                // 0.6.56: every route line sits under the first base-map label layer (street names on top).
                val below = s.layers.firstOrNull { it is SymbolLayer }?.id
                // 0.6.57 Da Vinci v2.1: contextual, family, then bug-out route classes (bottom to top), all under the base labels.
                RouteLayers.addImages(s, ctx.resources.displayMetrics.density)
                Shields.addImages(s, ctx.resources.displayMetrics.density)   // 0.6.58: readable I-/US shields
                RouteLayers.SOURCES.forEach { (src, cls) -> s.addSource(GeoJsonSource(src, FeatureCollection.fromFeatures(emptyList()))); RouteLayers.addClass(s, src, src, cls, below) }
                s.addSource(GeoJsonSource("hazards", FeatureCollection.fromFeatures(emptyList())))
                // 0.6.64 (DV S1-1): hazard areas back as amber fill + 2 dp outline (lethal/SOS: labelled red-orange), UNDER the route classes.
                val firstRoute = s.layers.firstOrNull { l -> RouteLayers.SOURCES.any { (src, _) -> l.id.startsWith("$src-") } }?.id
                val hf = FillLayer("hazard-area", "hazards").withProperties(fillColor(get("color")), fillOpacity(get("a")))
                val ho = LineLayer("hazard-outline", "hazards").withProperties(lineColor(get("color")), lineWidth(HazardFill.OUTLINE_DP), lineOpacity(get("oa")))
                if (firstRoute != null) { s.addLayerBelow(hf, firstRoute); s.addLayerBelow(ho, firstRoute) } else { s.addLayer(hf); s.addLayer(ho) }
                // vc113 B3.4: "pin-tail" = the straight, dashed road-end -> pin line ("Straight line, no road"); #0072B2 3dp, dash 2:2, 1dp white casing.
                s.addSource(GeoJsonSource("pin-tail", FeatureCollection.fromFeatures(emptyList())))
                s.addLayer(LineLayer("pin-tail-casing", "pin-tail").withProperties(lineColor("#FFFFFF"), lineWidth(5f)))   // solid casing (dash units scale with width, so a dashed casing would drift)
                s.addLayer(LineLayer("pin-tail", "pin-tail").withProperties(lineColor("#0072B2"), lineWidth(3f), lineDasharray(arrayOf(2f, 2f))))
                s.addSource(GeoJsonSource("soft", FeatureCollection.fromFeatures(emptyList())))   // yellow: soft obstacle (penalty only)
                s.addLayer(FillLayer("soft-fill", "soft").withProperties(fillColor("#FBC02D"), fillOpacity(0.45f)))
                // 0.6.14: hotspots are clustered (and hidden by default behind Layers → Hazards/POIs).
                s.addSource(GeoJsonSource("hot", FeatureCollection.fromFeatures(emptyList()), GeoJsonOptions().withCluster(true).withClusterRadius(45).withClusterMaxZoom(13)))
                s.addLayer(CircleLayer("hot-cluster", "hot").withProperties(circleColor("#37474F"), circleRadius(13f), circleOpacity(0.85f),
                    circleStrokeColor("#B0BEC5"), circleStrokeWidth(1f)).withFilter(has("point_count")))
                s.addLayer(SymbolLayer("hot-cluster-n", "hot").withProperties(textFont(arrayOf("Noto Sans Regular")), textField(toString(get("point_count"))),
                    textSize(11f), textColor("#FFFFFF"), textAllowOverlap(true), textIgnorePlacement(true)).withFilter(has("point_count")))
                s.addLayer(CircleLayer("hot-dot", "hot").withProperties(circleColor(get("color")),
                    circleRadius(interpolate(linear(), zoom(), stop(8, 2f), stop(14, 7f))),
                    circleOpacity(switchCase(get("reach"), literal(0.95f), literal(0.15f))),
                    circleStrokeColor("#FFFFFF"), circleStrokeWidth(0.5f)).withFilter(not(has("point_count"))).apply { maxZoom = 13f })
                // Zoomed in: category icons (placeholder vectors; Da Vinci v3 art swaps in here).
                SampleFamily.members.forEach { m -> listOf(false, true).forEach { cant -> s.addImage(Icons.avatarKey(m, cant), Outline.keyline(Icons.avatar(ctx, m, cant), ctx.resources.displayMetrics.density)) } }
                Hotspots.LABELS.keys.forEach { k -> s.addImage("cat-$k", Outline.keyline(Icons.category(ctx, k), ctx.resources.displayMetrics.density)) }
                s.addLayer(SymbolLayer("hot-icon", "hot").withProperties(iconImage(concat(literal("cat-"), get("cat"))), iconSize(0.55f),
                    iconAllowOverlap(true), iconOpacity(switchCase(get("reach"), literal(1f), literal(0.3f)))).withFilter(not(has("point_count"))).apply { minZoom = 13f })
                s.addLayer(SymbolLayer("hot-label", "hot").withProperties(textFont(arrayOf("Noto Sans Regular")), textField(get("label")), textSize(11f),
                    textOffset(arrayOf(0f, 1.2f)), textHaloColor("#FFFFFF"), textHaloWidth(1.5f),
                    textOpacity(switchCase(get("reach"), literal(1f), literal(0.3f)))).withFilter(not(has("point_count"))).apply { minZoom = 13.5f })
                s.addSource(GeoJsonSource("hazard-pts", FeatureCollection.fromFeatures(emptyList()),
                    org.maplibre.android.style.sources.GeoJsonOptions().withCluster(true).withClusterRadius(MapLabelKit.HAZARD_CLUSTER_RADIUS).withClusterMaxZoom(16)))
                // 0.6.93 (grouping v1.2 §1c): Warnings, lethal and on-route-ahead hazards, never clustered (removed from hazard-pts).
                s.addSource(GeoJsonSource("hazard-pri", FeatureCollection.fromFeatures(emptyList())))
                s.addLayer(SymbolLayer("route-label", "routes").withProperties(textFont(arrayOf("Noto Sans Regular")), textField(get("label")), textSize(11f),
                    symbolPlacement("line"), textColor("#FFFFFF"), textHaloColor("#000000"), textHaloWidth(2f)))
                s.addSource(GeoJsonSource("items", FeatureCollection.fromFeatures((if (Fakes.on()) repo.items() else emptyList()).map { Feature.fromGeometry(pt(it.at)) }),
                    GeoJsonOptions().withCluster(true).withClusterRadius(40).withClusterMaxZoom(18)))
                // 0.6.63 (Da Vinci SEV-2 "gold ring"): the gear-cache cluster drew as a gold ring under YOU at home. It is now a symbol that
                // collides, so the 30dp YOU clear zone (me-ko, placed first) hides it under YOU; elsewhere it shows with its count.
                s.addImage("items-c", android.graphics.Bitmap.createBitmap((36 * ctx.resources.displayMetrics.density).toInt(), (36 * ctx.resources.displayMetrics.density).toInt(), android.graphics.Bitmap.Config.ARGB_8888).also { b ->
                    val cv = android.graphics.Canvas(b); val n = b.width / 2f; val dn = ctx.resources.displayMetrics.density
                    cv.drawCircle(n, n, n - 0.5f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
                    cv.drawCircle(n, n, n - 2 * dn, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFAA00.toInt() }) })
                s.addLayer(SymbolLayer("clusters", "items").withProperties(iconImage("items-c"), textFont(arrayOf("Noto Sans Regular")), textField(toString(get("point_count"))),
                    textSize(14f), textColor("#000000"), iconAllowOverlap(false), textAllowOverlap(false), iconIgnorePlacement(false)).withFilter(has("point_count")))
                s.addLayer(CircleLayer("single", "items").withProperties(circleColor("#33CC33"), circleRadius(8f)).withFilter(not(has("point_count"))))
                s.addLayer(SymbolLayer("suggest-label", "suggest").withProperties(textFont(arrayOf("Noto Sans Regular")), textField(get("label")), symbolPlacement("line"),
                    textSize(13f), textColor("#0072B2"), textHaloColor("#FFFFFF"), textHaloWidth(2f)))
                // Disaster plan: green / yellow solid, red (3rd, least favorable) dashed.
                s.addLayer(SymbolLayer("family-pt", "family").withProperties(iconImage(get("icon")), iconSize(0.5f), iconAllowOverlap(true), iconIgnorePlacement(true),
                    textFont(arrayOf("Noto Sans Regular")), textField(get("label")), textSize(11f), textOffset(arrayOf(0f, 2.6f)), textAnchor("top"), textColor("#880E4F"),
                    textHaloColor("#FFFFFF"), textHaloWidth(2f), textAllowOverlap(true)).withFilter(eq(geometryType(), literal("Point"))))
                // 0.6.80 #4: Texas freight pack: rest stops (all modes) + low clearances (amber, z10+). Read off the main thread.
                s.addSource(GeoJsonSource("freight", FeatureCollection.fromFeatures(emptyList())))
                s.addLayer(CircleLayer("fr-rest", "freight").withProperties(circleColor("#0072B2"), circleRadius(7f), circleStrokeColor("#FFFFFF"), circleStrokeWidth(2f))
                    .withFilter(eq(get("k"), literal("rest_stop"))))
                s.addLayer(CircleLayer("fr-clr", "freight").withProperties(circleColor("#E69F00"), circleRadius(7f), circleStrokeColor("#000000"), circleStrokeWidth(1.5f))
                    .withFilter(neq(get("k"), literal("rest_stop"))).apply { minZoom = 10f })
                Thread { val f = runCatching { (FreightPack.restStops(ctx) + FreightPack.clearancePoints(ctx)).map { p -> Feature.fromGeometry(pt(p.at)).apply {
                        addStringProperty("k", p.kind); addStringProperty("fr", (listOfNotNull(p.name) + p.lines()).joinToString("\n")) } } }.getOrDefault(emptyList())
                    mapView.post { m.style?.getSourceAs<GeoJsonSource>("freight")?.setGeoJson(FeatureCollection.fromFeatures(f)) } }.start()
                // "Last updated" time at the bottom of every member photo (never faded)
                s.addLayer(SymbolLayer("family-stamp", "family").withProperties(textFont(arrayOf("Noto Sans Regular")), textField(get("stamp")), textSize(10f),
                    textColor("#FFFFFF"), textHaloColor("#000000"), textHaloWidth(3f), textOffset(arrayOf(0f, 1.25f)), textAllowOverlap(true), textIgnorePlacement(true))
                    .withFilter(eq(geometryType(), literal("Point"))))
                // Time-to-reach badge sits on the icon (top-right); red when they'd never make it.
                s.addLayer(SymbolLayer("family-badge", "family").withProperties(textFont(arrayOf("Noto Sans Regular")), textField(get("badge")), textSize(11f),
                    textColor("#FFFFFF"), textHaloColor(get("badgeColor")), textHaloWidth(4f),
                    textOffset(arrayOf(1.3f, -1.3f)), textAllowOverlap(true), textIgnorePlacement(true)).withFilter(eq(geometryType(), literal("Point"))))
                // 0.6.97 HOME v1-c-c (items 3-8): leader + true dot (only while pushed out), the 22dp square, the distance chip; per-theme colours,
                // never the locked violet. Bottom to top. All four sources are written only by homeDraw().
                HomeLayout.look(Themes.current).let { hl -> s.addImage("home-square", MapLabelKit.homeSquare(hl.fill, hl.glyph, ctx.resources.displayMetrics.density))
                    s.addSource(GeoJsonSource("home-leader", FeatureCollection.fromFeatures(emptyList())))
                    s.addLayer(LineLayer("home-leader", "home-leader").withProperties(lineColor(hl.fill), lineWidth(HomeLayout.LEADER_DP)))
                    s.addSource(GeoJsonSource("home-true", pointFc(null)))
                    s.addLayer(CircleLayer("home-true", "home-true").withProperties(circleColor(hl.fill), circleRadius(HomeLayout.TRUE_DOT_DP), circleStrokeColor(hl.glyph), circleStrokeWidth(1f)))
                    s.addSource(GeoJsonSource("home-icon", pointFc(null)))
                    s.addLayer(SymbolLayer("home-icon", "home-icon").withProperties(iconImage("home-square"), iconAnchor("center"), iconAllowOverlap(true), iconIgnorePlacement(true)))
                    s.addSource(GeoJsonSource("home-chip", pointFc(null)))
                    s.addLayer(SymbolLayer("home-label-chip", "home-chip").withProperties(iconImage("home-chip"), iconAnchor("center"), iconAllowOverlap(true), iconIgnorePlacement(true))) }
                // 0.6.16 My plans map-pin destination (long-press in pin mode to drop / move; Clear in My plans).
                s.addSource(GeoJsonSource("planpin", pointFc(null)))
                // 0.6.26 Da Vinci #10: ink teardrop (mypin-marker-v1/ic_map_my_pin.xml) anchored at its bottom tip; neutral ink-on-black label chip.
                // 0.6.61: drawn in the theme's map_pin fill + keyline (Night Ops umber, never white).
                (Themes.current?.pin ?: AppTheme.Pin("#FFFFFF", "#0B0D12")).let { pn -> s.addImage("my-pin", MapLabelKit.pin(pn.fill, pn.keyline, ctx.resources.displayMetrics.density)) }
                // vc115 E: kept pins under the active pin; single = pin glyph, 2+ within 48dp = count marker; labels only where PinLabel placed them.
                (Themes.current?.pin ?: AppTheme.Pin("#FFFFFF", "#0B0D12")).let { pn -> s.addSource(GeoJsonSource("mypins", FeatureCollection.fromFeatures(emptyList<Feature>())))
                    s.addLayer(SymbolLayer("mypins-dot", "mypins").withFilter(eq(get("n"), literal(1))).withProperties(iconImage("my-pin"), iconAnchor(MapLabels.PIN_ANCHOR), iconOffset(arrayOf(0f, MapLabels.PIN_TIP_OFFSET_PX)),
                        iconAllowOverlap(true), iconIgnorePlacement(true)))
                    s.addLayer(CircleLayer("mypins-count", "mypins").withFilter(gt(get("n"), literal(1))).withProperties(circleColor(pn.fill), circleRadius(18f), circleStrokeColor(pn.keyline), circleStrokeWidth(2f)))
                    s.addLayer(SymbolLayer("mypins-countText", "mypins").withFilter(gt(get("n"), literal(1))).withProperties(textFont(arrayOf("Noto Sans Regular")), textField(Expression.toString(get("n"))), textSize(MyPins.LABEL_SP * fs),
                        textColor(pn.keyline), textAllowOverlap(true), textIgnorePlacement(true)))
                    s.addLayer(SymbolLayer("mypins-label", "mypins").withFilter(has("label")).withProperties(textFont(arrayOf("Noto Sans Regular")), textField(get("label")), textSize(MyPins.LABEL_SP * fs),
                        textAnchor("center"), textOffset(arrayOf(0f, -3.2f)), textColor("#F2F2F2"), textHaloColor("#000000"), textHaloWidth(MyPins.LABEL_HALO_DP), textAllowOverlap(true), textIgnorePlacement(true))) }
                s.addLayer(SymbolLayer("planpin-dot", "planpin").withProperties(iconImage("my-pin"), iconAnchor(MapLabels.PIN_ANCHOR), iconOffset(arrayOf(0f, MapLabels.PIN_TIP_OFFSET_PX)),
                    iconAllowOverlap(true), iconIgnorePlacement(true)))
                s.addLayer(SymbolLayer("planpin-label", "planpin").withProperties(textFont(arrayOf("Noto Sans Regular")), textField(get("label")), textSize(MyPins.LABEL_SP * fs),   /* vc115 D: the pin's shown name, ellipsized */
                    // 0.6.61 (F3): the pin label avoids chip/button keep-outs and the 16dp edges (flips to a free side)
                    textAnchor("center"), textOffset(arrayOf(0f, -3.2f)), textColor("#F2F2F2"), textHaloColor("#000000"), textHaloWidth(MyPins.LABEL_HALO_DP), textAllowOverlap(true), textIgnorePlacement(true)))   // 0.6.95 F25: never dropped; side chosen by PinLabel in the keep-out updater
                // 0.6.97 F60d (pin notes v1 P1): 20dp camera badge on MY PIN when it has a photo (own source, so the pin and its label are unchanged).
                s.addImage("pin-photo-badge", PinTap.badge(ctx.resources.displayMetrics.density)); s.addSource(GeoJsonSource("planpin-badge", pointFc(null)))
                s.addLayer(SymbolLayer("planpin-badge", "planpin-badge").withProperties(iconImage("pin-photo-badge"), iconAnchor("center"), iconOffset(arrayOf(PinTap.BADGE_DX, PinTap.BADGE_DY)),
                    iconAllowOverlap(true), iconIgnorePlacement(true)))
                // 0.6.10 destination pin (end of the plan routes): big, labeled.
                s.addSource(GeoJsonSource("dest", FeatureCollection.fromFeatures(emptyList())))
                s.addLayer(CircleLayer("dest-ring", "dest").withProperties(circleColor("#FFFFFF"), circleRadius(17f)))
                // 0.6.14 (Da Vinci): no solid red; a small amber CLOSED tag on the pin, details live in the sheet.
                s.addLayer(CircleLayer("dest-pin", "dest").withProperties(circleColor("#1A1F27"), circleRadius(13f), circleStrokeColor("#FFB300"), circleStrokeWidth(2f)))
                s.addLayer(SymbolLayer("dest-flag", "dest").withProperties(textFont(arrayOf("Noto Sans Regular")), textField("★"), textSize(16f), textColor("#FFFFFF"),
                    textAllowOverlap(true), textIgnorePlacement(true)))
                s.addLayer(SymbolLayer("dest-label", "dest").withProperties(textFont(arrayOf("Noto Sans Regular")), textField(get("label")), textSize(11f),
                    textColor("#000000"), textHaloColor("#FFB300"), textHaloWidth(3f), textOffset(arrayOf(0f, -2.1f)), textAllowOverlap(true), textIgnorePlacement(true)))
                ResultDots123.addLayers(s, fs)   // vc123 (3/4): lettered result pins, above My Places + dest, under YOU
                s.addSource(GeoJsonSource("me", pointFc(null)))
                // 0.6.66 codex v1.8: Night Ops draws the dimmed YOU dot (halo + outer ring + fill with an amber ring), never full cyan.
                val yd = Themes.current?.youDot
                if (yd != null) { s.addLayer(CircleLayer("me-halo", "me").withProperties(circleColor(yd.halo), circleRadius(18f)))
                    s.addLayer(CircleLayer("me-outer", "me").withProperties(circleColor("rgba(0,0,0,0)"), circleRadius(15f), circleStrokeColor(yd.outer), circleStrokeWidth(3f))) }
                else s.addLayer(CircleLayer("me-halo", "me").withProperties(circleColor(YOU_CYAN), circleRadius(18f), circleOpacity(0.25f)))
                // 0.6.59 YOU keyline: flat 1dp ring outside the white 3dp ring (8 + 3 + 1).
                if (Outline.on) s.addLayer(CircleLayer("me-key", "me").withProperties(circleColor(Outline.casing()), circleRadius(8f + 3f + Outline.KEYLINE_DP)))
                s.addLayer(CircleLayer("me-dot", "me").withProperties(circleColor(yd?.fill ?: YOU_CYAN), circleRadius(8f),
                    circleStrokeColor(yd?.ring ?: "#FFFFFF"), circleStrokeWidth(yd?.ringDp ?: 3f),
                    circleOpacity(switchCase(has("brg"), literal(0f), literal(1f))), circleStrokeOpacity(switchCase(has("brg"), literal(0f), literal(1f)))))
                // 0.6.85 Da Vinci #7: moving = arrow along the GPS course (flat on the road in 3D); still = the dot. Stale = 60%.
                s.addImage("me-arrow", yd?.let { GpsArrow.bitmap(ctx.resources.displayMetrics.density, android.graphics.Color.parseColor(it.fill), android.graphics.Color.parseColor(it.ring)) }
                    ?: GpsArrow.bitmap(ctx.resources.displayMetrics.density))   // 0.6.97 Y1-1: Night Ops triangle = youDot fill + ring (2dp edge); Light/Dark unchanged
                s.addLayer(SymbolLayer("me-arrow", "me").withProperties(iconImage("me-arrow"), iconRotate(get("brg")), iconRotationAlignment("map"), iconPitchAlignment("map"),
                    iconOpacity(get("op")), iconAllowOverlap(true), iconIgnorePlacement(true)).withFilter(has("brg")))
                // 0.6.97 F59 (Chris 10:55): no YOU badge; the you-box image and me-label layer are gone. The dot, halo and arrow above are unchanged.
                val dn = ctx.resources.displayMetrics.density
                // Hazards: LOCKED amber label (functional-locked hazard_label) + ⚠ triangle; overlapping ones cluster into "⚠ N".
                // 0.6.93 (grouping v1.2 §1, Saxon S1-S3): ⚠ icon only at every zoom (24dp, no text-fit); the plate fades in at z13 and
                // grows with zoom × font scale; priority hazards (hazard-pri) are full size at every zoom. R1: every hazard symbol is
                // allow-overlap + ignore-placement, so draw order is free: all hazard layers sit below me-halo and YOU draws on top (R3/S2).
                Themes.hazardLabel.let { hl -> MapLabelKit.addBox(s, "hz-box", hl.bg, hl.border, hl.borderDp, dn)
                    s.addImage("hz-icon", MapLabelKit.hazardIcon(hl.bg, hl.border, hl.fg, hl.borderDp, dn))
                    fun plate(id: String, src: String) = SymbolLayer(id, src).withProperties(textFont(arrayOf("Noto Sans Regular")), textField(get("label")),
                        textColor(hl.fg), iconImage("hz-box"), iconTextFit("both"), iconTextFitPadding(arrayOf(2f, 5f, 2f, 5f)), textJustify("center"), textAnchor(coalesce(get("anc"), literal("center"))), textOffset(coalesce(get("off"), literal(arrayOf(0f, 0f)))),   // 0.6.95 T22: PlateEdge anchor; 0.6.96 P1: PlateYou offset
                        textAllowOverlap(true), textIgnorePlacement(true), iconAllowOverlap(true), iconIgnorePlacement(true))
                    fun mark(id: String, src: String) = SymbolLayer(id, src).withProperties(iconImage("hz-icon"), iconAllowOverlap(true), iconIgnorePlacement(true))
                    s.addLayerBelow(mark("hazard-icon", "hazard-pts").withFilter(not(has("point_count"))), "me-halo")
                    s.addLayerBelow(plate("hazard-label", "hazard-pts").withFilter(all(not(has("point_count")), neq(get("hide"), literal(true)))).apply { minZoom = HazardLabels.hazLabelOnZoom.toFloat() }, "me-halo")
                    s.addLayerBelow(SymbolLayer("hazard-cluster", "hazard-pts").withProperties(textFont(arrayOf("Noto Sans Regular")),
                        textField(concat(literal("⚠ "), toString(get("point_count")))), textSize(HazardLabels.clusterSize(fs)), textColor(hl.fg), iconImage("hz-box"), iconTextFit("both"),
                        iconTextFitPadding(arrayOf(10f, 12f, 10f, 12f)), textAllowOverlap(true), iconAllowOverlap(true)).withFilter(has("point_count")), "me-halo")
                    s.addLayerBelow(mark("hazard-pri-icon", "hazard-pri"), "me-halo")
                    s.addLayerBelow(plate("hazard-pri", "hazard-pri").withFilter(neq(get("hide"), literal(true))), "me-halo")
                    hazardSizes(s, fs, HazardLabels.capDp(mapWdp)) }
                // Keep-outs (top = placed first): YOU 30dp circle-box, then chip/button rects + 16dp edge strips (updated on camera idle).
                s.addImage("me-ko", MapLabelKit.block((2 * MapLabelKit.YOU_KEEPOUT_DP * dn).toInt(), (2 * MapLabelKit.YOU_KEEPOUT_DP * dn).toInt()))
                s.addLayer(SymbolLayer("me-ko", "me").withProperties(iconImage("me-ko"), iconAllowOverlap(true), iconIgnorePlacement(false), iconOpacity(0f)))
                s.addSource(GeoJsonSource("keepout", FeatureCollection.fromFeatures(emptyList())))
                s.addLayer(SymbolLayer("keepout", "keepout").withProperties(iconImage(get("img")), iconAllowOverlap(true), iconIgnorePlacement(false), iconOpacity(0f)))
                style = s
            }
            onStyleRef[0] = onStyle
            // 0.6.40: if the online style fails (no network), fall back to the built-in low-detail base so icons never float on blank.
            if (FrameStats.on) mapView.addOnDidFinishRenderingFrameListener { _, enc, rend -> FrameStats.add(enc, rend) }   // 0.6.59 debug timing
            mapView.addOnDidFailLoadingMapListener { err -> PairLog.add(System.currentTimeMillis(), "Map style failed (${OfflineMap137.why(err.toString()).text}); using built-in base")   // vc139 Sentinel L2: no raw MapLibre error in the UI
                if (!usingBuiltin) { usingBuiltin = true; style = null; runCatching { gate.swap(m, MapTiles.builtinStyle(ctx), onStyle) } } }
            gate.swap(m, sb, onStyle)
        }
    }
    // 0.6.13 live traffic: TomTom raster flow tiles UNDER the routes. Display only (never routing). URL holds the key: never logged.
    // 0.6.14: added once (no rebuild every 2 min), 50% under the routes, volatile (not kept in the ambient/offline cache).
    LaunchedEffect(style, traffic, trafficKey) {
        val st = style ?: return@LaunchedEffect
        val want = traffic && trafficKey.isNotEmpty()
        if (!want) { st.getLayer("traffic-layer")?.let { st.removeLayer(it) }; st.getSource("traffic")?.let { st.removeSource(it) }; return@LaunchedEffect }
        if (st.getSource("traffic") != null) return@LaunchedEffect
        val ts = org.maplibre.android.style.sources.TileSet("2.2.0", Traffic.tileUrl(trafficKey)).apply { attribution = Traffic.ATTRIBUTION }
        st.addSource(org.maplibre.android.style.sources.RasterSource("traffic", ts, 256).apply { isVolatile = true })
        st.addLayerBelow(org.maplibre.android.style.layers.RasterLayer("traffic-layer", "traffic")
            .withProperties(org.maplibre.android.style.layers.PropertyFactory.rasterOpacity(Traffic.OPACITY)), TrafficOrder127.anchor(st.layers.map { it.id to (it is SymbolLayer) }) ?: RouteLayers.LOWEST)   // vc126c item 8c: ABOVE route casing+fill, under the labels
    }
    // vc126c item 7: online satellite base (Sat127): raster under every route/overlay, one 400 ms crossfade, never the offline pack.
    val satSrc = Sat127.src(me)
    LaunchedEffect(Unit) { SatData134.load(ctx) }
    LaunchedEffect(style, Sat127.on, satSrc, SatData134.stream) {
        val st = style ?: return@LaunchedEffect
        st.getLayer("sat-layer")?.let { st.removeLayer(it) }; st.getSource("sat")?.let { st.removeSource(it) }
        if (!Sat127.on) return@LaunchedEffect
        val satPack = SatData134.pack(ctx)   // vc134 item 7: data saver Off = no online imagery; a saved pack still draws; else the vector map shows
        when (SatData134.use(SatData134.stream, satPack != null)) {
            SatData134.Use.BASE -> return@LaunchedEffect
            SatData134.Use.PACK -> st.addSource(org.maplibre.android.style.sources.RasterSource("sat", "pmtiles://file://" + satPack!!.absolutePath, 256))
            SatData134.Use.ONLINE -> st.addSource(org.maplibre.android.style.sources.RasterSource("sat", org.maplibre.android.style.sources.TileSet("2.2.0", satSrc.url).apply { maxZoom = satSrc.maxZoom.toFloat() }, 256)) }
        val lay = org.maplibre.android.style.layers.RasterLayer("sat-layer", "sat").withProperties(org.maplibre.android.style.layers.PropertyFactory.rasterOpacity(0f))
        if (st.getLayer("traffic-layer") != null) st.addLayerBelow(lay, "traffic-layer") else if (st.getLayer(RouteLayers.LOWEST) != null) st.addLayerBelow(lay, RouteLayers.LOWEST) else st.addLayer(lay)
        val t0 = System.currentTimeMillis(); var a = 0f
        while (a < 1f) { a = Sat127.fade(System.currentTimeMillis() - t0); lay.setProperties(org.maplibre.android.style.layers.PropertyFactory.rasterOpacity(a)); kotlinx.coroutines.delay(16) }
    }
    LaunchedEffect(style, me, home, tier, shownHot, ageOn, nowMs) {
        val st = style ?: return@LaunchedEffect
        val from = mapCenter(me, home)
        st.getSourceAs<GeoJsonSource>("hot")?.setGeoJson(FeatureCollection.fromFeatures(shownHot.map { h ->
            Feature.fromGeometry(pt(h.at)).apply {
                addStringProperty("name", h.name); addStringProperty("color", Hotspots.COLORS[h.cat] ?: "#999999")
                addStringProperty("label", if (ageOn) "${h.name} · ${hotAge(h)}" else h.name)
                addBooleanProperty("reach", true)   // no straight-line reach shading; times come from the road engine
                addStringProperty("cat", h.cat); addStringProperty("hotspot", "1")
                addNumberProperty("lat", h.at.lat); addNumberProperty("lng", h.at.lng) } }))
    }
    LaunchedEffect(style, familyPaths, selRid) {
        style?.getSourceAs<GeoJsonSource>("family")?.setGeoJson(FeatureCollection.fromFeatures(
            familyPaths.filter { it.path.size > 1 }.flatMapIndexed { i, o -> o.style().let { st -> RouteLayers.features(o.path, st, RouteLayers.rid(st, "$i"), o.label, selRid, o.label.firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' }?.toString()) } } +
            familyPaths.filter { it.path.size == 1 }.map { o ->
                Feature.fromGeometry(pt(o.path[0])).apply {
                    addStringProperty("color", o.color); addBooleanProperty("dashed", o.dashed); addStringProperty("label", o.label)
                    addStringProperty("icon", o.icon); addStringProperty("badge", o.badge); addStringProperty("badgeColor", o.badgeColor); addStringProperty("stamp", o.stamp)
                    o.member?.let { addStringProperty("member", it) } } }))
    }
    // 0.6.93 §1c: the route ahead (cut at the user's projection) decides on-route priority; recomputed on route/progress only.
    val ahead = remember(nav, me) { RouteAhead.remaining(nav, me) }
    val hzFeats = remember { arrayOf<List<Feature>>(emptyList(), emptyList()) }; val pinNow = rememberUpdatedState(planPin); val navNow = rememberUpdatedState(nav != null)
    LaunchedEffect(style, fs, mapWdp) { style?.let { hazardSizes(it, fs, HazardLabels.capDp(mapWdp)) } }   // re-applied on config change
    LaunchedEffect(style, extraHazards, nowMs, ageOn, fs, mapWdp, ahead) {
        style?.getSourceAs<GeoJsonSource>("hazards")?.setGeoJson(FeatureCollection.fromFeatures(
            extraHazards.map { h -> val id = Nav3d.key(Themes.current?.file); Feature.fromGeometry(circle(h.at, h.radiusKm)).apply {
                addStringProperty("color", HazardFill.color(h)); addNumberProperty("a", HazardFill.alpha(id, h.lethal && h.name.isNotBlank())); addNumberProperty("oa", HazardFill.outlineOpacity(id)) } }))
        val cap = HazardLabels.capDp(mapWdp); val (pri, rest) = extraHazards.partition { HazardLabels.isPriority(it, ahead) }
        fun hf(z: Hazard) = Feature.fromGeometry(pt(z.at)).apply { val p = HazardLabels.plate(TestHazards.label(z), if (ageOn) " · ${DataAge.of(z.timeMs, nowMs)}" else "", fs, cap)
            addStringProperty("label", p.label); addNumberProperty("szCap", p.szCap.coerceAtMost(HazardLabels.SZ_CAP_MAX)) }
        val fr = rest.map(::hf); val fp = pri.map(::hf); hzFeats[0] = fr; hzFeats[1] = fp   // 0.6.95 T22: kept for the edge pass in the keep-out updater
        style?.getSourceAs<GeoJsonSource>("hazard-pts")?.setGeoJson(FeatureCollection.fromFeatures(fr))
        style?.getSourceAs<GeoJsonSource>("hazard-pri")?.setGeoJson(FeatureCollection.fromFeatures(fp))
    }
    LaunchedEffect(style, routes, nowMs, ageOn, selRid) {
        style?.getSourceAs<GeoJsonSource>("routes")?.setGeoJson(FeatureCollection.fromFeatures(RouteRender.styles(routes).flatMapIndexed { i, r ->
            val st = RouteStyle("route.authority", r.color, RouteClass.BUGOUT, if (r.stale || r.dashed) RouteStyle.Dash.BUGOUT_RED else RouteStyle.Dash.SOLID)
            RouteLayers.features(r.path, st, RouteLayers.rid(st, "$i"), r.label + if (ageOn && !r.stale) " · checked ${DataAge.of(nowMs, nowMs)}" else "", selRid) }))
    }
    LaunchedEffect(style, soft) { style?.getSourceAs<GeoJsonSource>("soft")?.setGeoJson(FeatureCollection.fromFeatures(soft.map { Feature.fromGeometry(circle(it.at, it.radiusKm)) })) }
    LaunchedEffect(style, plan, selRid, nav) {   // vc118: PlanLine118 (MY PIN idle line never over the active route; BUGOUT core always)
        style?.getSourceAs<GeoJsonSource>("plan")?.setGeoJson(FeatureCollection.fromFeatures(PlanLine118.shown(plan, (nav?.size ?: 0) > 1).withIndex().reversed().flatMap { (i, o) ->
            PlanLine118.style(o).let { st -> RouteLayers.features(o.path, st, RouteLayers.rid(st, "$i"), o.label.ifBlank { "Bug-out route ${st.tier ?: ""}" }, selRid)
                .onEach { if (o.kind == null) Idle119.mark(it, Fam119.current()) } } }))   // vc119 V-1: MY PIN idle line
    }
    LaunchedEffect(style, pinTail) { style?.getSourceAs<GeoJsonSource>("pin-tail")?.setGeoJson(FeatureCollection.fromFeatures(pinTail?.let { t ->   // vc113: cleared with the route
        listOf(Feature.fromGeometry(org.maplibre.geojson.LineString.fromLngLats(t.map { pt(it) })).apply { addStringProperty("a11y", PinReach.TAIL_A11Y) }) } ?: emptyList())) }
    LaunchedEffect(style, ctxLines, selRid) { style?.getSourceAs<GeoJsonSource>("ctx")?.setGeoJson(FeatureCollection.fromFeatures(CtxPick.features(ctxLines, selRid))) }   // 0.6.97 MF4: context routes draw only once picked (V0697ContextRouteTest)
    // 0.6.58 nav sheet r3: camera padding keeps YOU between the banner and the sheet top (re-padded on every snap); camera commands.
    // 0.6.63 (Da Vinci SEV-4): while the mode/Places chips are shown, the camera's right padding covers them so YOU and the route ahead sit left of the chips.
    val chipsLeft = if (nav == null) null else (KeepOut.rects[D95.endPadKey(nav != null)] ?: KeepOut.rects["chips"])?.left   // 0.6.97 vc112 (A): browse = no end pad, so the rose recenter centres YOU. 0.6.95 Q8b: in nav the end pad = right stack hit rects (+8dp, already in the keep-out)
    LaunchedEffect(map, padTopDp, padBottomDp, padStartDp, chipsLeft, cam3d != null) { if (cam3d != null) return@LaunchedEffect   // 0.6.66 (Skippy #6): in 3D the padding rides in the follow's CameraPosition; no competing paddingTo ease
        val d = ctx.resources.displayMetrics.density
        val right = CamPad119.END_PX   // vc119: no right pad from the right stack (it pushed YOU left of centre on every recenter); chipsLeft stays a key for the plates
        map?.ownEase(CameraUpdateFactory.paddingTo((padStartDp * d).toDouble(), (padTopDp * d).toDouble(), right, (padBottomDp * d).toDouble()), maxOf(NavSpec.ANIM_MS, D95.PAD_ANIM_MS)) }
    // 0.6.84: browse 3D/2D (no route): one ease on each tap, no follow, so the map still pans freely.
    val browseSeen = remember { booleanArrayOf(false) }
    LaunchedEffect(map, browse3d) { val m = map ?: return@LaunchedEffect; val b = browse3d ?: return@LaunchedEffect
        if (!browseSeen[0]) { browseSeen[0] = true; if (!b) return@LaunchedEffect }
        val p = m.cameraPosition
        m.ownEase(CameraUpdateFactory.newCameraPosition(org.maplibre.android.camera.CameraPosition.Builder(p).tilt(Browse3d.pitch(b, p.zoom)).bearing(Browse3d.bearing(b, p.bearing, null))
            .padding(Cam122.pad(padStartDp, padTopDp, padBottomDp, ctx.resources.displayMetrics.density.toDouble())).build()), Nav3d.TRANSITION_MS) }   // vc122 #1: symmetric, never a stale fit pad
    // 0.6.64 nav-3d §1: 3D follow (pitch by zoom, heading-up). Entering/leaving 3D eases pitch+bearing together over 600 ms;
    // follow updates ease over 900 ms. Leaving 3D returns to north-up 2D (pitch 0, bearing 0).
    var was3d by remember { mutableStateOf(false) }
    // 0.6.71: user zoom in 3D (pinch / keys = gesture or API moves; −/+ below) is reported up and then held; no follow ease while a gesture runs.
    val cmdZoom = remember { arrayOfNulls<Double>(1) }; val gesture = remember { booleanArrayOf(false) }
    val cam3dNow by rememberUpdatedState(cam3d); val onUserZoomNow by rememberUpdatedState(onUserZoom3d)
    DisposableEffect(map) { val m = map ?: return@DisposableEffect onDispose { }
        val st = org.maplibre.android.maps.MapLibreMap.OnCameraMoveStartedListener { r -> gesture[0] = r == org.maplibre.android.maps.MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE
            if (gesture[0]) { CamOwn.pending = false; Follow126.unlock() } }   // vc126c: a user pan/pinch ends the tap-to-lock follow   // a pinch after one of our moves is the user's
        val idle = org.maplibre.android.maps.MapLibreMap.OnCameraIdleListener { gesture[0] = false; val z = m.cameraPosition.zoom; val own = CamOwn.pending; CamOwn.pending = false
            if (cam3dNow != null && Nav3d.userZoomed(own, z, cmdZoom[0])) { cmdZoom[0] = z; onUserZoomNow(z) } }
        m.addOnCameraMoveStartedListener(st); m.addOnCameraIdleListener(idle)
        onDispose { m.removeOnCameraMoveStartedListener(st); m.removeOnCameraIdleListener(idle) } }
    // 0.6.77: re-seat attribution/logo whenever the measured tab bar or the side inset (landscape, cutout) changes.
    val attrLeftPx = androidx.compose.foundation.layout.WindowInsets.safeDrawing.getLeft(androidx.compose.ui.platform.LocalDensity.current, androidx.compose.ui.platform.LocalLayoutDirection.current)
    LaunchedEffect(map, NavBar.liveDp, MapAttr.chromeDp, MapAttr.logoWdp, attrLeftPx) { map?.let { MapAttr.apply(it, ctx.resources.displayMetrics.density, attrLeftPx) } }
    androidx.compose.runtime.key(Dots123.holdsCam) {   // vc123 (3/4) D-2: pins up/down restarts the follow effect
    LaunchedEffect(map, cam3d, Alt120.session.holdsFollow, Start122.overview) { val m = map ?: return@LaunchedEffect; val c = cam3d
        if (c != null && gesture[0]) return@LaunchedEffect
        if (c != null && Start122.holdsOverview()) return@LaunchedEffect   // vc122 #2: the route overview holds until the rose recenters
        if (c != null && Alt120.session.holdsFollow) return@LaunchedEffect   // vc121 F-1: a selected Alt preview holds the frame like a manual pan
        if (c != null && Dots123.holdsCam) return@LaunchedEffect   // vc123 (3/4) D-2: result pins hold the frame; clearing them resumes the follow
        if (c != null && CamPolicy.followHeld(Places.mapCam)) return@LaunchedEffect   // vc115 C: panned = free look until the rose recenters
        if (c == null) { if (was3d) { was3d = false; if (browse3d != true) m.ownEase(CameraUpdateFactory.newCameraPosition(org.maplibre.android.camera.CameraPosition.Builder(m.cameraPosition).tilt(0.0).bearing(0.0).build()), Nav3d.TRANSITION_MS) }; return@LaunchedEffect }
        val dn = ctx.resources.displayMetrics.density.toDouble()   // padding rides in the position so the follow never drops the YOU-at-67% offset
        val pos = org.maplibre.android.camera.CameraPosition.Builder().target(LatLng(c.at.lat, c.at.lng)).zoom(c.zoom).tilt(c.pitch).bearing(c.bearing)
            .padding(CamPad119.horizontal(c.padStartDp, dn).let { h -> doubleArrayOf(h[0], c.padTopDp * dn, h[1], c.padBottomDp * dn) }).build()   // vc119: never the stale right pad
        BLog.i("BugOutNav3d") { "3d z=%.1f pitch=%.1f bearing=%.0f".format(c.zoom, c.pitch, c.bearing) }
        cmdZoom[0] = c.zoom; m.ownEase(CameraUpdateFactory.newCameraPosition(pos), if (was3d) Nav3d.FOLLOW_MS else Nav3d.TRANSITION_MS, !was3d); was3d = true } }   // vc123 key
    LaunchedEffect(map, me, Follow126.locked, cam3d == null, GpsHub.bearing) { val m = map ?: return@LaunchedEffect   // vc126c tap-to-lock: 2D follow, route or no route
        if (!Follow126.locked && cam3d == null) Follow126.auto(me, Places.mapCam?.panned == true)   // vc126c item 8a
        if (!Follow126.drives(Follow126.locked, cam3d != null, me) || gesture[0]) return@LaunchedEffect
        m.ownEase(CameraUpdateFactory.newCameraPosition(org.maplibre.android.camera.CameraPosition.Builder(m.cameraPosition).target(LatLng(me!!.lat, me.lng))
            .bearing(Follow126.bearing(GpsHub.bearing, m.cameraPosition.bearing)).build()), Follow126.EASE_MS) }
    LaunchedEffect(cam) { val c = cam ?: return@LaunchedEffect; val m = map ?: return@LaunchedEffect; camReal[0] = true   // Locate / zoom (rose recenter): asked for
        when (c.kind) { CamCmd.FOCUS -> c.at?.let { m.ownAnimate(CameraUpdateFactory.newCameraPosition(org.maplibre.android.camera.CameraPosition.Builder(m.cameraPosition).target(LatLng(it.lat, it.lng)).zoom(maxOf(m.cameraPosition.zoom, 16.0))
                .padding(Cam122.pad(padStartDp, padTopDp, padBottomDp, ctx.resources.displayMetrics.density.toDouble())).build()), NavSpec.ANIM_MS) }   // vc122 #1: never a stale fit pad
            CamCmd.ZOOM_IN -> { if (cam3dNow != null) onUserZoomNow((m.cameraPosition.zoom + 1).coerceAtMost(m.maxZoomLevel)); m.ownAnimate(CameraUpdateFactory.zoomIn(), NavSpec.ANIM_MS) }
            CamCmd.ZOOM_OUT -> { if (cam3dNow != null) onUserZoomNow((m.cameraPosition.zoom - 1).coerceAtLeast(m.minZoomLevel)); m.ownAnimate(CameraUpdateFactory.zoomOut(), NavSpec.ANIM_MS) }
            CamCmd.FIT -> (nav?.takeIf { it.size >= 2 } ?: suggestion?.takeIf { it.size >= 2 })?.let { p -> m.ownMove(MapPad.fit(p, ctx.resources.displayMetrics.density, 160f, 290f)) } } }   // 0.6.71: held in 3D
    // 0.6.56: the navigation route (road only; RoadOnly gate upstream) + one fit per destination.
    var navFitted by remember { mutableStateOf<String?>(null) }   // 0.6.80 (Skippy P1): keyed by the chosen destination, not the route
    val routeTilt = RouteWidth.tilted(cam3d?.pitch ?: Browse3d.pitch(browse3d == true, 16.0))   // vc117 R3: no NAV glow, core +1 dp in 3D
    LaunchedEffect(style, routeTilt) { style?.let { RouteLayers.tilt(it, routeTilt) } }
    LaunchedEffect(style, nav, selRid, navDim, alts) { val st = style ?: return@LaunchedEffect; val p = nav
        val altF = if (p == null || p.size < 2) emptyList() else RouteStyles.of(RouteKind.NAV).let { ns -> alts.flatMap { a ->   // drawn first = under the main route
            RouteLayers.features(a.path, ns, RouteLayers.rid(ns, "alt-${a.id}"), "Alternate route", null).onEach { AltLook119.mark(it, Fam119.current()) }
                .onEach { a.dash?.let { k -> Alt120.mark(it, k, a.pv, Fam119.current()) } } } }   // vc120: own dash per option, previewed one promoted   // vc118 A-1: no ring/rim; Night Ops NIGHT_TAN dashed
        st.getSourceAs<GeoJsonSource>("nav")?.setGeoJson(FeatureCollection.fromFeatures(altF + if (p == null || p.size < 2) emptyList() else RouteStyles.of(RouteKind.NAV).let { ns ->
            RouteLayers.features(p, ns, RouteLayers.rid(ns, "0"), "Route to destination", selRid).onEach { if (navDim) it.addNumberProperty("dimf", RouteWidth.DIM) } }))
        val nk = FitPolicy.key(dest?.first ?: p?.lastOrNull())
        if (p != null && p.size >= 2 && FitPolicy.shouldFit(navFitted, nk) && Resume134.skipFit) { navFitted = nk; Resume134.skipFit = false; BLog.i("BugOutCam") { "fit skipped: resume (nav)" } }   // vc134 item 3
        else if (p != null && p.size >= 2 && FitPolicy.shouldFit(navFitted, nk)) { navFitted = nk; BLog.i("BugOutCam") { "fit: new destination (nav)" }
            map?.ownMove(MapPad.fit(p, ctx.resources.displayMetrics.density, 160f, 290f)) }
        else if (p != null && p.size >= 2) BLog.i("BugOutCam") { "fit skipped: reroute, same destination (nav)" } }
    // vc122 #2: trip start = one fit of the whole route clear of the top card, the sheet and the right rail (follow held: Start122.overview).
    LaunchedEffect(Start122.fitTick, nav != null && nav.size >= 2) { val p = nav ?: return@LaunchedEffect; if (Start122.fitTick == 0 || p.size < 2 || !Start122.overview) return@LaunchedEffect
        BLog.i("BugOutCam") { "fit: trip start overview" }; map?.ownMove(MapPad.fit(Fit126b.pts(p, me), ctx.resources.displayMetrics.density, Start122.fitTopDp(padTopDp), Start122.fitBottomDp(padBottomDp))) }
    // vc120 A3: previewing an alternate fits the current route + that alternate (one own move; follow / rose state untouched).
    // vc134 item 2: that route only, into the clear area (banner+24 / sheet+24 / 24 / controls+16), flat north-up, 450 ms; re-fit on sheet snap.
    LaunchedEffect(Alt120.session.fitTick, AltCam134.sheetKey()) { if (Alt120.session.fitTick == 0) return@LaunchedEffect; val m = map ?: return@LaunchedEffect
        val a = alts.firstOrNull { it.pv }?.takeIf { it.path.size >= 2 } ?: return@LaunchedEffect; AltFit134.fit(m, ctx, a.path, padTopDp, cam3d?.zoom) }
    // Destination pin + one-time auto-fit (start through destination) when the plan routes first appear / destination changes.
    var fittedFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(style, dest, plan) {
        val st = style ?: return@LaunchedEffect
        st.getSourceAs<GeoJsonSource>("dest")?.setGeoJson(FeatureCollection.fromFeatures(dest?.let { (at, l) -> listOf(Feature.fromGeometry(pt(at)).apply { addStringProperty("label", l) }) } ?: emptyList()))
        val pts = plan.flatMap { it.path } + listOfNotNull(dest?.first, me ?: home)
        val key = dest?.let { "${it.second}@${it.first}" }
        if (dest == null) fittedFor = null
        else if (key != fittedFor && plan.any { it.path.size > 1 } && pts.size >= 2) { fittedFor = key
            map?.ownEase(MapPad.fit(pts, ctx.resources.displayMetrics.density, 236f, 160f), 800) }
    }
    LaunchedEffect(maxFps) { mapView.setMaximumFps(maxFps) }
    LaunchedEffect(style, meStale) { style?.getLayerAs<CircleLayer>("me-dot")?.setProperties(circleColor(if (meStale) "#9E9E9E" else Themes.current?.youDot?.fill ?: YOU_CYAN)) }
    var suggestFitted by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(style, suggestion) {
        val st = style ?: return@LaunchedEffect
        val path = suggestion
        st.getSourceAs<GeoJsonSource>("suggest")?.setGeoJson(FeatureCollection.fromFeatures(
            if (path == null || path.size < 2) emptyList() else listOf(
                RouteStyles.of(RouteKind.SUGGEST).let { ss -> RouteLayers.features(path, ss, RouteLayers.rid(ss, "0"), "SUGGESTED OUT ›", null) },
                RouteStyles.of(RouteKind.SUGGEST).let { ss -> RouteLayers.features(path.reversed(), ss, RouteLayers.rid(ss, "1"), "‹ BACK IN", null) }).flatten()))
        val sk = FitPolicy.key(path?.lastOrNull()); if (path == null) suggestFitted = null
        val fitNow = path != null && path.size >= 2 && FitPolicy.shouldFit(suggestFitted, sk)
        if (fitNow) { suggestFitted = sk; BLog.i("BugOutCam") { "fit: new suggestion destination" } }
        else if (path != null && path.size >= 2) BLog.i("BugOutCam") { "fit skipped: reroute, same destination" }
        if (fitNow && path != null) map?.ownEase(CameraUpdateFactory.newLatLngBounds(
            org.maplibre.android.geometry.LatLngBounds.fromLatLngs(path.map { LatLng(it.lat, it.lng) }), 120))
    }
    // 0.6.97 F60d: what a MY PIN tap shows (P-C2). The record is a saved place at the same point, else MY PIN's own pin_notes entry.
    var pinUi by remember { mutableStateOf(PinTap.Ui.NONE) }; var pinRev by remember { mutableStateOf(0) }
    val pinRec = remember(planPin, pinRev, pinRevExt) { planPin?.let { at -> when (val t = PinNotes.target(Places.load(ctx), at, MyPins.points(ctx))) {   // vc116 N4
        is PinNotes.Target.Saved -> PinTap.Rec(t, t.place.name, t.place.note, PinPhotos.has(ctx, at), t.place.name)
        is PinNotes.Target.Mine -> PinNotes.mine(ctx, at).let { d -> PinTap.Rec(t, d.name, d.note, PinPhotos.has(ctx, at), null) } } } }
    val pinLabel = remember(pinRec, pinRevExt, pinTitle) { MyPins.label(Search116.destShown(pinRec?.name, planPin?.let { MyPins.addrOf(ctx, it) }, pinTitle, planPin?.let { MyPins.nearest(it, MyPins.points(ctx), MyPins.SNAP_M) } != null), fs) }; val pinLabelNow = rememberUpdatedState(pinLabel)
    LaunchedEffect(style, planPin, pinLabel) { style?.getSourceAs<GeoJsonSource>("planpin")?.setGeoJson(labelFc(planPin, pinLabel)) }   // vc115 D
    val pinRecNow = rememberUpdatedState(pinRec); val pinNavNow = rememberUpdatedState(onPinNavigate)   // vc114 H1
    fun pinFly() = pinRecNow.value?.let { PinNav.opensFlyout(it, pinNavNow.value) } == true
    LaunchedEffect(style, planPin, pinRec) { style?.getSourceAs<GeoJsonSource>("planpin-badge")?.setGeoJson(pointFc(planPin?.takeIf { pinRec?.photo == true })) }
    LaunchedEffect(planPin) { pinUi = if (pinFlyNext[0]) PinTap.onTap(pinFly(), PinTap.Ui.NONE) else PinTap.Ui.NONE; pinFlyNext[0] = false }   // vc115 E: a tapped kept pin opens like a pin tap
    val pinTgt = remember { PinTap.Target({ pinUi = PinTap.onTap(pinFly(), pinUi) }, { pinUi = PinTap.onDouble(pinFly(), pinUi) },
        { if (pinUi == PinTap.Ui.FLYOUT) pinUi = PinTap.Ui.NONE }) }
    DisposableEffect(pinTgt) { PinTap.target = pinTgt; onDispose { if (PinTap.target === pinTgt) PinTap.target = null } }
    // 0.6.97 HOME v1-c-c MF-H3: HOME taps like MY PIN (P2/P3/P4/P7). Its record is a saved place at the same point, else its own
    // pin_notes entry keyed by the HOME point with the default name "Home".
    var homeUi by remember { mutableStateOf(PinTap.Ui.NONE) }; var homeRev by remember { mutableStateOf(0) }
    val homeRec = remember(home, homeRev) { home?.let { at -> when (val t = PinNotes.target(Places.load(ctx), at)) {
        is PinNotes.Target.Saved -> PinTap.Rec(t, t.place.name, t.place.note, PinPhotos.has(ctx, at), t.place.name)
        is PinNotes.Target.Mine -> PinNotes.mine(ctx, at, PinNotes.HOME).let { d -> PinTap.Rec(t, d.name, d.note, PinPhotos.has(ctx, at), null) } } } }
    val homeRecNow = rememberUpdatedState(homeRec)
    LaunchedEffect(home) { homeUi = PinTap.Ui.NONE }
    val homeTgt = remember { HomeTap.Target({ homeUi = PinTap.onTap(homeRecNow.value?.let(HomeTap::hasData) == true, homeUi) },
        { homeUi = PinTap.onDouble(homeRecNow.value?.let(HomeTap::hasData) == true, homeUi) }, { if (homeUi == PinTap.Ui.FLYOUT) homeUi = PinTap.Ui.NONE }) }
    DisposableEffect(homeTgt) { HomeTap.target = homeTgt; onDispose { if (HomeTap.target === homeTgt) HomeTap.target = null } }
    // Hazard plates and clusters win over HOME and MY PIN (48dp hazard tap box, window px in).
    DisposableEffect(map) { val m = map; val f: ((Float, Float) -> Boolean)? = m?.let { mm -> { x, y -> runCatching { val l = IntArray(2).also { mapView.getLocationInWindow(it) }
            val hr = MapLabelKit.HAZARD_TAP_DP / 2 * ctx.resources.displayMetrics.density; val px = x - l[0]; val py = y - l[1]
            mm.queryRenderedFeatures(android.graphics.RectF(px - hr, py - hr, px + hr, py + hr), "hazard-cluster", "hazard-pri", "hazard-label").isNotEmpty() }.getOrDefault(false) } }
        HomeTap.hazardAt = f; onDispose { if (HomeTap.hazardAt === f) HomeTap.hazardAt = null } }
    // 0.6.97 HOME v1-c-c (items 3-8, one write path): homeDraw() is the only writer of the home-leader / home-true / home-icon / home-chip
    // sources. Called from the me effect, the dead-reckoning loop and the keep-out pass (camera idle + throttled move); HOME set / clear
    // re-runs the me effect. Writes only sources whose content changed. No HOME saved = nothing drawn.
    val homeNow = rememberUpdatedState(home); val meDrawn = remember { arrayOfNulls<LatLon>(1) }
    val homeLast = remember(style) { arrayOfNulls<String>(5) }; val homeChipPx = remember(style) { FloatArray(2) }
    var homeAt by remember { mutableStateOf<android.graphics.PointF?>(null) }   // drawn square centre, map-view px (tap box + a11y)
    fun homeDraw(you: LatLon?) { val m = map ?: return; val st = m.style?.takeIf { it.isFullyLoaded } ?: return
        runCatching { val dn = ctx.resources.displayMetrics.density; val h = homeNow.value
            fun put(i: Int, src: String, fc: FeatureCollection) { val j = fc.toJson(); if (homeLast[i] != j) { st.getSourceAs<GeoJsonSource>(src)?.setGeoJson(fc); homeLast[i] = j } }
            val none = FeatureCollection.fromFeatures(emptyList<Feature>())
            val km = if (h != null && you != null) haversineKm(you, h) else null
            val out = h?.let { hh -> val text = ShotOverride.homeLabel(HomeLayout.text(km)); val hl = HomeLayout.look(Themes.current)
                if (homeLast[4] != "$text|$fs") { val b = MapLabelKit.homeChip(text, hl.chipBg, hl.chipFg, hl.chipBorder, dn, fs); st.addImage("home-chip", b)
                    homeChipPx[0] = b.width.toFloat(); homeChipPx[1] = b.height.toFloat(); homeLast[4] = "$text|$fs" }
                val q = m.projection.toScreenLocation(LatLng(hh.lat, hh.lng)); val y = you?.let { m.projection.toScreenLocation(LatLng(it.lat, it.lng)) }
                val l = IntArray(2).also { mapView.getLocationInWindow(it) }
                val kos = KeepOut.all(mapView.width, mapView.height, dn).map { (_, r) -> PinTap.R(r.left - l[0], r.top - l[1], r.right - l[0], r.bottom - l[1]) }
                HomeLayout.place(y?.let { HomeLayout.P(it.x, it.y) }, HomeLayout.P(q.x, q.y), km?.let(HomeLayout::here) == true, kos,
                    mapView.width.toFloat(), mapView.height.toFloat(), dn, homeChipPx[0], homeChipPx[1]) }
            if (h == null || out == null) { put(0, "home-leader", none); put(1, "home-true", none); put(2, "home-icon", none); put(3, "home-chip", none); if (homeAt != null) homeAt = null; return@runCatching }
            fun ll(x: Float, y: Float) = m.projection.fromScreenLocation(android.graphics.PointF(x, y)).let { Point.fromLngLat(it.longitude, it.latitude) }
            val icon = ll(out.icon.x, out.icon.y)
            put(0, "home-leader", if (out.pushed) FeatureCollection.fromFeature(Feature.fromGeometry(org.maplibre.geojson.LineString.fromLngLats(listOf(icon, pt(h))))) else none)
            put(1, "home-true", if (out.pushed) pointFc(h) else none)
            put(2, "home-icon", FeatureCollection.fromFeature(Feature.fromGeometry(icon)))
            put(3, "home-chip", out.chip?.takeIf { HomeLayout.chip(km) }?.let { c -> FeatureCollection.fromFeature(Feature.fromGeometry(ll((c.l + c.r) / 2, (c.t + c.b) / 2))) } ?: none)
            val p = android.graphics.PointF(out.icon.x, out.icon.y); if (homeAt?.equals(p.x, p.y) != true) homeAt = p
        }.onFailure { android.util.Log.w("BugOut", "home draw skipped: ${it.message}") } }
    // 0.6.85 dead reckoning (display only): between fixes the dot/arrow advances along speed + course (<= 3 s, then holds),
    // updated here at 5 Hz without recomposing the App screen. The debug sim and screenshot override keep control of the point.
    val meNow by rememberUpdatedState(me); val staleNow by rememberUpdatedState(meStale)
    fun meFc(at: LatLon?): FeatureCollection { val fc = labeledFc(at, ""); val now = System.currentTimeMillis()
        val brg = GpsHub.bearing; val age = GpsHub.ageMs(now) ?: Long.MAX_VALUE
        if (at != null && brg != null && GpsHub.motion.moving && !staleNow) fc.features()?.firstOrNull()?.let { f ->
            f.addNumberProperty("brg", brg); f.addNumberProperty("op", if (age > GpsAgeChip.AMBER_MS) 0.6 else 1.0) }
        return fc }
    LaunchedEffect(style) { val s = style ?: return@LaunchedEffect; var lastAt: LatLon? = null
        while (true) { val now = System.currentTimeMillis(); val base = meNow
            val live = base != null && !staleNow && ShotOverride.simMps == null && GpsHub.fix != null && !ShotOverride.on
            val at = if (live) GpsHub.displayAt(now)?.let { ShotOverride.fix(GpsFix(it, now)).at } ?: base else base
            if (live && at != null && at != lastAt && s.isFullyLoaded) runCatching { s.getSourceAs<GeoJsonSource>("me")?.setGeoJson(meFc(at)); lastAt = at; meDrawn[0] = at; homeDraw(at) }   // 0.6.86 crash fix: a theme switch reloads the style; touching the stale Style threw IllegalStateException
            kotlinx.coroutines.delay(if (live && GpsHub.motion.moving) 200 else 1000) } }
    LaunchedEffect(style, me, home) {
        val s = style ?: return@LaunchedEffect
        // 0.6.97 F59: no YOU label, so no YOU · HOME merge; HOME always reads "HOME".
        // 0.6.55: debug-only screenshot override (src/debug); release ShotOverride is a pass-through. Drawn pins only.
        val dMe = me; val dHome = home   // 0.6.56: the debug override now shifts at the source (fix + home), not here
        s.getSourceAs<GeoJsonSource>("me")?.setGeoJson(meFc(dMe))
        meDrawn[0] = dMe; homeDraw(dMe)   // 0.6.97 HOME v1-c-c: the one HOME writer (dHome = home; ShotOverride.homeLabel wraps the chip text)
        // 0.6.79: one automatic center ever (first launch with a fix). Returning to the map, sheets and later fixes never move it; Home never does.
        val m = map ?: return@LaunchedEffect; val fixAt = me
        if (fixAt != null && CamPolicy.autoCenter(camReal[0], fixAt, cam3d != null)) {
            camReal[0] = true; camAuto[0] = true
            m.ownMove(CameraUpdateFactory.newLatLngZoom(LatLng(fixAt.lat, fixAt.lng), CamPolicy.FIRST_FIX_ZOOM))
            BLog.i("BugOutCam") { "auto-center: first launch, GPS fix" } }
    }
    ResultDots123.MapEffects(map, style, mapView, me, nav != null)   // vc123 (3/4) D3/D4: fit once per query, ease on a card tap, restore on Close
    var mpp by remember { mutableStateOf(0.0) }
    var camTick by remember { mutableStateOf(0) }   // 0.6.87: alt callouts re-run the collision pass when the camera settles
    // vc115 E: kept pins, re-clustered when the camera settles (48dp, newest leads), never over the rose / keep-outs; labels zoom 14+, newest wins.
    val pinsAll = remember(pinRev, pinRevExt) { MyPins.all(ctx) }; val pinNames = remember(pinsAll) { pinsAll.map { MyPins.label(MyPins.shown(PinNotes.mine(ctx, it.at).name, it.addr), fs) } }
    LaunchedEffect(style, map, pinsAll, pinNames, camTick, planPin, KeepOut.rects.toMap()) { val m = map ?: return@LaunchedEffect; val st = style ?: return@LaunchedEffect
        val dn = ctx.resources.displayMetrics.density; val loc = IntArray(2).also { mapView.getLocationInWindow(it) }
        val blocks = KeepOut.all(mapView.width, mapView.height, dn).map { (_, r) -> MyPins.Box(r.left - loc[0], r.top - loc[1], r.right - loc[0], r.bottom - loc[1]) }
        val pts = pinsAll.indices.filter { i -> planPin == null || MyPins.meters(pinsAll[i].at, planPin) > Fix126.DUP_M }.mapNotNull { i ->
            runCatching { m.projection.toScreenLocation(LatLng(pinsAll[i].at.lat, pinsAll[i].at.lng)) }.getOrNull()?.let { q -> MyPins.Pt(i, q.x, q.y, pinsAll[i].droppedMs) } }
            .filter { MyPins.clear(it.x, it.y, MyPins.TAP_DP / 2 * dn, blocks) }
        val marks = MyPins.cluster(pts, MyPins.CLUSTER_DP * dn)
        val lab = MyPins.labelled(marks, m.cameraPosition.zoom, { MyPins.labelWidthPx(pinNames[it.lead], dn, fs) }, MyPins.LABEL_SP * fs * dn * 1.3f, 3.2f * MyPins.LABEL_SP * fs * dn, blocks)
        st.getSourceAs<GeoJsonSource>("mypins")?.setGeoJson(FeatureCollection.fromFeatures(marks.map { mk -> Feature.fromGeometry(pt(pinsAll[mk.lead].at)).apply {
            addNumberProperty("n", mk.count); if (mk.lead in lab) addStringProperty("label", pinNames[mk.lead]) } })) }
    LaunchedEffect(map) { val m = map ?: return@LaunchedEffect
        val dens = ctx.resources.displayMetrics.density
        val upd = { camTick++; mpp = m.projection.getMetersPerPixelAtLatitude(m.cameraPosition.target?.latitude ?: 0.0); m.cameraPosition.target?.let { Places.mapCenter = LatLon(it.latitude, it.longitude) } }
        // 0.6.79: every settled camera is kept (ViewModel + prefs) once it is a real one; log carries zoom/scale only, never coordinates.
        val keep = { val p = m.cameraPosition; p.target?.let { t ->
            val prev = Follow125.prevPanned(Places.mapCam, camVm?.cam, savedCam)   // vc125 #1: the live state (cleared by the rose recenter) wins
            val g0 = camStart[0]; val moved = g0 == null || runCatching { val a = m.projection.toScreenLocation(g0); val b = m.projection.toScreenLocation(t); CamPolicy.moved(b.x - a.x, b.y - a.y, dens) }.getOrDefault(true)
            val s = CamState(t.latitude, t.longitude, p.zoom, p.bearing, p.tilt, CamPolicy.panned(prev, camGesture[0] && moved, camAuto[0])); camStart[0] = null   // vc115 C
            camGesture[0] = false; camAuto[0] = false; Places.mapCam = s
            if (camReal[0]) { camVm?.cam = s; CamPolicy.save(ctx, s) }
            BLog.i("BugOutCam") { "idle z=%.2f scale=%s panned=%b kept=%b".format(p.zoom, ScaleLabel.label(mpp, dens), s.panned, camReal[0]) } } }
        val ms = org.maplibre.android.maps.MapLibreMap.OnCameraMoveStartedListener { r ->
            if (r == org.maplibre.android.maps.MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) { if (!camGesture[0]) camStart[0] = m.cameraPosition.target; camGesture[0] = true; camReal[0] = true } }
        upd(); val il = org.maplibre.android.maps.MapLibreMap.OnCameraIdleListener { upd(); keep() }; m.addOnCameraIdleListener(il); m.addOnCameraMoveStartedListener(ms)
        try { kotlinx.coroutines.awaitCancellation() } finally { m.removeOnCameraIdleListener(il); m.removeOnCameraMoveStartedListener(ms) } }   // 0.6.75 (Skippy F4): removed on teardown
    // 0.6.61 keep-outs: chip/button rects (+8dp) and 16dp edge strips become invisible collision blocks at their map position.
    // 0.6.75 (Skippy F1-F3, Helios P1-2): one guarded updater; style re-fetched each call (never a stale Style after a theme switch),
    // images re-made only when a rect's size changed, and the per-frame move path throttled to <= 4 Hz with tiny moves skipped.
    val koRects = KeepOut.rects.toMap()
    val koSizes = androidx.compose.runtime.remember(map, style) { HashMap<String, Long>() }   // 0.6.76 F3: size cache survives keep-out changes
    LaunchedEffect(map, style, koRects) { val m = map ?: return@LaunchedEffect; style ?: return@LaunchedEffect
        val sizes = koSizes; var lastAt = 0L; var lastCam: org.maplibre.android.camera.CameraPosition? = null
        val upd = upd@{ val st = m.style?.takeIf { it.isFullyLoaded } ?: return@upd
            try { val loc = IntArray(2); mapView.getLocationInWindow(loc); val dn = ctx.resources.displayMetrics.density
                val feats = KeepOut.all(mapView.width, mapView.height, dn).mapNotNull { (k, r0) -> val r = android.graphics.RectF(r0).apply { offset(-loc[0].toFloat(), -loc[1].toFloat()) }
                    val w = r.width().toInt(); val h = r.height().toInt(); if (w <= 0 || h <= 0) return@mapNotNull null
                    val sz = (w.toLong() shl 32) or h.toLong()
                    if (sizes[k] != sz || st.getImage("ko-$k") == null) { st.addImage("ko-$k", MapLabelKit.block(w, h)); sizes[k] = sz }
                    val ll = m.projection.fromScreenLocation(android.graphics.PointF(r.centerX(), r.centerY()))
                    Feature.fromGeometry(org.maplibre.geojson.Point.fromLngLat(ll.longitude, ll.latitude)).apply { addStringProperty("img", "ko-$k") } }
                st.getSourceAs<GeoJsonSource>("keepout")?.setGeoJson(FeatureCollection.fromFeatures(feats)); lastCam = m.cameraPosition
                // 0.6.95 F25: MY PIN label takes the nearest free side (above, end, start, below), never dropped.
                val kos = KeepOut.all(mapView.width, mapView.height, dn).map { (_, r0) -> PinSide95.R(r0.left - loc[0], r0.top - loc[1], r0.right - loc[0], r0.bottom - loc[1]) }
                pinNow.value?.let { pp -> val sp = m.projection.toScreenLocation(LatLng(pp.lat, pp.lng)); val tw = MyPins.labelWidthPx(pinLabelNow.value, dn, fs); val th = MyPins.LABEL_SP * fs * dn * 1.3f
                    val side = PinSide95.side(sp.x, sp.y, tw, th, dn, kos, mapView.width.toFloat(), mapView.height.toFloat())
                    st.getLayer("planpin-label")?.setProperties(textOffset(PinSide95.offsetEm(side, tw, th, dn, MyPins.LABEL_SP * fs * dn))) }
                // 0.6.95 T22: plates stay between the 16dp edges and the right stack; plates whose point is off screen hide.
                if (hzFeats[0].isNotEmpty() || hzFeats[1].isNotEmpty()) { val lo = 16f * dn
                    val hi = (KeepOut.rects[D95.endPadKey(navNow.value)] ?: KeepOut.rects["chips"])?.left?.minus(loc[0])?.coerceAtMost(mapView.width - lo) ?: (mapView.width - lo)
                    listOf("hazard-pts" to hzFeats[0], "hazard-pri" to hzFeats[1]).forEach { (src, fs0) -> if (fs0.isEmpty()) return@forEach
                        fs0.forEach { f -> val pt0 = f.geometry() as? Point ?: return@forEach; val q = m.projection.toScreenLocation(LatLng(pt0.latitude(), pt0.longitude()))
                            val half = HazardLabels.emWidth(f.getStringProperty("label") ?: "") * minOf(12f * fs, (f.getNumberProperty("szCap")?.toFloat() ?: 99f)) * dn / 2f
                            val szDp = minOf(12f * fs, (f.getNumberProperty("szCap")?.toFloat() ?: 99f)); val you = meNow?.let { y0 -> m.projection.toScreenLocation(LatLng(y0.lat, y0.lng)).let { it.x to it.y } }
                            val pk = PlateYou.pick(q.x, q.y, half, szDp * dn * 1.4f + 4f * dn, you, MapLabelKit.YOU_KEEPOUT_DP * dn, lo, hi, dn)   // 0.6.96 P1: the plate moves, YOU never does
                            f.addStringProperty("anc", pk.anchor); f.addProperty("off", com.google.gson.JsonArray().apply { add(0f); add(pk.offDp / szDp) }); f.addBooleanProperty("hide", !PlateEdge.visible(q.x, q.y, mapView.width.toFloat(), mapView.height.toFloat())) }
                        st.getSourceAs<GeoJsonSource>(src)?.setGeoJson(FeatureCollection.fromFeatures(fs0)) } }
                homeDraw(meDrawn[0] ?: meNow)   // 0.6.97 HOME v1-c-c: re-placed with the camera and the keep-outs
            } catch (e: Exception) { android.util.Log.w("BugOut", "keep-out update skipped: ${e.message}") } }
        upd(); val l = org.maplibre.android.maps.MapLibreMap.OnCameraIdleListener { lastAt = 0L; upd() }; m.addOnCameraIdleListener(l)
        val mv = org.maplibre.android.maps.MapLibreMap.OnCameraMoveListener { val now = android.os.SystemClock.uptimeMillis()
            if (now - lastAt < KeepOut.MOVE_MS) return@OnCameraMoveListener
            lastAt = now   // 0.6.76 F1a: throttle stamp set before the tiny-move check
            val c = m.cameraPosition; val p = lastCam
            if (p != null && KeepOut.tiny(p.zoom, c.zoom, p.bearing, c.bearing, p.tilt, c.tilt, runCatching { val a = m.projection.toScreenLocation(p.target!!); val b = m.projection.toScreenLocation(c.target!!); Math.hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()) }.getOrDefault(99.0))) return@OnCameraMoveListener
            upd() }
        m.addOnCameraMoveListener(mv)
        try { kotlinx.coroutines.awaitCancellation() } finally { m.removeOnCameraIdleListener(l); m.removeOnCameraMoveListener(mv) } }
    androidx.compose.foundation.layout.Box(modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize().semantics {   // vc113 MF3.5: TalkBack "Place actions" = the long-press menu at the map centre
            customActions = listOf(CustomAccessibilityAction(LongPressMenu.A11Y_ACTION) { map?.cameraPosition?.target?.let { t -> LongPressMenu.lastYou = false; lp(LatLon(t.latitude, t.longitude)) }; map != null }) })
        // 0.6.97 F59 a11y [S(b)]: the dot is a MapLibre layer, so a non-interactive node at its screen point reads "Your location".
        map?.let { m -> me?.let { y -> camTick; runCatching { m.projection.toScreenLocation(LatLng(y.lat, y.lng)) }.getOrNull()?.let { q -> val half = MapLabelKit.YOU_KEEPOUT_DP * ctx.resources.displayMetrics.density
            androidx.compose.foundation.layout.Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((q.x - half).toInt(), (q.y - half).toInt()) }.size((2 * MapLabelKit.YOU_KEEPOUT_DP).dp)
                .semantics { contentDescription = MapLabels.YOU_A11Y }.testTag("map:you")) } } }
        // 0.6.97 F60d: MY PIN tap box (window px, read by RoseTapMapView), its a11y node (P7, no touch handler) and the flyout / full view / edit sheet.
        val pinBox = map?.let { m -> planPin?.let { pp -> camTick; runCatching { m.projection.toScreenLocation(LatLng(pp.lat, pp.lng)) }.getOrNull()?.let { q -> PinTap.box(q.x, q.y, ctx.resources.displayMetrics.density) } } }
        SideEffect { val l = IntArray(2).also { mapView.getLocationInWindow(it) }; pinTgt.rect = pinBox?.let { android.graphics.RectF(it).apply { offset(l[0].toFloat(), l[1].toFloat()) } } }
        pinRec?.let { rec -> pinBox?.let { b -> val dn = ctx.resources.displayMetrics.density
            androidx.compose.foundation.layout.Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(b.left.toInt(), b.top.toInt()) }.size((b.width() / dn).dp, (b.height() / dn).dp)
                .semantics { contentDescription = PinTap.a11y(rec.savedName, rec.photo, rec.note.isNotBlank())
                    onClick(PinTap.A_NOTE) { pinUi = if (pinFly()) PinTap.Ui.FLYOUT else PinTap.Ui.EDIT; true }
                    customActions = listOf(CustomAccessibilityAction(PinTap.A_NOTE) { pinUi = if (pinFly()) PinTap.Ui.FLYOUT else PinTap.Ui.EDIT; true },
                        CustomAccessibilityAction(PinTap.A_FULL) { pinUi = if (pinFly()) PinTap.Ui.FULL else PinTap.Ui.EDIT; true },
                        CustomAccessibilityAction(PinTap.A_EDIT) { pinUi = PinTap.Ui.EDIT; true }) }.testTag(PinTap.TAG))
            if (pinUi == PinTap.Ui.FLYOUT) { val w = PinTap.FLY_W_DP * dn; val h = PinTap.FLY_H_DP * dn; val l = IntArray(2).also { mapView.getLocationInWindow(it) }
                val kos = KeepOut.all(mapView.width, mapView.height, dn).map { (_, r) -> PinTap.R(r.left - l[0], r.top - l[1], r.right - l[0], r.bottom - l[1]) } +
                    listOfNotNull(me?.let { y -> runCatching { map?.projection?.toScreenLocation(LatLng(y.lat, y.lng)) }.getOrNull()?.let { q -> val k = MapLabelKit.YOU_KEEPOUT_DP * dn; PinTap.R(q.x - k, q.y - k, q.x + k, q.y + k) } })
                val spot = PinTap.place(PinTap.R(b.left, b.top, b.right, b.bottom), w, h, PinTap.GAP_DP * dn, kos, mapView.width.toFloat(), mapView.height.toFloat())
                if (spot == null) LaunchedEffect(Unit) { pinUi = PinTap.Ui.FULL }   // P-C3: no free side, so the full view
                else PinFlyout(rec, ctx, Modifier.offset { androidx.compose.ui.unit.IntOffset(spot.second.l.toInt(), spot.second.t.toInt()) }.size(PinTap.FLY_W_DP.dp, PinTap.FLY_H_DP.dp),
                    onEdit = { pinUi = PinTap.Ui.EDIT }, onClose = { pinUi = PinTap.Ui.NONE }, onNavigate = PinNav.of(rec, onPinNavigate)?.let { f -> { pinUi = PinTap.Ui.NONE; f() } }, sub = pinTailText) }
            if (pinUi == PinTap.Ui.FULL) PinFullView(rec, ctx, onEdit = { pinUi = PinTap.Ui.EDIT }, onClose = { pinUi = PinTap.Ui.NONE }, onNavigate = PinNav.of(rec, onPinNavigate)?.let { f -> { pinUi = PinTap.Ui.NONE; f() } }, sub = pinTailText)
            if (pinUi == PinTap.Ui.EDIT) { val at = rec.t.at
                PinEditSheet(Place(rec.name, at, rec.note), Places.rounded(at), { n, note -> when (val t = rec.t) {
                        is PinNotes.Target.Saved -> Places.save(ctx, PinEdit.apply(Places.load(ctx), t.place, n, note))
                        is PinNotes.Target.Mine -> PinNotes.saveMine(ctx, at, n, note) }; pinRev++; onPinSaved(); pinUi = PinTap.Ui.NONE }, { pinUi = PinTap.Ui.NONE },
                    photo = rememberPinPhoto(at, pinRev) { pinRev++ }) } } }
        // 0.6.97 HOME v1-c-c MF-H3: HOME tap box on the drawn square (window px, read by RoseTapMapView), its a11y node and flyout / full view / edit.
        val homeBox = homeAt?.let { q -> HomeTap.box(q.x, q.y, ctx.resources.displayMetrics.density) }
        SideEffect { val l = IntArray(2).also { mapView.getLocationInWindow(it) }; homeTgt.rect = homeBox?.let { android.graphics.RectF(it.l + l[0], it.t + l[1], it.r + l[0], it.b + l[1]) } }
        homeRec?.let { rec -> homeBox?.let { b -> val dn = ctx.resources.displayMetrics.density; val has = HomeTap.hasData(rec)
            androidx.compose.foundation.layout.Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(b.l.toInt(), b.t.toInt()) }.size(((b.r - b.l) / dn).dp, ((b.b - b.t) / dn).dp)
                .semantics { contentDescription = HomeTap.a11y(rec.savedName, rec.photo, rec.note.isNotBlank())
                    onClick(PinTap.A_NOTE) { homeUi = if (has) PinTap.Ui.FLYOUT else PinTap.Ui.EDIT; true }
                    customActions = listOf(CustomAccessibilityAction(PinTap.A_NOTE) { homeUi = if (has) PinTap.Ui.FLYOUT else PinTap.Ui.EDIT; true },
                        CustomAccessibilityAction(PinTap.A_FULL) { homeUi = if (has) PinTap.Ui.FULL else PinTap.Ui.EDIT; true },
                        CustomAccessibilityAction(PinTap.A_EDIT) { homeUi = PinTap.Ui.EDIT; true }) }.testTag(HomeTap.TAG))
            if (homeUi == PinTap.Ui.FLYOUT) { val w = PinTap.FLY_W_DP * dn; val h = PinTap.FLY_H_DP * dn; val l = IntArray(2).also { mapView.getLocationInWindow(it) }
                val kos = KeepOut.all(mapView.width, mapView.height, dn).map { (_, r) -> PinTap.R(r.left - l[0], r.top - l[1], r.right - l[0], r.bottom - l[1]) } +
                    listOfNotNull(me?.let { y -> runCatching { map?.projection?.toScreenLocation(LatLng(y.lat, y.lng)) }.getOrNull()?.let { q -> val k = MapLabelKit.YOU_KEEPOUT_DP * dn; PinTap.R(q.x - k, q.y - k, q.x + k, q.y + k) } })
                val spot = PinTap.place(b, w, h, PinTap.GAP_DP * dn, kos, mapView.width.toFloat(), mapView.height.toFloat())
                if (spot == null) LaunchedEffect(Unit) { homeUi = PinTap.Ui.FULL }
                else PinFlyout(rec, ctx, Modifier.offset { androidx.compose.ui.unit.IntOffset(spot.second.l.toInt(), spot.second.t.toInt()) }.size(PinTap.FLY_W_DP.dp, PinTap.FLY_H_DP.dp),
                    onEdit = { homeUi = PinTap.Ui.EDIT }, onClose = { homeUi = PinTap.Ui.NONE }) }
            if (homeUi == PinTap.Ui.FULL) PinFullView(rec, ctx, onEdit = { homeUi = PinTap.Ui.EDIT }, onClose = { homeUi = PinTap.Ui.NONE })
            if (homeUi == PinTap.Ui.EDIT) { val at = rec.t.at
                PinEditSheet(Place(rec.name, at, rec.note), Places.rounded(at), { n, note -> when (val t = rec.t) {
                        is PinNotes.Target.Saved -> Places.save(ctx, PinEdit.apply(Places.load(ctx), t.place, n, note))
                        is PinNotes.Target.Mine -> PinNotes.saveMine(ctx, at, n, note, PinNotes.HOME) }; homeRev++; homeUi = PinTap.Ui.NONE }, { homeUi = PinTap.Ui.NONE },
                    photo = rememberPinPhoto(at, homeRev) { homeRev++ }) } } }
        map?.let { m -> if (alts.isNotEmpty() && nav != null && nav.size >= 2) { camTick
            val proj = { l: LatLon -> runCatching { m.projection.toScreenLocation(LatLng(l.lat, l.lng)).let { AltRoutes.Pt(it.x, it.y) } }.getOrNull() }
            AltMapLabels(nav.mapNotNull(proj), alts.map { a -> a to a.path.mapNotNull(proj) }, altFastest, me?.let(proj), (dest?.first ?: nav.last()).let(proj),
                mapView.width.toFloat(), mapView.height.toFloat(), altBottomDp, Themes.current?.let { ThemeMap.nightOps(it) } == true, padStartDp, onPick = onAltPick) } }
        chooser?.let { hs -> RouteChooser(hs, { selRid = it.rid; chooser = null }, { chooser = null }) }
        hazList?.let { hs -> androidx.compose.material3.AlertDialog(onDismissRequest = { hazList = null }, confirmButton = { androidx.compose.material3.TextButton({ hazList = null }) { androidx.compose.material3.Text("Close") } },
            title = { androidx.compose.material3.Text("⚠ ${hs.size} hazards here") }, text = { androidx.compose.foundation.layout.Column { hs.forEach { androidx.compose.material3.Text(it, modifier = Modifier.padding(vertical = 6.dp)) } } }) }
        // vc113 item 1: the collapsible route legend panel is removed; its rows (RouteKey.rows) live in Layers › Routes.
        if (mpp > 0) ScaleBar(mpp, Modifier.align(androidx.compose.ui.Alignment.BottomStart).padding(bottom = MapAttr.overlayBottom()))   // 0.6.53 #13: small, bottom-left
        // 0.6.43: always-on offline-roads status (independent of Wi-Fi / online), tap for detail
        val roads = remember(base, dlStatus) { runCatching { MapTiles.Status.of(ctx) }.getOrNull() }
        var roadsOpen by remember { mutableStateOf(false) }
        // 0.6.53 #15: the offline-roads line fades out after 3 s (full detail stays in Settings and the mesh-map ⓘ)
        var roadsShown by remember { mutableStateOf(true) }
        LaunchedEffect(roads, roadsOpen) { if (!roadsOpen) { roadsShown = true; kotlinx.coroutines.delay(MapTiles.Status.FADE_MS); roadsShown = false } }
        roads?.let { r -> androidx.compose.animation.AnimatedVisibility(roadsShown || roadsOpen, Modifier.align(androidx.compose.ui.Alignment.TopStart).padding(top = RoadsChip137.TOP_DP.dp).testTag("map:roadsChip"),   // vc137 (Skippy tap-steal 1): off the rose cluster
            enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) { Column(Modifier.padding(start = 8.dp)
            .background(androidx.compose.ui.graphics.Color(0xCC101418), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            .clickable { roadsOpen = !roadsOpen }.padding(horizontal = 8.dp, vertical = 4.dp)) {
            androidx.compose.material3.Text(MapTiles.Status.summary(r), color = androidx.compose.ui.graphics.Color(0xFFF2F2F2), fontSize = 16.sp)
            if (roadsOpen) MapTiles.Status.lines(r).forEach { androidx.compose.material3.Text(it, color = androidx.compose.ui.graphics.Color(0xFFB0B4BA), fontSize = 16.sp) } } } }
        val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u ->
            if (u != null) { dlStatus = "Importing starter roads…"; kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val st = MapTiles.importStarter(ctx, u); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { dlStatus = st; base = MapTiles.state(ctx)
                    if (base == BaseMap.STARTER) { usingBuiltin = false; style = null; map?.let { gate.swap(it, MapTiles.pmStyle(ctx, MapTiles.starterFile(ctx)), onStyleRef[0] ?: Style.OnStyleLoaded { s2 -> style = s2 }) } } } } } }
        LaunchedEffect(AutoLoad139.done) { if (AutoLoad139.done > 0) { val b2 = MapTiles.state(ctx); if (b2 == BaseMap.STARTER && base != BaseMap.STARTER) { base = b2   // vc139 item 1: side-loaded starter, no picker
            usingBuiltin = false; style = null; map?.let { gate.swap(it, MapTiles.pmStyle(ctx, MapTiles.starterFile(ctx)), onStyleRef[0] ?: Style.OnStyleLoaded { s2 -> style = s2 }) } } } }
        val prefs = remember { ctx.getSharedPreferences("bugout", android.content.Context.MODE_PRIVATE) }
        var askStarter by remember { mutableStateOf(base == BaseMap.BUILTIN_LOW && !prefs.getBoolean("starterAsked", false)) }
        if (askStarter) androidx.compose.material3.AlertDialog({ askStarter = false; prefs.edit().putBoolean("starterAsked", true).apply() },
            confirmButton = { androidx.compose.material3.TextButton({ askStarter = false; prefs.edit().putBoolean("starterAsked", true).apply()
                pick.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) }) { androidx.compose.material3.Text("Pick starter-tiles.zip") } },
            dismissButton = { androidx.compose.material3.TextButton({ askStarter = false; prefs.edit().putBoolean("starterAsked", true).apply() }) { androidx.compose.material3.Text("Not now") } },
            title = { androidx.compose.material3.Text("Import starter roads?") },
            text = { androidx.compose.material3.Text("If this app came over Bluetooth, the sender also sent ${StarterTiles.ZIP_NAME} (roads around them). It is in Files › Download. Import it so roads show now?") })
        var roadsHidden by remember { mutableStateOf(prefs.getString(RoadsBanner140.HIDDEN_KEY, null)) }
        val roadsShow = RoadsBanner140.show(base, prefs.getString("offline_key", null) != null || dlStatus?.startsWith(RoadsBanner140.SAVED_PREFIX) == true, usingBuiltin, roadsHidden)
        val hideRoads = { roadsHidden = RoadsBanner140.hideKey(base, usingBuiltin); prefs.edit().putString(RoadsBanner140.HIDDEN_KEY, roadsHidden).apply() }
        androidx.activity.compose.BackHandler(enabled = roadsShow) { hideRoads() }   // vc140: back always dismisses it
        if (roadsShow) MapRoadsBanner(dlStatus, Modifier.align(androidx.compose.ui.Alignment.TopCenter),
            starter = base == BaseMap.STARTER, onClose = hideRoads, onImport = { pick.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) }) {
            val c = me ?: home ?: Dfw.CENTER   // vc139 Skippy P3-4: one labeled demo fallback, no second literal
            dlStatus = "Starting download…"
            OfflineArea.ensureEv(ctx, c, "map roads") { ev -> dlStatus = ev.text
                if (ev is OfflineArea.Ev.Done) { base = MapTiles.state(ctx); usingBuiltin = false; style = null; map?.let { gate.swap(it, Style.Builder().fromUri(StyleSwap137.url(DayNight126.day, StyleSwap137.online(ctx), StyleSwap137.darkTheme(Themes.now()))), onStyleRef[0] ?: Style.OnStyleLoaded { s2 -> style = s2 }) } } } }
    }
}

/** US scale bar: picks a round ft / mi length that fits ~120 dp. */
@Composable
fun ScaleBar(metersPerPx: Double, modifier: Modifier = Modifier) {
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val maxFt = metersPerPx * 120 * density * 3.28084
    val steps = listOf(50.0, 100.0, 250.0, 500.0, 1000.0, 2640.0, 5280.0, 10560.0, 26400.0, 52800.0, 105600.0, 264000.0)
    val ft = steps.lastOrNull { it <= maxFt } ?: steps.first()
    val widthDp = (ft / 3.28084 / metersPerPx / density).toFloat()
    val label = ScaleLabel.label(metersPerPx, density)
    // 0.6.28 Saxon: inset from the left edge (plus a light backing) so the label and bar are never clipped.
    // 0.6.53 #13 (Da Vinci): no box. White text with a dark shadow over a thin white bar with a dark edge, readable on any tile.
    androidx.compose.foundation.layout.Column(modifier.padding(start = ScaleBarInset.START_DP.dp).keepOut(MapAttr.KO_SCALE)) {   // vc113 item 4: labels / pins / chips keep off it (cleared when mpp <= 0 drops it)
        androidx.compose.material3.Text(label, style = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, color = androidx.compose.ui.graphics.Color.White,
            shadow = androidx.compose.ui.graphics.Shadow(androidx.compose.ui.graphics.Color.Black, blurRadius = 4f)))
        androidx.compose.foundation.layout.Box(Modifier.width(widthDp.dp).height(4.dp).background(androidx.compose.ui.graphics.Color(0xCC000000)).padding(1.dp).background(androidx.compose.ui.graphics.Color.White))
    }
}

/** 0.6.40: never a silent blank map. */
@Composable
fun MapRoadsBanner(status: String?, modifier: Modifier = Modifier, starter: Boolean = false, onClose: () -> Unit = {}, onImport: () -> Unit = {}, onDownload: () -> Unit) {
    Column(modifier.padding(top = 56.dp, start = 10.dp, end = 10.dp).fillMaxWidth()
        .background(androidx.compose.ui.graphics.Color(0xE6101418), androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).padding(10.dp)) {
        androidx.compose.material3.Text(MapTiles.BANNER, color = androidx.compose.ui.graphics.Color(0xFFE69F00), fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        androidx.compose.material3.Text(if (starter) MapTiles.STARTER_SUB else MapTiles.BANNER_SUB, color = androidx.compose.ui.graphics.Color(0xFFF2F2F2), fontSize = 16.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            androidx.compose.material3.Button(onDownload, Modifier.weight(1f)) { androidx.compose.material3.Text("Download online", fontSize = 16.sp) }
            androidx.compose.material3.OutlinedButton({}, Modifier.weight(1f), enabled = false) { androidx.compose.material3.Text(MapTiles.NEARBY_SOON, fontSize = 16.sp) } }
        androidx.compose.material3.TextButton(onImport) { androidx.compose.material3.Text("Import ${StarterTiles.ZIP_NAME} (from Download)", fontSize = 16.sp) }
        androidx.compose.material3.TextButton(onClose, Modifier.testTag(RoadsBanner140.CLOSE_TAG)) { androidx.compose.material3.Text(RoadsBanner140.CLOSE, fontSize = 16.sp) }   // vc140: same TextButton style as Import
        status?.let { androidx.compose.material3.Text(it, color = androidx.compose.ui.graphics.Color(0xFFB0B4BA), fontSize = 16.sp) }
        runCatching { MapTiles.Status.lines(MapTiles.Status.of(LocalContext.current)) }.getOrNull()?.forEach { androidx.compose.material3.Text(it, color = androidx.compose.ui.graphics.Color(0xFFF2F2F2), fontSize = 16.sp) }
        androidx.compose.material3.Text(MapTiles.SHARE_NOTE, color = androidx.compose.ui.graphics.Color(0xFFB0B4BA), fontSize = 16.sp)
    }
}

/** 0.6.77: attribution, logo, scale bar and legend sit on the MEASURED tab bar (system nav inset included, NavBar.liveDp)
 *  plus a small gap, all in dp converted at run time. No fixed 96 dp / 56 dp offsets that assume one phone. */
/** 0.6.78 P0-2: everything also clears the MEASURED bottom chrome (the "Show" strip or open sheet, tab bar included), and the
 *  scale bar / legend stack ABOVE the measured logo + credits row, so the licence credits are never covered. No guessed logo width. */
object MapAttr { const val GAP_DP = 8f; const val STACK_DP = 4f
    const val KO_SCALE = "scalebar"; const val KO_ATTRIB = "attrib"   // vc113 item 4 keep-outs (ROOT px, like every KeepOut rect; A2-MF4b)
    /** vc113 item 4: union of the logo and (i) badges (root px after [toRoot]); null when none is shown. */
    fun union(rs: List<android.graphics.RectF>): androidx.compose.ui.geometry.Rect? = if (rs.isEmpty()) null else
        androidx.compose.ui.geometry.Rect(rs.minOf { it.left }, rs.minOf { it.top }, rs.maxOf { it.right }, rs.maxOf { it.bottom })
    private val chrome = mutableFloatStateOf(0f); var chromeDp: Float get() = chrome.floatValue; set(v) { chrome.floatValue = v }
    private val logoW = mutableFloatStateOf(0f); var logoWdp: Float get() = logoW.floatValue; set(v) { logoW.floatValue = v }
    private val badgeH = mutableFloatStateOf(0f); var badgeHdp: Float get() = badgeH.floatValue; set(v) { badgeH.floatValue = v }
    fun bottomDp(barDp: Float = NavBar.liveDp, chromeDp: Float = this.chromeDp) = maxOf(barDp, chromeDp) + GAP_DP
    fun overlayBottomDp(barDp: Float = NavBar.liveDp, chromeDp: Float = this.chromeDp, badgeDp: Float = badgeHdp) = bottomDp(barDp, chromeDp) + badgeDp + STACK_DP
    fun overlayBottom() = androidx.compose.ui.unit.Dp(overlayBottomDp())
    fun px(dp: Float, density: Float) = (dp * density).toInt()
    fun attrLeftDp(logoDp: Float = logoWdp) = GAP_DP + logoDp + STACK_DP
    fun apply(m: org.maplibre.android.maps.MapLibreMap, density: Float, insetLeftPx: Int = 0) { val b = px(bottomDp(), density)
        m.uiSettings.setAttributionMargins(insetLeftPx + px(attrLeftDp(), density), 0, 0, b); m.uiSettings.setLogoMargins(insetLeftPx + px(GAP_DP, density), 0, 0, b) }
    /** Reads the real logo / attribution view sizes after layout. */
    fun measure(v: MapView, density: Float) { if (density <= 0f) return
        // MapLibre 11 adds the logo and the (i) attribution as ImageView children without public ids: take the visible ones in the bottom-left quarter.
        fun all(g: android.view.ViewGroup): List<android.view.View> = (0 until g.childCount).flatMap { val c = g.getChildAt(it); listOf(c) + ((c as? android.view.ViewGroup)?.let(::all) ?: emptyList()) }
        val loc = IntArray(2).also { v.getLocationInWindow(it) }
        val badges = all(v).filter { it is android.widget.ImageView && it.visibility == android.view.View.VISIBLE && it.width > 0 }.filter { b ->
            val p = IntArray(2).also { b.getLocationInWindow(it) }; p[0] - loc[0] < v.width / 2 && p[1] - loc[1] > v.height / 4 }   // 0.6.81 #4: in nav at 1.5x the chrome lifts the logo above mid-screen; still measure it
        val w = badges.minByOrNull { IntArray(2).also { a -> it.getLocationInWindow(a) }[0] }?.width ?: 0
        val h = badges.maxOfOrNull { it.height } ?: 0
        if (w / density != logoWdp) logoWdp = w / density; if (h / density != badgeHdp) badgeHdp = h / density
        val r0 = rootInWindow(v)   // A2-MF4b: KeepOut is root px; the badges are measured in window px, so subtract the compose root's window offset
        KeepOut.set(KO_ATTRIB, union(badges.map { b -> val p = IntArray(2).also { b.getLocationInWindow(it) }; android.graphics.RectF((p[0] - r0[0]).toFloat(), (p[1] - r0[1]).toFloat(), (p[0] - r0[0] + b.width).toFloat(), (p[1] - r0[1] + b.height).toFloat()) }), density) }
    /** A2-MF4b: window offset of the Compose root that owns [v] (boundsInRoot origin); falls back to the window root view. */
    fun rootInWindow(v: android.view.View): IntArray { val root = generateSequence(v.parent as? android.view.View) { it.parent as? android.view.View }
            .firstOrNull { it.javaClass.name.endsWith("AndroidComposeView") } ?: v.rootView
        return IntArray(2).also { root.getLocationInWindow(it) } } }   // vc113 item 4: hidden = cleared

/** 0.6.71: every camera move this file makes is marked as ours, so a route fit or follow ease is never taken for a user zoom (pinch, keys). */
object CamOwn { @Volatile var pending = false }
private fun org.maplibre.android.maps.MapLibreMap.ownEase(u: org.maplibre.android.camera.CameraUpdate, ms: Int) { CamOwn.pending = true; easeCamera(u, ms) }
private fun org.maplibre.android.maps.MapLibreMap.ownEase(u: org.maplibre.android.camera.CameraUpdate, ms: Int, easing: Boolean) { CamOwn.pending = true; easeCamera(u, ms, easing) }
private fun org.maplibre.android.maps.MapLibreMap.ownEase(u: org.maplibre.android.camera.CameraUpdate) { CamOwn.pending = true; easeCamera(u) }
private fun org.maplibre.android.maps.MapLibreMap.ownMove(u: org.maplibre.android.camera.CameraUpdate) { CamOwn.pending = true; moveCamera(u) }
private fun org.maplibre.android.maps.MapLibreMap.ownAnimate(u: org.maplibre.android.camera.CameraUpdate, ms: Int) { CamOwn.pending = true; animateCamera(u, ms) }

/** 0.6.79: the scale-bar label as a pure function (also logged on camera idle as evidence it follows zoom). */
object ScaleLabel { private val STEPS = listOf(50.0, 100.0, 250.0, 500.0, 1000.0, 2640.0, 5280.0, 10560.0, 26400.0, 52800.0, 105600.0, 264000.0)
    fun feet(metersPerPx: Double, density: Float) = (metersPerPx * 120 * density * 3.28084).let { mx -> STEPS.lastOrNull { it <= mx } ?: STEPS.first() }
    fun label(metersPerPx: Double, density: Float): String = Us.scale(feet(metersPerPx, density) / 3.28084) }

/** vc134 item 2: the Alt card camera (own move, read-only on GpsHub/heading). Reduce Motion = jump. */
private object AltFit134 {
    fun fit(m: org.maplibre.android.maps.MapLibreMap, ctx: android.content.Context, path: List<LatLon>, padTopDp: Float, followZoom: Double?) {
        val dm = ctx.resources.displayMetrics; val dn = dm.density
        val pd = AltCam134.pads(AltCam134.topDp.takeIf { it > 0f } ?: padTopDp, AltCam134.sheetDp, dm.widthPixels / dn, dm.heightPixels / dn)
        val b = org.maplibre.android.geometry.LatLngBounds.fromLatLngs(path.map { LatLng(it.lat, it.lng) })
        val cp = m.getCameraForLatLngBounds(b, intArrayOf((pd.l * dn).toInt(), (pd.t * dn).toInt(), (pd.r * dn).toInt(), (pd.b * dn).toInt()), AltCam134.FIT_BEARING, AltCam134.FIT_PITCH) ?: return
        val pos = org.maplibre.android.camera.CameraPosition.Builder(cp).zoom(AltCam134.zoom(cp.zoom, followZoom)).tilt(AltCam134.FIT_PITCH).bearing(AltCam134.FIT_BEARING).build()
        BLog.i("BugOutCam") { "fit: alt card (that route only) z=%.1f".format(pos.zoom) }
        if (LayersTheme130.reduceMotion(ctx)) m.ownMove(CameraUpdateFactory.newCameraPosition(pos)) else m.ownEase(CameraUpdateFactory.newCameraPosition(pos), AltCam134.EASE_MS, true)
    }
}
