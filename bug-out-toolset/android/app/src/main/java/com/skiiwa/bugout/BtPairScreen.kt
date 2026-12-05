package com.skiiwa.bugout

import android.annotation.SuppressLint
import androidx.compose.ui.platform.testTag
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.ParcelUuid
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.skiiwa.bugout.mesh.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/* 0.6.36 "Bluetooth pair & test": discoverable, classic scan, createBond, send a tiny test file and the app itself
 * through the system Bluetooth share (classic OBEX/OPP; never BLE). RFCOMM receiver + ack for phones that run BugOutToolKit.
 * Permissions are asked only when the user taps. Every step goes to PairLog (shown in Radio diagnostics). */

private val PBg = Color(0xFF000000); private val PFg = Color(0xFFF2F2F2); private val PSub = Color(0xFF8A8A8A)
private val PCyan = Color(0xFF56B4E9); private val PAmber = Color(0xFFE69F00); private val PGreen = Color(0xFF009E73); private val PRed = Color(0xFFD55E00)
private val pct = SimpleDateFormat("h:mm:ss a", Locale.US).apply { timeZone = TimeZone.getTimeZone("America/Chicago") }

/** 0.6.37: app-scoped controller. The bond/discovery receiver and the RFCOMM server live here (registered once on the
 *  application context), NOT in the composable, so they keep listening while the system pairing / discoverable / share
 *  dialogs pause the screen. [rev] bumps on every change so Compose redraws; [target] survives recomposition. */
object BtPair {
    val model = PairTestModel()
    var open by mutableStateOf(false)
    var rev by mutableIntStateOf(0); private set
    var target by mutableStateOf<String?>(null)
    @Volatile private var receiver: BroadcastReceiver? = null
    /** 0.6.38 setting: right after BOND_BONDED, auto-start the OBEX app send (Razr drops a bond ~2 s after pairing if no profile connects). */
    // 0.6.54: default OFF (safe default: nothing is sent unless the user turns this on or taps Send).
    var autoSendOnBond by mutableStateOf(false)
    var lastFailure by mutableStateOf<String?>(null)
    /** 0.6.54: address just bonded while auto-send is off; the screen offers "Send now" (warn, don't block). */
    var sendNowPrompt by mutableStateOf<String?>(null)
    /** 0.6.40 mesh map: last time each address was heard (discovery hit, bond change, link up). */
    val lastSeen = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** 0.6.41: BluetoothClass major device class per address (from discovery EXTRA_CLASS or the bonded device). */
    val majorClass = java.util.concurrent.ConcurrentHashMap<String, Int>()
    /** 0.6.42: service UUIDs seen (for name AND UUID matching), pairing code from ACTION_PAIRING_REQUEST, local nicknames per MAC. */
    val uuids = java.util.concurrent.ConcurrentHashMap<String, List<String>>()
    var pairCode by mutableStateOf<Pair<String, String>?>(null)
    fun nick(c: Context, mac: String): String? = c.getSharedPreferences("nick", 0).getString(mac, null)
    fun setNick(c: Context, mac: String, v: String?) { c.getSharedPreferences("nick", 0).edit().apply { if (v.isNullOrBlank()) remove(mac) else putString(mac, v.trim().take(40)) }.apply(); bump() }
    /** Set by the open pair screen (needs an Activity to start the share). */
    @Volatile var onBonded: ((String) -> Unit)? = null
    fun bondName(st: Int) = when (st) { BluetoothDevice.BOND_NONE -> "NONE"; BluetoothDevice.BOND_BONDING -> "BONDING"; BluetoothDevice.BOND_BONDED -> "BONDED"; else -> "?($st)" }
    fun bump() { android.os.Handler(android.os.Looper.getMainLooper()).post { rev++ } }

