package com.skiiwa.bugout.mesh

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.concurrent.ConcurrentHashMap

/** 0.6.74 Wi-Fi Direct discovery (standard WifiP2pManager, no extra libraries). Finds nearby Wi-Fi Direct phones and
 *  advertises a "_bugout._tcp" DNS-SD service so other BugOut phones are tagged as BugOut. DISCOVERY ONLY: there is no
 *  Wi-Fi data link yet, so [send] always returns false and this radio is kept out of the mesh node's send chain.
 *  Every call is gated on the runtime permission the app asks for only when the user turns mesh on. */
@SuppressLint("MissingPermission")
class WifiDirectRadio(private val ctx: Context, val stats: RadioStats = RadioStats(TransportId.WIFI_DIRECT)) : RadioAdapter {
    data class Peer(val address: String, val name: String, val bugout: Boolean, val lastSeenMs: Long)
    override val name = "WIFI_DIRECT"; override val cost = 3.0; override val maxPayload = 4096
    private val peers = ConcurrentHashMap<String, Peer>()
    private val bugoutAddrs: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val mgr: WifiP2pManager? = ctx.getSystemService(WifiP2pManager::class.java)
    private var ch: WifiP2pManager.Channel? = null
    private val main = Handler(Looper.getMainLooper())
    @Volatile var started = false; private set
    @Volatile var lastError = ""; private set

    companion object {
        /** vc137 (ArtPad: a TCL Roku TV listed as a phone): count only BugOutToolKit peers. A peer counts when its BTK service record was
         *  seen ([bugout]) or, before the record arrives, when its WPS primary device type is a phone (category 10, "10-0050F204-x").
         *  vc139 Sentinel L1 / Skippy P3-1: DISPLAY-ONLY. This decides what the peer list shows and counts; it is spoofable (anyone can
         *  advertise a BTK record or a phone device type) and must never feed trust, pairing, keys or any accept decision. */
        fun btkPeer(primaryDeviceType: String?, bugout: Boolean): Boolean = bugout || (primaryDeviceType?.trim()?.startsWith("10-") == true)
        /** 0.6.75 (Skippy M2): set while navigating so the 30 s re-discovery scan never runs on the road. */
        @Volatile @JvmStatic var pauseDiscovery = false
        const val SERVICE_TYPE = "_bugout._tcp"; const val INSTANCE = "BugOut"
        const val PEER_TTL_MS = 120_000L; const val REDISCOVER_MS = 30_000L
        /** API 33+: NEARBY_WIFI_DEVICES. API 26-32: Wi-Fi Direct discovery needs fine location. */
        fun permissions(sdk: Int = Build.VERSION.SDK_INT): Array<String> =
            if (sdk >= 33) arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        fun hasPermissions(ctx: Context) = permissions().all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        /** Plain-language problems, worst first. Empty = ready. Warn, never block. */
        fun problems(supported: Boolean, permOk: Boolean, wifiOn: Boolean, locationOn: Boolean, sdk: Int): List<String> = buildList {
            if (!supported) { add("This phone has no Wi-Fi Direct."); return@buildList }
            if (!permOk) add(if (sdk >= 33) "Nearby devices permission is off, so Wi-Fi can't look for phones. Turn Mesh off and on to be asked again, or allow it in Android Settings > Apps > BugOut > Permissions."
                else "Location permission is off, so Wi-Fi can't look for phones (Android 12 needs it for Wi-Fi Direct). Allow it in Android Settings > Apps > BugOut > Permissions.")
            if (!wifiOn) add("Wi-Fi is off. Turn Wi-Fi on (you don't need to join a network) to find phones over Wi-Fi.")
            if (sdk < 33 && !locationOn) add("Location is off. Android 12 needs Location on for Wi-Fi Direct to find phones.") }
        fun failText(reason: Int) = when (reason) { WifiP2pManager.P2P_UNSUPPORTED -> "Wi-Fi Direct not supported"; WifiP2pManager.BUSY -> "Wi-Fi is busy, retrying"
            WifiP2pManager.NO_SERVICE_REQUESTS -> "no service request"; else -> "Wi-Fi Direct error ($reason)" }
    }

