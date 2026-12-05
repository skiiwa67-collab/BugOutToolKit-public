package com.skiiwa.bugout

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

/**
 * 0.6.85: ONE GPS stream for the whole app (no route needed). Owners acquire/release it: the activity while started
 * (foreground + PiP) and LocationService while minimized (if the OS allows a foreground service). No owner = GPS off.
 * The interval follows GpsPolicy (mode + speed band + turns + nav); the 1 Hz-class listener moves the dot.
 */
object GpsHub {
    var mode by mutableStateOf(GpsMode.DEFAULT); private set
    /** Newest real fix (unshifted). */
    var fix by mutableStateOf<GpsFix?>(null); private set
    /** 0.6.97 vc112 (B): last fix accepted by FixHold = the shown dot / camera / stale / HOME distance. [fix] stays the raw stream. */
    var held by mutableStateOf<GpsFix?>(null); private set
    var bearing by mutableStateOf<Double?>(null); private set
    var gpsOn by mutableStateOf(false); private set
    /** Wall time GPS last (re)started this session (Finding you… / No GPS timing). */
    var startedAtMs by mutableStateOf(0L); private set
    /** True until the first fresh fix after a (re)start: the dot jumps to it (no glide). */
    var finding by mutableStateOf(true); private set
    var band by mutableStateOf(GpsBand.STOPPED); private set
    @Volatile var nav = false
    @Volatile var lowPower = false
    /** "fg", "pip", "bg" (minimized with the service) — trace column `state`. */
    @Volatile var appState = "fg"
    var lastProvider: String? = null; private set
    val reckoner = DeadReckoner()
    val motion = MotionGate()
    /** 0.6.87 turn-boost trigger (15 deg / 3 s above 2 m/s). */
    val turn = TurnDetector()
    /** Trace column mode_source: "user" once the user picked a mode in Settings, else "default". Nothing else changes the mode. */
    var modeSource = "default"; private set
    private val raw = java.util.concurrent.CopyOnWriteArrayList<(Location) -> Unit>()
    private val owners = mutableSetOf<String>()
    private var lm: LocationManager? = null
    private var appCtx: Context? = null
    var curInterval = 0L; private set
    private val main = Handler(Looper.getMainLooper())

    fun load(c: Context) { val p = c.getSharedPreferences("general", 0); mode = GpsMode.parse(p.getString(GpsMode.PREF, null)); modeSource = if (p.contains(GpsMode.PREF)) "user" else "default" }
    /** User choice only (Settings). Persists; nothing else ever calls this. */
    fun setMode(c: Context, m: GpsMode) { mode = m; modeSource = "user"; c.getSharedPreferences("general", 0).edit().putString(GpsMode.PREF, m.name).apply(); reRegister() }
    fun addRaw(l: (Location) -> Unit) { raw.add(l) }
    fun removeRaw(l: (Location) -> Unit) { raw.remove(l) }