    @SuppressLint("MissingPermission")
    fun start(app: Context) {
        Transfers.init(app)
        if (receiver == null) {
            val rx = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) {
                val d: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    else @Suppress("DEPRECATION") i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                when (i.action) {
                    BluetoothDevice.ACTION_FOUND -> if (d != null) { lastSeen[d.address] = System.currentTimeMillis()
                        i.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt().takeIf { it > -127 }?.let { noteRssi(d.address, it) }
                        (if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(BluetoothDevice.EXTRA_CLASS, android.bluetooth.BluetoothClass::class.java)
                            else @Suppress("DEPRECATION") i.getParcelableExtra(BluetoothDevice.EXTRA_CLASS))?.let { majorClass[d.address] = it.majorDeviceClass }
                        val uuids = runCatching { d.uuids?.map(ParcelUuid::toString) }.getOrNull().orEmpty()
                        if (uuids.isNotEmpty()) BtPair.uuids[d.address] = uuids
                        val name = runCatching { d.name }.getOrNull() ?: i.getStringExtra(BluetoothDevice.EXTRA_NAME)
                        model.found(d.address, name, runCatching { d.bondState }.getOrNull() == BluetoothDevice.BOND_BONDED,
                            runCatching { d.type }.getOrNull() == BluetoothDevice.DEVICE_TYPE_LE, uuids,
                            i.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt().takeIf { it != Short.MIN_VALUE.toInt() }) }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> model.scanFinished()
                    BluetoothDevice.ACTION_PAIRING_REQUEST -> if (d != null) { val k = i.getIntExtra(BluetoothDevice.EXTRA_PAIRING_KEY, -1)
                        if (k >= 0) { pairCode = d.address to "%06d".format(k); PairLog.add(System.currentTimeMillis(), "Pairing code shown for ${Friendly.mask(d.address)}") } }
                    BluetoothDevice.ACTION_ACL_CONNECTED -> if (d != null) { lastSeen[d.address] = System.currentTimeMillis(); PairLog.add(System.currentTimeMillis(), "Link up: ${Friendly.mask(d.address)}")
                        if (btSendStartedMs > 0 && d.address == btSendTarget && System.currentTimeMillis() - btSendStartedMs < 180_000) { btSendLinked = true; btLinkUpMs = System.currentTimeMillis(); Transfers.start(d.address, true, btSendBytes) } }
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> if (d != null) { val dt = System.currentTimeMillis() - btSendStartedMs
                        // OBEX result codes are private to com.android.bluetooth; a link drop soon after our send is the observable failure signal.
                        if (btSendStartedMs > 0 && d.address == btSendTarget && !btSendLinked) { btSendStartedMs = 0; Transfers.live.remove(d.address) }   // never linked for our send: picker cancelled / other link
                        // 0.6.53 root cause (Chris's 13:01 Razr send): 0.6.52 called ANY drop < 20 s after send START a failure, but that span includes
                        // the picker + accept prompt, so a delivered small file was logged "failed" with no rate. Now: judged on the LINK span (up → down).
                        else if (btSendStartedMs > 0 && d.address == btSendTarget && btSendLinked) { val linkMs = System.currentTimeMillis() - btLinkUpMs; btSendStartedMs = 0
                            if (!Transfers.obexDelivered(linkMs)) { PairLog.add(System.currentTimeMillis(), "OBEX send likely failed: ${Friendly.mask(d.address)} link dropped ${linkMs} ms after connect"); lastFailure = Transfers.FAIL_TEXT; Transfers.add(app, Xfer(d.address, true, btSendName, btSendBytes, linkMs, System.currentTimeMillis(), "failed", "Bluetooth share (OBEX)", "link dropped ${linkMs} ms after connect (rejected?)")) }
                            else Transfers.add(app, Xfer(d.address, true, btSendName, btSendBytes, linkMs, System.currentTimeMillis(), "ok (est.)", "Bluetooth share (OBEX)", bps = Transfers.mbps(btSendBytes, linkMs)?.times(1e6))) }
                        else {
                            PairLog.add(System.currentTimeMillis(), "Link down: ${Friendly.mask(d.address)}") } }
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> if (d != null) {
                        val st = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, 10)
                        model.bondChanged(d.address, runCatching { d.name }.getOrNull(), st, i.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, -1).takeIf { it >= 0 })
                        val prev = i.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, -1)
                        lastSeen[d.address] = System.currentTimeMillis()   // 0.6.42: a bond change means we just talked to it
                        if (st != BluetoothDevice.BOND_BONDING) pairCode = null
                        PairLog.add(System.currentTimeMillis(), "Bond state: ${Friendly.mask(d.address)} ${bondName(prev)} -> ${bondName(st)}")
                        if (st == BluetoothDevice.BOND_BONDED) { BtPair.target = d.address
                            startServer(app) { bump() }   // 0.6.38: listener stays up so a profile can connect inside the Razr's ~2 s window
                            if (autoSendOnBond) onBonded?.let { cb -> PairLog.add(System.currentTimeMillis(), "Bonded: auto-starting classic BT (OBEX) app send"); cb(d.address) }
                            else sendNowPrompt = d.address } }   // 0.6.54: default OFF, but offer one-tap Send now (Razr re-pair window)
                }
                bump() } }
            ContextCompat.registerReceiver(app, rx, IntentFilter().apply { addAction(BluetoothDevice.ACTION_FOUND); addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED); addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED); addAction(BluetoothDevice.ACTION_PAIRING_REQUEST) }, ContextCompat.RECEIVER_EXPORTED)
            receiver = rx; PairLog.add(System.currentTimeMillis(), "Bluetooth listener started (app-wide)") }
        startServer(app) { bump() }
        refreshBonded(app)
        startPresence(app)
    }
    /** Re-read bonded devices (on open and on every resume): paired phones show at the top without scanning. */
    @SuppressLint("MissingPermission")
    fun refreshBonded(app: Context) {
        if (missing(app).isNotEmpty()) return
        val bonded = runCatching { adapter(app)?.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        bonded.forEach { b -> runCatching { b.bluetoothClass?.majorDeviceClass }.getOrNull()?.let { majorClass[b.address] = it } }
        model.syncBonded(bonded.map { Triple(it.address, runCatching { it.name }.getOrNull(), runCatching { it.type }.getOrNull() == BluetoothDevice.DEVICE_TYPE_LE) })
        bump() }
    @Volatile var server: BluetoothServerSocket? = null
    fun adapter(c: Context): BluetoothAdapter? = c.getSystemService(BluetoothManager::class.java)?.adapter
    fun missing(c: Context) = BleAdapter.permissions().filter { c.checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }

    /** Bluetooth share target: the activity that takes ACTION_SEND for [mime] whose package is the Bluetooth app. */
    fun bluetoothShareComponent(c: Context, mime: String): android.content.ComponentName? {
        val q = Intent(Intent.ACTION_SEND).setType(mime)
        val list = if (Build.VERSION.SDK_INT >= 33) c.packageManager.queryIntentActivities(q, android.content.pm.PackageManager.ResolveInfoFlags.of(0))
            else @Suppress("DEPRECATION") c.packageManager.queryIntentActivities(q, 0)
        return list.map { it.activityInfo }.firstOrNull { it.packageName == "com.android.bluetooth" || it.packageName.endsWith(".bluetooth") }
            ?.let { android.content.ComponentName(it.packageName, it.name) } }

    /** Hands [file] to Bluetooth share. Returns how it was sent ("component" or "chooser") or null if nothing could take it. */
    fun share(c: Context, file: File, mime: String): String? {
        val now = System.currentTimeMillis()
        val uri: Uri = runCatching { FileProvider.getUriForFile(c, c.packageName + ".vaultshare", file) }
            .getOrElse { PairLog.add(now, "Share: FileProvider failed: ${it.javaClass.simpleName} ${it.message}"); return null }
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val comp = bluetoothShareComponent(c, mime)
        PairLog.add(now, if (comp != null) "Share: Bluetooth target resolved: ${comp.packageName}/${comp.className.substringAfterLast('.')} ($mime)"
            else "Share: system Bluetooth share target NOT resolvable for $mime; falling back to the chooser (pick Bluetooth)")
        return runCatching {
            (if (comp != null) { c.startActivity(Intent(send).setComponent(comp)); comp.packageName }
            else { c.startActivity(Intent.createChooser(send, "Send with Bluetooth")); "chooser (pick Bluetooth)" }).also { noteObexStart(target, file.name, file.length()) } }
            .onSuccess { PairLog.add(System.currentTimeMillis(), "Share: intent started ($it)") }
            .onFailure { PairLog.add(System.currentTimeMillis(), "Share: intent FAILED: ${it.javaClass.simpleName} ${it.message}") }.getOrNull() }

    fun testFile(c: Context, now: Long): File { val d = File(c.cacheDir, "vshare").apply { mkdirs() }
        return File(d, PairRules.testFileName(now)).apply { writeText(PairRules.testFileBody(Build.MODEL ?: "phone", now)) } }
    /** Copies the installed signed APK (sourceDir) into the FileProvider cache under BugOutToolKit-<ver>.apk. */
    fun apkCopy(c: Context): File { val src = File(c.applicationInfo.sourceDir); val d = File(c.cacheDir, "vshare").apply { mkdirs() }
        val out = File(d, PairRules.apkFileName(BuildConfig.VERSION_NAME))
        if (out.length() != src.length()) src.inputStream().use { i -> out.outputStream().use { o -> i.copyTo(o, 1 shl 16) } }
        return out }

    /** 0.6.39: Bluetooth-only send as BugOutToolKit-<ver>.apk.zip / application/zip (the Razr answers OBEX 207 Unsupported Media Type to the APK MIME).
     *  Explicit com.android.bluetooth package, never a chooser (no Quick Share). */
    const val ZIP_MIME = "application/zip"
    fun zipName(ver: String) = PairRules.apkFileName(ver) + ".zip"
    fun apkZipCopy(c: Context): File { val apk = apkCopy(c); val out = File(apk.parentFile, zipName(BuildConfig.VERSION_NAME))
        if (out.length() != apk.length()) apk.inputStream().use { i -> out.outputStream().use { o -> i.copyTo(o, 1 shl 16) } }
        return out }
    @Volatile var btSendStartedMs = 0L
    @Volatile var btSendBytes = 0L
    @Volatile var btSendName = ""
    /** 0.6.52: an OBEX (system Bluetooth share) send was handed off: remember it for the history + map arrows. */
    fun noteObexStart(mac: String?, name: String, bytes: Long) { btSendStartedMs = System.currentTimeMillis(); btSendBytes = bytes; btSendName = name
        if (mac != null) btSendTarget = mac; btSendLinked = false }
    /** 0.6.52: true once the Bluetooth link to the target came up after the hand-off. A cancelled device picker never links, so it records nothing. */
    @Volatile var btSendLinked = false
    @Volatile var btLinkUpMs = 0L
    /** 0.6.45: last measured OPP rate per MAC this session (bytes ÷ send start → link drop, so approximate). In memory only. */
    val rates = java.util.concurrent.ConcurrentHashMap<String, Double>()
    /** 0.6.51: recent RSSI samples per MAC (≤ 30 s kept) for a smoothed max over ~10 s. */
    val rssiSamples = java.util.concurrent.ConcurrentHashMap<String, MutableList<Pair<Long, Int>>>()
    fun noteRssi(mac: String, rssi: Int) { val now = System.currentTimeMillis(); val l = rssiSamples.getOrPut(mac) { java.util.Collections.synchronizedList(ArrayList()) }
        synchronized(l) { l += now to rssi; l.removeAll { now - it.first > 30_000 } } }
    fun smoothedRssi(now: Long): Map<String, Int> = rssiSamples.mapNotNull { (k, v) -> synchronized(v) { MeshGraph.smoothMax(v.toList(), now) }?.let { k to it } }.toMap()
    /** 0.6.48: unfiltered BLE presence scan (LOW_LATENCY, no service filter, legacy + extended). Live hits stamp lastSeen and merge into classic/bonded entries. */
    @SuppressLint("MissingPermission")
    private var presenceCb: android.bluetooth.le.ScanCallback? = null
    fun startPresence(app: Context) {
        if (missing(app).isNotEmpty() || presenceCb != null) return
        val scanner = adapter(app)?.bluetoothLeScanner ?: return
        val cb = object : android.bluetooth.le.ScanCallback() {
            override fun onScanResult(cbType: Int, r: android.bluetooth.le.ScanResult) = onPresence(app, r)
            override fun onBatchScanResults(results: MutableList<android.bluetooth.le.ScanResult>) { results.forEach { onPresence(app, it) } }
        }
        val set = android.bluetooth.le.ScanSettings.Builder().setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setReportDelay(0).apply { if (android.os.Build.VERSION.SDK_INT >= 26) setLegacy(false) /* include extended */ }.build()
        runCatching { scanner.startScan(emptyList(), set, cb) }
            .onSuccess { presenceCb = cb; PairLog.add(System.currentTimeMillis(), "BLE presence scan started (unfiltered, LOW_LATENCY)") }
            .onFailure { PairLog.add(System.currentTimeMillis(), "BLE presence scan failed: ${it.message}") } }
    @SuppressLint("MissingPermission")
    private fun onPresence(app: Context, r: android.bluetooth.le.ScanResult) {
        val d = r.device ?: return; val mac = d.address ?: return
        lastSeen[mac] = System.currentTimeMillis()
        noteRssi(mac, r.rssi)
        val name = runCatching { d.name }.getOrNull() ?: r.scanRecord?.deviceName
        runCatching { d.bluetoothClass?.majorDeviceClass }.getOrNull()?.let { majorClass[mac] = it }
        // Android may expose the bonded identity behind a resolvable private address when the bond is present
        val bonded = runCatching { d.bondState == android.bluetooth.BluetoothDevice.BOND_BONDED }.getOrDefault(false)
        model.found(mac, name, bonded, leOnly = d.type == android.bluetooth.BluetoothDevice.DEVICE_TYPE_LE, rssi = r.rssi)
        // Also stamp any bonded classic that shares a normalized name with this advert (RPA → Mini-Me)
        if (name != null) { val key = MeshGraph.norm(name); if (key != null) model.devices.values.filter { it.bond == BondUi.PAIRED && MeshGraph.norm(it.name) == key }
            .forEach { lastSeen[it.address] = System.currentTimeMillis() } }
        bump() }

    @Volatile var btSendTarget: String? = null
    const val REJECT_MSG = "Receiver rejected the file type; try the .zip send."
    /** 0.6.40: cut starter roads (~4 mi around this phone's last GPS fix, else DFW; never Home) from this phone's OWN offline tiles into vshare/starter-tiles.zip. */
    fun starterZip(c: Context): File? = runCatching {
        val at = lastKnownFix(c)?.at ?: Dfw.CENTER   // 0.6.53 (tinkabot 12): never Home: a shared zip must not reveal the Home area
        val d = File(c.cacheDir, "vshare").apply { mkdirs() }; val pm = File(d, StarterTiles.ENTRY)
        val z = StarterTiles.cut(MapTiles.bestLocalSource(c), at.lat, at.lng, pm) ?: return null
        val out = File(d, StarterTiles.ZIP_NAME)
        java.util.zip.ZipOutputStream(out.outputStream()).use { zo -> zo.putNextEntry(java.util.zip.ZipEntry(StarterTiles.ENTRY)); pm.inputStream().use { it.copyTo(zo) }; zo.closeEntry() }
        PairLog.add(System.currentTimeMillis(), "Starter roads: z$z, ${out.length() / 1000} KB around %.3f, %.3f".format(at.lat, at.lng)); out }
        .onFailure { PairLog.add(System.currentTimeMillis(), "Starter roads skipped: ${it.javaClass.simpleName}") }.getOrNull()
    fun shareBluetoothOnly(c: Context, file: File, extra: File? = null): String? {
        val now = System.currentTimeMillis()
        val uris = runCatching { listOfNotNull(file, extra).map { FileProvider.getUriForFile(c, c.packageName + ".vaultshare", it) } }
            .getOrElse { PairLog.add(now, "BT-only: FileProvider failed: ${it.javaClass.simpleName} ${it.message}"); return null }
        val comp = bluetoothShareComponent(c, ZIP_MIME) ?: bluetoothShareComponent(c, PairRules.OCTET_MIME)
        // 0.6.40: app .zip + starter-tiles.zip in one Bluetooth share (ACTION_SEND_MULTIPLE) when starter roads exist
        val send = (if (uris.size > 1) Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            else Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])).setType(ZIP_MIME).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .setPackage(BT_PKG).apply { comp?.let { cmp -> if (uris.size == 1) component = cmp } }
        val names = listOfNotNull(file, extra).joinToString(" + ") { it.name }
        return runCatching { c.startActivity(send); noteObexStart(btSendTarget, names, listOfNotNull(file, extra).sumOf { it.length() }); "$BT_PKG ($names, $ZIP_MIME)" }
            .onSuccess { PairLog.add(System.currentTimeMillis(), "BT-only: send started via $it to ${btSendTarget ?: "(pick in Bluetooth list)"}") }
            .onFailure { PairLog.add(System.currentTimeMillis(), "BT-only: FAILED (${it.javaClass.simpleName}); system Bluetooth share not available") }.getOrNull() }
    const val BT_PKG = "com.android.bluetooth"

    /** 0.6.38: share the APK copy to ANY app (Quick Share / Nearby etc.): plain chooser, no package filter. */
    fun shareAny(c: Context, file: File): String? {
        val now = System.currentTimeMillis()
        val uri: Uri = runCatching { FileProvider.getUriForFile(c, c.packageName + ".vaultshare", file) }
            .getOrElse { PairLog.add(now, "Share any: FileProvider failed: ${it.javaClass.simpleName} ${it.message}"); return null }
        val send = Intent(Intent.ACTION_SEND).setType(PairRules.APK_MIME).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri(file.name, uri) }
        val chooser = Intent.createChooser(send, "Share app (any app)").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return runCatching { c.startActivity(chooser); "chooser (any app)" }
            .onSuccess { PairLog.add(System.currentTimeMillis(), "Share any: chooser started (${file.name})") }
            .onFailure { PairLog.add(System.currentTimeMillis(), "Share any: FAILED: ${it.javaClass.simpleName} ${it.message}") }.getOrNull() }

    /** 0.6.38: save the APK copy to public Downloads via MediaStore.Downloads (API 29+). Returns the visible path or null. */
    fun saveToDownloads(c: Context, file: File): String? {
        val name = PairRules.apkFileName(BuildConfig.VERSION_NAME)
        if (Build.VERSION.SDK_INT < 29) { PairLog.add(System.currentTimeMillis(), "Save to Downloads: needs Android 10+"); return null }
        return runCatching {
            val cr = c.contentResolver
            val coll = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val v = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, PairRules.APK_MIME)
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
                put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1) }
            val u = cr.insert(coll, v) ?: error("insert returned null")
            cr.openOutputStream(u)!!.use { o -> file.inputStream().use { i -> i.copyTo(o, 1 shl 16) } }
            cr.update(u, android.content.ContentValues().apply { put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            // never deletes an older copy; MediaStore may rename a duplicate to "... (1).apk", so report the real name
            val real = cr.query(u, arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { q -> if (q.moveToFirst()) q.getString(0) else null } ?: name
            "Download/$real" }
            .onSuccess { PairLog.add(System.currentTimeMillis(), "Saved APK to $it") }
            .onFailure { PairLog.add(System.currentTimeMillis(), "Save to Downloads FAILED: ${it.javaClass.simpleName} ${it.message}") }.getOrNull() }

    /** RFCOMM receiver (only while the pair screen is open and BLUETOOTH_CONNECT is granted). One small file per connection, then ack. */
    @SuppressLint("MissingPermission")
    fun startServer(c: Context, onChange: () -> Unit) {
        if (server != null || missing(c).isNotEmpty()) return
        val a = adapter(c) ?: return
        val s = runCatching { a.listenUsingRfcommWithServiceRecord(RfcommTest.SERVICE_NAME, RfcommTest.SERVICE_UUID) }.getOrNull() ?: return
        server = s; PairLog.add(System.currentTimeMillis(), "App link receiver listening (RFCOMM)")
        Thread({
            while (server === s) {
                val sock = runCatching { s.accept() }.getOrNull() ?: break
                val t0 = System.currentTimeMillis(); Transfers.start(runCatching { sock.remoteDevice?.address }.getOrNull(), false, 0)
                runCatching { sock.use { k ->
                    val (name, body) = RfcommTest.decode(k.inputStream) ?: return@use
                    k.remoteDevice?.address?.let { mac -> Transfers.add(c, Xfer(mac, false, name, body.size.toLong(), System.currentTimeMillis() - t0, System.currentTimeMillis(), "ok", "App link (RFCOMM)")) }
                    File(c.filesDir, "received").apply { mkdirs() }.let { File(it, name).writeBytes(body) }
                    k.outputStream.write(RfcommTest.ackLine(name, body).toByteArray()); k.outputStream.flush()
                    model.received(k.remoteDevice?.name ?: k.remoteDevice?.address ?: "?", name, body.size); onChange() } }
            } }, "bugout-rfcomm").apply { isDaemon = true }.start() }
    fun stopServer() { server?.let { runCatching { it.close() } }; server = null }

    @SuppressLint("MissingPermission")
    fun appSend(c: Context, d: BluetoothDevice, f: File): Pair<RfcommAck?, String?> { val t0 = System.currentTimeMillis(); Transfers.start(d.address, true, f.length())
        val r = runCatching {
        adapter(c)?.cancelDiscovery()
        d.createRfcommSocketToServiceRecord(RfcommTest.SERVICE_UUID).use { k -> k.connect()
            val body = f.readBytes(); k.outputStream.write(RfcommTest.encode(f.name, body)); k.outputStream.flush()
            val line = k.inputStream.bufferedReader().readLine(); RfcommTest.checkAck(line, f.name, body) to null } }
        .getOrElse { null to (it.message ?: it.javaClass.simpleName) }
        // 0.6.52: timed connect → ack, recorded per device
        Transfers.add(c, Xfer(d.address, true, f.name, f.length(), System.currentTimeMillis() - t0, System.currentTimeMillis(), if (r.first?.ok == true) "ok" else "failed", "App link (RFCOMM)", raw = if (r.first?.ok == true) "" else (r.first?.reason ?: r.second ?: "no ack")))
        return r }
}