    val supported: Boolean get() = mgr != null && ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)
    fun wifiOn() = runCatching { ctx.getSystemService(WifiManager::class.java)?.isWifiEnabled == true }.getOrDefault(false)
    fun locationOn() = runCatching { val lm = ctx.getSystemService(LocationManager::class.java)
        if (Build.VERSION.SDK_INT >= 28) lm?.isLocationEnabled == true else lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true }.getOrDefault(false)
    fun problems() = problems(supported, hasPermissions(ctx), wifiOn(), locationOn(), Build.VERSION.SDK_INT)
    override fun isAvailable() = supported && hasPermissions(ctx) && wifiOn()
    private fun prune() { val now = System.currentTimeMillis(); peers.entries.removeIf { now - it.value.lastSeenMs > PEER_TTL_MS } }
    override fun peersVisible(): List<String> { prune(); return if (isAvailable()) peers.keys.toList() else emptyList() }
    fun peerList(): List<Peer> { prune(); return if (isAvailable()) peers.values.sortedWith(compareBy({ !it.bugout }, { it.name })) else emptyList() }
    /** No Wi-Fi data link in this build: never claims a delivery. */
    override fun send(frame: ByteArray, peer: String) = false
    /** No Wi-Fi data link yet. When one lands it must pass the same caps as BLE (Sentinel P0-1): oversize frames are dropped here. */
    override fun onReceive(frame: ByteArray, now: Long) { if (frame.size > FrameCaps.MAX_FRAME) { stats.drop(DropReason.OTHER); return } }
    fun refreshPermission() { val miss = permissions().firstOrNull { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        stats.permission = if (miss == null) PermState.GRANTED else PermState.DENIED; stats.missingPermission = miss?.substringAfterLast('.') }

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { when (i.action) {
            WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> requestPeers()
            WifiP2pManager.WIFI_P2P_DISCOVERY_CHANGED_ACTION ->
                stats.isScanning = i.getIntExtra(WifiP2pManager.EXTRA_DISCOVERY_STATE, 0) == WifiP2pManager.WIFI_P2P_DISCOVERY_STARTED
            WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION ->
                if (i.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, 0) != WifiP2pManager.WIFI_P2P_STATE_ENABLED) { stats.isScanning = false; peers.clear() } } }
    }
    private fun requestPeers() { val c = ch ?: return; runCatching { mgr?.requestPeers(c) { list -> val now = System.currentTimeMillis()
        list?.deviceList?.filter { d -> btkPeer(d.primaryDeviceType, d.deviceAddress in bugoutAddrs) }?.forEach { d -> peers[d.deviceAddress] = Peer(   // vc137: BTK peers only (no TVs / printers)
            d.deviceAddress, d.deviceName?.takeIf { it.isNotBlank() } ?: "Wi-Fi Direct device", d.deviceAddress in bugoutAddrs, now) }
        if (list?.deviceList?.any { btkPeer(it.primaryDeviceType, it.deviceAddress in bugoutAddrs) } == true) stats.lastPeerSeenMs = now } } }
    private fun listener(what: String, ok: () -> Unit = {}) = object : WifiP2pManager.ActionListener {
        override fun onSuccess() = ok()
        override fun onFailure(reason: Int) { lastError = "$what: ${failText(reason)}"; stats.error(lastError); if (what == "discover") stats.isScanning = false } }
    private fun discover() { val c = ch ?: return
        runCatching { mgr?.discoverPeers(c, listener("discover") { stats.isScanning = true }) }
        runCatching { mgr?.discoverServices(c, listener("services")) } }
    private val loop = object : Runnable { override fun run() { if (!started) return; if (isAvailable() && !pauseDiscovery) discover(); main.postDelayed(this, REDISCOVER_MS) } }

    fun start(): Boolean {
        if (started) return true
        if (!isAvailable()) { lastError = problems().firstOrNull() ?: "Wi-Fi Direct unavailable"; return false }
        val m = mgr ?: return false
        val c = m.initialize(ctx, Looper.getMainLooper()) { stats.isScanning = false } ?: run { lastError = "Wi-Fi Direct did not start"; return false }
        ch = c
        val f = IntentFilter().apply { addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION); addAction(WifiP2pManager.WIFI_P2P_DISCOVERY_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION) }
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(rx, f, Context.RECEIVER_NOT_EXPORTED) else ctx.registerReceiver(rx, f)
        runCatching {
            m.setDnsSdResponseListeners(c, { _, type, dev -> if (type?.startsWith(SERVICE_TYPE) == true && dev != null) { bugoutAddrs += dev.deviceAddress
                peers[dev.deviceAddress] = Peer(dev.deviceAddress, dev.deviceName?.takeIf { it.isNotBlank() } ?: "BugOut phone", true, System.currentTimeMillis()) } }, null)
            m.addLocalService(c, WifiP2pDnsSdServiceInfo.newInstance(INSTANCE, SERVICE_TYPE, mapOf("v" to "1")), listener("advertise"))
            m.addServiceRequest(c, WifiP2pDnsSdServiceRequest.newInstance(), listener("service request")) }
        started = true; if (!pauseDiscovery) discover(); main.postDelayed(loop, REDISCOVER_MS); return true
    }
    fun stop() {
        if (!started) return; started = false; stats.isScanning = false; main.removeCallbacks(loop)
        val c = ch; val m = mgr
        if (c != null && m != null) { runCatching { m.stopPeerDiscovery(c, null) }; runCatching { m.clearLocalServices(c, null) }; runCatching { m.clearServiceRequests(c, null) } }
        runCatching { ctx.unregisterReceiver(rx) }
        if (Build.VERSION.SDK_INT >= 27) runCatching { c?.close() }
        ch = null; peers.clear()
    }
}
