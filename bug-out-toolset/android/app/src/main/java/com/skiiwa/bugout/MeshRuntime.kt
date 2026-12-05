package com.skiiwa.bugout

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager
import com.skiiwa.bugout.mesh.*

/** 0.6.33 mesh slice 1 runtime. Mesh is OFF by default (prefs "mesh"). Turning it on asks for the Bluetooth runtime
 *  permissions from the Settings switch; nothing is granted any other way. Settings warn, never clamp. */
object MeshPrefs {
    /** 0.6.35: mesh.lora.enabled (default OFF) lives in LoraSettings; persisted here. */
    var loraEnabled: Boolean get() = LoraSettings.enabled; set(v) { LoraSettings.enabled = v }
    /** 0.6.43 escape hatch: show smart-home clutter, power stations, robots, VR on the map + device list. Off by default; warns. */
    var showAllDevices = false
    var enabled = false; var diagnostics = BuildConfig.DEBUG; var animate = true; var dimLowBattery = true; var outageDebounceSec = 10
    val warnings: Map<String, String> get() = buildMap {
        if (showAllDevices) put("mesh.showAllDevices", DevClassify.SHOW_ALL_WARN)
        if (enabled) put("mesh.enabled", "Experimental: uses Bluetooth in the background and extra battery.")
        if (loraEnabled) put("mesh.lora.enabled", "LoRa on: uses the attached radio and its battery.")
        if (outageDebounceSec < 3) put("mesh.outageDebounce", "Under 3 s: short blips will show the pop-up.")
        if (outageDebounceSec > 120) put("mesh.outageDebounce", "Over 2 min: you may not learn data is stuck for a while.") }
    fun load(c: Context) { val p = c.getSharedPreferences("mesh", 0); enabled = p.getBoolean("enabled", false); diagnostics = p.getBoolean("diagnostics", BuildConfig.DEBUG)
        animate = p.getBoolean("animate", true); dimLowBattery = p.getBoolean("dim", true); outageDebounceSec = p.getInt("outageDebounceSec", 10)
        loraEnabled = p.getBoolean("loraEnabled", false); showAllDevices = p.getBoolean("showAllDevices", false) }
    fun save(c: Context) { c.getSharedPreferences("mesh", 0).edit().putBoolean("enabled", enabled).putBoolean("diagnostics", diagnostics)
        .putBoolean("animate", animate).putBoolean("dim", dimLowBattery).putInt("outageDebounceSec", outageDebounceSec).putBoolean("loraEnabled", loraEnabled).putBoolean("showAllDevices", showAllDevices).apply() }
}

