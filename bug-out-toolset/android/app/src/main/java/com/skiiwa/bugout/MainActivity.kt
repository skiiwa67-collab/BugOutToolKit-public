@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.skiiwa.bugout

import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.em
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.border
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.graphics.asImageBitmap
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.snapshots.SnapshotStateList
import org.maplibre.android.MapLibre

enum class Screen(val title: String, val art: Int) {
    HOME("Home", R.drawable.art_01_home_trigger),
    MAP("Map", R.drawable.art_02_map_dark),
    GROUP("Group", R.drawable.art_03_group),
    INVENTORY("Gear", R.drawable.art_04_inventory),   // 0.6.54 (Perseus): same name as the tab
    SCENARIO("Scenario", R.drawable.art_05_scenario_picker),
    ROUTE("Route", R.drawable.art_06_route_detail_override),
    PEOPLE("People", R.drawable.art_07_people),
    DRILL("Drill", R.drawable.art_08_drill),
    SETTINGS("Settings", R.drawable.art_09_settings),
    REPORTS("Reports", R.drawable.art_06_route_detail_override),
    LEGEND("Legend", R.drawable.art_legend),
    VAULT("Documents", R.drawable.art_09_settings),
    PLANS("My plans", R.drawable.art_09_settings),   // 0.6.16
    HISTORY("History", R.drawable.art_09_settings),   // 0.6.67 travel history v1.2.2a
}

val Bg = Color(0xFF0E1116); val Fg = Color(0xFFE8ECF1); val NeutralInk = Color(0xFFF2F2F2); val Red = Color(0xFFE53935); val Green = Color(0xFF2ECC71)

class MainActivity : androidx.fragment.app.FragmentActivity() {   // FragmentActivity: BiometricPrompt (vault)
    companion object { const val SPLASH_MIN_MS = 600L }
    /** Debug only: re-open the mesh map when the activity is already running (adb verification). */
    /** 0.6.52: launchMode=singleTop so a second start while running is delivered here (0.6.51 only brought the task to front). */
    override fun onNewIntent(intent: android.content.Intent) { super.onNewIntent(intent); setIntent(intent)
        ShotOverride.fromIntent(intent)   // 0.6.55 debug-only screenshot override (no-op in release)
        if (intent?.getBooleanExtra(Pip.EXTRA_END, false) == true) PipFeed.askEnd = true   // 0.6.88 PiP End trip -> full-screen End confirm
        Themes.init(this); Manifest139.load(this); AutoLoad139.start(this); Trust139.init(java.io.File(filesDir, "trust139.json")); if (BuildConfig.DEBUG) intent?.getStringExtra("theme")?.let { f -> Themes.loaded?.ok?.firstOrNull { it.file == f }?.let { Themes.choose(this, it) } }   // 0.6.59 debug shot hook
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("mapLight", false) == true) MapStyleAsset.light = true   // 0.6.58 shield check
        if (BuildConfig.DEBUG) GpsLine.debugHooks(intent?.getStringExtra("gpsline"), intent?.getBooleanExtra("gpslineOff", false) == true)   // vc113 AT5.16 / AT5.9-e debug-only measurement hooks
        if (BuildConfig.DEBUG && intent.getBooleanExtra("openMeshMap", false)) { MeshMap.demo = intent.getBooleanExtra("meshDemo", false); MeshMap.open = true }
        // 0.6.74: a saved Mesh-on starts the radios at launch (it used to wait until Settings or diagnostics was opened).
        runCatching { MeshPrefs.load(applicationContext); MeshRuntime.sync(applicationContext) }.onFailure { android.util.Log.w("BugOutMesh", "mesh start failed (${it.javaClass.simpleName})") } }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); Settings136.save(outState) }; override fun onCreate(savedInstanceState: Bundle?) { Settings136.restore(savedInstanceState)
        super.onCreate(savedInstanceState); StateWarm137.warm(); SpeedCam127.load(this)   // vc137: global snapshot state created before setContent   // vc126c item 5
        Places.appCtx = applicationContext   // vc115 B: search binds to the validated network
        PipMap.lowRam = (getSystemService(ACTIVITY_SERVICE) as? android.app.ActivityManager)?.isLowRamDevice == true   // 0.6.96 F27g
        ShotOverride.fromIntent(intent)   // 0.6.55 debug-only screenshot override (no-op in release)
        if (intent?.getBooleanExtra(Pip.EXTRA_END, false) == true) PipFeed.askEnd = true   // 0.6.88 PiP End trip -> full-screen End confirm
        Themes.init(this); Manifest139.load(this); AutoLoad139.start(this); Trust139.init(java.io.File(filesDir, "trust139.json")); if (BuildConfig.DEBUG) intent?.getStringExtra("theme")?.let { f -> Themes.loaded?.ok?.firstOrNull { it.file == f }?.let { Themes.choose(this, it) } }   // 0.6.59 debug shot hook
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("mapLight", false) == true) MapStyleAsset.light = true   // 0.6.58 shield check
        if (BuildConfig.DEBUG) GpsLine.debugHooks(intent?.getStringExtra("gpsline"), intent?.getBooleanExtra("gpslineOff", false) == true)   // vc113 AT5.16 / AT5.9-e debug-only measurement hooks
        if (BuildConfig.DEBUG) HeadingLadder.force = getSharedPreferences("general", 0).getBoolean(HeadingLadder.PREF, false) || intent?.getBooleanExtra("forceHeading", false) == true   // 0.6.70 Developer toggle
        org.maplibre.android.log.Logger.setLoggerDefinition(RedactingMapLog)   // never log the traffic key
        MapLibre.getInstance(applicationContext)
        ShotPolicy.load(applicationContext)   // 0.6.94 Allow screenshots (missing/corrupt = off), read before the first frame
        Pip.resecure(this); PipHooks.attach(this)   // 0.6.90 #9 re-apply secure; 0.6.88: debug PiP hook (no-op in release)
        GpsHub.load(applicationContext)   // 0.6.85: saved GPS mode (Medium by default)
        // 0.6.14 startup: prefs + key warm-up on IO behind a plain splash, then the app composes.
        setContent { MaterialTheme(colorScheme = darkColorScheme()) {
            val splashStart = remember { System.currentTimeMillis() }
            // 0.6.33: debug builds only - `am start ... --ez openRadioDiag true` opens Radio diagnostics (screenshots / testing).
            var radioDiag by remember { mutableStateOf(BuildConfig.DEBUG && intent?.getBooleanExtra("openRadioDiag", false) == true) }
            LaunchedEffect(Unit) { if (BuildConfig.DEBUG && intent?.getBooleanExtra("openBtPair", false) == true) BtPair.open = true }   // 0.6.36 debug screenshot hook
            if (BtPair.open) BtPairScreen { BtPair.open = false }
            if (MeshMap.open) MeshMapScreen { MeshMap.open = false }   // 0.6.40 Radio Diagnostics v4 3D map
            Composer139Host()   // vc139 item 5: Send composer (dialog; shows over any screen)
            LaunchedEffect(Unit) { if (BuildConfig.DEBUG && intent?.getStringExtra("shot86") != null) { Wire86.sample = true; val s86 = intent?.getStringExtra("shot86"); Wire86.realNav = null; Wire86.open = null; if (s86 in Wire86.REAL_NAV) Wire86.realNav = s86 else Wire86.open = s86 } }   // 0.6.86 debug shot hook (neutral sample data)
            LaunchedEffect(Unit) { if (BuildConfig.DEBUG && intent?.getBooleanExtra("openMeshMap", false) == true) { MeshMap.demo = intent?.getBooleanExtra("meshDemo", false) == true; MeshMap.open = true } }   // 0.6.37: app-level, survives the ⋮ menu / sheets
            if (radioDiag) { LaunchedEffect(Unit) { MeshPrefs.load(applicationContext); MeshRuntime.sync(applicationContext) }; RadioDiagnosticsScreen { radioDiag = false } }
            LaunchedEffect(Unit) { AppAlerts.init(applicationContext); runCatching { FeedWorker.schedule(applicationContext) }; PhotoShare.load(applicationContext); FaceDetectorHealth.onAppStart(); PhotoShare.detector = FaceDetectorHealth.load { TimedFaceDetector(MlKitFaceDetector()) }; AlertTreeParams.load(applicationContext.getSharedPreferences("alerttree", 0)); LifeSafety.load(applicationContext.getSharedPreferences("lifesafety", 0))
                getSharedPreferences("photos", 0).getFloat("blurMi", -1f).takeIf { it > 0 }?.let { LaneFeed.blurMi = it.toDouble() } }
            val ready by produceState(false) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                listOf("general", "bugout", "semi_nogo", "traffic_key").forEach { getSharedPreferences(it, 0).all }; TrafficKey.get(applicationContext) }
                delay(SPLASH_MIN_MS - (System.currentTimeMillis() - splashStart)); value = true }   // 0.6.19 N1: in-app splash (with version) shows >= 600 ms
            if (ready) { Box(Modifier.fillMaxSize()) { App(); if (PipFeed.inPip) PipNavContent(Themes.current?.let { ThemeMap.nightOps(it) } == true) else { PipHooks.Badge(Modifier.align(Alignment.TopCenter).padding(top = 4.dp)) } }   // 0.6.95: the DEBUG tag moved inline into the top chrome (drill banner / app bar)   // 0.6.88 PiP v1: App stays composed underneath
                PipParamsEffect(this@MainActivity) } else Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("BugOutToolKit", color = Fg, fontSize = 22.sp, fontWeight = FontWeight.Bold)   // 0.6.20
                    Text(Declutter.version(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), color = Color(0x99FFFFFF), fontSize = 16.sp) }   // 0.6.18 N1
            } } }   // 0.6.83 #1: no version overlay (splash already shows it in flow)
    }
    // 0.6.85 GPS lifecycle (Chris 4:07 AM, Da Vinci r3.1): foreground + PiP keep GPS on (activity owner); minimized keeps the
    // foreground location service if the OS allows it, otherwise GPS stops; returning to the foreground gets an immediate
    // high-accuracy fix and the dot jumps; fully closed (swiped / finished) = GPS off.
    override fun onStart() { super.onStart(); Hud126.resync(this); GpsHub.appState = "fg"; GpsHub.acquire(this, "activity"); GpsHub.fastFix()
        if (hasLocPerm()) LocationService.start(applicationContext) }
    override fun onPause() { super.onPause(); if (android.os.Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode) GpsHub.appState = "pip" }
    override fun onResume() { super.onResume(); GpsHub.appState = "fg"; Pip.resecure(this) }
    override fun onPostResume() { super.onPostResume(); Brightness.apply(this) }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) Hud126.resync(this) }   // vc126b HUD: live PiP re-sync on every return   // vc118 B2: restore on every resume (PiP is the same window)
    // 0.6.88 PiP v1: GPS is owned by the location FGS; PiP mode changes and onPause/onResume never acquire or release it.
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig); Pip.onMode(this, isInPictureInPictureMode); Hud126.onPipMode(isInPictureInPictureMode) }
    override fun onUserLeaveHint() { super.onUserLeaveHint(); Pip.onLeaveHint(this) }
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); PipMap.onTrim(level) }   // 0.6.96 F27g: PiP map -> text strip
    override fun onStop() { super.onStop(); GpsHub.appState = "bg"; GpsHub.release("activity") }
    override fun onDestroy() { if (isFinishing) LocationService.stop(applicationContext); Hud126.onDestroy(this); super.onDestroy() }
    private fun hasLocPerm() = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    // 0.6.15 item 8 (M7): the adb "--es trafficKey" debug hand-off is REMOVED (it put the key on the adb command line).
    // The key is entered only in Settings › Debug build only › Keys & services (vc124); debug loading is via stdin (tools/, never argv).
}