@SuppressLint("MissingPermission")
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun BtPairScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current; val app = ctx.applicationContext; val m = BtPair.model
    var tick by remember { mutableIntStateOf(0) }; tick
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val scope = rememberCoroutineScope()
    val bump = { tick++ }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val miss = BtPair.missing(app); m.permissions(miss.isEmpty(), miss); tick++
        if (miss.isEmpty()) { BtPair.start(app); pending?.invoke() }; pending = null }
    fun withPerms(action: () -> Unit) { if (BtPair.missing(app).isEmpty()) action() else { pending = action; perms.launch(BleAdapter.permissions()) } }
    val discoverable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        m.discoverable(if (r.resultCode > 0) r.resultCode else 0); tick++ }

    // 0.6.37: no DisposableEffect owns the receiver/server any more (onDispose fired when system dialogs paused us).
    LaunchedEffect(Unit) { BtPair.start(app) }
    fun sendBtOnly() { withPerms { scope.launch { PairLog.add(System.currentTimeMillis(), "Copying app as .apk.zip for Bluetooth-only send…"); tick++
        val f = withContext(Dispatchers.IO) { runCatching { BtPair.apkZipCopy(app) }.getOrNull() }
        val st = withContext(Dispatchers.IO) { BtPair.starterZip(app) }
        BtPair.btSendTarget = BtPair.target; BtPair.lastFailure = null
        if (f == null || BtPair.shareBluetoothOnly(ctx, f, st) == null) { BtPair.lastFailure = BtPair.REJECT_MSG
            android.widget.Toast.makeText(ctx, "Bluetooth share not available (see log)", android.widget.Toast.LENGTH_LONG).show() }; tick++ } } }
    DisposableEffect(ctx) { BtPair.onBonded = { _ -> android.os.Handler(android.os.Looper.getMainLooper()).post { sendBtOnly() } }
        onDispose { BtPair.onBonded = null } }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) { val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { BtPair.start(app); PairLog.add(System.currentTimeMillis(), "Resumed: re-read bond state") } }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) } }   // observer only; listeners stay up
    BtPair.rev
    var askedDiscoverable by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!askedDiscoverable) { askedDiscoverable = true   // 0.6.38: system prompt, the user taps Allow
        withPerms { runCatching { discoverable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)) } } } }
    var revealed by remember { mutableStateOf(setOf<String>()) }
    var renameMac by remember { mutableStateOf<String?>(null) }
    renameMac?.let { mac -> RenameDialog(mac, BtPair.nick(app, mac) ?: m.devices[mac]?.name.orEmpty(), m.devices[mac]?.name) { v -> if (v != null) BtPair.setNick(app, mac, v); renameMac = null } }
    fun sendFile(kind: String) { val addr = BtPair.target ?: return
        withPerms { scope.launch {
            if (kind == "rfcomm") { val f = BtPair.testFile(app, System.currentTimeMillis()); m.appSendStarted(addr, f.name); tick++
                val dev = BtPair.adapter(app)?.getRemoteDevice(addr) ?: return@launch
                val (ack, err) = withContext(Dispatchers.IO) { BtPair.appSend(app, dev, f) }; m.appSendResult(addr, ack, err); tick++; return@launch }
            if (kind == "test") { val f = BtPair.testFile(app, System.currentTimeMillis()); val how = BtPair.share(ctx, f, "text/plain")
                m.handedToShare(addr, f.name, f.length().toInt(), how != null, how ?: "no Bluetooth share"); tick++; return@launch }
            PairLog.add(System.currentTimeMillis(), "Copying app APK for Bluetooth share…"); tick++
            val f = withContext(Dispatchers.IO) { runCatching { BtPair.apkCopy(app) }.getOrNull() }
            if (f == null) { m.apkHandedToShare(addr, "APK", 0, PairRules.APK_MIME, false, "copy failed"); tick++; return@launch }
            val mime = PairRules.apkMime(BtPair.bluetoothShareComponent(app, PairRules.APK_MIME) != null)
            val how = BtPair.share(ctx, f, mime); m.apkHandedToShare(addr, f.name, f.length(), mime, how != null, how ?: "no Bluetooth share"); tick++ } } }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(PBg).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Bluetooth pair & test", color = PFg, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClose) { Text("Close", color = PCyan) } }
            Text("Classic Bluetooth only (pairing + Bluetooth share). The app file never goes over BLE.", color = PSub, fontSize = 16.sp)
            val bt = BtPair.adapter(app)
            if (bt == null) Text("This phone has no Bluetooth.", color = PRed)
            else if (BtPair.missing(app).isEmpty() && !bt.isEnabled) Text("Bluetooth is off: turn it on in quick settings.", color = PAmber, fontSize = 16.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ withPerms { discoverable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)) } },
                    Modifier.weight(1f)) { Text("Make this phone discoverable", fontSize = 16.sp) }
                Button({ withPerms { val ok = runCatching { bt?.cancelDiscovery(); bt?.startDiscovery() == true }.getOrDefault(false)
                    bt?.bondedDevices?.forEach { d -> m.found(d.address, runCatching { d.name }.getOrNull(), true, d.type == BluetoothDevice.DEVICE_TYPE_LE) }
                    m.scanStarted(ok); tick++ } }, Modifier.weight(1f)) { Text(if (m.scanning) "Scanning…" else "Scan for devices", fontSize = 16.sp) } }
            m.discoverableUntilMs?.let { u -> if (u > System.currentTimeMillis()) Text("Discoverable until ${pct.format(Date(u))} CT", color = PGreen, fontSize = 16.sp) }
            Text("Devices (tap to pair; tap a paired one to pick it)", color = PSub, fontSize = 16.sp)
            if (m.devices.isEmpty()) Text("None yet. Tap Scan for devices.", color = PSub, fontSize = 16.sp)
            m.devices.values.filter { d -> DevClassify.visibleInList(DevClassify.classify(BtPair.majorClass[d.address], d.name, false), d.bond == BondUi.PAIRED, MeshPrefs.showAllDevices) }.forEach { d ->   // 0.6.43: clutter hidden entirely
                val sel = d.address == BtPair.target
                val tyC = DevClassify.classify(BtPair.majorClass[d.address], d.name, false) in DevClassify.CLUTTER
                Row(Modifier.fillMaxWidth().background(if (sel) Color(0xFF14304A) else Color(0xFF111111), RoundedCornerShape(10.dp)).combinedClickable(onLongClick = { renameMac = d.address }) {
                    if (tyC && d.address !in revealed) { revealed = revealed + d.address; return@combinedClickable }
                    if (d.bond == BondUi.PAIRED) BtPair.target = d.address
                    else withPerms { runCatching { bt?.cancelDiscovery() }; val ok = runCatching { bt?.getRemoteDevice(d.address)?.createBond() == true }.getOrDefault(false)
                        m.bondRequested(d.address, ok); BtPair.target = d.address; tick++ } }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val ty = DevClassify.classify(BtPair.majorClass[d.address], d.name, false)
                    val shownName = if (d.address in revealed) (BtPair.nick(app, d.address) ?: d.name ?: "(no name)")
                        else ty.glyph + " " + displayFor(d.name, ty, d.bond == BondUi.PAIRED, BtPair.nick(app, d.address), BtPair.uuids[d.address].orEmpty())
                    Column(Modifier.weight(1f)) { Text(shownName, color = PFg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(Friendly.mask(d.address) + (d.rssi?.let { " · $it dBm" } ?: "") + if (ty in DevClassify.CLUTTER && d.address !in revealed) " · tap to show name" else "", color = PSub, fontSize = 16.sp) }
                    Text(d.bond.label, color = when (d.bond) { BondUi.PAIRED -> PGreen; BondUi.PAIRING -> PAmber; BondUi.FAILED -> PRed; else -> PSub }, fontSize = 16.sp) } }
            val t = BtPair.target?.let { m.devices[it] }
            Text(if (t == null) "Pick a paired device to send to." else "Send to: ${t.name ?: t.address} (${t.bond.label})", color = PFg, fontSize = 18.sp)
            val canSend = t?.bond == BondUi.PAIRED
            OutlinedButton({ sendFile("test") }, enabled = canSend, modifier = Modifier.fillMaxWidth()) { Text("1. Send test file (quick pre-check, < 1 KB)") }
            Button({ sendFile("apk") }, enabled = canSend, modifier = Modifier.fillMaxWidth()) { Text("2. Send app over Bluetooth (~57 MB)") }
            OutlinedButton({ sendFile("rfcomm") }, enabled = canSend, modifier = Modifier.fillMaxWidth()) { Text("Test app link (only if the other phone runs BugOutToolKit)") }
            Button({ sendBtOnly() }, modifier = Modifier.fillMaxWidth()) { Text("Send app via Bluetooth only (as .zip)") }
            val zn = BtPair.zipName(BuildConfig.VERSION_NAME)
            Text("On the receiving phone: open Files › Download, rename $zn to .apk (remove .zip), then tap it to install. Also accept ${StarterTiles.ZIP_NAME} (roads near you): the app offers to import it on first launch.", color = PAmber, fontSize = 16.sp)
            BtPair.lastFailure?.let { Text(it, color = PRed, fontSize = 18.sp) }
            BtPair.sendNowPrompt?.let { a -> Column(Modifier.fillMaxWidth().testTag("bt:sendNow")) {
                Text("Paired with ${Friendly.mask(a)}. Send the app now? (Some phones drop a new pairing within seconds.)", color = PFg, fontSize = 16.sp)
                Row { Button({ BtPair.sendNowPrompt = null; sendBtOnly() }) { Text("Send now") }
                    TextButton({ BtPair.sendNowPrompt = null }) { Text("Not now") } } } }
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Auto-send app right after pairing (keeps the bond alive)", color = PFg, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Switch(BtPair.autoSendOnBond, { BtPair.autoSendOnBond = it }) }
            Text("No Bluetooth target needed below: share with any app (Quick Share / Nearby) or keep a copy in Downloads.", color = PSub, fontSize = 16.sp)
            Button({ scope.launch { PairLog.add(System.currentTimeMillis(), "Copying app APK for any-app share…"); tick++
                val f = withContext(Dispatchers.IO) { runCatching { BtPair.apkCopy(app) }.getOrNull() }
                if (f == null || BtPair.shareAny(ctx, f) == null) android.widget.Toast.makeText(ctx, "Share failed (see log)", android.widget.Toast.LENGTH_LONG).show(); tick++ } },
                modifier = Modifier.fillMaxWidth()) { Text("Share app (any app)") }
            OutlinedButton({ scope.launch { PairLog.add(System.currentTimeMillis(), "Saving APK to Downloads…"); tick++
                val p = withContext(Dispatchers.IO) { runCatching { BtPair.apkCopy(app) }.getOrNull()?.let { BtPair.saveToDownloads(app, it) } }
                android.widget.Toast.makeText(ctx, if (p != null) "Saved: $p" else "Save to Downloads failed (see log)", android.widget.Toast.LENGTH_LONG).show(); tick++ } },
                modifier = Modifier.fillMaxWidth()) { Text("Save APK to Downloads") }
            m.sendText?.let { Text(it, color = when (m.send) { SendUi.DELIVERED -> PGreen; SendUi.FAILED -> PRed; else -> PAmber }, fontSize = 18.sp) }
            Text("Bluetooth share shows its own progress in the notification shade.", color = PSub, fontSize = 16.sp)
            PairLogView(12)
        }
    }
}