object MeshRuntime {
    var node: Node? = null; private set
    var ble: BleAdapter? = null; private set
    /** 0.6.74: Wi-Fi Direct discovery radio (discovery only; kept out of the node's send chain until it has a data link). */
    var wifi: WifiDirectRadio? = null; private set
    val outage = MeshOutageNotice()
    var drill = false
    /** No LoRa driver ships yet, so no radio is ever attached; LoRa lane and toggle stay hidden until one is. */
    val lora = LoraAdapter()
    val loraAttached get() = lora.attached
    /** 0.6.74: mesh runs whenever Mesh is on. Each radio starts on its own when its permission and switch allow it, so Wi-Fi
     *  discovery no longer waits on Bluetooth permission (and vice versa). Called at app start too (MainActivity). */
    @Synchronized fun sync(ctx: Context) {
        val c = ctx.applicationContext
        if (MeshPrefs.enabled) {
            if (node == null) { val stats = RadioStats(TransportId.BLE)
                val n = Node("me", null, adapterFactory = { nd -> listOf(BleAdapter(c, stats) { r, f, t -> nd.onFrame(r, f, t) }.also { ble = it }) })
                n.stats["BLE"] = stats; node = n }
            ble?.let { b -> if (BleAdapter.hasPermissions(c)) b.start() else b.stop() }
            val w = wifi ?: WifiDirectRadio(c).also { wifi = it }
            if (w.isAvailable()) w.start() else w.stop()
        } else { ble?.stop(); ble = null; node = null; wifi?.stop(); wifi = null }
        ble?.refreshPermission(); wifi?.refreshPermission()
    }
    /** Every runtime permission Mesh uses on this phone (Bluetooth + Wi-Fi Direct), asked together when Mesh is turned on. */
    fun permissions(): Array<String> = (BleAdapter.permissions() + WifiDirectRadio.permissions()).distinct().toTypedArray()
    fun hasAllPermissions(c: Context) = permissions().all { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** 0.6.74 peers/status screen: one row per transport, plain words. */
    data class TransportStatus(val label: String, val on: Boolean, val discovering: Boolean, val peers: Int, val problems: List<String>)
    data class PeerRow(val name: String, val transport: String, val bugout: Boolean, val lastSeenMs: Long?)
    fun bleProblems(c: Context): List<String> = buildList {
        if (!c.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) { add("This phone has no Bluetooth LE."); return@buildList }
        if (!BleAdapter.hasPermissions(c)) add("Bluetooth permission is off, so Bluetooth can't find phones. Turn Mesh off and on to be asked again, or allow \"Nearby devices\" in Android Settings > Apps > BugOutToolKit > Permissions.")
        else if (ble?.isAvailable() != true) add("Bluetooth is off. Turn Bluetooth on to find phones over Bluetooth.")
        ble?.lastError?.takeIf { it.isNotBlank() }?.let { add("Bluetooth: $it") } }
    fun status(c: Context): List<TransportStatus> {
        if (!MeshPrefs.enabled) return listOf(TransportStatus("Bluetooth", false, false, 0, listOf("Mesh is off.")), TransportStatus("Wi-Fi Direct", false, false, 0, listOf("Mesh is off.")))
        val b = ble; val w = wifi
        val bt = TransportStatus("Bluetooth", b?.isAvailable() == true, b?.stats?.isScanning == true, b?.peersVisible()?.size ?: 0, bleProblems(c))
        val wp = (w?.problems() ?: WifiDirectRadio.problems(false, false, false, false, android.os.Build.VERSION.SDK_INT)) +
            listOfNotNull(w?.lastError?.takeIf { it.isNotBlank() && w.isAvailable() }?.let { "Wi-Fi: $it" })
        val wf = TransportStatus("Wi-Fi Direct", w?.isAvailable() == true && w.started, w?.stats?.isScanning == true, w?.peersVisible()?.size ?: 0, wp)
        return listOf(bt, wf) }
    fun peers(): List<PeerRow> = (ble?.peersVisible().orEmpty().map { PeerRow("BugOutToolKit phone " + it.takeLast(5), "Bluetooth", true, ble?.stats?.lastPeerSeenMs) } +
        wifi?.peerList().orEmpty().map { PeerRow(it.name, "Wi-Fi Direct", it.bugout, it.lastSeenMs) })
    /** 0.6.77 #3: hand a family text to the real radios. Returns how many peers the frame went to (0 = not sent: no node,
     *  no peer in reach, or a radio write failed). Only a non-zero result may mark a message "relayed". */
    @Synchronized fun sendFamilyText(text: String, now: Long = System.currentTimeMillis()): Int {
        // 0.6.78 P0: mesh frames reach EVERY nearby BugOut phone. No family key exists yet, so refuse before any radio write.
        val seal = FamilyMeshKey.sealer ?: return MeshSend.NO_KEY
        val n = node ?: return 0
        val peers = n.adapters.values.filter { it.isAvailable() }.sumOf { it.peersVisible().size }
        if (peers == 0) return 0
        val e = runCatching { make(n.key, MsgType.FAMILY_TEXT, seal(text.toByteArray()), "", now / 1000, enc = 1) }.getOrNull() ?: return 0
        return if (runCatching { n.send(e) }.getOrDefault(false)) peers else 0
    }
    fun anyRadioUp(): Boolean = node?.adapters?.values?.any { it.isAvailable() && it.peersVisible().isNotEmpty() } == true

    private fun gms(c: Context) = runCatching { c.packageManager.getPackageInfo("com.google.android.gms", 0); true }.getOrDefault(false)

    /** One 1 Hz sample of every lane (Da Vinci SPEC §5). Nothing is invented: unmeasured values stay null. */
    fun sample(ctx: Context, now: Long = System.currentTimeMillis()): DiagSample {
        val pm = ctx.packageManager; val n = node; val bleA = ble
        val bm = ctx.getSystemService(BatteryManager::class.java); val pw = ctx.getSystemService(PowerManager::class.java)
        val batt = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        val mode = when { n?.mode == "griddown" -> PowerMode.GRIDDOWN; pw?.isPowerSaveMode == true || n?.mode == "saver" -> PowerMode.SAVER; else -> PowerMode.NORMAL }
        fun lane(id: TransportId, supported: Boolean, available: Boolean, reason: String?, s: RadioStats?, peers: Int, maxPayload: Int?, link: LinkType,
                 perm: PermState = s?.permission ?: PermState.NOT_NEEDED, extra: (RadioDiagSnapshot) -> RadioDiagSnapshot = { it }): RadioDiagSnapshot =
            extra(Diag.lane(id, supported, available, reason, s, peers, maxPayload, link, now, perm))   // 0.6.35: pure builder in :mesh
        val bleSupported = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val bleStats = n?.stats?.get("BLE")
        val blePerm = if (BleAdapter.hasPermissions(ctx)) PermState.GRANTED else PermState.DENIED
        val bleReason = when { !bleSupported -> "not on this phone"; !MeshPrefs.enabled -> "Mesh is off (Settings › Mesh › Radios)"; blePerm == PermState.DENIED -> "Bluetooth permission not granted"
            bleA?.isAvailable() != true -> "Bluetooth is off"; else -> null }
        val bleLane = lane(TransportId.BLE, bleSupported, bleReason == null, bleReason, bleStats, bleA?.peersVisible()?.size ?: 0, if (bleA != null) bleA.maxPayload else 512, LinkType.GATT, blePerm)
        val g = gms(ctx)
        val nearby = lane(TransportId.NEARBY, g, false, if (!g) "needs Google Play services" else "no Nearby adapter in this build yet", null, 0, null, LinkType.NONE) { it.copy(gmsAvailable = g) }
        val aware = pm.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)
        val awareLane = lane(TransportId.WIFI_AWARE, aware, false, if (!aware) "not on this phone" else "no Wi-Fi Aware adapter in this build yet", null, 0, null, LinkType.NONE) {
            it.copy(wifiMode = WifiMode.NONE) }
        val direct = pm.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)   // 0.6.35: Wi-Fi Direct lane; 0.6.74: real discovery
        val w = wifi; val wPerm = if (WifiDirectRadio.hasPermissions(ctx)) PermState.GRANTED else PermState.DENIED
        val wReason = when { !direct -> "not on this phone"; !MeshPrefs.enabled -> "Mesh is off (Settings › Mesh › Radios)"; wPerm == PermState.DENIED -> "Wi-Fi permission not granted"
            w?.wifiOn() != true -> "Wi-Fi is off"; else -> null }
        val directLane = lane(TransportId.WIFI_DIRECT, direct, wReason == null, wReason, w?.stats, w?.peersVisible()?.size ?: 0, null, LinkType.NONE, wPerm) {
            it.copy(wifiMode = if (wReason == null) WifiMode.DIRECT else WifiMode.NONE) }
        val loraLane = lane(TransportId.LORA, lora.attached, false, lora.reason, null, 0, null, LinkType.LORA)
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val cellUp = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true }.getOrDefault(false)
        val cellSupported = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        // 0.6.34: on Wi-Fi with a SIM ready, cell is standing by (not "Off"). SIM state needs no permission.
        val simReady = runCatching { ctx.getSystemService(android.telephony.TelephonyManager::class.java)?.simState == android.telephony.TelephonyManager.SIM_STATE_READY }.getOrDefault(false)
        val cellStandby = cellSupported && !cellUp && simReady
        val cellLane = lane(TransportId.CELL, cellSupported, cellUp, if (!cellSupported) "not on this phone" else if (cellStandby) "standing by · phone is using Wi-Fi now" else if (!cellUp) "no cellular data right now" else null,
            n?.stats?.get("CELL"), if (cellUp) 1 else 0, null, LinkType.NONE).let { if (cellStandby) it.copy(state = RadioState.STANDBY) else it }
        val nfcSupported = pm.hasSystemFeature(PackageManager.FEATURE_NFC)
        val nfc = lane(TransportId.NFC, nfcSupported, false, if (nfcSupported) "tap-to-pair only · not a mesh radio" else "not on this phone", null, 0, null, LinkType.NONE)
        return DiagSample(now, mode, batt, Diag.queueByPriority(n), n?.lastSosDeliveredMs, n?.lastSosHops,
            n?.lastSosVia?.let { v -> TransportId.entries.firstOrNull { it.name == v } }, loraAttached = loraAttached,
            lanes = Diag.adapterLanes(mapOf(AdapterKind.BLE to bleLane, AdapterKind.NEARBY to nearby, AdapterKind.WIFI_AWARE to awareLane,
                AdapterKind.WIFI_DIRECT to directLane, AdapterKind.LORA to loraLane), loraAttached, now) + listOf(cellLane, nfc))
    }
}