@Composable
fun App() {
    var screen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(ShotOverride.openScreen?.let { n -> Screen.entries.firstOrNull { it.name == n } } ?: Screen.HOME) }   // survives camera/picker recreation (0.6.9)
    var phase by remember { mutableStateOf(Phase.NORMAL) }
    var showArt by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    (ctx as? android.app.Activity)?.let { ShotPolicy.onScreen(it, ShotPolicy.kindOf(screen)) }   // 0.6.94 Sentinel #1: every screen change, in the body (before the new screen composes/draws), not an effect
    var home by remember { mutableStateOf(ShotOverride.shift(HomeStore.get(ctx))) }   // 0.6.56: debug screenshot override only (release: pass-through); never saved
    var fix by remember { mutableStateOf<GpsFix?>(null) }
    var rawFix by remember { mutableStateOf<GpsFix?>(null) }   // vc113 MF S4 (Saxon): the raw stream exactly as vc111's fix; nav mph + arrival read it, never the held dot
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var lowManual by remember { mutableStateOf(false) }
    var batteryPct by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ctx.getSharedPreferences("general", 0) }.let { Tunables.load(it) } }
    fun saveTun() = Tunables.save(ctx.getSharedPreferences("general", 0))
    val lowPower = PowerPlan.auto(batteryPct, lowManual); val plan = PowerPlan.ofCap(lowPower)
    LaunchedEffect(lowPower) { Themes.setLowPower(lowPower) }   // 0.6.60: theme low-power variant (Helios Eclipse)
    val gpsStale = fix?.stale(nowMs) == true && (GpsHub.ageMs(nowMs) ?: Long.MAX_VALUE) > GpsFix.STALE_MS   // vc112 B6 (vc113 S2 comment): stale = the RAW stream is old (GpsHub.ageMs); held age >= raw age, so the held half adds nothing. Never stale while raw fixes arrive.
    // Stale GPS is shown with its age but never used as live (home wins when set).
    val me: LatLon? = fix?.takeIf { !gpsStale || home == null }?.at
    var drillMode by remember { mutableStateOf(ShotOverride.drill) }   // 0.6.69: debug shotDrill only; release always false
    var lastNonSettings by remember { mutableStateOf(Screen.HOME) }   // 0.6.55: Settings › Back returns here
    LaunchedEffect(screen) { if (screen != Screen.SETTINGS) lastNonSettings = screen }
    val diversionReports = remember { androidx.compose.runtime.mutableStateListOf<DiversionReport>() }   // 0.6.15: filled by the official feed / ground reports (no live source yet)      // set by Simulate 911: drill data never mixes with real
    var scenStartMs by remember { mutableStateOf<Long?>(null) }
    var showWater by remember { mutableStateOf(true) }; var showFirstAid by remember { mutableStateOf(true) }
    var dangerPassed by remember { mutableStateOf(false) }; var plantId by remember { mutableStateOf(false) }
    val deviceSeed = remember { android.provider.Settings.Secure.getString(ctx.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: ME_ID }
    var tier by remember { mutableStateOf(ModeStore.load(ctx)) }   // 0.6.90 #7: the picked mode (Semi) survives a restart
    // 0.6.13 ANR fix: the 3 MB hotspot GeoJSON was parsed on the main thread at launch; now off-thread.
    // 0.6.14 (tinkabot #4): starts as null; routing producers wait for it (no double run, no "No reachable hotspot" flash).
    val hotN by produceState<List<Hotspot>?>(null) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Hotspots.load(ctx) } }
    val hot = hotN ?: emptyList()
    val inv = remember { mutableStateListOf<InvItem>().apply { if (Fakes.on()) SeedRepository.items().filter { it.owner == "me" }.forEach { add(InvItem(Us.convertText(it.name), it.qty)) } } }   // 0.6.87 no-fakes #3: sample gear only in debug + Demo
    var scenario by remember { mutableStateOf(Scenario.EARTHQUAKE) }
    val from = mapCenter(me, home)
    val reports = remember { mutableStateListOf<Report>() }
    var overrideReports by remember { mutableStateOf(false) }
    val audit = remember { AuditLog() }
    var sheet by remember { mutableStateOf(MapSheet.NONE) }
    var addName by remember { mutableStateOf<String?>(null) }   // 0.6.53: non-null = Places "Add place" mode (crosshair on the map)
    var trafficOn by remember { LiveTraffic126.state(ctx) }          // vc126c: ON by default, user Off saved; online only; display only
    var trafficAt by remember { mutableStateOf<Long?>(null) }

    var familyLines by remember { mutableStateOf(true) }
    var poisOn by remember { mutableStateOf(false) }   // 0.6.14: hotspot dots hidden by default (Layers → Hazards/POIs), clustered when on   // ON by default for logged-in family
    val reunionOn = remember { mutableStateMapOf<String, Boolean>() }
    val hasFuel = inv.any { isFuel(it.name) }
    // 0.6.76 (Chris 11:34-11:37): no seeded family. Members are added by hand on the Family screen; nothing family runs until
    // family routing is ON there and at least one member exists. The old sample family shows only in Demo mode.
    LaunchedEffect(Unit) { FamilyStore.load(ctx); DemoMode.load(ctx) }
    val family = FamilyStore.live() + (if (Fakes.on()) SampleFamily.members.filter { it.loggedIn } else emptyList())
    // 0.6.76 (Skippy P1): reunion / to-member routes start ONLY from a real GPS fix or a start the user chose. Never Home/DFW center silently.
    var famStartPick by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = Saves.LATLON) { mutableStateOf<LatLon?>(null) }   // 0.6.78 #5
    val famFrom: LatLon? = fix?.at ?: famStartPick
    val parentAt = famFrom ?: mapCenter(me, home)
    val scoped = FeatureMenus.scoped(reports, drillMode)
    val scenHaz = DrillHazards.of(scenario, drillMode, scenStartMs)   // 0.6.69 (Saxon): sample hazards only while a drill runs, labelled DRILL
    val famHazards = scenHaz + FeatureMenus.activeHazards(if (overrideReports) FeatureMenus.withoutMyReports(scoped) else scoped, nowMs)
    val triage = remember { mutableStateMapOf<String, FamilyMember>() }
    fun tri(m: FamilyMember) = triage[m.name] ?: m
    val homeAt = home ?: parentAt
    // Route keys snap to ~100 m so GPS jitter doesn't restart routing on every fix.
    fun snap(p: LatLon) = LatLon(Math.round(p.lat * 1000) / 1000.0, Math.round(p.lng * 1000) / 1000.0)
    val homeK = snap(homeAt); val parentK = snap(parentAt); val famFromK = famFrom?.let { snap(it) }
    // ROAD ROUTING (0.6.5): offline Valhalla on the phone. Only verified closures (scenario + A3+) are hard excludes.
    var truck by remember { mutableStateOf(TruckStore.load(ctx)) }   // 0.6.80 #1: persisted rig
    var truckOk by remember { mutableStateOf(TruckStore.confirmed(ctx)) }   // 0.6.81 #5: user-confirmed flag (persisted)
    val setTruck: (Truck) -> Unit = { t -> if (TruckStore.valid(t)) { truck = t; if (!truckOk) { truckOk = true; TruckStore.confirm(ctx) } } }   // invalid never replaces the last good rig
    LaunchedEffect(truck) { TruckStore.save(ctx, truck) }
    LaunchedEffect(Unit) { Us.metric = ctx.getSharedPreferences("general", android.content.Context.MODE_PRIVATE).getBoolean("metric", false) }
    // Semi driver no-go reports: stored locally (prefs), queued for satellite/relay sync. Trust rules live in NoGoTrust.
    val prefs = remember { ctx.getSharedPreferences("semi_nogo", android.content.Context.MODE_PRIVATE) }
    val gson = remember { com.google.gson.Gson() }
    val noGos = remember { mutableStateListOf<NoGo>().apply { runCatching { addAll(gson.fromJson(prefs.getString("all", "[]"), Array<NoGo>::class.java)) } } }
    fun saveNoGos() = prefs.edit().putString("all", gson.toJson(noGos.toList())).apply()
    SideEffect { ValhallaJson.truck = truck; ValhallaJson.truckSet = true; ValhallaJson.truckConfirmed = truckOk }   // 0.6.75 (Freight P0-3): the default 13'6"/80k/53'/5-axle rig is a real rig, so Semi always routes as a truck
    val engineLoaded by produceState<RoadEngine?>(null, MeshSettings128.xferOpen) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ValhallaEngine.get(ctx)?.let { ModeRouter(mapOf("Valhalla" to it)) } } }
    var engineChecked by remember { mutableStateOf(false) }
    LaunchedEffect(engineLoaded) { delay(100); engineChecked = true }
    val engine: RoadEngine = engineLoaded ?: StraightLineFallback
    val semiHard = if (tier == TravelMode.SEMI) NoGoTrust.hard(noGos, nowMs) else emptyList()
    val semiSoft = if (tier == TravelMode.SEMI) NoGoTrust.soft(noGos, nowMs) else emptyList()
    val hardEx = semiHard + scenHaz + FeatureMenus.activeHazards((if (overrideReports) FeatureMenus.withoutMyReports(scoped) else scoped).filter { FeatureMenus.isA3Plus(it) }, nowMs)
    // NO AUTO-REROUTE (0.6.6): family + suggestion routes use the ACCEPTED closure set. New hazard data only produces a
    // suggestion; the user's own actions (scenario, mode, ignore-reports, own semi report) re-latch immediately.
    var acceptedEx by remember { mutableStateOf<List<Hazard>?>(null) }
    var declinedEx by remember { mutableStateOf<List<Hazard>?>(null) }
    val usedEx = acceptedEx ?: hardEx
    LaunchedEffect(acceptedEx, engineLoaded) { if (acceptedEx == null && engineLoaded != null) acceptedEx = hardEx }
    LaunchedEffect(scenario, overrideReports, drillMode, tier, phase) { acceptedEx = null }
    val modes = family.map { (triage[it.name] ?: it).mode }
    data class FamRouting(val home: Map<String, HomeRoute>, val toMember: Map<String, RoadRoute?>, val meet: Map<String, Hotspot?>)
    val famRouting by produceState<FamRouting?>(null, hotN, engine, homeK, famFromK, usedEx, modes, tier, truck, family.size) {
        if (hotN == null || family.isEmpty()) { value = null; return@produceState }
        val g = RouteGen.current
        val r = kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.Default) {
            // Highest-priority / most-at-risk first: kids, then danger level.
            val t0 = System.currentTimeMillis(); BLog.i("BugOutRoute") { "family routing start (${engine.name})" }
            val order = family.sortedWith(compareBy<FamilyMember>({ if (it.role == FamilyRole.CHILD) 0 else 1 }, { -(triage[it.name] ?: it).danger.ordinal }))
            val home = order.associate { m -> val t = triage[m.name] ?: m
                m.name to Router.home(m.at, homeK, t.mode, usedEx, engine, if (m.role == FamilyRole.CHILD) Walk.KID_KMH else null) }
            BLog.i("BugOutRoute") { "family home routes ${System.currentTimeMillis() - t0} ms" }
            val toM = order.associate { m -> m.name to famFromK?.let { f -> engine.route(RouteReq(listOf(f, m.at), tier, usedEx)) } }
            val meet = order.associate { m -> m.name to if (toM[m.name] == null || (toM[m.name]!!.min > MAX_MINUTES)) famFromK?.let { f -> Reunion.meetPointRoad(engine, f, m.at, tier, hot, usedEx) } else null }
            BLog.i("BugOutRoute") { "family routing done ${System.currentTimeMillis() - t0} ms" }
            FamRouting(home, toM, meet)
        }
        if (!RouteGen.stale(g)) value = r   // superseded (mode switched mid-call): drop
    }
    LaunchedEffect(famRouting) { famRouting?.home?.forEach { (n, r) -> BLog.i("BugOutRoute") { "home $n: ${r.engine} ${Us.dist(r.km)} ${r.min.toInt()} min excl=${usedEx.map { it.name.substringBefore(" (") }}" } } }
    val pending = HomeRoute(emptyList(), 0.0, Double.MAX_VALUE, emptyList(), nowMs, listOf("routing…"), engine = engine.name)
    val famRoutes = family.associate { m -> m.name to (famRouting?.home?.get(m.name) ?: pending) }
    // 0.6.77 #5: no reunion ETA/distance from Home or a fallback spot: without a start there is no check (and no red line).
    val famChecks = family.associate { m -> m.name to if (famFrom == null) ReunionCheck(true, emptyList(), Double.NaN, Double.NaN, null, null) else Reunion.check(famFrom, m.at, tier, famHazards, hasFuel, hot,
        famRouting?.toMember?.get(m.name), engineLoaded != null, famRouting?.meet?.get(m.name)) }
    val queues = remember { mutableMapOf<String, StoreForward>() }
    val threads = remember { mutableMapOf<String, MessageThread>() }
    var queueTick by remember { mutableStateOf(0) }
    fun q(n: String) = queues.getOrPut(if (drillMode) "$n|drill" else n) { StoreForward() }   // drill queues never mix with real
    val kids = family.filter { it.role == FamilyRole.CHILD }.map { it.name }.toSet()
    // 0.6.56 (Chris): no straight lines. Every family line is a ROAD route (RoadOnly gate), coloured per member via RouteStyles.
    // 0.6.57 (review): screenshot mode hides family pins and family routes.
    val familyPaths = if (!familyLines || ShotOverride.hideFamily()) emptyList() else SampleFamily.ordered(family).withIndex().flatMap { (mi, m) ->
        val r = famRoutes.getValue(m.name)
        val toMember = RoadOnly.path(famRouting?.toMember?.get(m.name))
        listOfNotNull(
            toMember?.takeIf { reunionOn[m.name] != true }?.let { Ov(it, FAMILY_COLOR, dashed = true, label = m.name.substringBefore(" (") + " · to them", kind = RouteKind.FAMILY_TO_MEMBER, variant = mi) },      // dotted: road route to their live location
            r.path.takeIf { !r.estimate && it.size >= 2 && r.engine != StraightLineFallback.name }?.let { Ov(it, FAMILY_COLOR, label = m.name.substringBefore(" (") + " · route home", kind = RouteKind.FAMILY_HOME, variant = mi) },   // their ROAD route home
            if (reunionOn[m.name] == true) toMember?.let { Ov(it, FAMILY_COLOR, label = m.name.substringBefore(" (") + " · reunion", kind = RouteKind.FAMILY_REUNION, variant = mi) } else null,
            Ov(listOf(m.at), FAMILY_COLOR, label = m.name.substringBefore(" (") + " · " + ageLabel(m.lastSeenMs), member = m.name, stamp = clockLabel(lastUpdatedMs(m, threads[m.name])), icon = Icons.avatarKey(m, !r.makesIt),
                badge = if (r.makesIt) "${r.min.toInt()}m" else if (r.min == Double.MAX_VALUE) "✕" else "✕ ${r.min.toInt() / 60}h", badgeColor = if (r.makesIt) "#1B5E20" else "#D50000"))
    }
    var auditTick by remember { mutableStateOf(0) }
    var menu by remember { mutableStateOf<FeatureMenu?>(null) }
    var msgTo by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }; var msgDraft by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }   // 0.6.77 #4: survive rotation   // 0.6.76 family Message sheet
    val reportHazards = FeatureMenus.activeHazards(scoped, nowMs)
    // "Ignore my reports" drops ONLY my own reports, never A3+ (audit #3).
    val routeHazards = semiHard + scenHaz + ShotOverride.hazards() + FeatureMenus.activeHazards(if (overrideReports) FeatureMenus.withoutMyReports(scoped) else scoped, nowMs)
    val conflicts = FeatureMenus.conflicts(scoped, nowMs)
    // Map routes: the engine routes each sample corridor through its waypoints ("through" locations); state still vetted vs hazards.
    // 0.6.56: ids that really got a road path; the rest are not drawn (no straight sample corridors).
    var sampleGen by remember { mutableStateOf(0) }; var planGen by remember { mutableStateOf(0) }   // vc114 RC4/dPlan: produceState skips equal writes, so count completions
    val roadSampleP by produceState<Pair<List<RouteInfo>, Set<String>>?>(null, engine, usedEx, tier, Fakes.on()) { val g = RouteGen.current; val v = kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.Default) {
        val ok = mutableSetOf<String>()
        (if (Fakes.on()) SeedRepository.routes() else emptyList()).map { r -> val rr = engine.route(RouteReq(r.path, tier, usedEx)); if (RoadOnly.isRoad(rr)) { ok += r.id; r.copy(path = rr!!.path) } else r } to ok.toSet() }
        if (!RouteGen.stale(g)) { value = v; sampleGen++ } }
    val roadSample = roadSampleP?.first
    val roadIds = roadSampleP?.second ?: emptySet()
    val routesRaw = (roadSample ?: (if (Fakes.on()) SeedRepository.routes() else emptyList())).map { RouteVetting.evaluate(it, routeHazards) }
    // 0.6.8 authority defaults: signed (SAMPLE authority key), HLC + expiry; stale routes stay drawn (STALE, VERIFY).
    val authKey = remember { java.security.KeyPairGenerator.getInstance("EC").apply { initialize(java.security.spec.ECGenParameterSpec("secp256r1")) }.generateKeyPair() }
    val trusted = remember { mapOf("sample-fire-dfw" to authKey.public) }
    val authDefaults = remember { mutableStateMapOf<String, DefaultRoute>() }
    val authFlags = remember { mutableStateMapOf<String, Int>() }
    var personalPick by remember { mutableStateOf<String?>(null) }
    var pickWarn by remember { mutableStateOf<String?>(null) }
    var authMsg by remember { mutableStateOf("") }
    fun mkAuth(r: RouteInfo, tierRank: Int, ageMs: Long, signed: Boolean = true, issuer: String = "SAMPLE Fire/EMS (Dallas)"): AuthRoute {
        val now = System.currentTimeMillis(); val h = HlcClock.next(authDefaults["DFW-${r.id}"]?.route?.hlc, now - ageMs, "auth")   // issuer clock per area
        val a = AuthRoute(r.id, "DFW-${r.id}", tierRank, issuer, setOf("DFW-${r.id}"), r.path, h, now + 6 * 3_600_000L, "sample-fire-dfw")
        return if (signed) AuthSig.sign(authKey.private, a) else a }
    fun offerAuth(a: AuthRoute): RouteDefaults.Outcome { val (o, d) = RouteDefaults.offer(authDefaults[a.area], a, trusted, System.currentTimeMillis())
        if (d != null) authDefaults[a.area] = d
        if (o == RouteDefaults.Outcome.UNSIGNED) authFlags[a.area] = (authFlags[a.area] ?: 0) + 1
        audit.override("mesh", AuthorityTier.CIVILIAN, "Authority route ${a.id} (${a.area}, tier ${a.tierRank}, HLC ${a.hlc}): ${o.name}" + if (!o.accepted) " — default unchanged" else "", null, me ?: home, "route"); auditTick++
        authMsg = "Route ${a.id}: ${o.name}" + if (!o.accepted) " (default unchanged${if (o == RouteDefaults.Outcome.UNSIGNED) ", flag added" else ""})" else " (now default)"; return o }
    LaunchedEffect(Unit) { if (Fakes.on()) SeedRepository.routes().filter { it.id != "D" }.forEach { r ->   // 0.6.87 no-fakes #2: sample authority routes only in debug + Demo
        offerAuth(mkAuth(r, 2, when (r.id) { "A" -> 10 * 60_000L; "B" -> 40 * 60_000L; else -> 3 * 3_600_000L })) }; authMsg = "" }
    val unverifiedHaz = routeHazards - hardEx.toSet()
    val authStatus = authDefaults.mapValues { (_, d) -> RouteDefaults.status(d, nowMs, hardEx) }
    val routes = routesRaw.map { r -> val d = authDefaults["DFW-${r.id}"]; val st = authStatus["DFW-${r.id}"]
        if (d == null || st == null) r else r.copy(stale = st.stale, staleLabel = "STALE · last verified ${clockLabel(d.verifiedAtMs)}", verifiedAtMs = d.verifiedAtMs,
            flags = RouteDefaults.flags(d.route.path, unverifiedHaz) + (authFlags[d.route.area] ?: 0)) }
    // Spread people across the top 3 reachable spots instead of everyone to the single nearest.
    // Suggestions: engine matrix over nearby candidates (shelters/water etc. from the feed layers), spread across the top 3.
    data class Sug(val pick: Reach?, val road: RoadRoute?)
    val fromK = snap(from)
    val sug by produceState<Sug?>(null, hotN, phase, engine, fromK, tier, usedEx) { value = if (phase != Phase.BUG_OUT || hotN == null) null else kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.Default) {
        val p = Hotspots.spread(Hotspots.suggestRoad(engine, hot, fromK, tier, usedEx, 3), deviceSeed)
        Sug(p, p?.let { engine.route(RouteReq(listOf(fromK, it.h.at), tier, usedEx)) }) } }
    val pick = sug?.pick
    fun HomeRoute.road() = if (path.size < 2 || min == Double.MAX_VALUE) null else RoadRoute(path, km, min, steps, this.engine, emptyList(), this.estimate)
    val famCand by produceState<Map<String, RoadRoute?>?>(null, hardEx, usedEx, declinedEx, engine, famRouting, sug) {
        value = if (hardEx == usedEx || hardEx == declinedEx || engineLoaded == null) null else kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.Default) {
            family.associate { m -> val t = triage[m.name] ?: m
                "${m.name.substringBefore(" (")}'s route home" to Router.home(m.at, homeK, t.mode, hardEx, engine, if (m.role == FamilyRole.CHILD) Walk.KID_KMH else null).road() } +
            (pick?.let { mapOf("Suggested ${it.h.name}" to engine.route(RouteReq(listOf(fromK, it.h.at), tier, hardEx))) } ?: emptyMap()) } }
    val famAdvice = famCand?.let { c -> val cur = family.associate { m -> "${m.name.substringBefore(" (")}'s route home" to famRouting?.home?.get(m.name)?.road() } +
            (pick?.let { mapOf("Suggested ${it.h.name}" to sug?.road) } ?: emptyMap())
        RouteAdvice.compare(cur, c, hardEx - usedEx.toSet()) }.orEmpty()
    LaunchedEffect(famAdvice) { famAdvice.forEach { a -> audit.override("app", AuthorityTier.CIVILIAN, "Reroute suggested (${if (a.urgent) "URGENT" else "advisory"}): ${a.what}: ${a.reason}" +
        (if (a.deltaMin.isNaN()) "" else ", %+.0f min".format(a.deltaMin)), null, me ?: home, "suggestion only") }; if (famAdvice.isNotEmpty()) auditTick++ }
    // DISASTER PLAN: on BUG OUT, 3 road routes to the closest reachable family member (earthquake: a meet point both
    // phones route toward), else the nearest staffed fire station / shelter. Green best, yellow 2nd, red dashed 3rd.
    data class Plan(val choice: Destination.Choice, val routes: List<RoadRoute>, val hz: List<Hazard>, val closedWarn: String? = null)
    val assignedOthers = remember { mutableStateMapOf<String, Int>() }   // others already assigned to a venue (mesh/sim)
    var myRole by remember { mutableStateOf(runCatching { AuthorityTier.valueOf(ctx.getSharedPreferences("general", 0).getString("role", "CIVILIAN")!!) }.getOrDefault(AuthorityTier.CIVILIAN)) }
    var destOverride by remember { mutableStateOf<Destination.Kind?>(null) }
    val workAt = remember(home, phase) { Places.load(ctx).firstOrNull { it.name == Places.WORK }?.at }
    val profile = Destination.profile(home, workAt)   // 0.6.87 no-fakes #1: real Home/Work always win; sample only in debug + Demo
    val dPlan by produceState<Plan?>(null, Tunables.petsAsTargets, Tunables.safeCats, hotN, phase, engine, fromK, tier, hardEx, scenario, destOverride, truck, semiSoft, myRole, profile) { val g = RouteGen.current
        val v = if (phase != Phase.BUG_OUT || hotN == null) null else kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.Default) {
        val cr = ClosedPolicy.apply(hot) { h -> Destination.choose(engine, fromK, tier, profile, family.filter { !it.isDog || Tunables.petsAsTargets }.map { it.name to it.at }, h, hardEx,
            scenario == Scenario.EARTHQUAKE, destOverride) }
        val c = cr.choice ?: return@runInterruptible null
        val r = Plans.three(engine, fromK, c.target.at, tier, hardEx, soft = semiSoft)
        BLog.i("BugOutRoute") { "plan -> ${c.target.label} (${c.reason}): " + r.joinToString { Us.dist(it.km) + " %.0f min".format(it.min) } + " excl=${hardEx.map { it.name.substringBefore(" (") }}" }
        Plan(c, r, hardEx, cr.warning) }
        if (!RouteGen.stale(g)) { value = v; planGen++ } }
    // Never auto-reroute: the shown plan changes only on Accept (or user's own target/mode change). New hazards -> suggestion.
    var shown by remember { mutableStateOf<Plan?>(null) }
    // 0.6.24: one-time face-detector-unavailable notice (Chris 9:22).
    var faceNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { faceNotice = FaceDetectorHealth.takeNotice() }
    // 0.6.31 queue #1: cyber prefs (lags, servers), then the receiver transports (own inbox + optional HTTPS report server).
    LaunchedEffect(Unit) { CyberStore.load(ctx.getSharedPreferences("cyber", 0))   /* 0.6.35: ALL cyber settings at startup, not only when Settings opens */; Migr697.run(ctx.getSharedPreferences("cyber", 0))   /* 0.6.97 W4: once, release only */; CyberLive.load(java.io.File(ctx.filesDir, "cyber-live.json")); ReceiverTransports.start(ctx.filesDir) { fix?.at ?: home } }
    // 0.6.31 SKV-12 / SKV-06: GPS sanity on every fix; the official-feed suspect check uses the user's area.
    LaunchedEffect(fix) { fix?.let { GpsTrack.observe(it.at, it.timeMs); AppAlerts.officialFeeds.suspectArea = it.at } }
    MeshOutagePopup()   // 0.6.33 MESH-PLAN §9 LOCKED rule
    faceNotice?.let { n -> androidx.compose.material3.AlertDialog(onDismissRequest = { faceNotice = null }, confirmButton = { TextButton({ faceNotice = null }) { Text("OK") } },
        title = { Text("Face detection") }, text = { Text(n) }) }
    // Photo prompts (ASK / ASK_UNBLURRED) are driven by PhotoShare.pendingPrompt, set by prepareAsync callers.
    PhotoShare.pendingPrompt?.let { p -> when (p.state) {
        PhotoState.ASK -> androidx.compose.material3.AlertDialog(onDismissRequest = { PhotoShare.answerPending(false) },
            confirmButton = { TextButton({ PhotoShare.answerPending(true) }) { Text("Share") } },
            dismissButton = { TextButton({ PhotoShare.answerPending(false) }) { Text("Hold") } },
            title = { Text("Photo") }, text = { Text(p.note ?: PhotoShare.NO_FACES_ASK) })
        PhotoState.ASK_UNBLURRED -> androidx.compose.material3.AlertDialog(onDismissRequest = { PhotoShare.answerPending(false) },
            confirmButton = { TextButton({ PhotoShare.answerPending(true) }) { Text("Share unblurred") } },
            dismissButton = { TextButton({ PhotoShare.answerPending(false) }) { Text("Hold") } },
            title = { Text("Unblurred share") }, text = { Text(p.note ?: PhotoShare.UNBLURRED_CONFIRM) })
        else -> {} } }

    var declinedFor by remember { mutableStateOf<List<Hazard>?>(null) }
    LaunchedEffect(phase) { if (phase != Phase.BUG_OUT) { shown = null; declinedFor = null } }
    fun planAdvice(s: Plan, c: Plan) = RerouteAdvice.check(s.routes.firstOrNull(), c.routes.firstOrNull(), c.hz - s.hz.toSet())
        ?.let { a -> if (s.choice.target != c.choice.target) a.copy(reason = a.reason + " · new destination: ${c.choice.target.label}") else a }
    val advice = dPlan?.let { c -> shown?.let { s -> if (c.hz == s.hz || c.hz == declinedFor) null else planAdvice(s, c) } }
    LaunchedEffect(dPlan?.choice?.target) { dPlan?.let { p -> p.closedWarn?.let { w ->
        audit.override("app", myRole, "Closed destination (allowed, warned): $w", null, me ?: home, "closed-place rule"); auditTick++ } } }
    LaunchedEffect(dPlan) { val c = dPlan ?: return@LaunchedEffect; val s = shown
        // Replace only when no hazard data changed (user changed target/mode/position) or nothing real is shown yet.
        if (s == null || c.hz == s.hz || s.routes.firstOrNull()?.estimate == true) shown = c
        else if (c.hz != declinedFor) planAdvice(s, c)?.let { a ->
            audit.override("app", AuthorityTier.CIVILIAN, "Reroute suggested (${if (a.urgent) "URGENT" else "advisory"}): ${a.reason}, %+.0f min".format(a.deltaMin), null, me ?: home, "suggestion only"); auditTick++ } }
    // 0.6.11 mode-switch notice (UI only): shown until every route set recomputed for the new mode; latest switch only.
    var modeSwitch by remember { mutableStateOf<TravelMode?>(null) }
    var modeSwitchAt by remember { mutableStateOf(0L) }
    var modeErr by remember { mutableStateOf<String?>(null) }
    var famPendingSnap by remember { mutableStateOf<Any?>(null) }
    LaunchedEffect(famRouting) { famPendingSnap = null }
    var modeSnap by remember { mutableStateOf<Triple<Any?, Any?, Any?>?>(null) }
    LaunchedEffect(planGen, sampleGen, famRouting, modeSwitch) { val t = modeSwitch ?: return@LaunchedEffect; val snap = modeSnap ?: return@LaunchedEffect
        val cleared = RerouteNotice.cleared(phase == Phase.BUG_OUT, planGen, snap.first as Int, sampleGen, snap.second as Int)
        // 0.6.13 fix: clear on YOUR routes (plan + map routes). Family routes (long kid/dog walks, meet points) can take 30+ s
        // on the single on-device engine; they keep updating behind a small note instead of tripping the timeout.
        if (cleared) {
            famPendingSnap = if (famRouting === snap.third) snap.third else null
            modeSwitch = null
            if (phase == Phase.BUG_OUT && (dPlan == null || dPlan?.routes.isNullOrEmpty())) modeErr = RerouteNotice.failed(t.label) } }
    LaunchedEffect(modeSwitchAt) { if (modeSwitchAt == 0L) return@LaunchedEffect; delay(RerouteNotice.TIMEOUT_MS)
        modeSwitch?.let { modeErr = RerouteNotice.failed(it.label); modeSwitch = null } }
    LaunchedEffect(modeErr) { if (modeErr != null) { delay(15_000); modeErr = null } }
    // Venue capacity for the shown destination: me + family member I'm meeting + others assigned there.
    val capOverrides = remember { mutableStateMapOf<String, CapOverride>() }
    var earlyPct by remember { mutableStateOf(ctx.getSharedPreferences("general", 0).getInt("capEarlyPct", 80)) }
    SideEffect { Capacity.earlyPct = earlyPct }
    fun capFor(label: String) = capOverrides[ClosedPolicy.place(label)]?.cap ?: Capacity.maxOccupancy(label)
    // Venue capacity for the shown destination: (already there) + me + family member I'm meeting + others assigned there.
    val destCap = shown?.let { p -> val l = p.choice.target.label; val place = ClosedPolicy.place(l)
        val max = capFor(l); val n = 1 + (if (p.choice.target.meet) 1 else 0) + (assignedOthers[place] ?: 0)
        val here = reports.filter { venueOf(it.target) == place && it.status == PRESENCE }.maxByOrNull { it.timeMs }?.headcount ?: 0
        Triple(max, here + n, Capacity.policy(max, here + n, earlyPct)) to (here to n) }
    // 0.6.14: CLOSED destination -> one-tap nearest open alternative (suggestion only; never auto-switch).
    val nearestOpen = shown?.takeIf { it.closedWarn != null }?.let { p -> remember(p.choice.target, hotN) { NearestOpen.find(hot, p.choice.target.label, p.choice.target.at) } }
    val staffAlerts = remember { StaffAlerts() }
    LaunchedEffect(destCap, earlyPct) { val (cap, hn) = destCap ?: return@LaunchedEffect; val (max, total, a) = cap; val venue = ClosedPolicy.place(shown!!.choice.target.label)
        staffAlerts.update(venue, max, hn.first, hn.second, System.currentTimeMillis(), ME_ID, drillMode, earlyPct)?.let { d -> q("venue-staff").upsert(d); queueTick++
            BLog.i("BugOutVenue") { "staff alert queued for $venue: ${d.payload}" }
            if (a != Capacity.Action.OK && max != null) { audit.override("app", myRole, "Capacity ${a.name}: $venue $total/$max — not blocked; staff alerted", null, me ?: home, "capacity rule"); auditTick++ } } }
    val planOv = ShotOverride.bugoutPaths().takeIf { it.isNotEmpty() }?.mapIndexed { i, p -> Ov(p, Plans.COLORS[i], dashed = i == 2, kind = RouteKind.PLAN, variant = i) }   // 0.6.68 debug TEST tiers
        ?: shown?.routes?.mapIndexedNotNull { i, r -> RoadOnly.path(r)?.let { Ov(it, Plans.COLORS[i], dashed = i == 2, kind = RouteKind.PLAN, variant = i) } } ?: emptyList()   // 0.6.56: road only
    var pinIdleRoute by remember { mutableStateOf(MyPinIdleRoute.show) }   // 0.6.28 Saxon (default OFF)
    LaunchedEffect(Unit) { MyPinIdleRoute.load(ctx.getSharedPreferences("general", 0)); pinIdleRoute = MyPinIdleRoute.show }
    val routeList by produceState<List<Reach>?>(null, hotN, screen, engine, fromK, tier, usedEx) { value = if (screen != Screen.ROUTE) null else
        kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.Default) { Hotspots.suggestRoad(engine, hot, fromK, tier, usedEx, 8) } }
    val suggestion = RoadOnly.path(sug?.road)   // 0.6.56: never a straight line to the pick
    // Only draw hotspots within walking distance of the current + alternate routes (full DB stays on the phone).
    // Off the main thread (road paths have thousands of points; 0.6.5 ANR'd here). Paths thinned to <=400 points each.
    fun thin(p: List<LatLon>) = if (p.size <= 400) p else p.filterIndexed { i, _ -> i % (p.size / 400 + 1) == 0 } + p.last()
    val nearHot by produceState<List<Hotspot>>(emptyList(), Tunables.showAllNearby, Tunables.walkMi, Tunables.schoolsWorship, hot, suggestion, famRoutes.values.map { it.path }, reunionOn.toMap(), reports.toList(), routes.map { it.path }) {
        val paths = (listOfNotNull(suggestion) + famRoutes.values.map { it.path } + routes.map { it.path }).map(::thin); val sc = scoped
        value = kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.Default) { HotspotFilter.withPresence(hot, HotspotFilter.nearRoutes(hot, if (Tunables.showAllNearby) paths + listOf(listOf(from, LatLon(from.lat + 1e-4, from.lng))) else paths), sc) } }
    val shownHot = nearHot.filter { it.cat in Hotspots.LABELS && (showWater || it.cat !in LayerRank.WATER) && (showFirstAid || it.cat !in LayerRank.FIRST_AID) }
        .let { plan.cap(it) }
    val presence = scoped.filter { it.status == PRESENCE }.groupBy { it.target.substringAfter(": ").substringBefore(" @") }.mapValues { (_, v) -> v.maxOf { it.timeMs } }
    fun hotAge(h: Hotspot) = DataAge.of(presence[h.name] ?: DataAge.HOTSPOT_DB_MS, nowMs)
    val authTimes = scoped.filter { FeatureMenus.isA3Plus(it) }.map { it.timeMs } + audit.all.filter { it.authority != AuthorityTier.CIVILIAN }.map { it.timeMs }
    val layerAges = listOf(
        LayerAge("Hazards", DataAge.oldest(routeHazards.map { it.timeMs }, nowMs), routeHazards.size),
        LayerAge("Routes", DataAge.oldest(famRoutes.values.map { it.atMs }, nowMs), routes.size + famRoutes.size),
        LayerAge("Hotspots", DataAge.oldest(shownHot.map { presence[it.name] ?: DataAge.HOTSPOT_DB_MS }, nowMs), shownHot.size),
        LayerAge("Family", DataAge.oldest(family.map { lastUpdatedMs(it, threads[it.name]) }, nowMs), family.size),
        LayerAge("Authority", DataAge.oldest(authTimes, nowMs), authTimes.size),
        LayerAge("Auth routes" + authStatus.values.count { it.stale }.let { if (it > 0) " ($it stale)" else "" }, DataAge.oldest(authDefaults.values.map { it.verifiedAtMs }, nowMs), authDefaults.size))
    LaunchedEffect(plan) { while (true) { nowMs = System.currentTimeMillis()
        batteryPct = (ctx.getSystemService(android.content.Context.BATTERY_SERVICE) as android.os.BatteryManager).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }
        delay(plan.tickMs) } }
    // BATTERY FINAL CARD
    val drain = remember { BatteryDrain() }
    LaunchedEffect(batteryPct) { batteryPct?.let { drain.record(it, System.currentTimeMillis()) } }
    var simFinalAt by remember { mutableStateOf<Long?>(null) }; var simEarly by remember { mutableStateOf(false) }; var cardManual by remember { mutableStateOf(false) }
    var secNow by remember { mutableStateOf(System.currentTimeMillis()) }
    val minutesLeft = simFinalAt?.let { (5.0 - (secNow - it) / 60000.0).coerceAtLeast(0.0) } ?: batteryPct?.let { drain.minutesLeft(it, secNow) }
    val cardLevel = when { simFinalAt != null || cardManual -> FinalCardTrigger.Level.FINAL; simEarly -> FinalCardTrigger.Level.EARLY; else -> FinalCardTrigger.level(batteryPct, minutesLeft) }
    LaunchedEffect(cardLevel) { while (cardLevel != FinalCardTrigger.Level.NONE) { secNow = System.currentTimeMillis(); delay(1000) } }
    // 0.6.57 debug builds only: `am start ... --ez openFinalCard true` shows the card (device check without draining the battery).
    // 0.6.58: the 0.6.57 debug openFinalCard auto-show is gone (it showed the "about to die" card at 100%). The card opens by itself
    // only under the real trigger; the Settings drill button stays (labelled as a drill on the card).
    var cardHiddenAt by remember { mutableStateOf<Int?>(null) }   // hidden at this battery %; re-shows on the next drop (e.g. 2% -> 1%)
    var earlyDismissed by remember { mutableStateOf(false) }
    val cardData by produceState<FinalCardData?>(null, hot, fix?.at, famRouting, shown, sug, engine) { value = kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.Default) {
        val my = fix?.at ?: from; val r = shown?.routes?.firstOrNull() ?: sug?.road
        FinalCards.build(fix?.at ?: me, family, { lastUpdatedMs(it, threads[it.name]) }, shown?.choice?.target?.label ?: pick?.h?.name,
            shown?.choice?.target?.at ?: pick?.h?.at, r, Plans.target(engine, my, emptyList(), hot, tier, usedEx),
            anyNearest = hot.minByOrNull { haversineKm(my, it.at) }) } }
    LaunchedEffect(phase, shownHot.size) { if (phase == Phase.BUG_OUT) BLog.i("BugOut") { "BUG OUT displayed hotspots: ${shownHot.size} of ${hot.size}" } }
    var offline by remember { mutableStateOf("Saved area: pending") }
    fun hasLoc() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasLoc()) { currentFixTimed(ctx) { f -> if (f != null && (rawFix == null || f.timeMs >= rawFix!!.timeMs)) rawFix = ShotOverride.fix(f)   // vc113 S4: vc111 raw
            if (f != null && (fix == null || f.timeMs >= fix!!.timeMs) && GpsHub.oneShot(f)) fix = ShotOverride.fix(f) }   // vc113 S3: the one-shot also moves GpsHub.held
            GpsHub.acquire(ctx, "activity"); LocationService.start(ctx.applicationContext) }   // 0.6.85: stream starts as soon as permission lands
    }
    LaunchedEffect(Unit) {
        if (!hasLoc()) perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    // 0.6.85 (Skippy root cause): the dot no longer waits for a 60 s / 5 min poll. GpsHub's continuous stream (GpsPolicy
    // interval: mode + speed band + turns, never 5 min while moving, route or no route) sets the fix; dead reckoning
    // moves the dot between fixes (MapView). The 60 s loop stays only as a backstop one-shot when the stream went quiet.
    LaunchedEffect(Unit) { snapshotFlow { GpsHub.fix }.collect { f -> if (f != null && ShotOverride.simMps == null && (rawFix == null || f.timeMs >= rawFix!!.timeMs)) rawFix = ShotOverride.fix(f) } }   // vc113 S4: vc111 raw feed
    LaunchedEffect(Unit) { snapshotFlow { GpsHub.held }.collect { f -> if (f != null && ShotOverride.simMps == null && (fix == null || f.timeMs >= fix!!.timeMs)) fix = ShotOverride.fix(f) } }
    LaunchedEffect(Unit) { while (true) { delay(GpsPolicy.BACKSTOP_MS)
        if (hasLoc() && (GpsHub.ageMs() ?: Long.MAX_VALUE) >= GpsPolicy.BACKSTOP_MS) currentFixTimed(ctx) { f -> if (f != null && (rawFix == null || f.timeMs >= rawFix!!.timeMs)) rawFix = ShotOverride.fix(f)   // vc113 S4: vc111 raw
            if (f != null && (fix == null || f.timeMs >= fix!!.timeMs) && GpsHub.oneShot(f)) fix = ShotOverride.fix(f) } } }   // vc113 S3
    LaunchedEffect(lowPower) { GpsHub.lowPower = lowPower; GpsHub.refresh() }
    LaunchedEffect(home) { OfflineArea.miles = OfflineArea.loadMiles(ctx.getSharedPreferences("general", 0)); OfflineArea.ensure(ctx, home ?: Dfw.CENTER, if (home != null) "home" else "DFW demo") { offline = it } }
    // 0.6.57 SEV1: the shown home always goes through ShotOverride (release: pass-through), so a long-press in screenshot mode never draws the real spot.
    val setHomeNow: (LatLon) -> Unit = { h -> HomeStore.set(ctx, h); val shown = ShotOverride.shift(h) ?: h; home = shown; Toast.makeText(ctx, "Home set (${Places.rounded(shown)})", Toast.LENGTH_SHORT).show() }   // 0.6.53: never 5 decimals
    // 0.6.77 #6: replacing an existing Home or Work asks first. New ones save straight away.
    // 0.6.78 #5: the pending Home/Work choice is a saved Place (kind + spot), so the dialog survives rotation; the action is rebuilt from it.
    var confirmSet by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = Saves.PLACE) { mutableStateOf<Place?>(null) }
    var placesRev by remember { mutableIntStateOf(0) }
    val setHome: (LatLon) -> Unit = { h -> if (HomeWork.needsConfirm(home != null)) confirmSet = Place("Home", h) else setHomeNow(h) }
    fun saveWorkNow(at: LatLon) { Places.save(ctx, Places.upsert(Places.load(ctx), Place(Places.WORK, at))); placesRev++; Toast.makeText(ctx, "Work saved", Toast.LENGTH_SHORT).show() }
    fun setWork(at: LatLon) { if (HomeWork.needsConfirm(Places.load(ctx).any { it.name == Places.WORK })) confirmSet = Place("Work", at) else saveWorkNow(at) }
    fun runConfirmed(p: Place) { when (p.name) { "Home" -> setHomeNow(p.at); "Work" -> saveWorkNow(p.at)
        HomeWork.CLEAR_HOME -> { HomeStore.clear(ctx); home = null; Toast.makeText(ctx, "Home cleared", Toast.LENGTH_SHORT).show() }
        HomeWork.CLEAR_WORK -> { Places.save(ctx, Places.load(ctx).filterNot { it.name == Places.WORK }); placesRev++; Toast.makeText(ctx, "Work cleared", Toast.LENGTH_SHORT).show() } } }
    // 0.6.16 My plans: inputs persisted in prefs "plans"; pin mode makes a map long-press drop/move the destination pin instead of setting home.
    var plans by remember { mutableStateOf(MyPlans.load(ctx)) }
    /** 0.6.64 (Saxon privacy): in debug screenshot mode the destination is a fixed public spot too, so no shot ever routes toward the real pin. */
    val pinD = ShotOverride.dest(plans.pin)
    // vc113 item 3 (v1 B3.3 / v1-d Q3): a long-press "Drop pin here" is held (no route, no guidance) until "Navigate here".
    // Kept as the key of the pin it was made for, so any other way of setting a pin (pinMode, History, NoRoute, preview) is never held.
    val pinKeys = rememberPinKeys(ctx)   // vc113: one saveable for items 1 + 3 (App() method size); vc114 H6: held key from prefs on a cold start
    var pinHeldKey by pinKeys.held
    var pinNavKey by pinKeys.nav   // pin opened with "Navigate here" (tail / MF3.2 rules apply)
    var pinVia by pinKeys.via   // road end chosen for that pin (name = its key)
    val pinHold = plans.pin != null && pinHeldKey == PinReach.key(plans.pin)
    val pinNav = plans.pin != null && pinNavKey == PinReach.key(plans.pin)
    val pinViaAt = pinVia?.takeIf { pinNav && it.name == PinReach.key(plans.pin) }?.at
    var lpMenu by pinKeys.menu
    val plansScroll = androidx.compose.runtime.saveable.rememberSaveable(saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) }   // 0.6.19: kept across tabs
    val setPlans: (PlanInputs) -> Unit = { p -> plans = p; MyPlans.save(ctx, p) }
    // 0.6.23 (Helios H6): the alert path uses the real Drive/Walk/Bike road route to the pin when the engine has one.
    // 0.6.66 (Skippy #2): keyed on the snapped origin (~100 m), not every 1 s fix, and cancellable (runInterruptible, cancellation rethrown).
    val alertFrom = fix?.at?.let { snap(it) }
    val alertPinRoute by produceState<RoadRoute?>(null, pinD, alertFrom, engine, plans.travel, pinHold) { value = null
        val a = fix?.at; val b = if (pinHold) null else pinD   // vc113 AT3.11: a held pin makes no route request
        if (a != null && b != null && engine !== StraightLineFallback) value = try { kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.Default) {
            engine.route(RouteReq(listOf(a, b), MyPlans.planMode(plans))) } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null } }
    // 0.6.56 NAVIGATION (Chris's funeral-home test only dropped a pin): picking a destination = a real road route + turn-by-turn.
    // Recomputes live when the pin moves or the start changes; RouteThrottle debounces and spaces engine calls.
    var navFromHome by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var navLabel by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("MY PIN") }
    var navSteps by remember { mutableStateOf(false) }
    var navFrom by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = Saves.LATLON) { mutableStateOf<LatLon?>(null) }   // 0.6.76 Start-from picker: history / new address start
    val navStart = navFrom ?: if (navFromHome) home else fix?.at   // 0.6.76 (Skippy P1): no silent Home start without a fix
    val navThrottle = remember { RouteThrottle() }
    var navBusy by remember { mutableStateOf(false) }
    // 0.6.87 hazmat v1.2: per-trip flag in the trip's saved state (bundle, not prefs/profile); OFF on every new trip (H1/H5/H19).
    var hzTrip by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = Hazmat.SAVER) { mutableStateOf<Hazmat.Trip?>(null) }
    val hzLive = hzTrip?.takeIf { it.pin == Hazmat.pinKey(pinD) }; val hzOn = hzLive?.on == true; val hzNow by rememberUpdatedState(hzLive)
    var hzState by remember { mutableStateOf(Hazmat.State.OFF) }; var hzFar by remember { mutableStateOf(false) }; var hzSheet by remember { mutableStateOf(false) }
    var hzEnded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }; var hzChecked by remember { mutableStateOf(false) }; val hzDeb = remember { Hazmat.Debounce() }
    val navMode = tier   // 0.6.81 P0-1: nav + reroute use the Map tier the user picked (Semi -> truck costing), not the Plans default (ENGINE)
    // 0.6.57 (review): an old result never overwrites a newer one (generation tag; cancellation is rethrown, the engine call is
    // interruptible). A new destination clears the old route. On error the last good route stays and the panel offers Retry.
    var navGood by remember { mutableStateOf<RoadRoute?>(null) }
    var navGoodFor by remember { mutableStateOf<LatLon?>(null) }
    var navLast by remember { mutableStateOf<RoadRoute?>(null) }
    var navKeep by remember { mutableStateOf(false) }   // user chose "Keep last route": drawn dimmed until a new route arrives
    var navGoodFrom by remember { mutableStateOf<LatLon?>(null) }   // 0.6.58: where the route was requested from (false "Off route" fix)
    var navErr by remember { mutableStateOf(false) }
    var navRetry by remember { mutableStateOf(0) }
    // 0.6.81 #8: low bridges answered on this trip (detoured or kept) and the detour excludes.
    var bridgeSeen by remember(pinD) { mutableStateOf(setOf<String>()) }; var bridgeEx by remember(pinD) { mutableStateOf(listOf<Hazard>()) }
    val navGen = remember { java.util.concurrent.atomic.AtomicLong(0) }
    // 0.6.62 off-route (standard nav pattern): once a route exists, moving along it never re-requests. The origin key only
    // moves when YOU have been off route for [Nav.OFF_HOLD_MS] (then reroute from where YOU are), or while there is no route yet.
    var navOrigin by remember { mutableStateOf<LatLon?>(null) }
    val avd = remember(pinD) { NavAvoid() }; var navWhy by avd.why; var navAvoid by avd.avoid   // vc114 E4 / FDS / MF3 (one holder, this pin only: App() size)
    val navKey = if (navFromHome || navFrom != null || (navGood == null && !navBusy)) navStart?.let { snap(it) } else navOrigin ?: navStart?.let { snap(it) }   // vc114 (Tinkabot H1): no restart per ~100 m cell mid-request
    LaunchedEffect(navKey, pinD, engine, navMode, usedEx, navRetry, bridgeEx, hzOn, pinHold, pinViaAt) {
        navOrigin = navStart?.let { snap(it) }
        val g = navGen.incrementAndGet()
        val a = navStart; val b = if (pinHold) null else pinViaAt ?: pinD   // vc113: held = no request; Navigate here may route to the road end (pinVia)
        if (b != navGoodFor && navGood != null) { navLast = navGood; navKeep = false }   // 0.6.58: remembered (not drawn) for "Keep last route"
        if (b != navGoodFor) { navGood = null; navGoodFor = null }
        if (a == null || b == null || engine === StraightLineFallback) { navErr = false; navBusy = false; return@LaunchedEffect }   // a == null: NavSheet says "Waiting for GPS" (E3); re-keys on the first fix
        navBusy = true
        delay(navThrottle.waitMs(System.currentTimeMillis())); navThrottle.mark(System.currentTimeMillis())
        delay(hzDeb.waitMs(System.currentTimeMillis()))   // H13: rapid hazmat toggles -> one reroute with the last state
        // 0.6.87 B2/H20/H21/H23: every request (first route, off-route reroute, GPS-loss re-acquire, engine switch) is rebuilt from the trip.
        val hzT = if (navMode == TravelMode.SEMI) hzNow else null; val req = Exclude.inReq(Hazmat.req(RouteReq(listOf(a, b), navMode, usedEx + bridgeEx), hzT), a, b, avd.split(usedEx + bridgeEx, a, b, navMode))
        // vc114 FDS / MF3 / MF4: a covering area (bridge detours too) is dropped and named; a lethal one (or a Semi low bridge) is never dropped: NoRoute sheet
        if (avd.blocked.value.isNotEmpty()) { navErr = true; navWhy = RouteErr.Kind.AVOIDED; navBusy = false; return@LaunchedEffect }
        var hzOnline: TomTomHazmat.Result? = null; RouteErr.last = null
        val r = try { Route126.io {   /* vc126c (5): 20 s cap */
                hzOnline = hzT?.let { HazmatOnline.route(ctx, a, b, ValhallaJson.truck, it, req.excludes) }
                hzOnline?.route?.takeIf { RoadOnly.isRoad(it) } ?: engine.route(req) } }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { RouteErr.last = RouteErr.code(e); null }   // vc114 E4: never swallowed
        if (!NavGen.current(g, navGen.get())) return@LaunchedEffect   // superseded: drop
        val hzUsedOnline = hzOnline?.route != null && r === hzOnline?.route
        hzState = Hazmat.state(hzT, if (hzUsedOnline) Hazmat.Engine.ONLINE else Hazmat.Engine.OFFLINE, r?.takeIf { RoadOnly.isRoad(it) }, hzUsedOnline && hzOnline?.echoed == true,
            noRoute = !RoadOnly.isRoad(r) && hzT?.on == true)   // H8: never retried with hazmat OFF
        hzFar = hzT?.on == true && r != null && Hazmat.endpointFar(r.path, b)
        if (RoadOnly.isRoad(r)) { navGood = r?.copy(mode = req.mode); navGoodFor = b; navGoodFrom = a; navErr = false; navWhy = null } else { navErr = true; navWhy = RouteErr.kind(RouteErr.last, req.excludes.isNotEmpty()) }
        BLog.i("BugOutNav") { "nav route ${r?.let { "${it.engine} ${it.path.size} pts ${it.steps.size} steps" } ?: "unavailable"} gen=$g" }
        navBusy = false }
    val navRoute = navGood
    var clrChk by remember { mutableStateOf<FreightPack.RouteCheck?>(null) }; val clrWarn = clrChk?.low.orEmpty(); var clrKept by remember(pinD) { mutableStateOf(false) }   // #8: "Keep my route" on a low bridge   // 0.6.80 #4: on-route low clearances (pack)
    val navPath = RoadOnly.path(navRoute)
    val navProg = navRoute?.let { r -> fix?.at?.let { Nav.progress(r, it) } }
    val navGap = navRoute?.let { r -> fix?.at?.let { Nav.startGapM(r, navGoodFrom, it) } } ?: 0.0
    var arr90 by remember(pinD) { mutableStateOf(Arrive.State()) }   // 0.6.90 #3 arrival latch (per destination)
    val navOff = navProg?.let { Nav.offRoute(it, navGap) } == true && !Arrive.holdsRoute(arr90)   // 0.6.90 #3: never reroute to a reached / passed stop
    LaunchedEffect(navOff) { BLog.i("BugOutNav") { "offRoute=$navOff" } }
    val off125 = remember(pinD) { OffRoute125() }   // vc125 #3: N fixes over 35 m -> reroute from YOU, same settings, retried while off
    LaunchedEffect(fix) { val at = fix?.at ?: return@LaunchedEffect
        if (off125.onFix(navProg?.offRouteM, navGap, System.currentTimeMillis(), Arrive.holdsRoute(arr90))) { BLog.i("BugOutNav") { "off route: reroute from YOU" }; Why126.reroute(pinD, navGood?.steps?.getOrNull(navProg?.stepIndex ?: 0)?.street); navFrom = null; navFromHome = false; navOrigin = snap(at); navRetry++ } }
    var pinMode by remember { mutableStateOf(false) }
    var startPick by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = Saves.PLACE) { mutableStateOf<Place?>(null) }   // 0.6.76 destination waiting for a start choice
    /** 0.6.76 (0a): End clears the drawn route, stop markers and saved route state (pin persisted in MyPlans), so nothing
     *  comes back after a restart. Also drops the kept last route and the custom start. */
    var navPreview by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // 0.6.87 alt-routes v1.2 + addendum: up to 3 router alternates in preview only, real router data only (never seeded); failure -> retry line.
    var altRoutes by remember { mutableStateOf<List<RoadRoute>>(emptyList()) }
    var altLoad by remember { mutableStateOf(AltRoutes.Load.OFF) }
    var altRetry by remember { mutableStateOf(0) }
    LaunchedEffect(navPreview, navGoodFor, navGoodFrom, hzOn, usedEx, altRetry) {
        altRoutes = emptyList(); val a = navGoodFrom; val b = navGoodFor
        if (!navPreview || a == null || b == null || navGood == null || engine === StraightLineFallback) { altLoad = AltRoutes.Load.OFF; return@LaunchedEffect }
        if (hzState == Hazmat.State.VERIFIED) { altLoad = AltRoutes.Load.OFF; return@LaunchedEffect }   // online-verified hazmat main: no unverified alternates mixed in
        altLoad = AltRoutes.Load.LOADING
        val hzT = if (navMode == TravelMode.SEMI) hzNow else null
        val req = Hazmat.req(RouteReq(listOf(a, b), navMode, usedEx + bridgeEx, alternates = AltRoutes.MAX_ALTS), hzT)
        val got = try { kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.IO) { engine.routes(req) } }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { emptyList() }
        if (got.isEmpty()) { altLoad = AltRoutes.Load.FAILED; return@LaunchedEffect }
        altRoutes = got.drop(1).filter { RoadOnly.isRoad(it) }.take(AltRoutes.MAX_ALTS).map { it.copy(mode = req.mode) }; altLoad = AltRoutes.Load.READY
        BLog.i("BugOutNav") { "alternates ${altRoutes.size}" } }
    val altMain = navGood?.let { AltRoutes.of("main", it) }
    val altOpts = altRoutes.mapIndexed { i, r -> AltRoutes.of("a$i", r) }
    val altPlan = if (altMain == null) emptyList() else AltRoutes.plan(altMain, altOpts, hzOn)
    fun pickAlt(id: String) { val i = altOpts.indexOfFirst { it.id == id }; val old = navGood ?: return; if (i < 0) return
        navGood = altRoutes[i]; altRoutes = altRoutes.toMutableList().also { it[i] = old } }
    // vc114 (Saxon §4): a true arrival / pass at MY PIN ends guidance but keeps the pin, held. End / X (and every other destination) still clears it.
    val keepOnce = remember { booleanArrayOf(false) }   // E2: the next endNav() keeps the pin (Semi cold start)
    fun endNav() { navPreview = false; hzTrip = null; hzSheet = false; navGen.incrementAndGet(); Why132.reset()
        val kept = plans.pin?.takeIf { PinKeep.keep(keepOnce[0], Arrive.arriving, navLabel) }; keepOnce[0] = false
        setPlans(plans.copy(pin = kept)); navSteps = false; navGood = null; navGoodFor = null; navLast = null; navKeep = false
        navGoodFrom = null; navOrigin = null; navErr = false; navBusy = false; navFrom = null; navFromHome = false; pinHeldKey = PinReach.key(kept); pinNavKey = ""; pinVia = null; BLog.i("BugOutNav") { "route ended: ${if (kept != null) "pin kept (held)" else "cleared"}" } }   // vc113 AT3.13: endNav clears the hold
    // 0.6.90 #3 (Chris drive): arrival ends the route (Arrive v1.1: within R + nearly stopped + dwell, latched), says "You have arrived" when voice is on,
    // and returns to browse with a banner. Ticks every second too, so a parked phone with no new fix still arrives.
    var arrBanner by remember { mutableStateOf<Arrive.Outcome?>(null) }
    // 0.6.58 nav sheet r3: live GPS speed (1 s updates while guiding, 2 s moving average) + TomTom speed limit (never invented).
    // 0.6.83 #4: every Start-from choice (GPS included) opens the route preview first; guidance starts only on "Start"
    val navActive = screen == Screen.MAP && pinD != null && !pinMode && !navPreview && !pinHold   // vc113 item 3: a held pin is not guidance
    // 0.6.92 (Saxon C3): official alerts match the route corridor only while nav is live, in this process.
    androidx.compose.runtime.SideEffect { AlertRoute.path = if (navActive) navRoute?.path else null; Arrive.routeReady = RoadOnly.isRoad(navRoute) }
    LaunchedEffect(navActive) { if (navActive) { Places.mapCam = Places.mapCam?.copy(panned = false); if (!Resume134.begin(ctx, PinReach.key(plans.pin))) Start122.tripStarted() } else Start122.tripEnded() }   // vc134 item 3: relaunch mid-nav resumes the follow   // vc122 #2: every trip opens on the route overview; the rose starts the follow   // vc115 C   // vc114: no arrival before a road route
    // 0.6.87 B1/H19: a trip restored without its own hazmat record ends visibly (Semi), never resumes OFF. New trip -> OFF (H1).
    LaunchedEffect(pinD) { if (!hzChecked) { hzChecked = true
            if (plans.pin != null && !pinHold && !ShotOverride.on && Hazmat.restore(pinD, hzTrip, navMode == TravelMode.SEMI) == Hazmat.Restore.End) { keepOnce[0] = true; endNav(); hzEnded = true; return@LaunchedEffect } }
        val p = pinD; if (p == null) { hzTrip = null; hzState = Hazmat.State.OFF } else if (hzTrip?.pin != Hazmat.pinKey(p)) { hzTrip = Hazmat.newTrip(p); hzState = Hazmat.State.OFF } }
    fun toggleHazmat() { hzLive?.let { hzDeb.mark(System.currentTimeMillis()); hzTrip = it.copy(on = !it.on) } }
    // 0.6.81 #5 (Skippy P1-3): also check the previewed plan route before Start, not only the active nav route.
    val clrRoute = navRoute ?: if (!navActive) dPlan?.routes?.firstOrNull()?.takeIf { RoadOnly.isRoad(it) } else null
    LaunchedEffect(clrRoute, navMode, truck.heightFt) { clrChk = null; val r = clrRoute ?: return@LaunchedEffect
        if (navMode == TravelMode.SEMI) clrChk = withContext(Dispatchers.IO) { runCatching { FreightPack.routeWarnings(ctx, r.path, truck.heightFt) }.getOrElse { FreightPack.RouteCheck(false, emptyList(), 0) } } }   // Helios 7: a failed NBI load is "not checked"
    // 0.6.81 #8: nearest unanswered low bridge ahead on the live route, and the cost of going around it (null = no way around).
    // vc126 (Chris): only a REAL conflict (posted < rig) shows, as a brief fading popup (Clear126). No card, no detour, no reroute.
    val bridgeNext = if (navActive && navMode == TravelMode.SEMI) navRoute?.let { r -> LowBridge.next(Clear126.conflicts(clrWarn, truck.heightFt), r.km, navProg?.remainingKm, bridgeSeen) } else null
    fun navCaveat() = Clearance.caveat(clrChk, clrKept, ValhallaJson.truckConfirmed, truck.heightFt)   // vc126c L-1
    val navOnFoot = navMode == TravelMode.FOOT
    // 0.6.67 travel history: one trip per destination, recorded when it ends (End, new pin, or app closed). Destination only, no origin.
    val histPin = if (pinMode) null else plans.pin
    val histM = navGood?.km?.let { (it * 1000).toInt() }
    val histMRef = rememberUpdatedState(histM); val histLabelRef = rememberUpdatedState(navLabel)
    DisposableEffect(histPin) { val p = histPin; val start = System.currentTimeMillis()
        onDispose { if (p != null) { val end = System.currentTimeMillis(); val name = histLabelRef.value; val m = histMRef.value ?: 0; val shot = ShotOverride.on
            Thread { runCatching { if (!HistoryUiState.locked(ctx)) History.record(HistoryRepo.get(ctx), HistoryRepo.on(ctx), HistoryRepo.paused(ctx), shot,
                name, p, if (name == "Home") "Home" else null, start, java.time.ZoneId.systemDefault().id, end, m) } }.start() } } }
    val smoother = remember { SpeedSmoother() }
    var speedTick by remember { mutableStateOf(0L) }
    // 0.6.61 (#11): debug-only GPS-path sim (`--ei simPathMps 15`): drives YOU along the nav route, then veers off it (release: no-op).
    // Keyed on "a route exists", not the route itself: the first route is driven to the end so a reroute can't restart the path.
    LaunchedEffect(navActive, navRoute != null) { if (ShotOverride.simMps == null || !navActive) return@LaunchedEffect; var t = 0; val r = navRoute ?: return@LaunchedEffect
        while (true) { ShotOverride.simAt(r, t)?.let { p -> ShotOverride.simLast = p
            val now = System.currentTimeMillis(); fix = GpsFix(p, now, ShotOverride.simMps, 5.0, true)
            smoother.add(now, ShotOverride.simMps, true); speedTick = now   // 0.6.62: the sim feeds the speed card (debug only)
            android.util.Log.i("BugOutSim", "t=$t set=%.1f shown=%s (mi/h)".format(ShotOverride.simMps!! * 2.236936, SpeedSign.speedText(ShotOverride.demoMph ?: smoother.mph(now)))) }
            t++; kotlinx.coroutines.delay(1000) } }
    val speedTrail = remember { java.util.ArrayDeque<LatLon>() }
    // 0.6.70 heading ladder r2: moving COG → LIVE phone sensor (true north) → ≤ 2 s COG bridge → placeholder; never frozen.
    val headLadder = remember { HeadingLadder.Ladder() }; val headSensor = remember { HeadingSensor(ctx) }
    var dialCourse by remember { mutableStateOf<Double?>(null) }; var dialSrc by remember { mutableStateOf(HeadingLadder.Src.NONE) }
    // 0.6.90 #2: the ladder runs with or without a route (the cluster shows whenever there is a fix); the phone sensor only while navigating.
    LaunchedEffect(navActive) { if (navActive) headSensor.start()
        try { while (true) { val p = headLadder.pick(System.currentTimeMillis(), headSensor.deg); dialSrc = p.src; dialCourse = p.deg?.let { Math.round(it * 2) / 2.0 }; kotlinx.coroutines.delay(66) } }   // ~15 Hz
        finally { if (navActive) headSensor.stop() } }
    DisposableEffect(navActive) {
        val lm = ctx.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        val l: (android.location.Location) -> Unit = { loc -> val f = ShotOverride.fix(GpsFix(LatLon(loc.latitude, loc.longitude), loc.time))
            // 0.6.63: while the debug sim drives, the phone's real (stationary, ~0 m/s) GPS no longer feeds the smoother.
            // Logged before the fix: set 33.6 mi/h, shown 17 (sim 33.6 averaged with real 0 every second).
            if (ShotOverride.simMps == null) smoother.add(System.currentTimeMillis(), if (loc.hasSpeed()) loc.speed.toDouble() else null, !loc.hasAccuracy() || loc.accuracy <= 50f)
            // 0.6.70 ladder step 1/2: COG at ≥ 3 mph and bearingAccuracy ≤ 20°; every fix also sets the sensor's declination (true north).
            if (ShotOverride.simMps == null) headLadder.gps(loc.bearing.toDouble(), loc.hasBearing(), if (loc.hasBearingAccuracy()) loc.bearingAccuracyDegrees.toDouble() else null, if (loc.hasSpeed()) loc.speed.toDouble() else null, System.currentTimeMillis())
            headSensor.setFix(loc.latitude, loc.longitude, if (loc.hasAltitude()) loc.altitude else 0.0, loc.time)
            if (speedTrail.peekLast() != f.at) { speedTrail.addLast(f.at); while (speedTrail.size > 5) speedTrail.removeFirst() }
            speedTick = System.currentTimeMillis() }
        // 0.6.85: nav reads the ONE app GPS stream (GpsHub, which also runs with no route); nav asks it for 1 s updates.
        GpsHub.nav = navActive; GpsHub.refresh(); GpsHub.addRaw(l)   // 0.6.90 #2: live speed + COG feed the cluster in browse too
        onDispose { GpsHub.removeRaw(l); GpsHub.nav = false; GpsHub.refresh() } }
    val navMph = remember(speedTick, nowMs) { ShotOverride.demoMph ?: smoother.mph(System.currentTimeMillis()) }
    ArrivalWatch(navActive, pinD, rawFix, nowMs, ShotOverride.demoMph ?: navMph, navGood?.path?.lastOrNull(), arr90, { arr90 = it }) { o -> arrBanner = o; endNav() }   // 0.6.90 #3
    // 0.6.64 nav-3d: auto 3D (≥15 mph 5 s, not foot; off <8 mph 10 s / foot / stopped), manual pin until the trip ends, heading-up bearing.
    val footNow by rememberUpdatedState(navOnFoot); val truckNow by rememberUpdatedState(navMode == TravelMode.SEMI)   // 0.6.66 (Skippy #3): the 1 s loop reads the CURRENT mode, not the one at launch
    val auto3d = remember { Nav3d.Auto() }; val bearing3d = remember { Nav3d.Bearing() }
    VisitWatch123(rawFix)   // vc123 Q-1: visit log (dwell); arrivals are counted inside ArrivalWatch
    // 0.6.84 #2 (Chris): 3D never switches on by itself; only the button chooses, and the choice sticks (browse + nav, trips, pins, relaunch).
    val view3dPrefs = remember { ctx.getSharedPreferences("general", 0) }
    var more139 by remember { mutableStateOf<String?>(null) }   // vc139 item 10: Weather/Traffic › detail
    var view3d by remember { mutableStateOf(view3dPrefs.getBoolean(Browse3d.PREF, false)) }
    fun set3d(v: Boolean) { view3d = v; view3dPrefs.edit().putBoolean(Browse3d.PREF, v).apply() }
    var tick3d by remember { mutableStateOf(0L) }; var scr126 by remember { mutableStateOf(screen) }
    LaunchedEffect(screen) { if (Fix126.backFromSettings(scr126, screen) && navActive) tick3d++; scr126 = screen }   // vc126 #2
    var navBearing by remember { mutableStateOf<Double?>(null) }
    var lastCourseAt by remember { mutableStateOf<LatLon?>(null) }
    val last3d = remember { arrayOfNulls<LatLon>(1) }   // 0.6.65: last position for the held 3D camera (not state: no recomposition)
    LaunchedEffect(navActive, pinD) { auto3d.endTrip(); bearing3d.reset(); navBearing = null   // 0.6.84 #2: no view3d reset (the choice sticks)
        if (!navActive) return@LaunchedEffect
        while (true) { kotlinx.coroutines.delay(1000); view3d = Browse3d.tick(view3d, ShotOverride.demoMph ?: smoother.mph(System.currentTimeMillis())); tick3d++ } }   // 0.6.84 #2: speed never flips 3D (auto-on path no longer called)
    // 0.6.89 #10: nav/nav3d gate shots run the REAL nav screen over the rendered map (debug shot hook + ShotOverride only; in-memory pin, never saved)
    LaunchedEffect(Wire86.realNav) { val n = Wire86.realNav ?: return@LaunchedEffect
        if (BuildConfig.DEBUG && ShotOverride.on) { navPreview = false; tier = TravelMode.SEMI; plans = plans.copy(pin = LatLon(0.0, 0.0)); navLabel = Wire86.REAL_NAV_LABEL; view3d = n == "nav3d"; screen = Screen.MAP } }
    val lastBearingMs = remember { longArrayOf(0L) }
    // 0.6.71: 3D camera bearing + NO GPS FIX from the same heading ladder as the dial (~15 Hz).
    val headCam = remember { Nav3d.HeadingCam() }; val headHold = remember { Nav3d.Hold() }; val noFixGate = remember { NoFixPill.Gate() }; var noFix by remember { mutableStateOf(false) }
    var userZoom3d by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(pinD) { userZoom3d = null }
    LaunchedEffect(navProg?.stepIndex, navRoute) { userZoom3d = null }
    val mphAtZoom = remember { doubleArrayOf(0.0) }; LaunchedEffect(userZoom3d) { mphAtZoom[0] = navMph ?: 0.0 }   // vc139: speed when + / − was pressed   // vc139 (Chris): a manual zoom holds until the next maneuver or road change   // vc126c item 8e: a Settings/sheet round-trip (navActive flips) keeps the user zoom; only a new destination resets it
    LaunchedEffect(navActive, pinD) { headCam.reset(); noFix = false; if (!navActive) return@LaunchedEffect
        var last = System.currentTimeMillis()
        while (true) { kotlinx.coroutines.delay(66); val t = System.currentTimeMillis(); val p = headLadder.pick(t, headSensor.deg)
            noFix = noFixGate.update(p.src, t, ShotOverride.on)
            val b = headCam.update(p.deg, (t - last) / 1000.0); last = t
            headHold.feed(b); if (Nav3d.bearingChanged(navBearing, b)) navBearing = b } }
    LaunchedEffect(fix?.at) { val at = fix?.at ?: return@LaunchedEffect; val c = Nav3d.course(lastCourseAt, at)
        if (c != null || lastCourseAt == null) lastCourseAt = at   // under 3 m: the anchor is kept, so course spans several fixes when slow
        val tNow = System.currentTimeMillis(); val dt = Nav3d.dtS(lastBearingMs[0], tNow); lastBearingMs[0] = tNow   // 0.6.66 (Skippy #12): real dt
        bearing3d.update(c, navMph, dt)   // 0.6.71: the 3D camera bearing now comes from the heading ladder (below)
        ShotOverride.simMps?.let { v -> headLadder.gps(c, c != null, null, v, System.currentTimeMillis()) } }   // debug sim has no real bearing
    val limitCache = remember { SpeedLimitCache({ url -> SpeedLimitHttp.get(url) }, log = { if (BuildConfig.DEBUG) android.util.Log.i("BugOutLimit", it) }) }   // 0.6.60: raw fields, no key/URL
    var speedLimit by remember { mutableStateOf<Int?>(null) }
    // 0.6.66 (Skippy #1): keyed on the snapped position (~100 m), not every fix; the cache is synchronized and the HTTP call interruptible.
    LaunchedEffect(navActive, navOnFoot, speedTick / 4000, alertFrom) {
        if ((!navActive && fix == null) || navOnFoot) { speedLimit = null; return@LaunchedEffect }   // 0.6.90 #2: browse with a fix shows the limit too
        val trail = speedTrail.toList().ifEmpty { listOfNotNull(fix?.at) }
        val key = TrafficKey.get(ctx).ifEmpty { BuildConfig.TOMTOM_KEY }
        speedLimit = kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.IO) { limitCache.held(key, trail) } }   // 0.6.90 #4: hold the last valid limit
    var navStop by remember(pinD) { mutableStateOf(SheetStop.PEEK) }
    // 0.6.58 no-route sheet: options computed off the main thread; each one has actually routed. Cancel/Back hides it for this pin.
    var noRouteHidden by remember(pinD, navRetry, navMode) { mutableStateOf(false) }
    val noRoute = navActive && pinD != null && (ShotOverride.forceNoRoute || (navRoute == null && !navBusy && (navErr || engine === StraightLineFallback))
        || (pinNav && !navBusy && PinReach.far(navRoute, pinD)))   // vc113 MF3.2: a Navigate-here road end > 2 mi from the pin is no route, not a long tail
    LaunchedEffect(navAvoid) { if (navAvoid.isNotEmpty()) Toast.makeText(ctx, Exclude.warn(navAvoid), Toast.LENGTH_LONG).show() }   // vc114 FDS (copy: Da Vinci)
    val noRouteOpts by produceState<NoRoute.Options?>(null, noRoute, pinD, navMode, engine) { value = null
        val d = pinD; if (!noRoute || d == null) return@produceState
        val cands = Places.load(ctx).map { it.name to it.at } + hot.map { it.name to it.at }
        value = kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.Default) { NoRoute.plan(engine, navStart, d, navMode, Exclude.routable(usedEx, navStart, d, avd.allowFor(navMode)), cands, engineLoaded != null && engine !== StraightLineFallback, navWhy) } }
    // vc113 B3.4: a Navigate-here pin with a road within 2 mi goes straight to it (the sheet's "Route to nearest road"), keeping the pin as the tail end.
    LaunchedEffect(noRouteOpts) { val r = noRouteOpts?.road; if (noRoute && pinNav && pinVia == null && r != null && avd.blocked.value.isEmpty()) pinVia = Place(PinReach.key(plans.pin), r.at) }
    val pinTail = if (navActive && pinNav) PinReach.tail(navRoute, pinD) else null
    val pinTailText = if (navActive && pinNav) PinReach.tailText(navRoute, pinD) else null
   // default PEEK; remembered per trip (destination)
    var navCam by remember { mutableStateOf<CamCmd?>(null) }
    // 0.6.97 F53' (gate e6f §5 item 1): rose single tap = the old :990 recenter, unchanged, plus resume following while navigating; double tap = the plain switch.
    val roseRecenter: () -> Unit = { if (navActive) Places.mapCam = Places.mapCam?.copy(panned = false); Start122.recenter(); if (RoseRecenter118.restores3d(navActive, view3d)) { userZoom3d = null; tick3d++ }
        LocatePolicy.target(fix?.at)?.let { navCam = CamCmd(CamCmd.FOCUS, it) } ?: run { noFix = true; Toast.makeText(ctx, LocatePolicy.NO_FIX, Toast.LENGTH_SHORT).show() } }
    LaunchedEffect(Resume134.pending, fix != null) { if (Resume134.pending && fix != null) { Resume134.pending = false; roseRecenter() } }   // vc134 item 3
    LaunchedEffect(pinD == null) { if (pinD == null) Resume134.clear(ctx) }
    Tilt135Effect(navActive && view3d && !FxPower.kill, fix != null)   // vc135 item 1
    val roseSwitch: () -> Unit = { userZoom3d = null; set3d(Browse3d.tap(view3d)) }
    // 0.6.56 contextual routes (home-bank, home-grocery, grocery-bank, home-work) between saved places; road only.
    val savedPlaces = remember(sheet) { Places.load(ctx) }
    val ctxPairs = ContextRoutes.pairs(home, savedPlaces)
    // 0.6.58 (Helios): context routes have their own limiter so they never delay the navigation route.
    val ctxThrottle = remember { RouteThrottle() }
    var routeSel by pinKeys.routeSel   // vc113 item 1 (MF1.1): Layers › Routes pick, survives rotation
    val ctxLines by produceState<List<Ov>>(emptyList(), ctxPairs, engine, usedEx) {
        if (engine === StraightLineFallback) { value = emptyList(); return@produceState }
        val out = mutableListOf<Ov>()
        ctxPairs.forEach { p -> delay(ctxThrottle.waitMs(System.currentTimeMillis()).coerceAtMost(RouteThrottle.MIN_INTERVAL_MS)); ctxThrottle.mark(System.currentTimeMillis())
            val r = try { kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.Default) { engine.route(RouteReq(listOf(p.from.at, p.to.at), TravelMode.ENGINE, usedEx)) } }
                catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
            RoadOnly.path(r)?.let { out += Ov(it, "", label = "${p.from.name} – ${p.to.name}", kind = p.kind) }; value = out.toList() } }
    // 0.6.20: any storm reaching the user inside the plan horizon is pushed only via AppAlerts (AlertNotifier + PushGate).
    LaunchedEffect(plans, StormWatch.storms, fix?.at, nowMs / 60_000) {
        val mph = fix?.speedMps?.let { it * 2.23694 }; val nowA = System.currentTimeMillis()
        // 0.6.22 (Helios F2): the alert path uses the same pin and active route as the Plans screen.
        val pinA = MyPlans.pinValue(alertPinRoute, fix?.at, pinD, mph, MyPlans.planMode(plans))
        val actA = shown?.routes?.firstOrNull()?.let { rt -> MyPlans.Dest(rt.km * Us.MI_PER_KM, rt.min.takeIf { it < Double.MAX_VALUE }, "active route", false, null) }
        val r = MyPlans.resolve(plans, mph, nowA, pinA, actA)
        // 0.6.22 (Helios F6): storm timing at the pin (destination) through the same gate.
        val dep = ((plans.departMs ?: nowA) - nowA) / 60_000.0
        // 0.6.23 (Helios H5/H7): pin + every sampled active-route point, through the tree.
        val pts = (pinD?.let { listOf("your destination" to (it to (r.dest?.etaMin ?: 0.0))) } ?: emptyList()) +
            (shown?.routes?.firstOrNull()?.let { rt -> StormWatch.routePoints(rt.path, rt.min.takeIf { it < Double.MAX_VALUE } ?: 0.0) } ?: emptyList())
        if (pts.isNotEmpty()) StormWatch.pointTreeInputs(StormWatch.pointChecks(StormWatch.storms, fix?.at, pts, dep), pts.associate { it.first to it.second.first },
            !AppAlerts.hub.officialsDown(fix?.at)).forEach { AlertLogicTree.run(it.copy(at = fix?.at)) }
        // 0.6.22: AlertLogicTree runs ahead of PushGate (tree -> AlertHub -> AlertNotifier -> PushGate -> AndroidAlertSink).
        StormWatch.treeInputs(StormWatch.evaluate(StormWatch.storms, fix?.at, StormWatch.alertHorizonH(r.horizon.hours), mph ?: 0.0), fix?.at, r.horizon.hours,
            !AppAlerts.hub.officialsDown(fix?.at)).forEach { AlertLogicTree.run(it.copy(at = fix?.at)) } }
    // vc114 H3: every new pin starts fresh (no stale Start-from / preview / start pick from the last trip).
    fun freshPin() { navFrom = null; navFromHome = false; navPreview = false; startPick = null }
    val pinScope = androidx.compose.runtime.rememberCoroutineScope(); var pinRev by remember { mutableStateOf(0) }   // vc115 E: bumps on every store/name change
    fun keepPin(ll: LatLon) { MyPins.add(ctx, ll); pinRev++; pinScope.launch(Dispatchers.IO) { if (MyPins.fillAddrs(ctx)) pinRev++ } }   // vc115 E/D: every drop is kept; address in its own field
    val navShown = remember(navLabel, plans.pin, pinRev) { if (navLabel == PinNotes.MY_PIN) plans.pin?.let { MyPins.shownAt(ctx, it) } ?: navLabel else navLabel }   // vc115 D: display only; navLabel stays "MY PIN" for PinKeep
    val onMapLongPress: (LatLon) -> Unit = { ll -> if (pinMode) { freshPin(); setPlans(plans.copy(pin = ll)); pinMode = false; pinHeldKey = ""; pinNavKey = ""; navLabel = "MY PIN"; keepPin(ll); Toast.makeText(ctx, if (ShotOverride.on) "Pin set" else "Pin set: ${fmt3(ll)}", Toast.LENGTH_SHORT).show() } else lpMenu = LongPressMenu.pending(ll, LongPressMenu.lastYou) }   // 0.6.98 vc112 #3 (vc113): pinMode drop unchanged (clears the hold); else the long-press menu
    fun dropHeld(ll: LatLon, confirmed: Boolean = false) { if (PinMenu.asks(navActive, confirmed)) { pinKeys.dropAsk.value = ll; return }; freshPin(); setPlans(plans.copy(pin = ll)); keepPin(ll); navLabel = "MY PIN"; pinHeldKey = PinReach.key(ll); pinNavKey = ""; pinVia = null; Toast.makeText(ctx, "Pin set", Toast.LENGTH_SHORT).show() }   // vc113: never starts guidance
    // vc115 A (R1): Navigate here on/near an existing pin reuses that pin's point (its name, note and photo stay); only a new spot is a new pin
    fun navigateHere(ll: LatLon? = null) { arr90 = Arrive.State(); val at = ll?.let { MyPins.reuse(it, plans.pin, MyPins.points(ctx)) }; if (ll != null && at == null) { freshPin(); setPlans(plans.copy(pin = ll)); keepPin(ll) } else if (at != null) setPlans(plans.copy(pin = at)); if (ll != null) navLabel = "MY PIN"; val k = PinReach.key(at ?: ll ?: plans.pin); if (k.isEmpty()) return; pinVia = null; pinNavKey = k; pinHeldKey = "" }   // vc113: un-hold -> navActive, existing nav path; vc115 A/E: a tap near a kept pin reuses it
    LaunchedEffect(phase) { if (phase == Phase.ALERT) { delay(1500); phase = next(phase, true) } }
    // 0.6.14: online state from a ConnectivityManager callback (no system call per recomposition).
    var online by remember { mutableStateOf(false) }
    LaunchedEffect(online) { if (online && kotlinx.coroutines.withContext(Dispatchers.IO) { MyPins.fillAddrs(ctx) }) pinRev++ }   // vc115 D: addresses fill on the next online pass
    val incidentPrefs = remember { ctx.getSharedPreferences("incident", 0) }
    var incidentRadiusTick by remember { mutableStateOf(0) }
    // 0.6.14 encyclopedia: null = closed, "" = index, else entry id. Loaded lazily from assets; never power-gated.
    var encOpen by remember { mutableStateOf<String?>(null) }
    val encBook = remember(encOpen != null) { if (encOpen != null) Encyclopedia.load(ctx) else null }
    DisposableEffect(Unit) { val cm = ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val cb = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(n: android.net.Network, c: android.net.NetworkCapabilities) { online = c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) }
            override fun onLost(n: android.net.Network) { online = false } }
        runCatching { cm.registerDefaultNetworkCallback(cb) }; onDispose { runCatching { cm.unregisterNetworkCallback(cb) } } }
    var trafficKey by remember { mutableStateOf(Key124.live(ctx)) }
    val trafficStatus = Traffic.status(trafficOn, trafficKey.isNotEmpty(), online, trafficAt, nowMs)
    val sheetMin = remember { mutableStateMapOf<Screen, Boolean>() }
    val sheetFull = remember { mutableStateMapOf<Screen, Boolean>() }
    val tabPlan = rememberTabPlan95()   // 0.6.95 F26: labels measured with TextMeasurer; pad 4 → 2dp → autosize (floor) → 4 tabs (Group to More)
    val primaryTabs = tabPlan.tabs
    var contactsOpen by remember { mutableStateOf(false) }
    // vc139 item 7 (tablet v1 / v1-a): rail + Steps panel | map box | Layers panel. Compact: only the map box (no panels, no rail).
    val cfg139 = androidx.compose.ui.platform.LocalConfiguration.current; val cls139 = Tablet139.active(cfg139.screenWidthDp)
    var stepsOpen139 by remember { mutableStateOf(Tablet139.open(ctx, Tablet139.STEPS)) }; var layersOpen139 by remember { mutableStateOf(Tablet139.open(ctx, Tablet139.LAYERS)) }
    val tw139 = if (!Tablet139.ON) Tablet139.NONE else Tablet139.widths(cfg139.screenWidthDp, screen == Screen.MAP && !showArt, stepsOpen139, layersOpen139); val side139 = tw139.rail + tw139.steps + tw139.layers
    SideEffect { Tablet139.roseScale = Tablet139.scaleFor(cls139); if (Tablet139.rail(cls139)) NavBar.liveDp = 0f }
    val mapCfg139 = remember(cfg139, side139) { if (side139 == 0f) cfg139 else android.content.res.Configuration(cfg139).apply { screenWidthDp = (cfg139.screenWidthDp - side139).toInt() } }
    Row(Modifier.fillMaxSize().background(Bg)) {
        if (Tablet139.rail(cls139)) Rail139(primaryTabs.map { Triple(Declutter.tabIcon(it), Declutter.tabLabel(it), it == screen) } + Triple(Contacts126.ICON, Contacts126.LABEL, Contacts126.selected(screen, primaryTabs) || contactsOpen)) { i ->
            primaryTabs.getOrNull(i)?.let { s -> if (s == screen && s != Screen.MAP) sheetMin[s] = !(sheetMin[s] ?: false) else screen = s } ?: run { contactsOpen = true } }
        if (tw139.steps > 0f) { if (tw139.stepsOpen) StepsPanel139(tw139.steps, navRoute.takeIf { navActive }, navProg, nowMs) { stepsOpen139 = false; Tablet139.setOpen(ctx, Tablet139.STEPS, false) }
            else PanelTab139(Tablet139.STEPS, "›", 0f) { stepsOpen139 = true; Tablet139.setOpen(ctx, Tablet139.STEPS, true) } }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalConfiguration provides mapCfg139) {
    Box(Modifier.weight(1f).fillMaxHeight().background(Bg).semantics { traversalIndex = 1f }) {
        val scrDp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp; val scrWDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat()
        val land89 = Land.compact(scrDp)   // 0.6.89: compact height = start panel / side sheet, so the map's focus moves into the map area
        val padStart89 = Land.mapPadStart(land89, navActive && navRoute != null && !navPreview, navPreview || sheet == MapSheet.LAYERS || Wire86.open in Wire86.SIDE, scrWDp)
        var appBarBottomPx by remember { mutableIntStateOf(0) }   // 0.6.84: measured top-bar bottom (grows at 1.5 font); the 3D/2D toggle hangs under it. 0.6.95: = top chrome bottom (drill banner / status inset when the bar is removed)
        var navBannerPx by remember { mutableIntStateOf(0) }   // 0.6.83 #2: real banner height (it grows at large font)
        val dn95 = androidx.compose.ui.platform.LocalDensity.current.density; val noBar95 = D95.noAppBar(screen, navActive, drillMode); val ui95 = remember { D95.Ui() }
        LaunchedEffect(navActive) { if (!navActive) ui95.notices.clear() }   // F23: collapse memory lives for one trip
        val navPadTop = if (land89 && navActive) Land.NAV_PAD_TOP_DP else if (navActive && navRoute != null) D95.navPadTopDp(appBarBottomPx / dn95, navBannerPx / dn95) else 0f   // 0.6.95: measured (top chrome + 8 + card + 8)
        val navPadBottom = if (!navActive) 0f else if (land89) Land.NAV_PAD_BOTTOM_DP else when (navStop) { SheetStop.PEEK -> NavSpec.PEEK_DP + Dial.CLUSTER_H + 24f; SheetStop.HALF -> scrDp * NavSpec.HALF_FRAC + Dial.CLUSTER_H + 24f; SheetStop.FULL -> 0f }
        SideEffect { AltCam134.topDp = navPadTop }   // vc134 item 2
        val navViewport = (scrDp - navPadTop - navPadBottom - NavBar.liveDp).coerceAtLeast(0f)
        // 0.6.65 stop-hold: 3D stays while stopped/slow, while a sheet is open, while the route recomputes and through a missing fix
        // (last position held); only the toggle (or the trip ending) returns to flat north-up.
        fix?.at?.let { last3d[0] = it }
        val cam3d = if (view3d && navActive && !FxPower.kill) (fix?.at ?: last3d[0])?.let { at -> val sc = if (SpeedCam127.active(userZoom3d, PipFeed.inPip)) SpeedCam127.live.step(navMph ?: 0.0, System.currentTimeMillis()) else null   // vc126c item 5
            val z = sc?.zoom ?: userZoom3d?.let { SpeedCam127.onTop(it, navMph ?: 0.0, mphAtZoom[0]) } ?: Nav3d.zoom3d(null, Nav3d.zoomFor(navMph))   // vc139: user level minus the tiny speed offset
            Cam3d(at, z, sc?.pitch ?: Tilt137.pitch(z), Nav3d.camBearing(navBearing, headHold.deg, Places.mapCam?.bearing), navPadTop + (sc?.let { SpeedCam127.youExtraTopDp(navViewport, it.frac) } ?: Nav3d.youExtraTopDp(navViewport)), navPadBottom, tick3d, padStart89) } else null
        MapHost131 {   // vc131 item 1
        BugOutMap(SeedRepository, fix?.at, home, tier, suggestion, if (poisOn) shownHot else emptyList(), familyPaths, routeHazards, { menu = it }, onMapLongPress, Modifier.fillMaxSize(), planPin = pinD,
            routes = if (Fakes.on()) routes.filter { it.id in roadIds } else emptyList(),   // 0.6.88 no-fakes: sample routes A-D only in debug + Demo
            meStale = gpsStale, hotAge = ::hotAge, nowMs = nowMs, maxFps = plan.maxFps, ageOn = phase != Phase.NORMAL, plan = planOv + (if (pinIdleRoute) listOfNotNull(MyPinIdleRoute.overlay(shown == null, pinD, alertPinRoute)) else emptyList()), soft = semiSoft,
            traffic = trafficOn, trafficKey = trafficKey, onTrafficLoaded = { trafficAt = it; Key124.record(Key124.TRAFFIC, 200, "tiles loaded", it) },   // stays drawn offline: "offline (cached)"
            dest = shown?.let { p -> p.choice.target.at to (if (p.closedWarn != null) "⚠ CLOSED" else "") },
            nav = navPath ?: (if (navKeep) RoadOnly.path(navLast) else null), navDim = navRoute == null && navKeep, ctxLines = ctxLines, routeSel = routeSel, onRouteSel = { routeSel = it }, pinTail = pinTail, onPinNavigate = if (pinHold) ({ navigateHere() }) else null, pinTailText = pinTailText, pinRevExt = pinRev, pinTitle = navLabel, onPinSaved = { pinRev++ }, onPinPick = { dropHeld(it) }, cam = navCam,
            padTopDp = navPadTop + (if (cam3d != null) Nav3d.youExtraTopDp(navViewport) else 0f), padBottomDp = navPadBottom, padStartDp = padStart89, cam3d = cam3d, onUserZoom3d = { userZoom3d = it }, browse3d = if (navActive) null else view3d,
            alts = if (AltRoutes.drawAlts(navPreview, false, false, false)) altPlan.map { p -> altRoutes[altOpts.indexOf(p.opt)].let { r -> AltRoutes.MapAlt(p.opt.id, r.path, p.line1, p.line2, r.mode) } } else emptyList(),
            altFastest = navPreview && altMain != null && AltRoutes.mainTag(altMain, altOpts, true) != null, altBottomDp = if (land89) 0f else scrDp * 0.45f + 200f + NavBar.HEIGHT.value, onAltPick = ::pickAlt)
        }   // vc131 item 1: end MapHost131
        // 0.6.85 Da Vinci #1: GPS age chip, bottom-start inside safeDrawing, above the scale bar / nav cluster (hidden when fresh).
        BlockIn {   // vc113: own method (App() JVM 64 KB limit)
        if (!(navActive && navRoute != null && !land89)) GpsAgeChipUi(fix, Modifier.align(Alignment.BottomStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 8.dp, bottom = (navPadBottom + 56f).dp))
        Hud126.Log(navActive, navRoute != null, land89, navStop.name, sheet.name)
        RoseStatusLine(fix, navActive && navRoute != null && !land89, view3d, navActive && !land89 && GpsBadge.kind(fix != null, gpsStale, noFix) != GpsBadge.Kind.NONE, noFix && land89)   // vc113 item 5: the GPS line by the rose (own scope; reads the holder in layout only)
        }
        // 0.6.64 nav-3d §6: sky (one gradient quad) from the viewport top, behind the banner, down to the horizon (banner bottom + 40 dp),
        // then the fog band (15% of the ground below it) fading into the map. Ada/Helios/Saxon derive theirs from bg. No blur.
        Nav3dSky131 {   // vc131 item 1
        if (Sky134.DRAW_BAND && cam3d != null) { val t = Themes.current; val sky = Nav3d.sky(Nav3d.key(t?.file), t?.col("bg") ?: "#12161A")
            fun c(h: String) = Color(ThemeCheck.argb(h))
            val horizonDp = navPadTop + 32f; val fogDp = (navViewport * Nav3d.FOG_FRAC.toFloat()).coerceAtLeast(24f)   // 0.6.95: horizon = measured card bottom + 40
            Column(Modifier.fillMaxWidth().testTag("nav:sky")) {
                Box(Modifier.fillMaxWidth().height(horizonDp.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    if (sky.sfumato) listOf(c(sky.top), androidx.compose.ui.graphics.lerp(c(sky.top), c(sky.bottom), 0.6f), c(sky.bottom)) else listOf(c(sky.top), c(sky.bottom)))))
                Box(Modifier.fillMaxWidth().height(fogDp.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(c(sky.fog), c(sky.fog).copy(alpha = 0f))))) } }
        }   // vc131 item 1: end Nav3dSky131
        // 0.6.13 trip average + ETA (moving time only); fed by the existing GPS polling, reset on Reset/new drill.
        val trip = remember { TripStats() }
        var tripTick by remember { mutableStateOf(0) }
        LaunchedEffect(fix) { fix?.let { if (phase == Phase.BUG_OUT || ShotOverride.simMps != null) { trip.add(it); tripTick++ } } }   // sim (debug only) feeds the average too
        LaunchedEffect(phase) { if (phase != Phase.BUG_OUT) trip.reset() }
        // 0.6.14 (tinkabot #1): ETA from the distance LEFT along the route (fix projected onto the polyline).
        val etaNum = shown?.routes?.firstOrNull()?.let { r -> tripTick.let { EtaCalc.of(RouteProgress.remainingKm(r.path, fix?.at) ?: r.km, r.km, trip.avgMps(), r.min) } }
        val eta = EtaCalc.label(etaNum)
        // Family share: numbers only (etaMin, src, etaAt; schema v2), throttled to 30 s / 150 m / ETA change >10%.
        val shareThrottle = remember { ShareThrottle() }
        LaunchedEffect(fix, etaNum) { val f = fix ?: return@LaunchedEffect; if (phase != Phase.BUG_OUT || etaNum == null) return@LaunchedEffect
            val now = System.currentTimeMillis(); if (!shareThrottle.should(f.at, now, etaNum.min)) return@LaunchedEffect
            val at = now + (etaNum.min * 60_000).toLong()
            family.forEach { m -> FamilySync.sendOrHold(m.name, LocationShare(ME_ID, f.at, f.timeMs, false, etaNum.min, etaNum.src, at))?.let { q(m.name).upsert(it.copy(drill = drillMode)) } }; queueTick++ }
        // 0.6.13 DECLUTTER (Da Vinci SPEC-v1): one 48dp top bar, floating chips, one bottom sheet at a time. Layout only.
        val bad = if (familyLines) famChecks.filter { !it.value.ok } else emptyMap()
        val incidentInfo = scenario.incident()
        val incidentR = remember(scenario, incidentRadiusTick) { QuakeRadius.pick(incidentInfo, null, QuakeRadius.decode(incidentPrefs.getString("r_" + scenario.name, null)), System.currentTimeMillis()) }
        LaunchedEffect(scenario, online) {   // cache the last radius for offline; refresh from USGS ShakeMap when online + real event id
            incidentR?.takeIf { QuakeRadius.cacheable(it) }?.let { if (incidentPrefs.getString("r_" + scenario.name, null) == null) incidentPrefs.edit().putString("r_" + scenario.name, QuakeRadius.encode(it)).apply() }
            val id = incidentInfo.usgsEventId
            if (online && id != null) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { QuakeRadius.fetchUsgsMi(id) }?.let { mi ->
                incidentPrefs.edit().putString("r_" + scenario.name, QuakeRadius.encode(IncidentRadius(mi, RadiusSrc.USGS, System.currentTimeMillis()))).apply(); incidentRadiusTick++ } }
        val incident = IncidentChip.text(incidentInfo, incidentR)   // 0.6.14: plain language; blocked count lives in the sheet
        val anyStale = gpsStale || authStatus.values.any { it.stale }
        val urgentAny = famAdvice.any { it.urgent } || advice?.urgent == true
        // Live speed only while navigating (BUG OUT plan shown) with a fresh fix that reports speed.
        val navigating = phase == Phase.BUG_OUT && shown != null
        val liveMps = if (navigating) SpeedGate.live(rawFix, System.currentTimeMillis()) else null   // fix <10 s old, else "— mph"
        var dotMenu by remember { mutableStateOf(false) }
        LaunchedEffect(screen) { if (sheet != MapSheet.NONE && screen != Screen.MAP && screen != Screen.GROUP) sheet = MapSheet.NONE }
        BlockIn { Column(Modifier.fillMaxWidth().align(Alignment.TopCenter).statusBarsPadding().keepOut("appbar").onGloballyPositioned { appBarBottomPx = it.boundsInRoot().bottom.toInt() }) {
            // 0.6.54 (Helios 35, Skippy): a running drill is always announced, on every screen, with one-tap Stop.
            if (drillMode) Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).background(Color(0xFFFFB300)).padding(horizontal = 10.dp).testTag("drillBanner"), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 4.dp).semantics(mergeDescendants = true) { contentDescription = DrillBanner.TEXT }) {   // 0.6.70: two lines, never cut off
                    Text(DrillBanner.LINE1, color = Color.Black, fontSize = 18.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                    Text(D95.drillLine2(phase == Phase.ALERT), color = Color.Black, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2) }   // 0.6.95 F4: "DRILL · 911…" rides on line 2
                DemoData.Marker(Wire86.sample || Fakes.on(), Modifier.padding(horizontal = 4.dp).background(Color(0xCC000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp))   // dev-only DEBUG tag
                TextButton({ sheet = MapSheet.NONE; phase = Phase.NORMAL; drillMode = false }) { Text("Stop drill", color = Color.Black, fontWeight = FontWeight.Bold) } }
            // vc134 item 5: no DEBUG tag on the map; it lives in Tools › Data ages
            if (!noBar95) FlowRow(Modifier.fillMaxWidth().heightIn(min = 48.dp).background(Color(0xE60E1116)).padding(horizontal = 6.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {   // 0.6.76: wraps to a 2nd line at large font instead of clipping
                @Composable fun Chip(t: String, bg: Color, fg: Color, onClick: () -> Unit, mod: Modifier = Modifier) = Text(t, color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,   // 0.6.14: never truncates ("2 blocked" always visible)
                    modifier = mod.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).background(bg, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 7.dp))
                if (phase == Phase.NORMAL) Text(screen.title, color = Fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (drillMode) Text("DRILL", color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.background(Color(0xFFFFB300), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp))
                if (phase != Phase.NORMAL) Chip("data " + Declutter.oldest(layerAges) + (if (lowPower) " 🔋" else ""), if (anyStale) Color(0xFFFFB300) else Color(0xFF2A2F38), if (anyStale) Color.Black else Color.White,
                    { sheet = Declutter.toggle(sheet, MapSheet.AGES) })
                if (phase == Phase.BUG_OUT) Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { Row(Modifier.heightIn(min = 32.dp).background(Color(0xFF2A2F38), RoundedCornerShape(16.dp))
                    .then(if (urgentAny) Modifier.border(1.5.dp, Color(0xFFFFB300), RoundedCornerShape(16.dp)) else Modifier)
                    .clickable { sheet = Declutter.toggle(sheet, MapSheet.INCIDENT) }
                    .semantics(mergeDescendants = true) { contentDescription = IncidentChip.describe(incidentInfo, incidentR) }
                    .padding(horizontal = 8.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (urgentAny) Text("⚠ ", color = Color(0xFFFFB300), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    if (IncidentChip.showsIcon(incidentInfo)) androidx.compose.material3.Icon(painterResource(incidentInfo.type!!.icon!!), null, Modifier.padding(end = 5.dp).size(20.dp), tint = Color.White)
                    // never truncates: wraps to a 2nd line instead of ellipsis
                    Text(incident, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp) } }
                if (trafficOn) Text(Traffic.icon(trafficStatus, trafficAt, nowMs), color = if (Traffic.greyed(trafficStatus)) Color.Gray else Color(0xFF80CBC4),
                    fontSize = 16.sp, maxLines = 1, softWrap = false, modifier = Modifier.clickable { sheet = Declutter.toggle(sheet, MapSheet.LAYERS) }.padding(horizontal = 2.dp))
                if (fix != null && gpsStale) Text("GPS ${DataAge.of(fix!!.timeMs, nowMs)}", color = Color(0xFFFFB300), fontSize = 16.sp)
                if (phase != Phase.BUG_OUT) Spacer(Modifier.weight(1f))
                if (phase == Phase.ALERT) Text("DRILL · 911…", color = Color(0xFFFFB300), fontSize = 16.sp)
                Box { TextButton({ dotMenu = true }, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp), contentPadding = PaddingValues(0.dp)) { Text("⋮", color = Fg, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                    DropdownMenu(dotMenu, { dotMenu = false }) {
                        DropdownMenuItem({ Text("BugOutToolKit v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontSize = 16.sp) }, { dotMenu = false }, enabled = false)
                        DropdownMenuItem({ Text("Version ${Declutter.version(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)} · build ${BuildConfig.GIT_SHA}", fontSize = 16.sp, softWrap = true) }, { dotMenu = false }, enabled = false)   // 0.6.82: commit stamp
                        if (Encyclopedia.enabled(Tunables.lowMode, lowPower)) DropdownMenuItem({ Text(androidx.compose.ui.res.stringResource(R.string.enc_title)) }, { dotMenu = false; encOpen = "" })
                        DropdownMenuItem({ Text("Reports") }, { dotMenu = false; screen = Screen.REPORTS })
                        SpokenRow135 { dotMenu = false }   // vc135 PC-8
                        // 0.6.97: Reset, Bluetooth, Radio mesh map, Legend withdrawn (homes verified). The rest stays until the 6f §4 card homes land (gap, held for 6f-a).
                        DropdownMenuItem({ Text("My plans") }, { dotMenu = false; screen = Screen.PLANS })
                        if (BuildConfig.DEBUG || showArt) DropdownMenuItem({ Text(if (showArt) "Live view" else "Art (concept)") }, { dotMenu = false; showArt = !showArt }) } }   // 0.6.27 Da Vinci #5: debug builds only
            }
            modeSwitch?.let { t -> Row(Modifier.fillMaxWidth().background(Color(0xF00D47A1)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp))
                Text(RerouteNotice.working(t.label), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) } }   // 0.6.95 E7: wraps at word breaks, no ellipsis
            if (famPendingSnap != null && modeSwitch == null) Text("Family routes updating…", color = Color.White, fontSize = 16.sp,
                modifier = Modifier.padding(start = 8.dp, top = 2.dp).background(Color(0xCC0D47A1), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
            modeErr?.let { e -> Row(Modifier.fillMaxWidth().background(Red).clickable { modeErr = null }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text(e, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2) } }
        }
        } // Block
        // 0.6.53 Places "Add place": crosshair at the map center (the camera target the place is saved at)
        if (addName != null && screen == Screen.MAP && sheet == MapSheet.PLACES) Text("⊕", color = Color.White, fontSize = 44.sp, modifier = Modifier.align(Alignment.Center).testTag("place:crosshair"),
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 6f)))
        val l88 = rememberLand()   // 0.6.88 landscape v1.1 (compact height)
        // Floating map chips (right edge): travel mode + layers/family. Visible on Map and Group.
        // 0.6.58: while guiding, the sheet's own controls (incl. layers) replace these chips in HALF/FULL so nothing overlaps.
        if (screen in setOf(Screen.MAP, Screen.GROUP) && !showArt && (!noBar95 || ModeChips.semi(navActive, navMode, tier)) && !(navActive && sheet == MapSheet.NONE && navStop != SheetStop.PEEK)) BlockIn { FlowRow(Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))   // 0.6.83 #2: status-bar inset + measured banner, chips wrap
                .padding(top = if (noBar95) ModeChips.stackTopDp(navActive && navRoute != null && !l88.on && sheet == MapSheet.NONE, appBarBottomPx / dn95, navBannerPx / dn95, ui95.noticePx / dn95).dp else if (navActive && navRoute != null && !l88.on) NavSpec.BANNER_TOP_DP.dp + with(androidx.compose.ui.platform.LocalDensity.current) { navBannerPx.toDp() } + 12.dp else 52.dp, end = ModeChips.END_PAD_DP.dp, start = if (l88.on && navActive) (l88.panelDp + 8).dp else 8.dp).keepOut("chips"),   // 0.6.84: chips flow on the start side of the 3D/2D toggle; 0.6.89: compact nav = map area between the start panel and the button column
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // 0.6.96 (Saxon e4 T1/F37): the top-left mode pill is gone; the mode selector lives in Search ("Travel mode" row) and the magnifier badge.
            // 0.6.80 #3: truck chip + amber clearance caveat (beside/below via FlowRow, never on top)
            // vc142 (Chris, 2nd ask): no on-map truck height chip; the magnifier truck badge shows truck mode
            if (TruckChip.ON_MAP) if (ModeChips.semi(navActive, navMode, tier) && !navActive) TruckModeChips(truck, if (CaveatOnce.inChips(navActive)) navCaveat()?.takeIf { Toast124.conflict(it) } else null, Modifier.widthIn(max = 360.dp), unset = !truckOk, onUnset = { screen = Screen.SETTINGS })
            // 0.6.89: Layers, Search and Mesh moved into the end-side map button column (MapButtonColumn), browse + nav, both orientations
            // 0.6.52 #6: Places drawer (address search + saved places)
            // 0.6.53 #12: labelled "📍 Places" (an unlabelled pin read as "drop a pin")
            if (screen == Screen.MAP && !noBar95 && !(navActive && sheet == MapSheet.NONE)) Text("⌕ Places", color = TC.chipFg, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.tap48().heightIn(min = 44.dp)
                .background(TC.chipBg, RoundedCornerShape(22.dp)).border(1.dp, TC.chipBorder, RoundedCornerShape(22.dp))
                .semantics { contentDescription = "Places" }.clickable { sheet = Declutter.toggle(sheet, MapSheet.PLACES) }.padding(horizontal = 12.dp, vertical = 11.dp))
        } }   // 0.6.96: BlockIn keeps App() under the JVM method limit
        PeekBars131 {   // vc131 item 1
        if (navActive && navRoute != null && sheet == MapSheet.NONE && navStop == SheetStop.PEEK) StartPanelSurface(l88, with(androidx.compose.ui.platform.LocalDensity.current) { appBarBottomPx.toDp() })   // 0.6.89: real start panel
        if (navActive && navRoute != null && sheet == MapSheet.NONE && navStop == SheetStop.PEEK) { val r86 = navRoute!!; val left86 = navProg?.remainingKm ?: r86.km; val min86 = if (r86.km > 0) r86.min * left86 / r86.km else null   // 0.6.86 slim bar + arrival gate
            var slow86 by remember { mutableStateOf<Long?>(null) }; LaunchedEffect((navMph ?: 99.0) < ArrivalGate.SLOW_MPH) { slow86 = if ((navMph ?: 99.0) < ArrivalGate.SLOW_MPH) System.currentTimeMillis() else null }
            val bm86 = endBarMod(l88).endBarAnchor(EndAnchor.live); val arr86 = ArrivalGate.arrived(false, null, left86 * 1000, navMph ?: 99.0, slow86, nowMs); Hud126.BarGuard(arr86 || l88.on)   // 0.6.86 b4: dial anchored above the End bar
            if (arr86.also { PipFeed.arrived = it }) ArrivedBar(false, { endNav() }, { pinMode = true }, bm86) else if (l88.on) SlimBar(min86, left86, Wire86.eta(min86), { endNav() }, { navStop = SheetStop.HALF }, bm86, if (l88.on) Land.END_DP else 48) }
        }   // vc131 item 1: end PeekBars131
        BlockIn { SideEffect { ModeRow.current = tier; ModeRow.onPick = { t -> if (t != tier) { RouteGen.next(); modeSnap = Triple(planGen, sampleGen, famRouting); modeErr = null; modeSwitch = t; modeSwitchAt = System.currentTimeMillis() }; tier = t; ModeStore.save(ctx, t) } } }   // 0.6.96 T1: Search "Travel mode" row (was the mode sheet)
        LaunchedEffect(Wire86.open) { if (Wire86.open == "layers") { sheet = MapSheet.LAYERS } }; val saved86 = remember(Wire86.open) { Places.load(ctx) }; Wire86Overlays(SearchScreen.Slots(home = home != null, work = saved86.any { it.name.equals(Places.WORK, true) }, terminal = saved86.any { it.name.equals("Terminal", true) },
            custom = saved86.map { it.name }.filterNot { n -> SearchScreen.FIXED.any { it.equals(n, true) } }), SearchHooks(fix?.at, fix?.timeMs, pinRev, { n, at -> if (n == PinNotes.MY_PIN) navigateHere(at) else { navLabel = n; setPlans(plans.copy(pin = at)) } }, roseRecenter, { pinRev++ }) { startPick = it }) { sheet = MapSheet.PLACES }   // v1.1 slots: names only, no saved values
        KeepScreenOnWhile(navActive); LaunchedEffect(navActive) { com.skiiwa.bugout.mesh.WifiDirectRadio.pauseDiscovery = navActive }; NavVoiceEffect(navActive, navRoute, navProg, navOff)   // 0.6.75 P0-1 / P0-2
        PipPublish(navActive, navRoute, navProg, navOff || navBusy, routeHazards, fix?.at, bridgeNext?.first?.text, drillMode); PipEndAsk { endNav() }   // 0.6.88 PiP v1 (live state only)
        if (navActive && sheet == MapSheet.NONE && navRoute != null && (!l88.on || navStop == SheetStop.PEEK)) BlockIn { NavBannerSlot(l88, navRoute, navProg, { navProg?.let { p -> Nav.pointAtKm(navRoute, Nav.startKm(navRoute, p.stepIndex + 1)) }
            ?.let { navCam = CamCmd(CamCmd.FOCUS, it) } }, Modifier.onSizeChanged { navBannerPx = it.height }.keepOut("banner"), D95.cardTopDp(appBarBottomPx / dn95)) {
            NoticeSlot95(routeHazards.filter { HazardLabels.isPriority(it, null) }, if (phase == Phase.BUG_OUT) incident else null, { sheet = Declutter.toggle(sheet, MapSheet.INCIDENT) }, nowMs, ui95.notices, Modifier.padding(top = 8.dp).onSizeChanged { ui95.noticePx = it.height }.keepOut("notices")) } }   // 0.6.88: start panel in compact height
        // 0.6.84 (Da Vinci): always-on 3D/2D toggle, top-end under the measured top bar, same spot in browse and nav (never jumps).
        if (screen == Screen.MAP && !showArt) { val tgDens = androidx.compose.ui.platform.LocalDensity.current; val tgTop = with(tgDens) { appBarBottomPx.toDp() }
            // 0.6.89 landscape v1.1 rule 2: one end-side column (3D/2D, Layers, Search, Mesh, More overflow) in browse and nav, both orientations; the 3D/2D spot is unchanged.
            if (noBar95) BlockIn { RightStack95(ui95.tools, { ui95.tools = it }, ToolsMenu.items(phase == Phase.ALERT, phase == Phase.BUG_OUT, Encyclopedia.enabled(Tunables.lowMode, lowPower), BuildConfig.DEBUG || showArt,
                    (navActive && navMode == TravelMode.SEMI) || (!navActive && tier == TravelMode.SEMI), view3d, TripEta.pill(TripEta.pillMode(navActive, navRoute?.mode ?: navMode, tier)), TripEta.pillMode(navActive, navRoute?.mode ?: navMode, tier)), { ui95.tools = false; Wire86.open = "search" }, { id -> when (id) {
                    "view" -> if (navActive && Nav3d.tapRestores(view3d, userZoom3d)) { userZoom3d = null; tick3d++ } else { userZoom3d = null; set3d(Browse3d.tap(view3d)) }
                    "layers" -> sheet = Declutter.toggle(sheet, MapSheet.LAYERS); "vehicle" -> Wire86.open = "search"; "truck" -> screen = Screen.SETTINGS
                    "places" -> sheet = Declutter.toggle(sheet, MapSheet.PLACES); "data" -> sheet = Declutter.toggle(sheet, MapSheet.AGES); "incident" -> sheet = Declutter.toggle(sheet, MapSheet.INCIDENT)
                    "enc" -> encOpen = ""; "reports" -> screen = Screen.REPORTS; "docs" -> screen = Screen.VAULT; "plans" -> screen = Screen.PLANS; "art" -> showArt = !showArt } },   // 0.6.97: withdrawn keys gone (ToolsMenu.WITHDRAWN)
                Modifier.align(Alignment.TopEnd).padding(top = if (navActive && navRoute != null && !l88.on && sheet == MapSheet.NONE) (D95.navPadTopDp(appBarBottomPx / dn95, navBannerPx / dn95) + ui95.noticePx / dn95).dp else tgTop + Browse3d.GAP_DP.dp)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End)).padding(end = Browse3d.END_DP.dp).keepOut(D95.RIGHT_STACK_KEY), badge = if (ModeBadge.show(navActive)) tier else null,
                onLayers = if (LayersBtn95.show(navActive, navRoute != null, l88.on, androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.toFloat(), tgTop.value)) ({ sheet = Declutter.toggle(sheet, MapSheet.LAYERS) }) else null); ToolsScrim121(ui95.tools) { ui95.tools = false } }   // vc121 #1: scrim z 6 under the stack (z 7 while open). BlockIn: keeps App() under the JVM method limit. 0.6.95 E2-2/F11: magnifier + Tools tab (nav + drill)
            else MapButtonColumn(view3d, if (navActive) navBearing else Places.mapCam?.bearing?.takeIf { view3d }, {
                if (navActive && Nav3d.tapRestores(view3d, userZoom3d)) { userZoom3d = null; tick3d++ } else { userZoom3d = null; set3d(Browse3d.tap(view3d)) } },
                MapButtons.availDp(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.toFloat(), tgTop.value), LayersSheet.badge(LayersSheet.MapType.DEFAULT, trafficOn),
                { b -> when (b) { "Layers" -> sheet = Declutter.toggle(sheet, MapSheet.LAYERS); "Search" -> Wire86.open = "search" } },   // 0.6.97: Mesh button withdrawn (Settings › Mesh › Open)
                Modifier.align(Alignment.TopEnd).padding(top = tgTop + Browse3d.GAP_DP.dp)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End)).padding(end = Browse3d.END_DP.dp).keepOut("mapButtons"), searchMode = if (ModeBadge.show(navActive)) tier else null) }
        if (screen == Screen.MAP && !showArt && navActive && !l88.on && sheet == MapSheet.NONE && navStop != SheetStop.FULL) BlockIn {   // vc119 B1: right-edge rail (MapRail119)
            NavRail119({ navCam = CamCmd(CamCmd.ZOOM_IN) }, { navCam = CamCmd(CamCmd.ZOOM_OUT) }) { sheet = Declutter.toggle(sheet, MapSheet.LAYERS) } }
        val chromeDensity = androidx.compose.ui.platform.LocalDensity.current.density
        // 0.6.78 P0-2: measure the bottom chrome (Show strip / open sheet) so map credits, scale bar and legend stack above it
        BlockIn { Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter).zIndex(if (navActive && navStop != SheetStop.PEEK) 5f else 0f).onGloballyPositioned { c -> val rootH = c.findRootCoordinates().size.height
                MapAttr.chromeDp = D95.chromeDp(rootH.toFloat(), c.boundsInRoot().top, if (navActive && !l88.on) D95.sheetTopPx else Float.NaN, chromeDensity) }.navigationBarsPadding()) {
            // 0.6.19 N2 (moved from top): pin-mode hint anchored at the bottom, just above the sheet / tab bar; text wraps, Cancel always visible.
            if (pinMode && screen == Screen.MAP) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                    .background(Color.Black, RoundedCornerShape(16.dp)).border(3.dp, NeutralInk, RoundedCornerShape(16.dp)).padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {   // 0.6.26 Da Vinci #11: neutral banner (amber = hazard only)
                Column(Modifier.weight(1f)) { Text(MapPinHint.TITLE, color = NeutralInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(MapPinHint.TEXT, color = Color(0xFFB8B8B8), fontSize = 16.sp, maxLines = 2) }
                OutlinedButton({ pinMode = false }, Modifier.heightIn(min = 48.dp), border = androidx.compose.foundation.BorderStroke(2.dp, NeutralInk)) { Text("Cancel", color = NeutralInk, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) } }
            // 0.6.56 navigation panel: route summary, next turn, steps, start choice. Never a straight line: unavailable says so.
            // 0.6.58: Da Vinci nav-sheet r3 replaces the 0.6.56 panel: PEEK/HALF/FULL sheet, docked speed cluster + map controls.
            if (navActive && sheet == MapSheet.NONE) { val cfg = androidx.compose.ui.platform.LocalConfiguration.current
                val topDp = if (noBar95) appBarBottomPx / dn95 else with(androidx.compose.ui.platform.LocalDensity.current) { WindowInsets.statusBars.getTop(this) / density }   // 0.6.95: measured top chrome
                val fullDp = cfg.screenHeightDp - topDp - NavSpec.BANNER_TOP_DP - NavSpec.BANNER_DP - NavSpec.BANNER_GAP_DP - NavBar.liveDp
                val bw = bridgeNext
                NavSheet(navStop, { navStop = it }, cfg.screenHeightDp.toFloat(), fullDp, navShown, navRoute, navProg, navBusy,
                    if (navErr && navRoute != null) NavText.KEPT else RoadOnly.reason(engineLoaded != null, navRoute, navBusy, hasStart = navStart != null, why = navWhy),
                    navErr, { navRetry++ }, navFromHome, home != null, { navFromHome = it }, { pinMode = true }, { endNav() },
                    { i -> navRoute?.let { r -> Nav.pointAtKm(r, Nav.startKm(r, i)) }?.let { navCam = CamCmd(CamCmd.FOCUS, it) } }, nowMs, 0f, navOff, compactDp = if (l88.on) l88.panelDp else null, info = NavSpec.panelInfo(Hazmat.cardLine(hzState), altRoutes.size) + listOfNotNull(pinTailText),
                    hazmat = if (Hz123.shown(navActive, navMode, hzLive != null)) ({ HazmatToggle123(hzOn) { toggleHazmat() } }) else null) { st ->   // vc123 (4/4) S-1
                    Column(Modifier.fillMaxWidth().then(if (l88.on && st == SheetStop.PEEK) Modifier.navigationBarsPadding() else Modifier).then(if (l88.on) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else Modifier).padding(start = if (l88.on) l88.panelDp.dp else 0.dp)) { RoadPill(navRoute?.steps?.getOrNull(navProg?.stepIndex ?: -1)?.street, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))   // 0.6.86 P0: current road   // 0.6.82: speed/controls/Resume row sits above the low-bridge banner; the banner docks on the panel top + 8dp
                    Row(Modifier.fillMaxWidth().padding(start = NavSpec.CLUSTER_GAP_DP.dp, end = 4.dp, bottom = (if (l88.on) NavSpec.CLUSTER_GAP_DP else D95.ATTR_ROW_DP).dp).then(if (l88.on) Modifier else Modifier.anchoredAboveEndBar(EndAnchor.live)), verticalAlignment = Alignment.Bottom) {
                        // 0.6.65: compass speed dial (v1.3.2) replaces the speed card; Places sits right of the over-limit tab while navigating.
                        Box(Modifier.onGloballyPositioned { GpsLine.setCluster(it.boundsInRoot()) }) { ScaledCluster(l88.on, l88.availDp) { SpeedDialCluster(navMph, trip.avgMps()?.let { it * 2.236936 }, speedLimit, navOnFoot, dialCourse, false, if (view3d) Nav3d.camBearing(navBearing, headHold.deg, Places.mapCam?.bearing) else 0.0,
                            truckWarn = null, truckWarnTiny = null, postedCar = false /* vc124 (Chris 11:29): Toast124 popups, nothing sticks */, pitch = cam3d?.pitch, onRoseTap = roseRecenter, onRoseDouble = roseSwitch, onTrailBox = GpsLine.onTrail, headSrc = dialSrc, noFix = noFix && l88.on) {   // 0.6.95 E2-1: portrait nav shows the GPS badge instead   // 0.6.68: v1.5.1 3D rose pedestal follows the camera pitch
                            // 0.6.76: HUD distance. Route: remaining + ETA; dest without route: straight line; none: hidden.
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {   // 0.6.81 #4: HUD distance and Places stack. 0.6.95: route = one-line ETA chip (Places folded into the magnifier); landscape keeps the HUD + Places
                            if (navRoute == null || l88.on)   // vc119 B2: the route ETA card moved to EtaDock119 (sheet top border)
                            HudDistance.text(navRoute?.let { r -> navProg?.remainingKm ?: r.km }, navRoute?.let { r -> val left = navProg?.remainingKm ?: r.km; if (r.km > 0) r.min * left / r.km else null },
                                if (navRoute == null) pinD?.let { d -> fix?.at?.let { haversineKm(it, d) } } else null)?.let { t ->
                                Text(t, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(end = 8.dp)
                                    .background(Color(0xE60E1116), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 8.dp).testTag("nav:hudDist")) }
                            if (l88.on) Text("⌕ Places", color = TC.chipFg, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.tap48().heightIn(min = 44.dp)
                                .background(TC.chipBg, RoundedCornerShape(22.dp)).border(1.dp, TC.chipBorder, RoundedCornerShape(22.dp)).testTag("nav:places")
                                .semantics { contentDescription = "Places" }.clickable { sheet = Declutter.toggle(sheet, MapSheet.PLACES) }.padding(horizontal = 12.dp, vertical = 11.dp)) } } }   // 0.6.88: ScaledCluster closes here
                            if (!l88.on) GpsBadge95(GpsBadge.kind(fix != null, gpsStale, noFix), fix?.let { f -> java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(f.timeMs)) },
                                Modifier.align(Alignment.BottomStart).padding(start = GpsBadge.hitStartDp().dp, bottom = GpsBadge.hitBottomDp().dp)) }   // 0.6.95 E2-1/F24: sibling overlay; the dial itself is untouched
                        Spacer(Modifier.weight(1f))
                        // 0.6.81 #9 (Da Vinci P2): Resume pill stacked directly above the map controls in the same layout pass (no measured anchor).
                        // vc119 B1/B2: +, − and Layers moved to the NavRail119 overlay; the ETA card docks here, 8dp above the sheet's top edge.
                        if (!l88.on) navRoute?.let { r -> EtaDock119(r, navProg, nowMs, androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.toFloat(), D95.ATTR_ROW_DP.toFloat(), hz = Toast124.border(hzOn && navMode == TravelMode.SEMI, Fam119.current()), clr = Toast124.arrow(navMode == TravelMode.SEMI, navCaveat(), Fam119.current())) { navStop = SheetStop.HALF; Toast124.tap++ } } }   // 0.6.84: the toggle moved to the top-end spot (one toggle, browse + nav)
                    if (bw != null) ClearancePopup126(bw.first, bw.second, truck, { bridgeSeen = bridgeSeen + LowBridge.key(bw.first) }, Modifier.padding(bottom = 8.dp))
                    } } }
            // 0.6.90 #2 (Chris drive test): speedometer + heading stay whenever there is a GPS fix (route ended, browse, no route): live GPS speed + held heading.
            // Visibility and inputs only: the same protected cluster (flat rose, upright sign) as in nav.
            arrBanner?.let { o -> if (screen == Screen.MAP && !navActive) { ArrivalBanner(o, { arrBanner = null }); WhyCard126(pinD, fix?.speedMps?.times(2.23694), true) } }   // 0.6.90 #3
            SideEffect { Sat127.tick(tier == TravelMode.SEMI, fix?.at, pinD, navActive, arrBanner != null) }   // vc126c item 7   // vc129: SatCredit127 moved out to the map Box
            if (ClusterShow.browse(screen == Screen.MAP, navActive, fix != null, sheet == MapSheet.NONE, pinMode, navPreview, showArt))
                BrowseCluster(l88, navMph, speedLimit, navOnFoot, dialCourse, view3d, dialSrc, roseRecenter, roseSwitch)
            // 0.6.13: map-overlay sheets (one at a time) replace the screen sheet while open; never cover the top bar.
            // 0.6.81 #10: the Places sheet sits in the scaffold: max 0.9 of the window minus the safe-drawing top, IME-aware, list ends innerPadding bottom + 16 dp.
            val sheetDens = androidx.compose.ui.platform.LocalDensity.current; val sheetWinDp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.toFloat()
            val sheetTopDp = WindowInsets.safeDrawing.getTop(sheetDens) / sheetDens.density
            @Composable fun Sheet(title: String, places: Boolean = false, header: Boolean = true, frame: Boolean = true, content: @Composable ColumnScope.() -> Unit) = if (!frame) Column(Modifier.fillMaxWidth().keepOut("overlaySheet"), content = content) else Column(Modifier.fillMaxWidth()
                .then(if (places) Modifier.imePadding().heightIn(max = PlacesSheetSpec.maxDp(sheetWinDp, sheetTopDp).dp) else Modifier.heightIn(max = 420.dp)).keepOut("overlaySheet")
                .background(Color(0xFF1A1F27), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))) {
                if (header) OverlaySheetHead119(title) { sheet = MapSheet.NONE }   // vc119: pinned close (SheetClose.kt)
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = if (places) PlacesSheetSpec.listBottom(NavBar.HEIGHT + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()) else 8.dp + NavBar.HEIGHT), verticalArrangement = Arrangement.spacedBy(4.dp), content = content) }
            MapSheets131 {   // vc131 item 1: sheet cascade lives in its own method (App() size)
            if (sheet == MapSheet.AGES) Sheet((if (drillMode) "DRILL · " else "") + "Data age by layer (oldest)") {
                layerAges.forEach { Text("${it.layer}: ${it.oldest} · ${it.items} item(s)", color = Color.White, fontSize = 16.sp) }
                if (fix != null) Text("GPS: ${DataAge.of(fix!!.timeMs, nowMs)}" + if (gpsStale) " (STALE, not used as live)" else "", color = if (gpsStale) Color(0xFFFFB300) else Color.White, fontSize = 16.sp)
                if (lowPower) Text("🔋 low-power mode", color = Color.White, fontSize = 16.sp)
                ImageryCredit133(Sat127.on, Sat127.src(fix?.at)); DemoData.Marker(Wire86.sample || Fakes.on()) }   // vc131 (Skippy 3, Sentinel): no stray `;`, credit only for the imagery in use   // vc130: USGS imagery credit lives here (Chris + Legal), not on the map
            else if (sheet == MapSheet.INCIDENT && phase == Phase.BUG_OUT) Sheet((incidentInfo.type?.word ?: incidentInfo.word)) {
                    Text(incident, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    if (Encyclopedia.enabled(Tunables.lowMode, lowPower)) OutlinedButton({ encOpen = Encyclopedia.idFor(incidentInfo.type) ?: "" }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                        Text("? " + androidx.compose.ui.res.stringResource(R.string.enc_open), fontSize = 18.sp, color = Color.White) }
                    Text(IncidentChip.blockedLine(bad.size), color = if (bad.isEmpty()) Color.White else Color(0xFFFF8A80), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(IncidentChip.sourceLine(incidentR, nowMs), color = Color(0xFFB0BEC5), fontSize = 16.sp)
                    Text(Encyclopedia.CALL_LINE, color = Color(0xFFFF8A80), fontSize = 16.sp, fontWeight = FontWeight.Bold)   // 0.6.15 (Helios review)
                    HospitalDiversion.advisories(hot, diversionReports, listOfNotNull(me ?: home), nowMs).forEach { Text("🏥 $it", color = Color(0xFFFFE082), fontSize = 16.sp) }   // advisory only
                    if (incidentInfo.type == IncidentType.RADIATION) Text(RadRadius.FALLOUT_NOTE, color = Color(0xFFFFB300), fontSize = 16.sp)
                    bad.forEach { (n, c) -> Text("⚠ ${n.substringBefore(" (")}: ${c.reasons.joinToString("; ")}", color = Color(0xFFFF8A80), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    conflicts.forEach { Text("⚡ Conflict · $it", color = Color(0xFFFFB74D), fontSize = 16.sp) }
                    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(showFirstAid, { showFirstAid = !showFirstAid }, { Text("✚ First aid", fontSize = 16.sp) }, Modifier.padding(end = 4.dp))
                        FilterChip(showWater, { showWater = !showWater }, { Text("💧 Water", fontSize = 16.sp) }, Modifier.padding(end = 4.dp))
                        if (!dangerPassed) OutlinedButton({ dangerPassed = true }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Initial danger passed", fontSize = 16.sp) }
                        else FilterChip(plantId, { plantId = !plantId }, { Text("🌿 Plant ID", fontSize = 16.sp) })
                    }
                    if (plantId && dangerPassed) { Text(Plants.DISCLAIMER, color = Color(0xFFFFE082), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Plants.DFW.forEach { p -> Text("${p.name}: ${p.label} · ${p.note}", color = if (p.label.startsWith("EDIBLE")) Color(0xFFA5D6A7) else Color(0xFFFF8A80), fontSize = 16.sp) } }
                    if (famAdvice.isNotEmpty()) FamAdviceCard(famAdvice, { audit.override("me", AuthorityTier.CIVILIAN, "Reroute ACCEPTED (family/suggestion): " + famAdvice.joinToString { it.what }, null, me ?: home, "user"); auditTick++; acceptedEx = hardEx },
                        { audit.override("me", AuthorityTier.CIVILIAN, "Reroute DECLINED (family/suggestion): " + famAdvice.joinToString { it.what }, null, me ?: home, "user"); auditTick++; declinedEx = hardEx })   // 0.6.90: card body in RerouteCards.kt (App() JVM size)
                    advice?.let { a -> AdviceCard(a, { audit.override("me", AuthorityTier.CIVILIAN, "Reroute ACCEPTED: ${a.reason}", null, me ?: home, "user"); auditTick++; shown = dPlan },
                        { audit.override("me", AuthorityTier.CIVILIAN, "Reroute DECLINED: ${a.reason}", null, me ?: home, "user"); auditTick++; declinedFor = dPlan?.hz }) }
                    if (tier == TravelMode.SEMI) { var why by remember { mutableStateOf(NoGoTrust.REASONS[0]) }; var open by remember { mutableStateOf(false) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box { OutlinedButton({ open = true }) { Text("No-go: $why ▾", color = Color.White, fontSize = 16.sp) }
                                DropdownMenu(open, { open = false }) { NoGoTrust.REASONS.forEach { r -> DropdownMenuItem({ Text(r) }, { why = r; open = false }) } } }
                            Spacer(Modifier.width(6.dp))
                            Button({ val at = me ?: from; val n = NoGo(newId(), at, "road at ${fmt(at)}", "any", why, ME_ID, timeMs = System.currentTimeMillis())
                                noGos += n; saveNoGos(); acceptedEx = null
                                q("semi-nogo").enqueue(SyncDelta("SemiNoGo", n.id, "upsert", gson.toJson(n), AuthorityTier.CIVILIAN, n.timeMs, ME_ID, drillMode)); queueTick++
                                audit.override("me (semi)", AuthorityTier.CIVILIAN, "Semi no-go reported: $why at ${fmt(at)}", null, at, "driver report"); auditTick++ }) { Text("Report here", fontSize = 16.sp) } }
                        NoGoTrust.groups(noGos, nowMs).forEach { g -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text((if (g.state == NoGoTrust.State.CONFIRMED) "🟥 " else "🟨 ") + g.label(nowMs), color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            TextButton({ g.reports.forEach { r -> noGos[noGos.indexOf(r)] = r.copy(cleared = true) }; saveNoGos()
                                audit.override("me (semi)", AuthorityTier.CIVILIAN, "Semi no-go cleared/undone: ${g.key.reason} at ${fmt(g.key.at)}", null, g.key.at, "driver undo"); auditTick++ }) { Text("Clear", fontSize = 16.sp) } } } }
                    Text("BUG OUT (sim) · Scenario: ${scenario.label} · ${scenario.outages}" + (pick?.let { " · Suggested: ${it.h.name} (${Hotspots.LABELS[it.h.cat]}), ${Us.dist(sug?.road?.km ?: it.km)} by road ~%.0f min — suggestion only".format(it.min) } ?: " · No reachable hotspot clear of hazards"),
                        color = Color(0xFFFFE082), fontSize = 16.sp)            }
            else if (sheet == MapSheet.DEST && shown != null) Sheet("Destination") { val p = shown!!
                // 0.6.14: amber-bordered CLOSED banner, one-line why, legend list; nothing cut off (sheet scrolls).
                p.closedWarn?.let { Text("⚠ $it", color = Color(0xFFFFD54F), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().border(1.5.dp, Color(0xFFFFB300), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) }
                nearestOpen?.let { a -> OutlinedButton({ audit.override("me", AuthorityTier.CIVILIAN, "Viewed nearest-open alternative: ${a.h.name} (suggestion only)", null, me ?: home, "user"); auditTick++
                        menu = FeatureMenu(a.h.name, a.h.name, a.h.at, emptyList(), "hotspot", a.h.cat) },
                    Modifier.fillMaxWidth().heightIn(min = 44.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2ECC71))) {
                    Text(NearestOpen.label(a) + " · suggestion", color = Color(0xFFA5D6A7), fontSize = 16.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) } }
                Text(Declutter.why(p.choice.target.label, p.choice.reason), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (profile.home == null) Text(Fakes.HOME_UNSET, color = Color(0xFFFFE082), fontSize = 16.sp, modifier = Modifier.testTag("plan:homeUnset"))
                Row(Modifier.horizontalScroll(rememberScrollState())) { (listOf<Destination.Kind?>(null) + Destination.kinds(profile)).forEach { k ->
                    FilterChip(destOverride == k, { destOverride = k
                        audit.override("me", AuthorityTier.CIVILIAN, "Destination override: ${k?.label ?: "Auto"}", null, me ?: home, "user override"); auditTick++ },
                        { Text(k?.label ?: "Auto", fontSize = 16.sp) }, Modifier.padding(end = 4.dp)) } }
                // Chris's rule: green best, yellow 2nd, red dashed 3rd.
                p.routes.take(3).forEachIndexed { i, r -> Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (i == 2) "╍╍╍" else "━━━", color = Color(android.graphics.Color.parseColor(Plans.COLORS[i])), fontSize = 16.sp, fontWeight = FontWeight.Black)
                    Text("  " + listOf("best", "2nd", "3rd")[i], color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, softWrap = false, modifier = Modifier.widthIn(min = 56.dp).padding(end = 6.dp))
                    Text(Us.dist(r.km) + " · ~" + TripEta.dur(r.min) + if (r.estimate) " · ESTIMATE" else "", color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f)) } }
                destCap?.let { (c, _) -> val (max, n, a) = c; val ov = capOverrides[ClosedPolicy.place(p.choice.target.label)]
                    Text(Capacity.label(max, n) + (ov?.let { " (staff-set ${DataAge.compact(nowMs - it.timeMs)} ago)" } ?: "") + when {
                        a == Capacity.Action.OVER && max != null -> " · ⚠ ${Capacity.overText(max, n)}"
                        a == Capacity.Action.APPROACHING && max != null -> " · approaching cap ($n/$max)"
                        else -> "" }, color = if (a != Capacity.Action.OK) Color(0xFFFFD54F) else Color.LightGray, fontSize = 16.sp) }
                // 0.6.14 (tinkabot 8): Why this route — what it avoided and which engine.
                Text("Why this route: avoids " + (p.hz.map { it.name.substringBefore(" (") }.distinct().ifEmpty { listOf("no verified closures") }.joinToString(", ")) +
                    " · ${p.routes.firstOrNull()?.engine ?: engine.name}" + (if (p.routes.firstOrNull()?.estimate == true) " (estimate)" else "") + (Plans.note?.let { " · $it" } ?: ""),
                    color = Color.LightGray, fontSize = 16.sp)
                // tinkabot 6: unreachable family get a visible reason.
                famChecks.filter { !it.value.ok }.forEach { (n, c) -> Text("✕ ${n.substringBefore(" (")}: ${c.reasons.joinToString("; ")}", color = Color(0xFFFF8A80), fontSize = 16.sp, maxLines = 2) }
                if (!Tunables.petsAsTargets && family.any { it.isDog }) Text("🐾 Pets not routed (Settings → Include pets)", color = Color.LightGray, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp)) }
            else if (sheet == MapSheet.PLACES) Sheet(if (addName != null) "Add place" else "Places", places = true) {
                // 0.6.53 Places (Da Vinci 16-20, Perseus/Saxon privacy, tinkabot 8/10/11): opaque, no raw coordinates, Home editable, named adds with a crosshair
                var q by remember { mutableStateOf("") }; var res by remember { mutableStateOf<List<Places.Hit>>(emptyList()) }; var why by remember { mutableStateOf<String?>(null) }
                var busy by remember { mutableStateOf(false) }; var saved by remember(placesRev) { mutableStateOf(Places.load(ctx)) }; var editPin by remember { mutableStateOf<Place?>(null) }; val pscope = rememberCoroutineScope()
                var addrs by remember { mutableStateOf(mapOf<LatLon, String>()) }
                // 0.6.54 (tinkabot 1, privacy HIGH): no automatic reverse lookup. A place's point goes to OpenStreetMap only when its "Address" button is tapped.
                var addrBusy by remember { mutableStateOf<LatLon?>(null) }
                fun addrOf(l: LatLon) = addrs[l] ?: Places.cachedAddress(ctx, l)
                fun subOf(l: LatLon) = addrOf(l) ?: "Saved · tap to go"
                fun lookUp(l: LatLon): (() -> Unit)? = if (addrOf(l) != null) null else ({ if (addrBusy == null) { addrBusy = l; pscope.launch {
                    val a = withContext(Dispatchers.IO) { Places.reverse(ctx, l) }; addrBusy = null
                    if (a != null) addrs = addrs + (l to a) else Toast.makeText(ctx, "Address lookup needs internet", Toast.LENGTH_SHORT).show() } } })
                fun go(p: Place) { Dots123.routing(); startPick = p; sheet = MapSheet.NONE }   // vc123 (3/4) D4: Route clears the result pins (no camera restore)   // 0.6.76: Start-from picker first (GPS / history / new address)   // 0.6.56: a destination, routed
                val here = Places.mapCenter ?: me ?: home
                @Composable fun PlaceRow(icon: String, title: String, sub: String, onTap: () -> Unit, onDel: (() -> Unit)? = null, tag: String = "", onAddr: (() -> Unit)? = null, below: (@Composable () -> Unit)? = null, titleLines: Int = 1) = Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onTap).padding(horizontal = 4.dp).testTag("place:$tag"), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { Text(icon, fontSize = 18.sp, lineHeight = 22.sp) }
                    Column(Modifier.weight(1f).padding(start = 4.dp)) { Text(title, color = Fg, fontSize = 18.sp, maxLines = titleLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        if (sub.isNotEmpty()) Text(sub, color = Color.Gray, fontSize = 16.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        below?.invoke() }   // 0.6.78 #7: extra row content starts exactly at the title text (no fixed indent)
                    onAddr?.let { TextButton(it, contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.testTag("place:addr:$tag")) { Text("Address", fontSize = 16.sp) } }
                    onDel?.let { TextButton(it, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("✕", color = Color.Gray) } } }
                val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                SearchDots123(q, res)   // vc123 (3/4): result pins (ResultDots123.kt)
                if (addName != null) { val nm = addName ?: ""; val at = Places.mapCenter
                    Text("Move the map so the ⊕ crosshair sits on the place, name it, then Save.", color = Color.LightGray, fontSize = 16.sp)
                    OutlinedTextField(nm, { addName = it.take(40) }, Modifier.fillMaxWidth().testTag("place:name"), placeholder = { Text("Name (e.g. Gym)") }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp, color = Fg))
                    val dup = at?.let { Places.duplicateOf(saved + listOfNotNull(home?.let { Place("Home", it) }), nm.ifBlank { Places.nextName(saved) }, it) }
                    dup?.let { Text("⚠ Already saved: ${it.name}${if (it.name.equals(nm.trim(), true)) " (same name, Save replaces it)" else " is right here"}", color = Color(0xFFFFE082), fontSize = 16.sp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ addName = null; kb?.hide() }) { Text("Cancel") }
                        Button({ at?.let { val b4 = saved; saved = Places.upsert(saved, Place(nm.ifBlank { Places.nextName(saved) }, it)); Places.save(ctx, saved); Places123.saveMeta(ctx, Places123.tagNew(Places123.loadMeta(ctx), b4, saved, Places123.Src.PERSONAL, System.currentTimeMillis())) }; addName = null; kb?.hide() }, enabled = at != null) { Text(if (dup != null) "Save anyway" else "Save") } }
                    if (at == null) Text("Waiting for the map to settle…", color = Color.Gray, fontSize = 16.sp)
                } else {
                fun find() { kb?.hide(); if (q.isNotBlank() && !busy) { busy = true; pscope.launch { val o = withContext(Dispatchers.IO) { Search122.run(ctx, q, me, here, tier == TravelMode.SEMI) }; res = o.hits; why = o.why; busy = false } } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(q, { q = it }, Modifier.weight(1f).heightIn(min = 48.dp), placeholder = { Text("Address or place", fontSize = 16.sp) }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp, color = Fg),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search), keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { find() }))
                    Spacer(Modifier.width(6.dp))
                    Button({ find() }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(if (busy) "…" else "Search", fontSize = 16.sp) } }
                QuickPickSection { name, at -> go(Place(name, at)) }   // 0.6.67: pinned + recent (hidden in screenshot mode, unlock text while locked)
                Text("Search uses OpenStreetMap online.", color = Color.Gray, fontSize = 16.sp)
                Text(Search122.credit(), color = Color.Gray, fontSize = 16.sp)   // 0.6.53 (tinkabot): Nominatim/ODbL attribution; vc122: + TomTom when its results are used
                why?.let { Text(it, color = Color(0xFFFFE082), fontSize = 16.sp) }
                Dots123.caption(res.size)?.let { Text(it, color = Color.Gray, fontSize = 16.sp, modifier = Modifier.testTag("result:caption")) }   // vc123 D1
                res.forEachIndexed { i, h -> ResultCard123(i, h, 0xFF1A1F27, 0, false) { PlaceRow(if (Dots123.letter(i) != null && i < Dots123.shown.size) "" else "🔎", h.place.name, listOf(h.line, Places.dist(h.meters)).filter { it.isNotEmpty() }.joinToString(" · "), { go(h.place) }, tag = "result", below = {
                    // 0.6.77 #7 / 0.6.78 #7: Set as Home / Work inside the row's text column, so they align with the title at any font size
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ setHome(h.place.at) }, Modifier.heightIn(min = 48.dp).testTag("result:home")) { Text(HomeWork.SET_HOME, fontSize = 16.sp, color = Fg) }
                        OutlinedButton({ setWork(h.place.at) }, Modifier.heightIn(min = 48.dp).testTag("result:work")) { Text(HomeWork.SET_WORK, fontSize = 16.sp, color = Fg) } } }) } }
                // vc123 (2/4): compact Places list (Da Vinci v1/v1-b/v1-c, Saxon P-1..P-4, Q-1) in PlacesList123.kt (App() JVM 64 KB limit)
                PlacesList123(saved, { saved = it; Places.save(ctx, saved) }, home, me, navActive, navGood?.path, { addrOf(it) }, { lookUp(it) }, { go(it) },
                    { here?.let { setHome(it) } ?: Toast.makeText(ctx, "Move the map first", Toast.LENGTH_SHORT).show() }, { h -> confirmSet = Place(HomeWork.CLEAR_HOME, h) },
                    { here?.let { val b4 = saved; saved = Places.upsert(saved, Place(Places.WORK, it)); Places.save(ctx, saved); Places123.saveMeta(ctx, Places123.tagNew(Places123.loadMeta(ctx), b4, saved, Places123.Src.WORK, System.currentTimeMillis())) } ?: Toast.makeText(ctx, "Move the map first", Toast.LENGTH_SHORT).show() },
                    { p -> confirmSet = Place(HomeWork.CLEAR_WORK, p.at) }, { editPin = it }, { setHome(it) })
                editPin?.let { ep -> PinEditSheet(ep, subOf(ep.at), { n, note -> saved = PinEdit.apply(saved, ep, n, note); Places.save(ctx, saved); editPin = null }, { editPin = null }) }
                ImportSavedPlaces(saved, { val b4 = saved; saved = it; Places.save(ctx, saved); Places123.saveMeta(ctx, Places123.tagNew(Places123.loadMeta(ctx), b4, saved, Places123.Src.IMPORTED, System.currentTimeMillis())) }, { setHome(it) }, { at -> saved = Places.upsert(saved, Place(Places.WORK, at)); Places.save(ctx, saved) })
                OutlinedButton({ addName = "" }, Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("place:add")) { Text("+ Add place (map center)", fontSize = 16.sp) } } }
            else if (sheet == MapSheet.LAYERS) Sheet("Layers", header = false, frame = false) {   // batch-2: only the X in LayersSheetContent, no "Close"; v1.2: the sheet draws its own themed frame + half/full

                var mapType86 by remember { mutableStateOf(LayersSheet.MapType.DEFAULT) }   // 0.6.86 layers sheet v1/v1.1; existing controls below stay
                val th86 = Themes.loaded?.ok.orEmpty(); LayersSheetContent(mapType86, th86.map { it.name }, Themes.current?.name ?: "", mapOf("traffic" to trafficOn, "family" to familyLines, "mesh" to (Wire86.meshOn.values.all { it })), { mapType86 = it; Sat127.pick(it) },
                    { n -> th86.firstOrNull { it.name == n }?.let { Themes.choose(ctx, it) } }, { id -> when (id) { "traffic" -> trafficOn = !trafficOn; "family" -> familyLines = !familyLines; else -> {} } }, { sheet = MapSheet.NONE; screen = Screen.SETTINGS }, { sheet = MapSheet.NONE },
                    Modifier.then(if (compactHeight()) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)).width(SideSheet.widthDp(scrWDp).dp) else Modifier),   // 0.6.89: start side sheet in compact height
                    halfDp = sheetWinDp / 2f, fullDp = SheetClamp131.fullDp(sheetWinDp, sheetTopDp, maxOf(appBarBottomPx, TopHud131.etaBottomPx) / sheetDens.density),   /* vc131 item 13 */ startFull = compactHeight(), side = compactHeight(), swatch = { n -> th86.firstOrNull { it.name == n }?.let { it.argb("panel") to it.argb("accent") } ?: (0xFF8A8F98 to LayersSheet.BLUE) }, bld3dOn = MapDetails139.bld3dOn(MapLive139.onlineBase, Places.mapCam?.zoom, Places.mapCam?.tilt),
                    stale = setOfNotNull("traffic".takeIf { trafficStatus == Traffic.Status.STALE }, "weather".takeIf { Weather127.last?.let { Weather127.stale(it, nowMs) } == true }),
                    onDetail = { id -> sheet = MapSheet.NONE; when (id) { "weather" -> more139 = "weather"; "traffic" -> more139 = "traffic"; "mesh" -> { MapDetails139.openPeers(); screen = Screen.SETTINGS } } }, extra = {   // older controls kept, not moved behind more taps
                RoutesLayersSection(RouteKey.rows(familyPaths, ctxLines), navActive, routeSel) { routeSel = it }   // vc113 item 1: the old map legend, above Family lines
                FamilyLinesSwitch(familyLines, { familyLines = it })
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Traffic: ${if (trafficOn) "ON" else "OFF"}", color = Fg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text((if (trafficOn) Traffic.label(trafficStatus, trafficAt, nowMs) + " · " else "") + (if (trafficKey.isEmpty()) "no key · " else "") + "live, online only · ${Traffic.ATTRIBUTION} · display only, never used for routing",
                            color = if (trafficOn && Traffic.greyed(trafficStatus)) Color.Gray else Color.LightGray, fontSize = 16.sp) }
                    Switch(checked = trafficOn, onCheckedChange = { trafficOn = it; if (!it) trafficAt = null }, colors = blueSwitch()) }
                Text(Traffic.PRIVACY_NOTE, color = Color(0xFFFFE082), fontSize = 16.sp, modifier = Modifier.padding(horizontal = 8.dp))
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("Hazards/POIs: ${if (poisOn) "ON" else "OFF"}", color = Fg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Hotspot dots near your routes (clustered). Hazard areas always show.", color = Color.LightGray, fontSize = 16.sp) }
                    Switch(checked = poisOn, onCheckedChange = { poisOn = it }, colors = blueSwitch()) }
                if (poisOn) Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(Tunables.showAllNearby, { Tunables.showAllNearby = !Tunables.showAllNearby }, { Text("Show all nearby (${Us.dist(Tunables.ALL_NEARBY_MI / Us.MI_PER_KM)})", fontSize = 16.sp) })
                    Text("  " + PowerPlan.shownLabel(shownHot.size, nearHot.size), color = Color.LightGray, fontSize = 16.sp) }
                Row { FilterChip(showFirstAid, { showFirstAid = !showFirstAid }, { Text("✚ First aid", fontSize = 16.sp) }, Modifier.padding(end = 6.dp))
                    FilterChip(showWater, { showWater = !showWater }, { Text("💧 Water", fontSize = 16.sp) }) } }) }
            else if (screen in setOf(Screen.MAP, Screen.GROUP) && !showArt && shown != null) shown?.let { p ->
                // 0.6.14 collapsed sheet: ONE line + small amber ⚠ chip at the right edge. Tap = expand.
                Row(Modifier.fillMaxWidth().height(36.dp).background(Color(0xFF1A1F27), RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .clickable { sheet = MapSheet.DEST }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Who/place may ellipsize; distance + ETA never do.
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(Declutter.destLine(p.choice.target.label, null), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Text(Declutter.tail(p.routes.firstOrNull()?.km, etaNum?.min), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    if (p.closedWarn != null) Text("⚠", color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(start = 6.dp).background(Color(0xFFFFB300), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp)) } }
            }   // vc131 item 1: end MapSheets131
            if (sheet != MapSheet.NONE) {}
            else if (screen == Screen.INVENTORY && !showArt) InventorySheet(inv, expanded = sheetMin[Screen.INVENTORY] != true, onToggle = { sheetMin[Screen.INVENTORY] = sheetMin[Screen.INVENTORY] != true })   // 0.6.55 (Da Vinci I3): tab toggles Gear too
            else if ((screen != Screen.MAP && screen != Screen.SETTINGS) || showArt) {
                val min = sheetMin[screen] == true
                // 0.6.13: half-height by default (~40%); drag the handle up for full, down for half / minimized.
                val full = sheetFull[screen] == true
                Column(Modifier.fillMaxWidth().then(if (min) Modifier.wrapContentHeight() else Modifier.fillMaxHeight(if (full) 0.85f else 0.4f))
                    .background(Color(0xFF1A1F27), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))) {
                    PullHandle({ if (min) sheetMin[screen] = false else sheetFull[screen] = true }, { if (full) sheetFull[screen] = false else sheetMin[screen] = true })
                    ExpandChip(open = !min, label = screen.title, onToggle = { sheetMin[screen] = !min })
                    if (screen == Screen.PLANS) Spacer(Modifier.height(12.dp))   // 0.6.25 Saxon #1 / Perseus #12: keep the Close · My plans pill clear of Destination
                    if (!min) Box(Modifier.fillMaxSize()) {
                        if (showArt) Image(painterResource(screen.art), screen.title + " concept art", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        else when (screen) {
                Screen.HOME -> HomeScreen(hot, phase, onTest = { phase = next(Phase.NORMAL, true) }, onMap = { screen = Screen.MAP },
                    stale = HomeStatus.unknown(anyStale, AppAlerts.hub.officialsDown(fix?.at ?: home)), dataAge = Declutter.oldest(layerAges),
                    ready = HomeStatus.ready(home != null, MeshPrefs.enabled, family.map { q(it.name).lastSentMs }, drillsRun = 0))
                Screen.MAP -> {}
                Screen.PLANS -> MyPlansScreen(plans, setPlans, fix, engine, tier, pinMode, scroll = plansScroll, { pinMode = it; if (it) screen = Screen.MAP },
                    activeRoute = (shown?.routes?.firstOrNull()?.let { r -> MyPlans.Dest(r.km * Us.MI_PER_KM, r.min.takeIf { it < Double.MAX_VALUE }, "active route", false, null) }
                        ?: sug?.road?.let { r -> MyPlans.Dest(r.km * Us.MI_PER_KM, r.min.takeIf { it < Double.MAX_VALUE }, "active route", false, null) }))
                Screen.INVENTORY -> {}
                Screen.ROUTE -> EmergencySheet136(RouteDedup.suggest(RouteDedup.dedupe(routeList ?: emptyList())),   // vc136 item 1: Emergency Routing sheet (old rows kept under Advanced)
                    routes.mapIndexed { i, r -> Emergency136.Choice(r.id, "Route ${r.id}: ${r.state.label} · ${r.via}", Emergency136.cue(r.state.label), i == 0) },
                    listOf("${tier.label}", "Up to ${TripEta.dur(MAX_MINUTES)}"), RouteSheet.footer(if (engineLoaded != null) ValhallaEngine.status else "${engine.name} · ${ValhallaEngine.status}", hardEx.size),
                    onGo = { r -> menu = FeatureMenu(r.h.name, r.h.name, r.h.at, emptyList(), "hotspot", r.h.cat) }, onChoice = { pickWarn = it }, picked = personalPick,
                    family = { FamilySection139(fix?.at, SettingsColors.night(Themes.current?.file), { n, at -> menu = FeatureMenu(n, n, at, emptyList(), "peer") },
                        { n -> MeshMap.openName = n; MeshMap.open = true }) { MapDetails139.openPeers(); screen = Screen.SETTINGS } },   // vc139 item 8
                    advanced = { (listOf("Nearby by road (${tier.label}, limit ${TripEta.dur(MAX_MINUTES)} — Settings; times from the routing engine):") +
                    RouteDedup.suggest(RouteDedup.dedupe(routeList ?: emptyList())).map { RouteDedup.label(it) } +   // 0.6.29 one row per place; 0.6.54 CLOSED ranked last, still listed
                    (sug?.road?.let { rr -> listOf("", "Turn-by-turn to ${pick?.h?.name}: ${Us.dist(rr.km)}, ~${rr.min.toInt()} min (${rr.engine})") + rr.steps.map { "  ${it.text} (${Us.dist(it.km)})" } } ?: emptyList()) +
                    listOf("", "Map routes (road-routed; states computed vs hazards):") + routes.map { "Route ${it.id}: ${it.state.label} · ${it.via} — ${it.note}" }).forEach { Text(it, color = Fg, fontSize = 16.sp) }
                        
                        if (authDefaults.isNotEmpty()) Text(if (Fakes.on()) "Authority defaults (signed, SAMPLE key)" else "Authority defaults (signed)", color = Fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        if (authMsg.isNotEmpty()) Text(authMsg, color = Color(0xFFFFE082), fontSize = 16.sp)
                        routes.forEach { r -> val d = authDefaults["DFW-${r.id}"]; val st = authStatus["DFW-${r.id}"]
                            if (d != null && st != null) {
                                Text("Route ${r.id} · DEFAULT · ${d.route.issuer} · tier ${d.route.tierRank} · ${d.route.area}", color = Fg, fontSize = 18.sp)
                                Text(if (st.stale) "STALE, VERIFY · last verified ${clockLabel(d.verifiedAtMs)} (${DataAge.compact(st.ageMs).let { if (it == "now") "just now" else "$it ago" }}) · ${st.reason} · still shown, lower confidence"
                                     else "Verified ${clockLabel(d.verifiedAtMs)} (${DataAge.compact(st.ageMs).let { if (it == "now") "just now" else "$it ago" }}) · goes stale after ${st.ttlMs / 60000} min",
                                    color = if (st.stale) Color(0xFFFFB300) else Color(0xFF2ECC71), fontSize = 16.sp)
                                if (r.flags > 0) Text("⚑ ${r.flags} unverified report(s) near this route — flag only, default unchanged", color = Color(0xFFFFE082), fontSize = 16.sp)
                                if (personalPick == r.id) Text("✓ Your pick (this phone only)", color = Color(0xFF64B5F6), fontSize = 16.sp)
                                else OutlinedButton({ pickWarn = r.id }) { Text("Use route ${r.id} as my own pick", fontSize = 16.sp) }
                            } }
                        routes.filter { authDefaults["DFW-${it.id}"] == null }.forEach { r ->
                            Text("Route ${r.id} · no authority default (ground report)", color = Fg, fontSize = 18.sp)
                            if (personalPick == r.id) Text("✓ Your pick (this phone only)", color = Color(0xFF64B5F6), fontSize = 16.sp)
                            else OutlinedButton({ pickWarn = r.id }) { Text("Use route ${r.id} as my own pick", fontSize = 16.sp) } }
                        pickWarn?.let { id -> BottomSheetPopup("Use your own route?", { pickWarn = null }) {
                            Text("You are choosing route $id yourself instead of following the authority default. This applies to this phone only, is not shared, and is logged. It is not blocked, but check conditions yourself.", color = Fg, fontSize = 18.sp)
                            Row { TextButton({ pickWarn = null }) { Text("Cancel") }; Spacer(Modifier.weight(1f))
                                Button({ personalPick = id; audit.override("me", AuthorityTier.CIVILIAN, RouteDefaults.personalPickAudit(id, "DFW-$id", authDefaults["DFW-$id"]?.route?.id), null, me ?: home, "user"); auditTick++; pickWarn = null }) { Text("Use my route") } } } }
                     })
                Screen.GROUP -> GroupSheet136(GroupSheet.rows(Fakes.on()))   // vc136 GP-1   // 0.6.79 (tinkabot): v0.4.0 placeholder rows only in Demo mode
                Screen.PEOPLE -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = NavBar.HEIGHT), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(Sheets136.title("People", family.size), color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)   // vc136 CS-1 / PE-1
                    FamilySetupBlock(CamPolicy.pickedSpot(Places.mapCam))   // 0.6.79: only a spot the user panned to (never the auto camera / Home)
                    if (Fakes.on()) Text("Sample data is ON: sample family shown (Settings → Mesh → Sample data).", color = Color(0xFFFFE082), fontSize = 16.sp)
                    if (family.isNotEmpty()) FamilyLinesSwitch(familyLines, { familyLines = it })
                    if (family.isNotEmpty() && famFrom == null) Column(Modifier.fillMaxWidth().background(Color(0xFF3A2A10), RoundedCornerShape(8.dp)).padding(8.dp)) {   // Skippy P1
                        Text(FamilyStart.NO_FIX, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            home?.let { h -> OutlinedButton({ famStartPick = h }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Start from Home", fontSize = 16.sp, color = Color.White) } }
                            Places.mapCenter?.let { c -> OutlinedButton({ famStartPick = c }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Start from map center", fontSize = 16.sp, color = Color.White) } } } }
                    SampleFamily.ordered(family).forEach { mem -> val r = famRoutes.getValue(mem.name); val t = tri(mem)
                        TextButton(onClick = { menu = FeatureMenu("Family: ${mem.name}", "Family: ${mem.name}", mem.at, emptyList(), "member", mem.name) }, contentPadding = PaddingValues(0.dp)) {
                            Box(Modifier.padding(end = 8.dp)) { Image(Icons.avatar(ctx, mem, !r.makesIt).asImageBitmap(), null, Modifier.size(40.dp))
                                Text(queueTick.let { clockLabel(lastUpdatedMs(mem, threads[mem.name])) }, color = Color.White, fontSize = 16.sp,
                                    modifier = Modifier.align(Alignment.BottomCenter).background(Color.Black, RoundedCornerShape(4.dp)).padding(horizontal = 3.dp)) }
                            Text((if (r.makesIt) "● ${r.min.toInt()}m " else "✕ ") + "${mem.name} · ${t.mode.name0} · danger ${t.danger.label} · ${q(mem.name).status()}",
                                color = if (r.makesIt) Fg else Color(0xFFFFB300), fontSize = 16.sp) }   // 0.6.54 (Da Vinci PE1): amber, red-orange is SOS/failure only
                        // 0.6.54 (Skippy 3): a High-danger member never reached gets a red banner and one-tap retry (queues a location share)
                        if (ReachRule.notReached(t.danger, q(mem.name).lastHeardMs, System.currentTimeMillis())) Row(Modifier.fillMaxWidth().background(Color(0xFF5A1010), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp).testTag("notReached:${mem.name}"), verticalAlignment = Alignment.CenterVertically) {
                            Text(ReachRule.banner(mem.name.substringBefore(" ("), MeshPrefs.enabled), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton({ FamilySync.sendOrHold(mem.name, LocationShare(ME_ID, fix?.at ?: home ?: Dfw.CENTER, System.currentTimeMillis(), false))?.let { q(mem.name).enqueue(it) }; queueTick++ }) { Text("Retry", color = Color.White) } } }
                    if (family.isNotEmpty()) Text("Kids first. Two-way: every member also sees you.", color = Color.Gray, fontSize = 16.sp)
                }
                Screen.SCENARIO -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + NavBar.HEIGHT)) {
                    Text("Scenario", color = Fg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Scenario.entries.forEach { sc -> Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(sc == scenario, { scenario = sc })
                        ScenarioIcons.icon(sc)?.let { ic -> androidx.compose.material3.Icon(painterResource(ic), null, Modifier.size(24.dp), tint = Color.White); Spacer(Modifier.width(8.dp)) }   // 0.6.27: v5 icons
                        Text(sc.label, color = Fg) } }
                    Text(scenario.outages, color = Fg)
                    scenario.hazards.forEach { Text("• ${it.name}", color = Color.Gray) }
                }
                Screen.REPORTS -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + NavBar.HEIGHT), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(overrideReports, { v -> overrideReports = v
                        audit.override("me", AuthorityTier.CIVILIAN, if (v) "Routing: ignore report hazards" else "Routing: restore report hazards", null, me ?: home); auditTick++ })
                        Text("Override: ignore my reports when routing", color = Fg) }
                    CyberStatusCard(fix?.at ?: home)   // 0.6.31 FLOWS-cyber-v1 first slice
                    CyberReportBlock(fix?.at, home, !AppAlerts.hub.officialsDown(fix?.at ?: home))   // 0.6.30 cyber plan step 2 (first slice)
                    // 0.6.28 Perseus #3 live slice: Share a photo -> PhotoShareAction -> PhotoOutbox (the only path; faces held/blurred, EXIF stripped).
                    run { val scope = androidx.compose.runtime.rememberCoroutineScope(); var photoMsg by remember { mutableStateOf("") }; var photoOff by remember { mutableStateOf(false) }
                        val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) scope.launch {
                            photoMsg = PhotoShareAction.status(PhotoShareAction.fromUri(ctx, uri, fix?.at, photoOff)) } }
                        Row(verticalAlignment = Alignment.CenterVertically) { OutlinedButton({ pick.launch("image/*") }) { Text("Share a photo", color = Fg) }
                            Spacer(Modifier.width(8.dp)); Checkbox(photoOff, { photoOff = it }); Text("Keep this one on the phone", color = Fg, fontSize = 16.sp) }
                        if (photoMsg.isNotEmpty()) Text(photoMsg, color = Color.LightGray, fontSize = 16.sp) }
                    if (reports.isEmpty()) Text("No reports yet. Tap a bridge on the map.", color = Color.Gray)
                    conflicts.forEach { Text("⚡ Conflict · $it", color = Color(0xFFFFB74D), fontSize = 16.sp) }
                    Text("Authority is never hard-locked: every tier can override; every override is logged.", color = Color.Gray, fontSize = 16.sp)
                    Text("Audit log (${auditTick.let { audit.all.size }})", color = Fg, fontWeight = FontWeight.Bold)
                    audit.all.reversed().forEach { o -> Text("#${o.id} ${o.who} (${o.authority.label}, P${o.priority}) · ${o.what} · ${((System.currentTimeMillis() - o.timeMs) / 60000)}m ago · ${fmt(o.at)}" + (o.reason?.let { " · $it" } ?: ""), color = Fg, fontSize = 16.sp) }
                    Text("Reports", color = Fg, fontWeight = FontWeight.Bold)
                    reports.sortedWith(compareByDescending<Report> { it.priority }.thenByDescending { it.timeMs }).forEach { r -> Text((if (r.status == PRESENCE) "${r.target}: ${presenceSummary(r)}" else "${r.target}: ${r.status} · src ${r.source} · ${ATier.label(r.tier)} · ${r.ageMin()}m ago") + " · ${r.authority.label} P${r.priority}", color = Fg) }
                }
                Screen.LEGEND -> LegendSheet()
                Screen.VAULT -> VaultScreen()
                Screen.HISTORY -> HistoryScreen { name, at -> navLabel = name; setPlans(plans.copy(pin = at)); screen = Screen.MAP }
                Screen.DRILL -> ListScreen((1..7).map { "D$it — not run" }) {
                    Text("DRILL", color = Color(0xFFFFB300), fontWeight = FontWeight.Black, fontSize = 18.sp)
                    Text("Nothing here is sent to 911. This is a practice path only.", color = Color.Gray, fontSize = 16.sp)
                    OutlinedButton(onClick = { drillMode = true; scenStartMs = System.currentTimeMillis(); phase = next(Phase.NORMAL, true) },
                        border = androidx.compose.foundation.BorderStroke(2.dp, Color(0xFFFFB300)), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text("Simulate 911  ·  DRILL", color = Color(0xFFFFB300), fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                    if (phase != Phase.NORMAL) OutlinedButton(onClick = { sheet = MapSheet.NONE; phase = Phase.NORMAL; drillMode = false; dangerPassed = false; plantId = false },
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.Gray), modifier = Modifier.fillMaxWidth()) { Text("End drill", color = Fg) }
                }
                Screen.SETTINGS -> {}   // 0.6.55: full-screen page, see SettingsPage below
            }
                    }
                }
            }
            // 0.6.14: slim ~48dp tab row, icon + short label.
            // 0.6.25 Saxon #4: primary tabs scroll; overflow (Reports/Legend/Docs/Plans) lives in the ⋮ menu so no label is clipped.
            // 0.6.61 (#6): 5 fixed tabs + More, never scrolls; Gear/Scenario/People/Drill live in More as 64dp rows. No "Plans" rename.
            // 0.6.76 P0-3: fit is measured from the window width and font scale, never a device model.
            // vc139 item 7: tabPlan / primaryTabs hoisted above the Row (the rail reads them)
            /* vc126b Step 0 (b7045b14 / 9a4cb7b9): the ☰ More tab and sheet are deleted; Contacts (♥) takes the slot (Contacts126.kt). Documents → Privacy; Drill, Scenario, Art → Developer options (debug). */
            // vc139 item 7: contactsOpen hoisted above the Row (the rail reads them)
            androidx.activity.compose.BackHandler(enabled = Settings136.returnTo != null && screen != Screen.SETTINGS) { Settings136.backFromMap { screen = Screen.SETTINGS } }   // vc136 NV-5
            // 0.6.53 (tinkabot): the tab bar hides while the keyboard is up, so drawers keep their room
            val imeUp = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
            LaunchedEffect(imeUp) { if (imeUp) NavBar.liveDp = 0f }
            val tabDensity = androidx.compose.ui.platform.LocalDensity.current.density
            if (!imeUp && !Tablet139.rail(cls139)) Row(Modifier.fillMaxWidth().onSizeChanged { NavBar.liveDp = it.height / tabDensity }.background(TC.panel).navigationBarsPadding().heightIn(min = Declutter.TAB_MIN_DP.dp)   /* 0.6.78 #7: no own-height min (feedback loop); only consumers read liveDp */, verticalAlignment = Alignment.CenterVertically) {   // 0.6.76 P0-3: above the system nav bar, grows with font scale
                @Composable fun Tab(icon: String, label: String, sel: Boolean, onClick: () -> Unit) =
                    Column(Modifier.weight(1f).heightIn(min = Declutter.TAB_MIN_DP.dp).clickable(onClick = onClick).background(if (sel) TC.chipBg else Color.Transparent)
                        .semantics { contentDescription = label },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        // 0.6.60 (Ada #2): themed bar, monochrome icons in chip_icon, full-word 14sp labels
                        Text(icon, fontSize = 16.sp, lineHeight = 20.sp, color = if (sel) TC.accent else TC.chipIcon)
                        Text(label, fontSize = tabPlan.sp(androidx.compose.ui.platform.LocalDensity.current.fontScale).sp, lineHeight = 20.sp, maxLines = 1, softWrap = false,   /* 0.6.95 F26: one line, measured fit, no ellipsis/Clip */ color = if (sel) TC.accent else TC.ink2,
                            modifier = Modifier.padding(horizontal = tabPlan.padDp.dp).fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            onTextLayout = { r -> if (r.hasVisualOverflow) TabFit95.corr.value = TabFit95.corrected(TabFit95.corr.value, r.getLineRight(0) - r.getLineLeft(0), r.size.width.toFloat()) }) }
                primaryTabs.forEach { s -> val tap = { if (s == screen && s != Screen.MAP) sheetMin[s] = !(sheetMin[s] ?: false) else screen = s }
                    if (s == Screen.ROUTE) BugOutTab137(s == screen, tabPlan.sp(androidx.compose.ui.platform.LocalDensity.current.fontScale), Modifier.weight(1f), tap) else Tab(Declutter.tabIcon(s), Declutter.tabLabel(s), s == screen, tap) }   // vc136 item 1   // vc137 v1-b/v1-c: Bug Out tab
                Tab(Contacts126.ICON, Contacts126.LABEL, Contacts126.selected(screen, primaryTabs) || contactsOpen) { contactsOpen = true }
            }
            if (contactsOpen) ContactsSheet126(primaryTabs, { contactsOpen = false }, { Contacts136.open(it, sheetMin) { s -> screen = s } })   /* vc136 item 3 */ { SettingsNav.next = Area.Family.route; screen = Screen.SETTINGS }
        }
        } // Block
        // vc129 HUD fix: full-size overlays (internal Box(fillMaxSize)) are map-Box siblings, never children of the BottomCenter column (it stretched the column: nav sheet/cluster pushed to top, BrowseCluster off screen after End)
        BlockIn { if (screen == Screen.MAP && !PipFeed.inPip) SatCredit127(fix?.at)   // vc126c item 7
            when (more139) { "weather" -> HourlySheet139(fix?.at, nowMs) { more139 = null }
                "traffic" -> TrafficRouteSheet139(MapDetails139.onRoute(routeHazards, if (navActive) navRoute?.path else null), navActive) { more139 = null } }   // vc139 item 10 v1-b ›
            if (screen == Screen.MAP && !PipFeed.inPip && sheet == MapSheet.NONE) WeatherChip127(fix?.at, if (navActive) navRoute?.path else null, navMph ?: 0.0, nowMs) }   // vc126c item 6
        BlockIn { NavEtaOverlay(navActive && sheet != MapSheet.NONE && screen == Screen.MAP && !showArt, navRoute, navProg, nowMs, appBarBottomPx) }   // 0.6.90 #6: ETA while a map sheet is open
        BlockIn { Alt120Host(screen == Screen.MAP && !showArt, navGood, navGoodFor, navGoodFrom, navMode, usedEx + bridgeEx, if (navMode == TravelMode.SEMI) hzNow else null, engine, fix?.at,
            hzState == Hazmat.State.VERIFIED, { r -> navGood = r; roseRecenter() }) { SettingsNav.next = Area.Routing.route; screen = Screen.SETTINGS } }   // vc120 Alt Routes (AltRoutes120.kt)
        // Chris 0.6.14: version on EVERY screen and over open sheets; tiny, low contrast, top-right corner overlay (takes no layout space).
        // 0.6.55: full-screen Settings page (Chris). Same controls, grouped; drawer version removed.
        if (screen == Screen.SETTINGS && !showArt) BlockIn { SettingsPage(listOf(
            SettingsSection(SettingsGroups.ROUTING, "Truck ${TruckChip.height(truck)} · ${if (Us.metric) "Kilometers" else "Miles"} · Voice ${NavVoice.mode.label.lowercase()}") {
                        SubHead("Offline data"); DataLines139("settings:routingData")   // vc139 item 6: Map & Routing data lines
                        VoiceSettingsBlock()   // 0.6.76: Off (default) / Turns only / Full
                        AltRoutesSettings120()   // vc120: Route options for Alt Routes
                        SubHead("Semi profile")
                        LabeledControlRow("Units") { FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(false to Us.UNITS_LABEL_US, true to Us.UNITS_LABEL_METRIC).forEach { (m, l) ->
                                FilterChip(Us.metric == m, { Us.metric = m; ctx.getSharedPreferences("general", android.content.Context.MODE_PRIVATE).edit().putBoolean("metric", m).apply(); acceptedEx = null }, { Text(l, fontSize = 16.sp) }) } } }
                        KeyStatus124(trafficKey)   // vc124 (Chris 11:23): read-only; key entry moved to Debug build only › Keys & services
                        truck.let { k -> Text(TruckUi.settingsLine(truckOk), color = if (truckOk) Fg else Color(0xFFFFE082), fontSize = 16.sp)
                            // 0.6.90 #7: a rig that already matches the sample had no way to be confirmed (only an edit confirmed it); Save confirms it as-is.
                            TextButton({ setTruck(truck) }, Modifier.heightIn(min = 48.dp).testTag("truck:save")) { Text(TruckUi.saveLabel(truckOk), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                            TruckHeightRow(k) { setTruck(it) }   // 0.6.80 #2: ft + in, number pad, range-checked (replaces decimal "Height ft")
                            // 0.6.81 #5 (Skippy P1-1): the field keeps what you type; only an in-range value replaces the saved rig (no new UI).
                            listOf<Triple<String, String, (String) -> Truck?>>(
                                Triple("Weight lb", k.weightLb.toInt().toString()) { v -> TruckStore.weight(truck, v) },
                                Triple("Trailer ft", k.trailerFt.toString()) { v -> TruckStore.trailer(truck, v) },
                                Triple("Axles", k.axles.toString()) { v -> TruckStore.axles(truck, v) }).forEachIndexed { i, (l, v0, f) ->
                                var v by remember(l) { mutableStateOf(v0) }; var shown by remember(l) { mutableStateOf(false) }   // #12: validated on blur (and on Save = each commit)
                                val fld = listOf(TruckUi.Field.WEIGHT, TruckUi.Field.TRAILER, TruckUi.Field.AXLES)[i]; val err = if (TruckUi.SHOW_INLINE_ERRORS && shown) TruckUi.error(fld, v) else null
                                var had by remember(l) { mutableStateOf(false) }
                                OutlinedTextField(v, { n -> v = n; f(n)?.let(setTruck) }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) had = true else if (had) shown = true }, label = { Text(l) }, singleLine = true, isError = err != null,
                                    supportingText = err?.let { e -> { Row(verticalAlignment = Alignment.CenterVertically) { Text("ⓘ ", fontSize = 16.sp); Text(e, fontSize = 16.sp) } } }) } }
                        TunSlider("Spot time limit: ${TripEta.dur(Tunables.maxMin)} (farther spots still shown, flagged)", Tunables.maxMin.toFloat(), 15f..600f) { Tunables.maxMin = (it / 15).toInt() * 15.0; saveTun() }
                        TunSlider("Show hotspots within ${Us.dist(Tunables.walkMi / Us.MI_PER_KM)} of a route", Tunables.walkMi.toFloat(), 0.1f..10f) { Tunables.walkMi = Math.round(it * 10) / 10.0; saveTun() }
                        LabeledControlRow("Schools + places of worship (ranked lower, \"${Tunables.CHECK_OPEN}\")", ControlKind.Switch) {
                            Switch(Tunables.schoolsWorship, { Tunables.schoolsWorship = it; saveTun() }) }
                        Text("Safe places, in rank order (tap to add/remove; ↑ moves up):", color = Fg, fontSize = 16.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Tunables.ALL_SAFE.forEach { c -> val i = Tunables.safeCats.indexOf(c)
                            FilterChip(i >= 0, { Tunables.safeCats = if (i >= 0) Tunables.safeCats - c else Tunables.safeCats + c; saveTun() },
                                { Text((if (i >= 0) "${i + 1}. " else "") + (Hotspots.LABELS[c] ?: c), fontSize = 16.sp) }, Modifier.padding(end = 4.dp))
                            if (i > 0) TextButton({ Tunables.safeCats = Tunables.safeCats.toMutableList().apply { removeAt(i); add(i - 1, c) }; saveTun() }, contentPadding = PaddingValues(0.dp), modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) { Text("↑", fontSize = 16.sp) } } }
                        Text("Routing engine: ${ValhallaEngine.status} (offline)", color = Fg, fontSize = 16.sp)
                        LabeledControlRow("Show route to MY PIN when idle", ControlKind.Switch) {   // 0.6.28 Saxon, default OFF
                            Switch(checked = pinIdleRoute, onCheckedChange = { v -> MyPinIdleRoute.show = v; MyPinIdleRoute.save(ctx.getSharedPreferences("general", 0)); pinIdleRoute = v }) }
            },
            SettingsSection(SettingsGroups.FAMILY, ContactsCard126.sub(family.size, FamilyStore.routingOn)) {
                        if (Settings136.sub == Settings136.FAMILY) FamilySub136(family.size, { Settings136.sub = null }) { Settings136.openOnMap(Settings136.FAMILY) { screen = Screen.PEOPLE } }   // vc136 NV-3/NV-4
                        else { ContactsCard126(family.size) { Settings136.sub = Settings136.FAMILY }; FamilyRows126(fix?.at) }   // vc126c: Contacts card (Family is a menu item inside)
                        LabeledControlRow("Include pets in meet-up plans", ControlKind.Switch) {
                            Switch(Tunables.petsAsTargets, { Tunables.petsAsTargets = it; saveTun() }) }
            },
            SettingsSection(SettingsGroups.ALERTS, "Sensitivity ${AlertTreeParams.alertSensitivity.name.lowercase().replaceFirstChar { it.uppercase() }} · early warning $earlyPct%") {
                        OfficialFeedSettings()   // 0.6.20
                        AlertLogicSettings()   // 0.6.23 (Chris 9:07 / 9:16 CT)
                        CyberAlertsRows { screen = Screen.REPORTS }   // 0.6.97 W3: Hospital/911 + Reports chip
                        LabeledControlRow("Venue early warning at $earlyPct% of cap") { FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(70, 80, 90).forEach { v -> FilterChip(earlyPct == v, { earlyPct = v; ctx.getSharedPreferences("general", 0).edit().putInt("capEarlyPct", v).apply() }, { Text("$v%", fontSize = 16.sp) }) } } }
                            FilterChip(Tunables.reducedWatch, { Tunables.reducedWatch = !Tunables.reducedWatch }, { Text(if (Tunables.reducedWatch) Tunables.reducedWatchLabel() else "Reduced storm watch area (saves battery): off", fontSize = 16.sp) })
                        TunSlider("Radiation fallback, nuclear: ${Us.approxMi(Tunables.radNukeMi)} (est., only if none reported)", Tunables.radNukeMi.toFloat(), 1f..300f) { Tunables.radNukeMi = Math.round(it).toDouble(); saveTun() }
                        TunSlider("Radiation fallback, dirty bomb: ${Us.approxMi(Tunables.radDirtyMi)} (est., only if none reported)", Tunables.radDirtyMi.toFloat(), 0.5f..100f) { Tunables.radDirtyMi = Math.round(it).toDouble(); saveTun() }
            },
            SettingsSection(SettingsGroups.MAP, "Offline area ${Us.dist(OfflineArea.miles / Us.MI_PER_KM)}") { NavPrefs126()
                        // 0.6.97 W3: themes live only under Layers (Theme row pull-out); the failed-check list is in Dev Options.
                        // 0.6.17: 5-level authority display reachable from Settings.
                        SubHead("Authority levels")
                        AuthLevel.entries.reversed().forEach { a -> Text("${a.level} · ${a.label}", color = Fg, fontSize = 16.sp) }
                        TextButton({ screen = Screen.LEGEND }) { Text("Open map legend") }
                        SubHead("Home location")
                        // 0.6.54 (Perseus top 1): exact coordinates hidden until tapped (default hidden; resets when Settings closes)
                        var showCoords by remember { mutableStateOf(false) }
                        fun masked(l: LatLon?) = if (l == null) fmt(null) else if (showCoords) fmt(l) else "set ✓ (hidden)"
                        Text("Saved home: ${masked(home)}", color = Fg)
                        Text("Current GPS: ${masked(fix?.at)}" + (fix?.let { " · ${DataAge.of(it.timeMs, nowMs)} old" + if (gpsStale) " (STALE, not used as live)" else "" } ?: ""), color = Fg)
                        if (home != null || fix != null) TextButton({ showCoords = !showCoords }, Modifier.testTag("settings:revealCoords")) { Text(if (showCoords) "Hide coordinates" else "Show coordinates", fontSize = 16.sp) }
                        Button(onClick = { if (hasLoc()) currentFix(ctx) { f -> if (f != null) { setHome(f) } else Toast.makeText(ctx, "No GPS fix yet", Toast.LENGTH_SHORT).show() }
                            else perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }) { Text("Set home from current GPS") }
                        Text("Or long-press the map to set home.", color = Color.Gray)
                        SubHead("Offline: always-saved area around home")
                        TunSlider("Saved area radius: ${Us.dist(OfflineArea.miles / Us.MI_PER_KM)}", OfflineArea.miles.toFloat(), 2f..OfflineArea.MAX_MI) { OfflineArea.miles = Math.round(it).toDouble()
                            ctx.getSharedPreferences("general", 0).edit().putFloat(OfflineArea.PREF, OfflineArea.miles.toFloat()).apply(); OfflineArea.ensure(ctx, home ?: Dfw.CENTER, if (home != null) "home" else "DFW demo") { offline = it } }
                        Text(offline, color = Fg)
                        OfflineMap137.Actions(home ?: Dfw.CENTER, if (home != null) "home" else "DFW demo") { offline = it }   // vc137: (re)download + starter import
                        remember(offline) { runCatching { MapTiles.Status.lines(MapTiles.Status.of(ctx)) }.getOrDefault(emptyList()) }.forEach { Text(it, color = Fg, fontSize = 16.sp) }   // 0.6.43 offline-roads status
                        val packs = remember(offline) { listOf(java.io.File(ctx.getExternalFilesDir(null), PMTILES_NAME) to "Map extract", ValhallaEngine.tilesFile(ctx) to "Routing tiles")
                            .filter { it.first.exists() }.map { (f, n) -> OfflineArea.packStatus(f.length(), f.lastModified(), System.currentTimeMillis(), n) } }
                        packs.forEach { Text(it.text, color = if (it.old) Color(0xFFFFB300) else Color.LightGray, fontSize = 16.sp) }
                        SubHead("Map data & sources")
                        Text("Satellite (optional, off): NAIP default in US — \"Imagery: USDA FSA NAIP; USGS National Map\"; Sentinel-2 outside US. Not wired yet.", color = Color.Gray)
                        Text("Sample clusters/routes/hazards: Dallas-Fort Worth sample data.", color = Color.Gray)
                        FreightPack.ATTRIBUTION.forEach { Text(it, color = Color.Gray) }   // 0.6.80 #4 Texas freight pack
                        Text(FreightPack.status.text, color = Color.Gray)
                        Text("Hotspots: © OpenStreetMap contributors (ODbL), via Protomaps build 2026-10-13 and Geofabrik (water).", color = Color.Gray)
                        Text("Power plants: U.S. Energy Information Administration (EIA-860). Public domain.", color = Color.Gray)
                        Text("Shelters: FEMA National Shelter System (incl. American Red Cross records as published by FEMA). Public domain. Open now: 0 at 2026-10-13 09:28 CT.", color = Color.Gray)
                        Text("Cooling/warming centers: unavailable (no official open-data feed found).", color = Color.Gray)
                        Text("Substations, water towers + gap-fill water sites: © OpenStreetMap contributors (ODbL), via DFW hotspot DB (one-to-many 0b22259).", color = Color.Gray)
                        hot.groupingBy { Hotspots.label(it.cat) }.eachCount().forEach { (k, v) -> Text("$k: $v", color = Fg) }
            },
            SettingsSection(SettingsGroups.MESH, "Sample data ${if (DemoMode.on) "on" else "off"} · battery mode ${Tunables.lowMode.name.lowercase()}") {
                        LabeledControlRow("Sample data (test)", ControlKind.Switch) { Switch(DemoMode.on, { DemoMode.set(ctx, it) }) }
                        Text("Shows the SAMPLE routes A-D and sample family. Off = only your own data.", color = Color.LightGray, fontSize = 16.sp)
                        SubHead("Open")   // 0.6.97 (6f §3): the Mesh card is the single home for the mesh screens
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeshOpen.CHIPS.forEach { (id, label) -> OutlinedButton({ MeshOpen.open(id) }, Modifier.heightIn(min = MeshOpen.CHIP_DP.dp).testTag("mesh:open:$id")) { Text(label, color = Fg, fontSize = 16.sp) } } }
                RadiosSettingsBlock()   // 0.6.33 mesh slice 1 + radio diagnostics v1
                MeshSettings128()   // vc128 Settings > Mesh six sections (v1-a D2/C) + Share the app
                        SubHead("GPS")   // 0.6.85 Da Vinci #6: user GPS modes (never switched automatically)
                        GpsModeRows()
                        FakeGpsRow()   // 0.6.97 W3: fake-GPS check moved from Cyber
                        SubHead("Battery")
                        // 0.6.14 no-absolutes: every former hard limit is a starting value here.
                        LabeledControlRow("Low-battery mode" + (batteryPct?.let { " (battery $it%)" } ?: "") + if (lowPower) " · ON" else "") { FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Tunables.LowMode.entries.forEach { m -> FilterChip(Tunables.lowMode == m, { Tunables.lowMode = m; lowManual = false; saveTun() }, { Text(m.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 16.sp) }) } } }
                        TunSlider("Auto at or below ${Tunables.lowPct}% battery", Tunables.lowPct.toFloat(), 5f..50f) { Tunables.lowPct = it.toInt(); saveTun() }
                        TunSlider("Low-power hotspot cap: ${Tunables.lowCap}", Tunables.lowCap.toFloat(), 10f..500f) { Tunables.lowCap = it.toInt(); saveTun() }
                        Text("Low power: GPS follows your GPS mode (never 5 min while moving) · map ≤${plan.maxFps} fps · ages refresh ${plan.tickMs / 1000}s · hotspots ${PowerPlan.shownLabel(shownHot.size, nearHot.size)}", color = Color.Gray, fontSize = 16.sp)
                        Text("Comms ladder: cell → mesh → radio", color = Fg)
                        Text("Power policy: balanced", color = Fg)
            },
            SettingsSection(SettingsGroups.PRIVACY, "Photo sharing ${if (PhotoShare.shareDefaultOn) "on" else "off"} · blur ${Us.dist(LaneFeed.blurMi / Us.MI_PER_KM)}" + ShotPolicy.summary()) {
                        DocsRow126 { screen = Screen.VAULT }   // vc126b Step 0: Documents lives here only (one home)
                        AllowScreenshotsRow()   // 0.6.94 Chris 8:05 AM (Sentinel GO-WITH-FIXES)
                        FilterChip(false, { screen = Screen.HISTORY }, { Text(HistoryText.PRIVACY_CHIP, fontSize = 16.sp) }, Modifier.heightIn(min = 48.dp).testTag("privacy:history"))   // 0.6.97 item 5 (e6f §5.4): History via the Privacy chip; HISTORY stays ALWAYS_SECURE (SecureWindow)
                        FilterChip(false, { HistoryIntent.clear = true; screen = Screen.HISTORY }, { Text(HistoryText.CLEAR_ROW, fontSize = 16.sp) }, Modifier.heightIn(min = 48.dp).testTag("privacy:clearHistory"))   // 0.6.97 6g-b E12: opens the secure History view with its Clear dialog (H6/H7), never a dialog over Settings
                        PhotoShareSettings(top = true)   // 0.6.24: levels 0-3, prominent (Chris 9:23)
                        LifeSafetySettings()   // 0.6.26 life-safety toggles (PLAN §C5)
                            // 0.6.20 (Perseus #5/#6/#8): 0.25 mi blur toggle; photo sharing default (persisted with consent).
                        PhotoShareSettings(top = false)   // 0.6.24: levels 4-5 (lower on the screen)
                        run {
                            FilterChip(LaneFeed.blurMi == LaneFeed.BLUR_SMALL_MI, { LaneFeed.blurMi = if (LaneFeed.blurMi == LaneFeed.BLUR_SMALL_MI) LaneFeed.BLUR_DEFAULT_MI else LaneFeed.BLUR_SMALL_MI
                                    ctx.getSharedPreferences("photos", 0).edit().putFloat("blurMi", LaneFeed.blurMi.toFloat()).apply() },
                                { Text(if (LaneFeed.blurMi == LaneFeed.BLUR_SMALL_MI) "Location blur: ${Us.dist(LaneFeed.BLUR_SMALL_MI / Us.MI_PER_KM)} (smaller)" else "Location blur: ${Us.dist(LaneFeed.BLUR_DEFAULT_MI / Us.MI_PER_KM)} · tap for smaller", fontSize = 16.sp) })
                            FilterChip(PhotoShare.shareDefaultOn, { PhotoShare.shareDefaultOn = !PhotoShare.shareDefaultOn; PhotoShare.save(ctx) },
                                { Text(if (PhotoShare.shareDefaultOn) "Photo sharing: on" else "Photo sharing: off", fontSize = 16.sp) })
                        }
                        CyberPrivacyRows()   // 0.6.97 W3: outage reports, photos, (i) never-uploaded, Advanced: your servers
            },
            // 0.6.97 W3 (e6f-a §3): no Cyber card; its rows moved to Privacy, Alerts, Mesh › GPS and Dev Options.
            SettingsSection(SettingsGroups.DEBUG, "Debug build only") {
                        if (BuildConfig.DEBUG) TiltDev136();   // vc139 item 6: Dev Options cards (davinci-dev-options-v1 / v1-a), order: Tilt, Drills, Voice, Map data, Outage, Other, Mesh
                        if (BuildConfig.DEBUG) DevCard139(DevCard139.DRILLS) { DevTools126(drillMode, { screen = it }, drill = { on -> if (on) { drillMode = true; scenStartMs = System.currentTimeMillis(); phase = next(Phase.NORMAL, true) }
                            else { sheet = MapSheet.NONE; phase = Phase.NORMAL; drillMode = false; dangerPassed = false; plantId = false } }) { showArt = !showArt } }
                        if (BuildConfig.DEBUG) DevCard139(DevCard139.VOICE) { DevVoice139() }
                        if (BuildConfig.DEBUG) DevCard139(DevCard139.MAPDATA) { DevSat139() }
                        if (BuildConfig.DEBUG) DevCard139(DevCard139.OUTAGE) { CyberDevRows() }
                        if (BuildConfig.DEBUG) DevCard139(DevCard139.OTHER) { DevArt139 { showArt = !showArt } }
                        DevMeshRow128()   // vc128 Dev Options > Mesh (debug only, v1-c)
                        if (BuildConfig.DEBUG) Themes.loaded?.rejected?.takeIf { it.isNotEmpty() }?.let { r -> SubHead("Theme files"); r.forEach { (f, _) -> Text("$f: failed the theme check, not listed", color = Color(0xFFB8B8B8), fontSize = 16.sp) } }   // 0.6.97 W3: lags + one-report-clear, debug builds only
                        if (BuildConfig.DEBUG) KeysDev124(trafficKey) { trafficKey = it; if (it.isEmpty()) trafficOn = false }   // vc124: key entry + Keys & services
                        if (BuildConfig.DEBUG) { SubHead("Developer"); DevGpsPanel(); PipHooks.DevRows()   // 0.6.86 dev GPS scale v1   // 0.6.70: debug builds only
                            var gpsTrace by remember { mutableStateOf(ctx.getSharedPreferences("general", 0).getBoolean(GpsTrace.PREF, true)) }   // 0.6.85 tinkabot 1 Hz trace (private storage)
                            LabeledControlRow("GPS trace log, 1 Hz (private files only)", ControlKind.Switch) { Switch(checked = gpsTrace, onCheckedChange = { v -> gpsTrace = v; GpsHub.setTrace(ctx, v) }, modifier = Modifier.testTag("dev:gpsTrace")) }
                            var forceHead by remember { mutableStateOf(HeadingLadder.force) }
                            LabeledControlRow("Force sample heading (W 273°)", ControlKind.Switch) {
                                Switch(checked = forceHead, onCheckedChange = { v -> HeadingLadder.force = v; forceHead = v; ctx.getSharedPreferences("general", 0).edit().putBoolean(HeadingLadder.PREF, v).apply() }, modifier = Modifier.testTag("dev:forceHeading")) } }

                        // 0.6.97 (e6f F4): the hint and the sim buttons inject sample data, so they are developer-build only
                        if (BuildConfig.DEBUG && !drillMode) Text("Sim buttons appear here while a drill is running (Drill tab › Start). Nothing here is real.", color = Color.LightGray, fontSize = 16.sp)
                        if (BuildConfig.DEBUG && drillMode) {   // 0.6.15 Helios; 0.6.54 (Skippy 5): sim buttons only while a drill is running, debug builds too
                        SubHead("Sim controls (drill only)")
                        Row { OutlinedButton({ simFinalAt = System.currentTimeMillis(); cardHiddenAt = null }) { Text("Sim final card", fontSize = 16.sp) }
                            Spacer(Modifier.width(6.dp)); OutlinedButton({ simEarly = true; earlyDismissed = false }) { Text("Sim 5% warning", fontSize = 16.sp) } }
                        OutlinedButton({ val now = System.currentTimeMillis()
                            listOfNotNull(shown?.routes?.firstOrNull()?.path, famRouting?.home?.values?.firstOrNull { it.path.size > 2 && it.min < Double.MAX_VALUE }?.path).forEach { p ->
                                reports += Report("Road: Sim closure ${reports.size + 1}", "Down", "sim (fire dept)", "A4", now, p[p.size / 2], drill = true) }
                            audit.override("sim", AuthorityTier.CIVILIAN, "Sim: new hazard on current routes", null, me ?: home, "debug") ; auditTick++ }) { Text("Sim new hazard on my route", fontSize = 16.sp) }
                        OutlinedButton({ shown?.let { p -> val pl = ClosedPolicy.place(p.choice.target.label); assignedOthers[pl] = (assignedOthers[pl] ?: 0) + 110 } }) { Text("Sim +110 assigned at my destination", fontSize = 16.sp) }
                        Row { OutlinedButton({ SeedRepository.routes().first { it.id == "A" }.let { offerAuth(mkAuth(it, 2, 0)) } }) { Text("Sim verified pass (A)", fontSize = 16.sp) }
                            Spacer(Modifier.width(6.dp)); OutlinedButton({ SeedRepository.routes().first { it.id == "C" }.let { offerAuth(mkAuth(it, 2, 0)) } }) { Text("Sim verified pass (C)", fontSize = 16.sp) } }
                        Row { OutlinedButton({ SeedRepository.routes().first { it.id == "A" }.let { offerAuth(mkAuth(it, 3, 0, signed = false)) } }) { Text("Sim unsigned route (A)", fontSize = 16.sp) }
                            Spacer(Modifier.width(6.dp)); OutlinedButton({ SeedRepository.routes().first { it.id == "B" }.let { offerAuth(mkAuth(it, 1, 0)) } }) { Text("Sim lower-tier pass (B)", fontSize = 16.sp) } }
                        }
            },
        ), Tunables.warnings.values.toList(), onBack = { screen = lastNonSettings }) }   // 0.6.90: BlockIn = own method (App() JVM 64 KB limit)
        BlockIn {   // vc114: start-from / preview / hazmat UI moved unchanged into their own method (App() JVM 64 KB limit)
        startPick?.let { dp0 ->
            fun begin(from: LatLon?, why: String) { navFrom = from; navFromHome = false; navPreview = !Start122.guidanceAtOnce(from == null);   // vc122 #2: GPS start = guidance at once
                setPlans(plans.copy(pin = dp0.at)); navLabel = dp0.name; startPick = null
                Toast.makeText(ctx, (if (navPreview) "Route preview: " else "Route: ") + "${dp0.name} from $why", Toast.LENGTH_SHORT).show() }
            StartFromSheet(dp0, fix?.at != null, Places.load(ctx), home, { begin(null, "GPS") }, { n, at -> begin(at, n) },
                { q -> withContext(Dispatchers.IO) { Places.search(q, Places.mapCenter ?: me).first } },
                { setHome(dp0.at) }, { setWork(dp0.at) },
                { startPick = null }) }
        if (navPreview && pinD != null && screen == Screen.MAP && startPick == null) RoutePreviewCard(navShown, navRoute, navBusy, navErr,
            onStart = { navPreview = false }, onCancel = { endNav() }, sideOrBottom(l88.on, NavBar.HEIGHT),   // 0.6.89: start side panel in compact height
            hzOn = hzOn, hzState = hzState, hzLines = Hazmat.caveats(hzState, hzLive, hzFar), onHazmat = if (navMode == TravelMode.SEMI && hzLive != null) ({ toggleHazmat() }) else null,
            altMain = altMain, alts = altPlan, altLoad = altLoad, onPickAlt = ::pickAlt, onAltRetry = { altRetry++ },
            profile = if (navMode == TravelMode.SEMI) AltRoutes.profileLine(ValhallaJson.truck, ValhallaJson.truckSet) else null, onEditProfile = { screen = Screen.SETTINGS })
        if (screen == Screen.MAP) NavPopups124(navActive && navMode == TravelMode.SEMI, truck, navMode == TravelMode.SEMI, navCaveat(), Modifier.align(Alignment.TopStart).padding(top = (navPadTop + 8f).dp, start = (if (l88.on) l88.panelDp + 8f else 8f).dp))   // vc124 (Chris 11:29): no hazmat chip; brief popups only
        if (hzSheet && hzLive != null && screen == Screen.MAP) HazmatSheet(hzOn, hzState, Hazmat.caveats(hzState, hzLive, hzFar), { toggleHazmat() }, { hzSheet = false },
            sideOrBottom(l88.on, NavBar.HEIGHT))
        if (hzEnded) HazmatEndedBanner({ hzEnded = false }, Modifier.align(Alignment.TopCenter))
        }
        encOpen?.let { id -> EncyclopediaScreen(encBook, id, { encOpen = it }, { encOpen = null }) }
        confirmSet?.let { p -> val kind = p.name; val exists = if (kind == "Home") home != null else kind == "Work" && Places.load(ctx).any { it.name == Places.WORK }
          AlertDialog({ confirmSet = null }, title = { Text(HomeWork.dialogTitle(kind, exists), fontSize = 20.sp) },
            text = { Text(HomeWork.dialogBody(kind, exists), fontSize = 18.sp) },
            confirmButton = { TextButton({ confirmSet = null; runConfirmed(p) }, Modifier.heightIn(min = 48.dp).testTag("confirm:ok")) { Text(HomeWork.confirmLabel(kind, exists), fontSize = 18.sp) } },
            dismissButton = { TextButton({ confirmSet = null }, Modifier.heightIn(min = 48.dp)) { Text("Keep current", fontSize = 18.sp) } }) }   // 0.6.78: same pattern for Set, Replace and Clear
        menu?.let { m ->
            if (m.kind == "member") {
                val mem = family.first { it.name == m.cat }; val c = famChecks.getValue(mem.name); val t = tri(mem); val r = famRoutes.getValue(mem.name)
                var msg by remember(mem.name) { mutableStateOf("") }
                val cant = !r.makesIt; val first = mem.name.substringBefore(" (")
                val age = ageLabel(mem.lastSeenMs)   // keeps its age, never fades
                val lastRep = reports.filter { it.status != PRESENCE }.maxByOrNull { it.timeMs }
                var more by remember(mem.name) { mutableStateOf(false) }
                val th = threads.getOrPut(mem.name) { MessageThread(mem.name) }
                fun relay(via: String) { th.relayed(q(mem.name).contact(via, kids), via); queueTick++ }
                msgTo?.takeIf { it == mem.name }?.let { FamilyMessageSheet(first, fix?.at, pinD?.let { navShown }, navRoute?.min?.toInt(), { b -> th.sendOnce(b, q(mem.name)); queueTick++; MeshRuntime.sendFamilyText(b).also { if (MeshSend.reached(it)) relay("mesh") } }, { msgTo = null; msgDraft = "" }, msgDraft) }
                fun send(kind: String, text: String) { q(mem.name).enqueue(SyncDelta(kind, newId(), "append", text, AuthorityTier.CIVILIAN, System.currentTimeMillis(), ME_ID, drillMode)); queueTick++
                    Toast.makeText(ctx, "$kind queued for $first · ${q(mem.name).status()}", Toast.LENGTH_SHORT).show() }
                androidx.compose.ui.window.Popup(alignment = Alignment.BottomCenter, onDismissRequest = { menu = null },
                    properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
                  val red = Color(0xFFC00000); val card = Color(0xFF15171A); val tile = Color(0xFF24272B)
                  Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp + NavBar.HEIGHT).border(2.dp, if (cant) red else Color.White, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                      .background(card, androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).padding(10.dp).heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.6f).dp).verticalScroll(rememberScrollState()),   // 0.6.76 P0-2: 60% of the window, adaptive
                      verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) { Box { Image(Icons.avatar(ctx, mem, cant).asImageBitmap(), null, Modifier.size(56.dp))
                            Text(age, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomEnd)
                                .background(Color.Black, androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).border(1.dp, Color.White, androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).padding(horizontal = 4.dp)) }
                            Text(queueTick.let { clockLabel(lastUpdatedMs(mem, th)) }, color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(top = 2.dp)
                                .background(Color.Black, RoundedCornerShape(4.dp)).padding(horizontal = 3.dp)) }
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(mem.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text("Last seen $age · ${mem.place}", color = Color.LightGray, fontSize = 16.sp)
                            if (cant) Text("✕ CAN'T MAKE IT", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                modifier = Modifier.padding(top = 2.dp).background(red, androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
                            else Text("Home ${r.min.toInt()} min · ${r.status()}", color = Color(0xFF7FD17F), fontSize = 16.sp, maxLines = 2)
                            FamilyStart.staleLabel(mem.lastSeenMs)?.let { Text("Route/ETA $it", color = Color(0xFFFFE082), fontSize = 16.sp) }
                            if (famFrom == null) Text(FamilyStart.NO_FIX + " (Family screen)", color = Color(0xFFFFE082), fontSize = 16.sp)
                        }
                        TextButton({ menu = null }) { Text("✕", color = Color.White, fontSize = 18.sp) }
                    }
                    // Triage first: alone / mode / danger (tap a tile to change it)
                    // 0.6.76: 2-column grid (was 3 squeezed tiles that wrapped letter by letter); whole-word wrap only.
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), maxItemsInEachRow = 2) {
                        @Composable fun Tile(big: String, small: String, onClick: () -> Unit, lead: @Composable () -> Unit) =
                            Column(Modifier.weight(1f).heightIn(min = 64.dp).border(1.dp, Color.Gray, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .background(tile, androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Row(verticalAlignment = Alignment.CenterVertically) { lead(); Text(big, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                                if (small.isNotEmpty()) Text(small, color = Color.LightGray, fontSize = 16.sp) }
                        Tile(when (t.alone) { true -> "ALONE"; false -> "WITH OTHERS"; null -> "ALONE?" }, when (t.alone) { true -> "nobody near"; false -> "with others"; null -> "unknown" },
                            { triage[mem.name] = t.copy(alone = when (t.alone) { null -> true; true -> false; false -> null }) }) { Text(if (t.alone == false) "👥 " else "👤 ", fontSize = 18.sp) }
                        val md = t.mode
                        Tile(when (md) { TravelMode.FOOT -> "ON FOOT"; TravelMode.BIKE -> "BIKE"; else -> "ENGINE" }, md.label,
                            { triage[mem.name] = t.copy(mode = TravelMode.entries[(md.ordinal + 1) % TravelMode.entries.size]) }) {}
                        val dc = when (t.danger) { Danger.LOW -> Color(0xFF009E73); Danger.MED -> Color(0xFFE69F00); else -> Color(0xFFD55E00) }
                        Tile(t.danger.label.uppercase(), "danger", { triage[mem.name] = t.copy(danger = Danger.entries[(t.danger.ordinal + 1) % Danger.entries.size]) }) {
                            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(end = 6.dp)) { (1..3).forEach { i ->
                                Box(Modifier.padding(end = 2.dp).width(6.dp).height((6 + 5 * i).dp).background(if (i <= t.danger.ordinal + 1) dc else Color.DarkGray)) } } }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {   // 0.6.76: one full-width button per row, labels fit at 18sp
                        @Composable fun Act(l: String, bg: Color, onClick: () -> Unit) = Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = bg), shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) { Text(l, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                        Act("✉ Message", Color(0xFF0072B2)) { msgTo = mem.name }
                        val her = if (mem.role == FamilyRole.CHILD) "them" else first
                        if (cant) { Act("Send help req.", red) { send("Help request", "Help needed: $first at ${mem.place}") }
                            Act("Ask nearby group", Color(0xFF0072B2)) { send("Group ask", "Anyone near ${mem.place} able to reach $first?") }
                            Act("Pin → Guard (A4)", Color(0xFF34383D)) { reports.add(Report(first, "Needs help", "me", "A1", System.currentTimeMillis(), mem.at, note = "Request to Guard (A4)", drill = drillMode)); send("Help request", "Pinned $first for A4 guard") } }
                        else { Act("Route to $her", Color(0xFF0072B2)) { reunionOn[mem.name] = true
                                audit.override("me (parent)", AuthorityTier.CIVILIAN, "Reunion route to ${mem.name} overrides authority routing", AuthorityTier.FEMA_IC, parentAt, "parent reunion priority"); auditTick++ }
                            Act("Set meet point", Color(0xFF9E3D7D)) { send("Meet point", "Meet at ${c.meetPoint?.name ?: "home"}") }
                            Act("Ping (mesh)", Color(0xFF34383D)) { relay("mesh") } }
                    }
                    lastRep?.let { rp -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(rp.tier, color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.background(Color.White, androidx.compose.foundation.shape.RoundedCornerShape(3.dp)).padding(horizontal = 4.dp))
                        Text("  ${ATier.label(rp.tier).substringAfter(' ').replaceFirstChar { it.uppercase() }}: ${rp.target} ${rp.status.lowercase()}, ${rp.ageMin()} min", color = Color.White, fontSize = 16.sp) } }
                    if (!c.ok) Text("⚠ " + c.reasons.joinToString("; "), color = Color(0xFFFF6B6B), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    // Two-way thread (cache-and-relay over the same queue)
                    var shownN by remember(mem.name) { mutableStateOf(4) }
                    if (th.msgs.size > shownN) TextButton({ shownN += 10 }) { Text("▲ Show earlier (${th.msgs.size - shownN})", fontSize = 16.sp) }
                    queueTick.let { th.msgs.takeLast(shownN) }.forEach { mm -> val mine = mm.from == ME_ID
                        Text((if (mine) "You: " else "$first: ") + mm.text + (if (mine) "  · ${mm.status.label}${mm.via?.let { " via $it" } ?: ""}" else ""),
                            color = if (mine) Color.White else Color(0xFFF2B6DA), fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth().background(if (mine) Color(0xFF1E3A52) else Color(0xFF3A2433), RoundedCornerShape(6.dp)).padding(6.dp)) }
                    if (Fakes.on() && th.msgs.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {   // 0.6.87 no-fakes #5: debug + Demo only
                        Text("Sample relay:", color = Color.Gray, fontSize = 16.sp, modifier = Modifier.align(Alignment.CenterVertically))
                        listOf("🚒 fire truck" to "fire truck", "📱 phone" to "phone", "🛰 Starlink" to "Starlink").forEach { (l, v) ->
                            OutlinedButton({ relay(v) }, Modifier.heightIn(min = 44.dp), contentPadding = PaddingValues(horizontal = 8.dp)) { Text(l, fontSize = 16.sp, color = Color.White) } }
                        OutlinedButton({ th.receive("OK, heading to meet point", th.msgs.lastOrNull { it.from == ME_ID && it.status == MsgStatus.RELAYED }?.id, q(mem.name)); queueTick++ }, Modifier.heightIn(min = 44.dp), contentPadding = PaddingValues(horizontal = 8.dp)) { Text("↩ sim reply", fontSize = 16.sp, color = Color.White) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(msg, { msg = it }, Modifier.weight(1f), placeholder = { Text("Message $first…", fontSize = 16.sp) }, singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                        Button({ if (msg.isNotBlank()) { msgDraft = msg; msgTo = mem.name; msg = "" } },   // 0.6.76 P0-7: preview + Send, never instant
                            Modifier.padding(start = 6.dp).size(56.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0072B2)),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp), contentPadding = PaddingValues(0.dp)) { Text("➤", color = Color.White, fontSize = 20.sp) }
                    }
                    Text(if (more) "▼ Less" else "▶ More · ${queueTick.let { q(mem.name).status() }}", color = Color.LightGray, fontSize = 16.sp,
                        modifier = Modifier.tap48().heightIn(min = 40.dp).clickable { more = !more }.padding(top = 10.dp))
                    if (more) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Home: " + r.status(), color = Color.White, fontSize = 16.sp)
                        r.steps.take(12).forEach { st -> Text("  ↳ ${st.text} (${Us.dist(st.km)})", color = Color.LightGray, fontSize = 16.sp) }
                        if (r.steps.size > 12) Text("  … ${r.steps.size - 12} more steps", color = Color.Gray, fontSize = 16.sp)
                        Text("At ${mem.place} · you reach them " + FamilyStart.reachLine(famFrom != null, c.min) + " (${tier.name0})", color = Color.White, fontSize = 16.sp)
                        if (mem.role == FamilyRole.CHILD) Text("Parents: you ${famFrom?.let { Us.dist(haversineKm(it, mem.at)) } ?: FamilyStart.NO_FIX_DASH} · " +
                            family.filter { it.role == FamilyRole.PARENT }.joinToString(" · ") { "${it.name.substringBefore(" (")} ${Us.dist(haversineKm(it.at, mem.at))}" }, color = Color.White, fontSize = 16.sp)
                        c.alternative?.let { Text("Alt: $it", color = Color.White, fontSize = 16.sp) }
                        c.meetPoint?.takeIf { !c.ok }?.let { Text("Meet-point: ${it.name}", color = Color.White, fontSize = 16.sp) }
                        Row { OutlinedButton({ relay("mesh") }, Modifier.heightIn(min = 48.dp).padding(end = 4.dp)) { Text("Mesh contact", fontSize = 16.sp) }
                              OutlinedButton({ relay("satellite") }, Modifier.heightIn(min = 48.dp)) { Text("Sat contact", fontSize = 16.sp) } }
                        if (mem.role == FamilyRole.CHILD) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (reunionOn[mem.name] == true) "Reunion ON: your choice wins over authority; both routes shown (logged)" else "Reunion priority (logged)", color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Switch(reunionOn[mem.name] == true, { v -> reunionOn[mem.name] = v
                                audit.override("me (parent)", AuthorityTier.CIVILIAN, (if (v) "Reunion route to ${mem.name} overrides authority routing" else "Reunion priority off for ${mem.name}"),
                                    AuthorityTier.FEMA_IC, parentAt, "parent reunion priority"); auditTick++ })
                        }
                    }
                  }
                }
            } else
            if (m.kind == "hotspot") PresenceDialog(m, me, staffAlerts.current[venueOf(m.target)] ?: staffAlerts.current[ClosedPolicy.place(m.title)],
                capText = venueOf(m.target).let { v -> capOverrides[v]?.let { "cap ${it.cap} · set by ${it.by} ${clockLabel(it.timeMs)} (${DataAge.compact(System.currentTimeMillis() - it.timeMs)} ago)" }
                    ?: "cap ${Capacity.maxOccupancy(m.target) ?: Capacity.maxOccupancy(m.title) ?: "unknown"} (from feed)" },
                onSetCap = { c -> val v = venueOf(m.target); val old = capFor(venueOf(m.target)); capOverrides[v] = CapOverride(c, "me", System.currentTimeMillis())
                    audit.override("me (staff)", myRole, "Venue cap changed: $v ${old ?: "unknown"} → $c", null, m.at, "staff cap edit"); auditTick++ }, reports.filter { it.target == m.target && it.status == PRESENCE }.maxByOrNull { it.timeMs },
                onSave = { reports.add(it.copy(drill = drillMode)); menu = null; Toast.makeText(ctx, "Status saved for ${m.title}", Toast.LENGTH_SHORT).show() },
                onDismiss = { menu = null }) else
            BottomSheetPopup("Report · ${m.title}", { menu = null }) {   // 0.6.14: bottom sheet, not a center dialog
                m.options.forEach { o -> TextButton(onClick = { reports.add(Report(m.target, o, "me", "A0", System.currentTimeMillis(), m.at, drill = drillMode)); menu = null
                        Toast.makeText(ctx, "Reported ${m.target}: $o", Toast.LENGTH_SHORT).show() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(o, fontSize = 17.sp, modifier = Modifier.fillMaxWidth()) } }
                TextButton(onClick = { menu = null }) { Text("Cancel") } }
        }
        BlockIn {   // vc113 item 3: own method (App() JVM 64 KB limit)
        lpMenu?.let { p -> LongPressMenuSheet(p, compactHeight(), home != null,
            remember(placesRev, p) { Places.load(ctx).any { it.name == Places.WORK } },
            onDrop = { lpMenu = null; dropHeld(p.at) }, onNavigate = { lpMenu = null; PinMenu.navigate(ctx, p) { navigateHere(it) } },   // vc114 E5 (LongPressMenu.kt)
            onHome = { lpMenu = null; setHome(p.at) }, onWork = { lpMenu = null; setWork(p.at) }, onCancel = { lpMenu = null }) }   // vc113 item 3 (MF3.1: only setHome/setWork)
        DropAskDialog(pinKeys) { ll -> endNav(); dropHeld(ll, confirmed = true) }   // vc114 E6 (LongPressMenu.kt)
        // vc113 B3.4: never silent. A Navigate-here pin with no route while a sheet is open gets a 4 s notice instead of the sheet.
        PinNoRouteNote(noRoute && pinNav && (noRouteOpts != null || !navBusy), noRouteOpts?.reason, sheet != MapSheet.NONE || pinMode)   // vc113 B3.4 (own scope: App() is at the JVM method-size limit)
        }
        BlockIn {   // vc113: no-route sheet + final card moved into their own method unchanged (App() JVM 64 KB limit)
        if (noRoute && !noRouteHidden && sheet == MapSheet.NONE && !pinMode && !(pinNav && pinVia == null && noRouteOpts?.road != null && avd.blocked.value.isEmpty())) NoRouteSheet(noRouteOpts, navMode, navLast != null || navGood != null,   // 0.6.60: a prior route for this pin counts too
            onRetry = { navRetry++ }, onKeepLast = { if (navLast == null) navLast = navGood; navKeep = true; noRouteHidden = true }, onMode = { m -> setPlans(plans.copy(travel = m)) },
            onGo = { name, at -> navLabel = name; setPlans(plans.copy(pin = at)) }, onPick = { noRouteHidden = true; pinMode = true }, onCancel = { noRouteHidden = true }, blocked = avd.blocked.value, onAnyway = { avd.anyway(); navRetry++ })   // vc114 MF3
        if (cardLevel == FinalCardTrigger.Level.EARLY && !earlyDismissed)
            Column(Modifier.fillMaxWidth().background(Color(0xFFFFD600)).padding(12.dp).align(Alignment.TopCenter)) {
                Text("Battery ${batteryPct ?: 5}% — get paper and pencil ready." + (minutesLeft?.let { " About ${it.toInt()} min left." } ?: ""), color = Color.Black, fontWeight = FontWeight.Black, fontSize = 18.sp)
                Row { Button({ cardManual = true; cardHiddenAt = null; earlyDismissed = true }) { Text("Show card now") }
                    Spacer(Modifier.width(8.dp)); OutlinedButton({ earlyDismissed = true; simEarly = false }) { Text("Later", color = Color.Black) } } }
        if (cardLevel == FinalCardTrigger.Level.FINAL && (cardHiddenAt == null || (batteryPct ?: 100) < cardHiddenAt!!)) cardData?.let { d ->
            FinalCardScreen(FinalDirections.destLine(navShown, navRoute)?.takeIf { d.dest == "No destination set" }?.let { d.copy(dest = it) } ?: d, minutesLeft, batteryPct,
                FinalDirections.title(navShown), FinalDirections.lines(navRoute), real = simFinalAt == null && !cardManual) { if (simFinalAt != null || cardManual) { simFinalAt = null; cardManual = false; simEarly = false } else cardHiddenAt = batteryPct ?: 0 } }
        }
    } } // vc139 item 7: map box + CompositionLocalProvider
        if (tw139.layers > 0f) { if (tw139.layersOpen) LayersPanel139({ sheet = MapSheet.LAYERS }) { layersOpen139 = false; Tablet139.setOpen(ctx, Tablet139.LAYERS, false) }
            else PanelTab139(Tablet139.LAYERS, "‹", 2f) { layersOpen139 = true; Tablet139.setOpen(ctx, Tablet139.LAYERS, true) } }
    } // vc139 item 7: Row
}

