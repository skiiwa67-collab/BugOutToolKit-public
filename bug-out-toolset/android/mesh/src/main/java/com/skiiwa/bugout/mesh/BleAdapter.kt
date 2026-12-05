package com.skiiwa.bugout.mesh

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 0.6.33 BLE adapter (MESH-PLAN §8). Carries frames only; no routing or priority logic. Advertises the mesh service,
 *  scans for peers advertising it, and writes frames to a GATT characteristic (MTU 517 -> 512-byte frames).
 *  Every Bluetooth call is gated on runtime permissions the app requests only when the user turns mesh on; if they are
 *  missing the adapter reports unavailable and does nothing. */
@SuppressLint("MissingPermission")
class BleAdapter(private val ctx: Context, val stats: RadioStats = RadioStats(TransportId.BLE), private val sink: (radio: String, frame: ByteArray, nowS: Long) -> Unit) : RadioAdapter {
    private val rssi = ConcurrentHashMap<String, Int>()
    init { stats.linkType = LinkType.GATT }
    override val name = "BLE"; override val cost = 1.0; override val maxPayload = 512
    private val mgr = ctx.getSystemService(BluetoothManager::class.java)
    private val peers = ConcurrentHashMap<String, Long>()          // address -> last seen ms
    private var server: BluetoothGattServer? = null; private var started = false
    var lastError = ""; private set

    companion object {
        val SERVICE: UUID = UUID.fromString("6b0f5a10-33c5-4f1e-9a63-0b0d5e5a0633")
        val FRAME: UUID = UUID.fromString("6b0f5a11-33c5-4f1e-9a63-0b0d5e5a0633")
        const val PEER_TTL_MS = 30_000L
        /** Runtime permissions needed for this API level; requested by the app only when the user enables mesh. */
        fun permissions(): Array<String> = if (Build.VERSION.SDK_INT >= 31)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        fun hasPermissions(ctx: Context) = permissions().all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }

    override fun isAvailable(): Boolean = hasPermissions(ctx) && mgr?.adapter?.isEnabled == true
    override fun peersVisible(): List<String> { val now = System.currentTimeMillis(); peers.entries.removeIf { now - it.value > PEER_TTL_MS }
        rssi.keys.retainAll(peers.keys); stats.bestRssiDbm = rssi.values.maxOrNull()
        return if (isAvailable()) peers.keys.toList() else emptyList() }
    /** Refresh permission fields for the diagnostics screen (#4). */
    fun refreshPermission() { val miss = permissions().firstOrNull { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        stats.permission = if (miss == null) PermState.GRANTED else PermState.DENIED; stats.missingPermission = miss?.substringAfterLast('.') }
    val supported: Boolean get() = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
    override fun onReceive(frame: ByteArray, now: Long) = sink(name, frame, now)

    fun start(): Boolean {
        if (started) return true
        if (!isAvailable()) { lastError = "Bluetooth off or permission not granted"; return false }
        val a = mgr.adapter
        server = mgr.openGattServer(ctx, object : BluetoothGattServerCallback() {
            override fun onCharacteristicWriteRequest(d: BluetoothDevice, id: Int, c: BluetoothGattCharacteristic, prep: Boolean, resp: Boolean, off: Int, v: ByteArray?) {
                if (resp) server?.sendResponse(d, id, BluetoothGatt.GATT_SUCCESS, 0, null)
                if (c.uuid == FRAME && v != null && !prep && off == 0 && v.size <= FrameCaps.MAX_FRAME) runCatching { peers[d.address] = System.currentTimeMillis(); stats.lastPeerSeenMs = peers[d.address]; onReceive(v, System.currentTimeMillis() / 1000) }   // 0.6.74 Sentinel P0-1: bounded, never throws on the binder thread
            }
        })?.also { s -> s.addService(BluetoothGattService(SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply {
            addCharacteristic(BluetoothGattCharacteristic(FRAME, BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE)) }) }
        a.bluetoothLeAdvertiser?.startAdvertising(AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER).setConnectable(true).build(),
            AdvertiseData.Builder().addServiceUuid(ParcelUuid(SERVICE)).build(), advCb)
        a.bluetoothLeScanner?.startScan(listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE)).build()),
            ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build(), scanCb)
        started = true; stats.isScanning = true; return true
    }
    fun stop() {
        if (!started) return; started = false; stats.isScanning = false
        runCatching { mgr.adapter.bluetoothLeScanner?.stopScan(scanCb) }; runCatching { mgr.adapter.bluetoothLeAdvertiser?.stopAdvertising(advCb) }
        runCatching { server?.close() }; server = null; peers.clear()
    }
    private val advCb = object : AdvertiseCallback() { override fun onStartFailure(errorCode: Int) { lastError = "advertise failed $errorCode"; stats.error(lastError) } }
    private val scanCb = object : ScanCallback() {
        override fun onScanResult(type: Int, r: ScanResult) { val now = System.currentTimeMillis(); peers[r.device.address] = now
            rssi[r.device.address] = r.rssi; stats.lastPeerSeenMs = now; stats.bestRssiDbm = rssi.values.maxOrNull() }
        override fun onScanFailed(errorCode: Int) { lastError = "scan failed $errorCode"; stats.error(lastError); stats.isScanning = false }
    }

    /** Blocking write of one frame to [peer]; call off the main thread. False = not delivered (the buffer layer retries). */
    override fun send(frame: ByteArray, peer: String): Boolean {
        if (!isAvailable() || frame.size > maxPayload) return false
        val dev = runCatching { mgr.adapter.getRemoteDevice(peer) }.getOrNull() ?: return false
        val done = CountDownLatch(1); var ok = false
        val gatt = dev.connectGatt(ctx, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) {
                if (state == BluetoothProfile.STATE_CONNECTED) g.requestMtu(517) else done.countDown() }
            override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { g.discoverServices() }
            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                val c = g.getService(SERVICE)?.getCharacteristic(FRAME) ?: run { done.countDown(); return }
                val r = if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, frame, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
                    else { @Suppress("DEPRECATION") run { c.value = frame; c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; g.writeCharacteristic(c) } }
                if (!r) done.countDown() }
            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { ok = status == BluetoothGatt.GATT_SUCCESS; done.countDown() }
        }, BluetoothDevice.TRANSPORT_LE)
        stats.chunksInFlight = 1; val t0 = System.currentTimeMillis()
        done.await(5, TimeUnit.SECONDS); runCatching { gatt?.disconnect(); gatt?.close() }
        stats.chunksInFlight = 0
        if (ok) { stats.missedAcks = 0; val rtt = (System.currentTimeMillis() - t0).toInt(); stats.srttMs = stats.srttMs?.let { (it * 7 + rtt) / 8 } ?: rtt }
        else { stats.missedAcks++; if (stats.missedAcks >= 3) stats.error("no ack from $peer (3 missed)") }
        return ok
    }
}