@Composable
fun PairLogView(n: Int) {
    val lines = PairLog.all().takeLast(n)
    Column(Modifier.fillMaxWidth().background(Color(0xFF111111), RoundedCornerShape(10.dp)).padding(10.dp)) {
        Text("Pair & test log", color = PSub, fontSize = 16.sp)
        if (lines.isEmpty()) Text("No steps yet.", color = PSub, fontSize = 16.sp)
        lines.forEach { (at, msg) -> Text("${pct.format(Date(at))}  $msg", color = PFg, fontSize = 16.sp) } }
}

/** 0.6.42 long-press Rename: local nickname per MAC (this phone only). */
@Composable
fun RenameDialog(mac: String, current: String, raw: String?, done: (String?) -> Unit) {
    var v by remember { mutableStateOf(current) }
    AlertDialog({ done(null) }, confirmButton = { TextButton({ done(v) }) { Text("Save") } }, dismissButton = { TextButton({ done(null) }) { Text("Cancel") } },
        title = { Text("Rename ${Friendly.mask(mac)}") },
        text = { Column { OutlinedTextField(v, { v = it }, singleLine = true, label = { Text("Nickname (this phone only)") })
            raw?.let { Text("Broadcast name: $it", fontSize = 16.sp) }
            if (raw?.startsWith("EF-", true) == true) Text(Friendly.ECOFLOW_NOTE, fontSize = 16.sp)
            Text("Leave empty to clear.", fontSize = 16.sp) } })
}