/** Full-screen, high-contrast, no map tiles: everything needed to keep going on paper. */
@Composable
fun FinalCardScreen(d: FinalCardData, minutesLeft: Double?, pct: Int?, dirTitle: String = "", directions: List<String> = emptyList(), real: Boolean = true, onHide: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val head = if (!real) FinalDirections.header(false, pct) else if (minutesLeft != null) { val m = kotlin.math.ceil(minutesLeft).toInt(); val ss = ((minutesLeft * 60).toInt() % 60)
            "In ${if (m <= 1) "less than 1 minute" else "$m minutes"} you will have no phone. Write this data down now.\n%d:%02d left".format((minutesLeft).toInt(), ss) }
            else FinalDirections.header(true, pct)
        Text(head, color = Color(0xFFFFEB3B), fontSize = 28.sp, fontWeight = FontWeight.Black, lineHeight = 34.sp)
        @Composable fun H(t: String) = Text(t, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
        @Composable fun L(t: String) = Text(t, color = Color.White, fontSize = 20.sp, lineHeight = 26.sp)
        Text(Encyclopedia.CALL_LINE, color = Color(0xFFFF8A80), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        H("YOU ARE AT"); L(d.me?.let { "%.5f, %.5f".format(it.lat, it.lng) } ?: "GPS unknown")
        H("GO TO"); L(d.dest)
        if (d.waypoints.isNotEmpty()) { H("TURNS"); d.waypoints.forEach { L(it) } }
        // 0.6.57: the navigation route's full directions, one per line, big and plain (for writing down).
        if (directions.isNotEmpty()) { H(dirTitle); directions.forEach { Text(it, color = Color.White, fontSize = 22.sp, lineHeight = 30.sp, modifier = Modifier.testTag("final:dir")) } }
        H("NEAREST STAFFED STATION / SHELTER"); L(d.nearestSafe)
        H("FAMILY (last known)"); d.family.forEach { L(it) }
        OutlinedButton(onHide) { Text("Hide (comes back at next % drop)", color = Color.White, fontSize = 16.sp) }
    }
}

@Composable
fun PhaseBanner(phase: Phase, onReset: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(if (phase == Phase.BUG_OUT) Red else Color(0xFFFFA000)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(if (phase == Phase.BUG_OUT) "BUG OUT  (SIMULATED 911 TEST)" else "ALERT: 911 test received…",
            color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp, modifier = Modifier.weight(1f).testTag("phase"))
        TextButton(onClick = onReset) { Text("Reset", color = Color.White) }
    }
}

@Composable
fun HomeScreen(hot: List<Hotspot>, phase: Phase, onTest: () -> Unit, onMap: () -> Unit, stale: Boolean = false, dataAge: String = "—", ready: List<Pair<Boolean, String>> = emptyList()) {
    // 0.6.52 #6: compact drawer; demo/sample lines moved to the bottom, small
    // 0.6.53 (Saxon 8/14): scrolls, with room above the tab bar, so "Sample data" is never clipped
    // 0.6.55 (Da Vinci H1/H2): dense, left-aligned card. Status chip + one line of key numbers; no "Open map" (the map is behind);
    // dev copy (hotspot source, sample counts) shrunk into one SAMPLE footnote. Numbers use thousands separators.
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 8.dp + NavBar.HEIGHT),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {   // chip, then data age on its own line (no narrow wrap)
            Text(HomeStatus.label(phase, stale), color = if (stale) Color.Black else Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(if (stale) Color(0xFFFFB300) else Color(0xFF2A3340), RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 5.dp).testTag("home:status"))
            Text("data ${dataAge}" + if (stale) " · check before acting" else "", color = if (stale) Color(0xFFFFB300) else Color.LightGray, fontSize = 16.sp) }
        Text(HomeDense.numbers(hot.size, ready.count { it.first }, ready.size), color = Fg, fontSize = 18.sp)
        // 0.6.54 (Perseus must-have): data pack status on Home (was only deep in Settings)
        val hctx = androidx.compose.ui.platform.LocalContext.current
        val packLines = remember { runCatching { MapTiles.Status.lines(MapTiles.Status.of(hctx)) }.getOrDefault(emptyList()) +
            listOf(java.io.File(hctx.getExternalFilesDir(null), PMTILES_NAME) to "Map extract", ValhallaEngine.tilesFile(hctx) to "Routing tiles").map { (f, n) ->
                if (f.exists()) OfflineArea.packStatus(f.length(), f.lastModified(), System.currentTimeMillis(), n).text else "$n · not on this phone" } }
        Column(Modifier.fillMaxWidth().testTag("home:packs"), verticalArrangement = Arrangement.spacedBy(2.dp)) { Text("Ready check", color = Fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)   // 0.6.54 (Skippy 4)
            ready.forEach { (ok, t) -> Text((if (ok) "✓ " else "✗ ") + t, color = if (ok) Color.LightGray else Color(0xFFFFB300), fontSize = 16.sp) }
            packLines.forEach { Text("• $it", color = Color.LightGray, fontSize = 16.sp) }
            DataLines139("home:packsChecked") }   // vc139 item 6: each data file checked against the signed list
        Text(HomeDense.FOOT, color = Color.Gray, fontSize = 16.sp)
    }
}