    private fun hasLoc(c: Context) = ContextCompat.checkSelfPermission(c, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(c, android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun acquire(c: Context, owner: String) { main.post {
        appCtx = c.applicationContext; val was = owners.isNotEmpty(); owners.add(owner)
        if (!was || !gpsOn) start() } }
    fun release(owner: String) { main.post { owners.remove(owner); if (owners.isEmpty()) stop() } }
    fun owned(owner: String) = owners.contains(owner)

    private val listener = LocationListener { loc -> onLocation(loc) }

    @SuppressLint("MissingPermission")
    private fun start() {
        val c = appCtx ?: return
        if (!hasLoc(c)) return
        lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (!gpsOn) { startedAtMs = System.currentTimeMillis(); finding = true; reckoner.reset(); turn.reset() }
        gpsOn = true; curInterval = 0L; reRegister()
        fastFix()
        GpsTrace.start(c)
    }
    fun setTrace(c: Context, on: Boolean) { c.getSharedPreferences("general", 0).edit().putBoolean(GpsTrace.PREF, on).apply(); GpsTrace.enabled = on
        if (on && gpsOn) GpsTrace.start(c) else if (!on) GpsTrace.stop() }
    private fun stop() { runCatching { lm?.removeUpdates(listener) }; gpsOn = false; curInterval = 0L; GpsTrace.stop() }

    /** r3.1: immediate high-accuracy one-shot fix (foreground return / start). Also the 60 s backstop. */
    @SuppressLint("MissingPermission")
    fun fastFix() { val c = appCtx ?: return; if (!hasLoc(c)) return
        runCatching { currentFixTimed(c) { f -> if (f != null) main.post { offer(f, null, null, "oneshot") } } } }

    @SuppressLint("MissingPermission")
    private fun reRegister() { main.post {
        val m = lm ?: return@post; if (!gpsOn) return@post; val c = appCtx ?: return@post; if (!hasLoc(c)) return@post
        val want = GpsPolicy.intervalMs(mode, fix?.speedMps, reckoner.yawDegS, nav, lowPower, turn.turning)
        if (want == curInterval) return@post
        runCatching { m.removeUpdates(listener) }
        // 0.6.87: every request is high accuracy (turn boost = 1 s at high accuracy in every mode).
        fun req(p: String) { if (android.os.Build.VERSION.SDK_INT >= 31) m.requestLocationUpdates(p, android.location.LocationRequest.Builder(want)
                .setQuality(android.location.LocationRequest.QUALITY_HIGH_ACCURACY).setMinUpdateIntervalMillis(want).build(), ContextCompat.getMainExecutor(c), listener)
            else m.requestLocationUpdates(p, want, 0f, listener, Looper.getMainLooper()) }
        val ok = runCatching { req(LocationManager.GPS_PROVIDER) }.isSuccess
        // no GPS provider (or disabled): network keeps the dot alive at the same pace
        if (!ok || !m.isProviderEnabled(LocationManager.GPS_PROVIDER)) runCatching { req(LocationManager.NETWORK_PROVIDER) }
        curInterval = want
        BLog.i("BugOutGps") { "poll ${want}ms mode=${mode.name} band=${band.label} nav=$nav turn=${turn.turning} src=$modeSource" } } }

    private fun onLocation(loc: Location) {
        val f = loc.toFix()
        val brg = if (loc.hasBearing() && loc.hasSpeed() && loc.speed >= DeadReckoner.MIN_MPS) loc.bearing.toDouble() else null
        offer(f, brg, loc, loc.provider)
        raw.forEach { runCatching { it(loc) } }
    }
    private fun offer(f: GpsFix, brg: Double?, loc: Location?, provider: String?) {
        val old = fix
        if (old != null && f.timeMs < old.timeMs) return
        fix = f; lastProvider = provider; if (brg != null) bearing = brg
        val took = FixHold.take(held, f, provider == LocationManager.GPS_PROVIDER); if (took) held = f   // 0.6.97 vc112 (B): dot hold only; rate/rose inputs below unchanged
        if (BuildConfig.DEBUG) BLog.i(FixTrace.TAG) { FixTrace.line(f.accM, provider, took) }   // vc113: debug-only, no coordinates
        appCtx?.let { c -> AlertFixStore.note(c, f) }   // 0.6.92 R7: last fix for the background alert worker (stays on the phone)
        AlertCorridor.note(f)                            // 0.6.93 alert v1.2 §2: speed EMA for the route corridor (in-process only)
        if (brg == null && (f.speedMps ?: 0.0) < DeadReckoner.MIN_MPS) bearing = null
        reckoner.add(DeadReckoner.Fix(f.at.lat, f.at.lng, f.timeMs, f.speedMps, brg, f.accM))
        motion.update(f.speedMps, f.timeMs); turn.add(f.timeMs, brg, f.speedMps)
        band = GpsBand.of(f.speedMps)
        if (System.currentTimeMillis() - f.timeMs < 10_000) finding = false
        reRegister()
    }
    /** Re-evaluate the interval (nav / lowPower changed). */
    fun refresh() = reRegister()
    /** vc113 S3: a one-shot fix (permission grant / 60 s backstop) goes through the same hold, so the 5 Hz dot (displayAt -> held) and `me` agree.
     *  Touches only [held]: the raw [fix], poll rate and the rose / cluster feeds are unchanged. One-shots pass gps = false (no speed gate). */
    fun oneShot(f: GpsFix): Boolean { val h = held
        if (h != null && f.timeMs < h.timeMs) return false
        val took = FixHold.take(h, f, false); if (took) held = f
        if (BuildConfig.DEBUG) BLog.i(FixTrace.TAG) { FixTrace.line(f.accM, null, took, oneShot = true) }
        return took }
    fun ageMs(now: Long = System.currentTimeMillis()) = fix?.let { now - it.timeMs }
    /** Dot/arrow shown position: dead-reckoned between fixes (display only). */
    fun displayAt(now: Long = System.currentTimeMillis()): LatLon? = held?.let { h -> if (h === fix) reckoner.predict(now)?.let { LatLon(it.first, it.second) } else h.at }   // vc112 (B): held fix = no drift
}

/** r3/r3.1: foreground location service so GPS stays on while minimized or in PiP. Swiped away = stops. */
class LocationService : Service() {
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { GpsHub.release(OWNER); stopSelf(); return START_NOT_STICKY }
        val ok = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(NOTE_ID, note(), android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            else startForeground(NOTE_ID, note()) }.isSuccess
        if (!ok) { stopSelf(); return START_NOT_STICKY }   // OS denied: fallback (GPS stops when the app leaves the foreground)
        GpsHub.acquire(this, OWNER); running = true
        return START_NOT_STICKY
    }
    override fun onTaskRemoved(rootIntent: Intent?) { GpsHub.release(OWNER); stopSelf() }
    override fun onDestroy() { running = false; GpsHub.release(OWNER); super.onDestroy() }
    private fun note(): Notification {
        LocationChannel.ensure(this, CHANNEL)   // channel lives in AppAlerts.kt (V0620: one notification gate file)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, LocationService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val text = "Keeping your position up to date" + if (GpsHub.mode == GpsMode.SAVER) " · Battery Saver" else ""
        fun b() = (if (android.os.Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this))
            .setSmallIcon(R.drawable.ic_map_my_pin).setOngoing(true).setOnlyAlertOnce(true)
        val pub = b().setContentTitle("Location on").build()
        return b().setContentTitle("BugOutToolKit is using your location").setContentText(text).setContentIntent(open)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(pub)
            .addAction(Notification.Action.Builder(null, "Stop location", stop).build()).build()
    }
    companion object {
        const val OWNER = "service"; const val CHANNEL = "location"; const val NOTE_ID = 4851; const val ACTION_STOP = "com.skiiwa.bugout.STOP_LOCATION"
        @Volatile var running = false
        /** Started from the foreground (allowed). Returns false when the OS refuses; caller falls back. */
        fun start(c: Context): Boolean = runCatching { ContextCompat.startForegroundService(c, Intent(c, LocationService::class.java)) }.isSuccess
        fun stop(c: Context) { runCatching { c.stopService(Intent(c, LocationService::class.java)) } }
    }
}

/** Debug-only 1 Hz GPS trace CSV for tinkabot's harness. Private app storage only (filesDir/gps-traces). */
object GpsTrace {
    const val PREF = "gpsTrace"
    @Volatile var enabled = true
    private var w: java.io.BufferedWriter? = null
    private var t0 = 0L
    private var lastFixT = 0L
    private val h = Handler(Looper.getMainLooper())
    private val tick = object : Runnable { override fun run() { write(); h.postDelayed(this, 1000) } }
    fun start(c: Context) { if (!BuildConfig.DEBUG || w != null) return
        enabled = c.getSharedPreferences("general", 0).getBoolean(PREF, true); if (!enabled) return
        runCatching { val dir = java.io.File(c.filesDir, "gps-traces").apply { mkdirs() }
            val name = "trace-" + java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date()) + ".csv"
            w = java.io.File(dir, name).bufferedWriter().also { it.write(GpsTraceFormat.HEADER); it.newLine() }
            t0 = System.currentTimeMillis(); h.post(tick) } }
    fun stop() { h.removeCallbacks(tick); runCatching { w?.flush(); w?.close() }; w = null }
    private fun write() { val out = w ?: return; val now = System.currentTimeMillis(); val f = GpsHub.fix
        val fresh = f != null && f.timeMs > lastFixT; if (f != null) lastFixT = maxOf(lastFixT, f.timeMs)
        runCatching { out.write(GpsTraceFormat.row((now - t0) / 1000, f?.at?.lat, f?.at?.lng, f?.speedMps, f?.accM, fresh, GpsHub.appState, GpsHub.nav,
            GpsHub.bearing, f?.let { now - it.timeMs }, GpsHub.lastProvider, GpsHub.band, GpsHub.gpsOn, GpsHub.mode, GpsHub.curInterval, GpsHub.modeSource)); out.newLine(); out.flush() } }
}