@Composable
fun ListScreen(rows: List<String>, footer: String? = null, extra: @Composable ColumnScope.() -> Unit = {}) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 12.dp + NavBar.HEIGHT), verticalArrangement = Arrangement.spacedBy(6.dp)) {   // 0.6.52 #6 compact
        rows.forEach { Text(it, color = Fg, fontSize = 18.sp) }
        extra()
        footer?.let { Text(it, color = Color.Gray, fontSize = 16.sp) }   // 0.6.28 Saxon: small footer
    }
}

@Composable
fun PresenceDialog(m: FeatureMenu, me: LatLon?, staffAlert: String?, capText: String = "", onSetCap: (Int) -> Unit = {}, latest: Report?, onSave: (Report) -> Unit, onDismiss: () -> Unit) {
    val label = staffLabelFor(m.cat)
    var head by remember { mutableStateOf("") }; var staff by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }
    // 0.6.13: bottom sheet at half height (pull up for more), never a near-fullscreen dialog over the map.
    var full by remember { mutableStateOf(false) }
    androidx.compose.ui.window.Popup(alignment = Alignment.BottomCenter, onDismissRequest = onDismiss, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
    val h = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * (if (full) 0.85f else 0.45f)).dp
    Column(Modifier.fillMaxWidth().height(h).background(Color(0xFF1A1F27), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).padding(horizontal = 14.dp)) {
        PullHandle({ full = true }, { if (full) full = false else onDismiss() })
        Row(verticalAlignment = Alignment.CenterVertically) { Text(m.title, color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text("Close") }
            TextButton(onClick = { onSave(Report(m.target, PRESENCE, "me", "A0", System.currentTimeMillis(), m.at,
                head.toIntOrNull(), staff.toIntOrNull(), label, note)) }) { Text("Save status") } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = NavBar.HEIGHT), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            staffAlert?.let { Text("STAFF ALERT · $it", color = Color(0xFFFF8A80), fontWeight = FontWeight.Black) }
            Text("Venue $capText — a starting point, not a wall", fontSize = 16.sp)
            var capIn by remember { mutableStateOf("") }
            Row(verticalAlignment = Alignment.CenterVertically) { OutlinedTextField(capIn, { capIn = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("Adjust cap (staff)") }, singleLine = true)
                TextButton({ capIn.toIntOrNull()?.let { onSetCap(it); capIn = "" } }) { Text("Set cap") } }
            Text("Who's present", fontWeight = FontWeight.Bold)
            Text("App phones nearby (auto): ${autoPhonesNear(m.at, me)} — this phone ${if (me == null) "(no GPS fix)" else ""} + mesh peers: 0 (mesh not connected yet)")
            Text("Latest status: ${presenceSummary(latest)}")
            var open by remember { mutableStateOf(true) }
            ExpandChip(open, "Report", { open = !open })
            if (open) {
            OutlinedTextField(head, { head = it.filter(Char::isDigit) }, label = { Text("Headcount (people here)") }, singleLine = true)
            OutlinedTextField(staff, { staff = it.filter(Char::isDigit) }, label = { Text(label) }, singleLine = true)
            OutlinedTextField(note, { note = it }, label = { Text("Notes (free text)") })
            }
        } } }
}

/** Drag handle: swipe up = expand, swipe down = shrink (tap = expand). >=48dp target. */
@Composable
fun PullHandle(onUp: () -> Unit, onDown: () -> Unit) {
    var dy by remember { mutableStateOf(0f) }
    Box(Modifier.fillMaxWidth().height(28.dp).clickable { onUp() }.pointerInput(Unit) {
        detectVerticalDragGestures(onDragStart = { dy = 0f }, onDragEnd = { if (dy < -20) onUp() else if (dy > 20) onDown() }) { _, d -> dy += d } },
        contentAlignment = Alignment.Center) {
        Box(Modifier.width(44.dp).height(5.dp).background(Color(0xFF8A8F98), RoundedCornerShape(3.dp))) }
}

/**
 * Clearly tappable expand/collapse chip: filled, high-contrast, >=48dp target.
 * Open = amber with ▼ and "Hide"; closed = cyan with ▶ and "Show". Shape + words carry state, not color alone.
 */
@Composable
fun ExpandChip(open: Boolean, label: String, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    // 0.6.55 (Da Vinci P2/P3): no big cyan/outlined pill. One neutral 48 dp title row: title left (16 sp), show/hide right.
    // vc119: pinned close last in the row while open (closes to the collapsed sheet, never ends navigation); title ellipsizes.
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onToggle).padding(start = 12.dp, end = if (open) 0.dp else 12.dp).testTag("sheetTitle:$label"),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Fg, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(SheetTitle.control(open), color = Color.LightGray, fontSize = 18.sp)
        if (open) SheetClose(label, Fg, Color(OVERLAY_SURF), onClose = onToggle)
    }
}

/** Labeled on/off switch (map layers control + People sheet). */
@Composable
fun FamilyLinesSwitch(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Family lines: ${if (on) "ON" else "OFF"}", color = Fg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Show lines to your family members", color = Color.LightGray, fontSize = 16.sp)
        }
        Switch(checked = on, onCheckedChange = onChange, colors = blueSwitch())
    }
}

@Composable
fun LegendSheet() {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = NavBar.HEIGHT), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // 0.6.27 Da Vinci #1: four avatars in a row, short label under each.
        Text("Family", color = Fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            LegendKey.familySamples().zip(LegendKey.FAMILY).forEach { (m, lbl) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) { Image(Icons.avatar(ctx, m.first, m.second).asImageBitmap(), lbl, Modifier.size(30.dp)); Text(lbl, color = Fg, fontSize = 16.sp) } } }
        Text(LegendKey.HEADER, color = Fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        DisasterIcons.ALL.chunked(2).forEach { row -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (n, ic) -> Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(painterResource(ic), n, Modifier.size(22.dp), tint = Color.White); Spacer(Modifier.width(6.dp)); Text(n, color = Fg, fontSize = 16.sp) } } } }
        Text("Badges", color = Fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        // 0.6.28 Da Vinci #6: each badge shown on a sample icon, top-right, as on the map.
        DisasterIcons.BADGES.forEach { (n, ic) -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp)) {
                Box(Modifier.size(28.dp).align(Alignment.BottomStart).border(2.dp, Color.White, androidx.compose.foundation.shape.CircleShape))   // 0.6.30 Da Vinci: neutral plain circle, not the trefoil
                androidx.compose.material3.Icon(painterResource(ic), n, Modifier.size(16.dp).align(Alignment.TopEnd).background(Color.Black, androidx.compose.foundation.shape.CircleShape), tint = Color.White) }
            Spacer(Modifier.width(6.dp)); Text(n, color = Fg, fontSize = 16.sp) } }
        Text("Badge on avatar = time home: green 12m = makes it in time · red ✕ = won't make it in time", color = Fg, fontSize = 16.sp)
        // 0.6.27 Da Vinci #3: route key (same colors as the map).
        Text("Routes and lines", color = Fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        LegendKey.ROUTES.forEach { l -> Row(verticalAlignment = Alignment.CenterVertically) {
            val c = Color(android.graphics.Color.parseColor(l.hex))
            androidx.compose.foundation.Canvas(Modifier.size(width = 28.dp, height = 10.dp)) { drawLine(c, androidx.compose.ui.geometry.Offset(0f, size.height / 2), androidx.compose.ui.geometry.Offset(size.width, size.height / 2), 5f,
                pathEffect = if (l.dashed) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 6f)) else null) }
            Spacer(Modifier.width(6.dp)); Text(l.label, color = Fg, fontSize = 16.sp) } }
        Text("Blue solid (white casing) = authority route · thin pink dots = to live location", color = Fg, fontSize = 16.sp)
        Text("Zoomed out: colored dots · zoomed in: icons. Only places within ${Us.dist(HotspotFilter.WALK_KM)} of a route are drawn.", color = Color.Gray, fontSize = 16.sp)
        Text("Authority: ${AuthLevel.entries.reversed().joinToString(" · ") { "${it.level} ${it.label}" }}", color = Fg, fontSize = 16.sp)
        Palette.P.forEach { (_, p) -> Row(verticalAlignment = Alignment.CenterVertically) {
            Image(Icons.pal(ctx, p).asImageBitmap(), null, Modifier.size(26.dp)); Text("  ${p.label}", color = Fg, fontSize = 16.sp) } }
    }
}

/** 0.6.14: pop-ups open as bottom sheets (never centered over the map). */
@Composable
fun VersionTag(mod: Modifier = Modifier) = Text(Declutter.version(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), color = Color(0x99FFFFFF),
    fontSize = 16.sp, softWrap = true, modifier = mod.padding(horizontal = 16.dp, vertical = 8.dp))   // 0.6.83 #1: in-flow only, wraps

/** 0.6.14 encyclopedia: true-black, body 20sp+, headings 26sp, no animation, single column, offline. */
@Composable
fun EncyclopediaScreen(book: Encyclopedia.Book?, id: String, onNav: (String) -> Unit, onClose: () -> Unit) {
    val off = Color(0xFFF2F2F2)
    androidx.activity.compose.BackHandler { if (id.isEmpty()) onClose() else onNav("") }
    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (id.isEmpty()) androidx.compose.ui.res.stringResource(R.string.enc_title) else book?.entry(id)?.title ?: id, color = off, fontSize = 26.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            OutlinedButton(if (id.isEmpty()) onClose else ({ onNav("") })) { Text(androidx.compose.ui.res.stringResource(if (id.isEmpty()) R.string.enc_close else R.string.enc_back), fontSize = 18.sp, color = off) } }
        if (book == null) { Text(androidx.compose.ui.res.stringResource(R.string.enc_missing), color = off, fontSize = 20.sp); return@Column }
        Text(book.disclaimer, color = Color(android.graphics.Color.parseColor(UiInk.DISCLAIMER)), fontSize = 20.sp, lineHeight = 26.sp)   // once per screen
        Text(book.callLine, color = Color(0xFFFF8A80), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (id.isEmpty()) book.entries.forEach { e ->
            Row(Modifier.fillMaxWidth().border(1.dp, Color(0xFF555555), RoundedCornerShape(10.dp)).clickable { onNav(e.id) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                IncidentType.values().firstOrNull { it.encId == e.id }?.icon?.let { ic -> androidx.compose.material3.Icon(painterResource(ic), null, Modifier.size(28.dp), tint = off); Spacer(Modifier.width(12.dp)) }
                Text(e.title + if (e.pending) " · " + androidx.compose.ui.res.stringResource(R.string.enc_pending) else "", color = off, fontSize = 22.sp) } }
        else book.entry(id)?.let { e ->
            e.note?.let { Text(it, color = off, fontSize = 20.sp, lineHeight = 26.sp) }
            if (e.pending) Text(book.pendingText, color = off, fontSize = 20.sp, lineHeight = 26.sp)
            e.steps.forEachIndexed { i, st ->
                Text(androidx.compose.ui.res.stringResource(R.string.enc_step, i + 1), color = Color(0xFFB0BEC5), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(st.text, color = off, fontSize = 20.sp, lineHeight = 27.sp)
                // 0.6.29 Da Vinci: standalone crosswind mark (wind lines, bold arrow at 90°) beside the crosswind escape step.
                if (st.text.contains("crosswind (sideways to the wind)")) androidx.compose.material3.Icon(painterResource(EscapeRule.MARK), EscapeRule.TEXT, Modifier.size(96.dp), tint = Color.Unspecified)
                // 0.6.25: Da Vinci encyclopedia-v8 entry #10 diagrams (chemical / radiation / wildfire), never rotated.
                Enc10Art.FOR_ENTRY[e.id]?.let { variants -> val labels = Enc10Art.load(LocalContext.current)
                    variants.forEach { v -> Enc10Art.DRAWABLES[v]?.let { ic ->
                        androidx.compose.material3.Icon(painterResource(ic), labels?.let { Enc10Art.caption(it, v) } ?: v, Modifier.fillMaxWidth().height(180.dp), tint = Color.Unspecified)
                        Text(labels?.let { Enc10Art.caption(it, v) } ?: v, color = Color(0xFFB0BEC5), fontSize = 16.sp, lineHeight = 22.sp) } } }
            }
            Text(androidx.compose.ui.res.stringResource(R.string.enc_sources), color = off, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            e.steps.map { it.source }.distinct().mapNotNull { book.sources[it] }.forEach { src ->
                Text("${src.org}: ${src.title}\n${src.url} (${src.retrieved})", color = Color(0xFFB0BEC5), fontSize = 18.sp, lineHeight = 24.sp) } }
        Text(androidx.compose.ui.res.stringResource(R.string.enc_reviewed, book.reviewedOn, book.contentVersion), color = Color(0xFF9E9E9E), fontSize = 16.sp)
    }
}

@Composable
fun BottomSheetPopup(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.ui.window.Popup(alignment = Alignment.BottomCenter, onDismissRequest = onDismiss, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        Column(Modifier.fillMaxWidth().heightIn(max = 460.dp).background(Color(0xFF1A1F27), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).navigationBarsPadding()
            .padding(horizontal = 14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PullHandle({}, onDismiss)
            Text(title, color = Fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            content(); Spacer(Modifier.height(8.dp)) } }
}

@Composable
fun TunSlider(label: String, v: Float, range: ClosedFloatingPointRange<Float>, onDone: (Float) -> Unit) {
    var x by remember(v) { mutableStateOf(v) }
    Column { Text(label, color = Fg, fontSize = 16.sp); Slider(x, { x = it }, valueRange = range, onValueChangeFinished = { onDone(x) }) }
}

/** Non-inline wrapper: compiles its content into a separate method (keeps App() under the JVM 64 KB method limit) and
 *  gives it its own recomposition scope, so clock/fix ticks recompose only the block that reads them. */
@Composable
fun Block(content: @Composable () -> Unit) = content()
@Composable
fun androidx.compose.foundation.layout.BoxScope.BlockIn(content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) = content()


/** 0.6.87 alt-routes v1.2 Route options: main first, then alternates in ETA order; list scrolls above the pinned Start (max 45% of screen). */
@Composable
fun RouteOptions(main: AltRoutes.Option, alts: List<AltRoutes.Alt>, load: AltRoutes.Load, onPick: (String) -> Unit, onRetry: () -> Unit, mode: TravelMode? = null) {
    // 0.6.89 #7: rows go straight into the preview's SnapRows (whole rows above the pinned Start); no inner scroll. Follows the theme (#5).
    val k = layersSkin(); val ink = Color(k.text); val ink2 = Color(k.sec); val blue = Color(AltLook119.argb(Fam119.current()))   // vc118 A-1: swatch = the map's alternate colour
    // 0.6.96 e4 T2: "Route options · [icon] On foot" (the mode these routes were costed for) and a 24dp icon on every row.
    Row(Modifier.testTag("alt:options").semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(if (mode != null) "Route options · " else "Route options", color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (mode != null) { ModeIcon(mode, 24f, tint = ink); Spacer(Modifier.width(4.dp)); Text(ModeIcon.words(mode), color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold) } }
    @Composable fun Row1(o: AltRoutes.Option, picked: Boolean, a: AltRoutes.Alt?) = Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .let { if (a != null && a.show == AltRoutes.Show.CHOOSABLE) it.clickable { onPick(o.id) } else it }.testTag("alt:row:${o.id}"), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(6.dp).heightIn(min = 44.dp).background(blue.copy(alpha = if (picked) 1f else AltLook119.look(Fam119.current()).opacity), RoundedCornerShape(3.dp)))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { if (mode != null) { ModeIcon(mode, 24f, tint = ink); Spacer(Modifier.width(6.dp)) }
            Text(Eta.fmt(o.min), color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("alt:dur:${o.id}")) }   // 0.6.95 e4: same Eta.fmt as the ETA chips ("2 h 4 min", not "124 min")
            Text(if (a?.restriction != null) "${a.line1} · ${a.line2}" else AltRoutes.detail(o), color = ink2, fontSize = 16.sp) }
        if (picked) Text("Picked", color = ink, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 12.dp))
        else if (a?.show == AltRoutes.Show.CHOOSABLE) OutlinedButton({ onPick(o.id) }, Modifier.heightIn(min = 48.dp).testTag("alt:pick:${o.id}"),
            border = androidx.compose.foundation.BorderStroke(1.dp, blue), colors = ButtonDefaults.outlinedButtonColors(contentColor = ink)) { Text("Pick", fontSize = 16.sp) } }
    Row1(main, true, null)
    alts.forEach { Row1(it.opt, false, it) }
    when (load) {
        AltRoutes.Load.LOADING -> Text("Finding other routes…", color = ink2, fontSize = 16.sp)
        AltRoutes.Load.FAILED -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(AltRoutes.FAILED, color = ink2, fontSize = 16.sp, modifier = Modifier.weight(1f))
            OutlinedButton(onRetry, Modifier.heightIn(min = 48.dp).testTag("alt:retry"), border = androidx.compose.foundation.BorderStroke(1.dp, blue), colors = ButtonDefaults.outlinedButtonColors(contentColor = ink)) { Text("Retry", fontSize = 16.sp) } }
        AltRoutes.Load.STOPS -> Text(AltRoutes.STOPS, color = ink2, fontSize = 16.sp)
        AltRoutes.Load.READY -> if (alts.isEmpty()) Text(AltRoutes.NONE, color = ink2, fontSize = 16.sp)
        AltRoutes.Load.OFF -> Unit }
}

/** 0.6.83 #4: route preview shown before guidance for every start point (GPS, history, address). Adaptive: wraps, min heights only.
 *  0.6.89 #7 (alt-routes v1.2): opaque theme sheet, up to 45% of the screen in portrait, whole rows snap above a pinned 56dp full-width #56B4E9 Start;
 *  Cancel is the 48dp ✕ in the header; truck profile line with a 48dp Edit. */
@Composable
fun RoutePreviewCard(label: String, r: RoadRoute?, busy: Boolean, err: Boolean, onStart: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier,
                     hzOn: Boolean = false, hzState: Hazmat.State = Hazmat.State.OFF, hzLines: List<String> = emptyList(), onHazmat: (() -> Unit)? = null,
                     altMain: AltRoutes.Option? = null, alts: List<AltRoutes.Alt> = emptyList(), altLoad: AltRoutes.Load = AltRoutes.Load.OFF,
                     onPickAlt: (String) -> Unit = {}, onAltRetry: () -> Unit = {}, profile: String? = null, onEditProfile: () -> Unit = {}) {
    val k = layersSkin(); val ink = Color(k.text); val ink2 = Color(k.sec)   // 0.6.89 #5: opaque, follows the theme (Light = white)
    val capDp = if (compactHeight()) null else androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * AltRoutes.SHEET_FRAC
    Column(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .padding(12.dp).background(Color(layersSkin().surf), RoundedCornerShape(16.dp)).then(if (capDp != null) Modifier.heightIn(max = capDp.dp) else Modifier)
        .padding(16.dp).testTag("nav:preview"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Route to $label", color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(Modifier.size(48.dp).clickable(onClick = onCancel).testTag("nav:previewCancel").semantics { contentDescription = "Cancel" }, contentAlignment = Alignment.Center) { Text("✕", color = ink, fontSize = 22.sp) } }
        SnapRows(Modifier.weight(1f, fill = false).testTag("nav:previewRows")) {
            Text(when { r != null -> "${Us.dist(r.km)} · ${r.min.toInt()} min"; err -> if (hzOn) Hazmat.NO_ROUTE else "No road route found"; busy -> "Finding route…"; else -> "Waiting for a start point…" },
                color = ink, fontSize = 18.sp)
            if (onHazmat != null) HazmatChip(hzOn, ink, onHazmat)   // 0.6.87 hazmat v1.1 placement: above Start, Semi only
            if (hzOn && !busy) HazmatLines(hzState, hzLines, ink, ink2)
            if (altMain != null && altLoad != AltRoutes.Load.OFF) RouteOptions(altMain, alts, altLoad, onPickAlt, onAltRetry, r?.mode)
            if (profile != null) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("alt:profile"), verticalAlignment = Alignment.CenterVertically) {
                Text(profile, color = ink2, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clickable(onClick = onEditProfile).padding(horizontal = 8.dp).testTag("alt:profileEdit"), contentAlignment = Alignment.Center) {
                    Text("Edit", color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) } } }
        Button(onStart, Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("nav:previewStart"), enabled = r != null,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF56B4E9), contentColor = Color(0xFF0B1F2A))) { Text("▶ Start", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }
}
