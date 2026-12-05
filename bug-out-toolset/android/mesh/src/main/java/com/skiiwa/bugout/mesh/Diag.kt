package com.skiiwa.bugout.mesh

import kotlin.math.log2
import kotlin.math.roundToInt

/* 0.6.33 Radio diagnostics v1 (Da Vinci SPEC §5). One RadioDiagSnapshot per transport, sampled 1 Hz (5 s in low-power dim).
 * All 18 NEEDS-HOOK fields live here (RadioStats / DiagHub) and are fed by the protocol core and the adapters.
 * Honesty rule: anything not measured is null and shown as "—" or "not measured", never invented. */

enum class TransportId(val label: String) { BLE("BLE"), NEARBY("Nearby"), WIFI_AWARE("Wi-Fi Aware"), WIFI_DIRECT("Wi-Fi Direct"), CELL("Cell"), LORA("LoRa"), NFC("NFC") }
enum class PermState { GRANTED, DENIED, NOT_NEEDED }
enum class LinkType(val label: String) { GATT("GATT"), L2CAP("L2CAP"), BT_CLASSIC("BT classic"), WIFI_LAN("Wi-Fi LAN"), WIFI_HOTSPOT("Wi-Fi hotspot"),
    AWARE_NDP("Aware NDP"), LTE("LTE"), LORA("LoRa"), NONE("—") }
enum class RadioState(val label: String) { UNAVAILABLE("Unavailable"), OFF("Off"), SCANNING("Scanning"), CONNECTED("Connected"), SENDING("Sending"),
    WARNING("Unstable"), FAILED("Failed"),
    /** 0.6.34: present and usable but not the active link (e.g. cell while the phone is on Wi-Fi). */ STANDBY("Standby") }
enum class DropReason { DUP, TTL, RATE, OTHER }
enum class WifiMode { AWARE, DIRECT, NONE }
enum class PowerMode(val label: String) { NORMAL("Normal power"), SAVER("Battery saver"), GRIDDOWN("Grid-down") }
enum class PrioGroup { SOS, ALERT, NORMAL }

fun dropReasonOf(why: String): DropReason = when (why) {
    "duplicate", "replay_floor" -> DropReason.DUP
    "expired", "hops_out_of_bounds", "max_hops_above_class", "expiry_above_class", "reassembly_timeout", "partial_expired" -> DropReason.TTL
    "rate", "collapsed" -> DropReason.RATE
    else -> DropReason.OTHER }

/** Live per-radio counters (the NEEDS-HOOK rows that are per transport). Thread-safe enough for 1 Hz sampling. */
class RadioStats(val id: TransportId) {
    @Volatile var permission = PermState.NOT_NEEDED; @Volatile var missingPermission: String? = null     // #4
    @Volatile var lastPeerSeenMs: Long? = null                                                           // #6
    @Volatile var bestRssiDbm: Int? = null                                                               // #7
    @Volatile var linkType = LinkType.NONE                                                               // #8
    @Volatile var isScanning = false                                                                     // #11
    @Volatile var transferType: Int? = null                                                              // #14 MsgType
    @Volatile var transferId: String? = null; @Volatile var transferBytes = 0L; @Volatile var ackedBytes = 0L
    @Volatile var chunksInFlight = 0; @Volatile var missedAcks = 0; @Volatile var srttMs: Int? = null
    @Volatile var sentCount = 0L; @Volatile var relayedCount = 0L                                        // #20
    val dropped = java.util.concurrent.ConcurrentHashMap<DropReason, Long>()                              // #21
    @Volatile var rxHopsMin: Int? = null; @Volatile var rxHopsMax: Int? = null                           // #22
    @Volatile var drainPctPerHour: Float? = null                                                         // #24 null = not measured
    @Volatile var lastError: String? = null; @Volatile var lastErrorMs: Long? = null                     // #26
    @Volatile var flapUntilMs: Long? = null; @Volatile var demotedUntilMs: Long? = null
    private val txLog = ArrayDeque<Pair<Long, Int>>(); private val rxLog = ArrayDeque<Pair<Long, Int>>()
    @Synchronized fun tx(bytes: Int, nowMs: Long) { sentCount++; txLog.addLast(nowMs to bytes) }
    @Synchronized fun rx(bytes: Int, nowMs: Long) { rxLog.addLast(nowMs to bytes) }
    fun drop(r: DropReason) { dropped.merge(r, 1L, Long::plus) }
    fun rxHops(h: Int) { rxHopsMin = minOf(rxHopsMin ?: h, h); rxHopsMax = maxOf(rxHopsMax ?: h, h) }
    fun error(msg: String, nowMs: Long = System.currentTimeMillis()) { lastError = msg; lastErrorMs = nowMs }
    /** #18 throughput over the last [windowMs]. */
    @Synchronized fun rates(nowMs: Long, windowMs: Long = 3000): Pair<Float, Float> {
        while (txLog.isNotEmpty() && nowMs - txLog.first().first > windowMs) txLog.removeFirst()
        while (rxLog.isNotEmpty() && nowMs - rxLog.first().first > windowMs) rxLog.removeFirst()
        val s = windowMs / 1000f; return txLog.sumOf { it.second } / s to rxLog.sumOf { it.second } / s }
}

data class RadioDiagSnapshot(
    val id: TransportId, val isSupported: Boolean, val isAvailable: Boolean, val unavailableReason: String?,
    val permission: PermState, val missingPermission: String?, val peerCount: Int, val lastPeerSeenMs: Long?, val bestRssiDbm: Int?,
    val linkType: LinkType, val maxPayloadBytes: Int?, val rangeFt: Int?, val isScanning: Boolean, val state: RadioState,
    val transferId: String?, val transferType: Int?, val transferBytes: Long, val ackedBytes: Long, val chunksInFlight: Int,
    val missedAcks: Int, val srttMs: Int?, val txBytesPerSec: Float, val rxBytesPerSec: Float, val sentCount: Long, val relayedCount: Long,
    val dropped: Map<DropReason, Long>, val rxHopsMin: Int?, val rxHopsMax: Int?, val drainPctPerHour: Float?,
    val flapUntilMs: Long?, val demotedUntilMs: Long?, val lastError: String?, val wifiMode: WifiMode? = null, val gmsAvailable: Boolean? = null,
    val loraSnrDb: Float? = null, val loraRssiDbm: Int? = null, val airtimePct: Float? = null, val channelUtilPct: Float? = null, val loraNodeCount: Int? = null,
)

/** Whole-screen sample: header + lanes. */
data class DiagSample(val atMs: Long, val powerMode: PowerMode, val batteryPct: Int?, val queueByPriority: Map<PrioGroup, Int>,
                      val lastSosDeliveredMs: Long?, val lastSosHops: Int?, val lastSosVia: TransportId?, val loraAttached: Boolean,
                      val lanes: List<RadioDiagSnapshot>)

object Diag {
    /** 0.6.35: pure lane builder (no Context), moved out of MeshRuntime.sample. Nothing is invented: unmeasured stays null. */
    fun lane(id: TransportId, supported: Boolean, available: Boolean, reason: String?, s: RadioStats?, peers: Int, maxPayload: Int?, link: LinkType,
             now: Long, perm: PermState = s?.permission ?: PermState.NOT_NEEDED): RadioDiagSnapshot {
        val (tx, rx) = s?.rates(now) ?: (0f to 0f)
        val off = reason != null && supported && (reason.startsWith("Mesh is off") || reason.contains("permission") || reason.endsWith("is off") || reason.startsWith("no cellular"))
        val st = when { reason == null -> state(true, available, perm, peers, s?.chunksInFlight ?: 0, s, now); off -> RadioState.OFF; else -> RadioState.UNAVAILABLE }
        return RadioDiagSnapshot(id, supported, available, reason, perm, s?.missingPermission, peers, s?.lastPeerSeenMs, s?.bestRssiDbm, link, maxPayload, null,
            s?.isScanning ?: false, st,
            s?.transferId, s?.transferType, s?.transferBytes ?: 0, s?.ackedBytes ?: 0, s?.chunksInFlight ?: 0, s?.missedAcks ?: 0, s?.srttMs, tx, rx,
            s?.sentCount ?: 0, s?.relayedCount ?: 0, s?.dropped?.toMap().orEmpty(), s?.rxHopsMin, s?.rxHopsMax, s?.drainPctPerHour,
            s?.flapUntilMs, s?.demotedUntilMs, s?.lastError) }
    /** 0.6.35: one lane per mesh adapter (SPEC §3g), in screen order. A kind with no lane given is shown honestly as
     *  unavailable ("not in this build"). LoRa is hidden unless a radio is attached. */
    val LANE_ORDER = listOf(AdapterKind.BLE, AdapterKind.NEARBY, AdapterKind.WIFI_AWARE, AdapterKind.WIFI_DIRECT, AdapterKind.LORA)
    fun transportOf(k: AdapterKind) = when (k) { AdapterKind.BLE -> TransportId.BLE; AdapterKind.NEARBY -> TransportId.NEARBY
        AdapterKind.WIFI_AWARE -> TransportId.WIFI_AWARE; AdapterKind.WIFI_DIRECT -> TransportId.WIFI_DIRECT; AdapterKind.LORA -> TransportId.LORA }
    fun adapterLanes(byKind: Map<AdapterKind, RadioDiagSnapshot>, loraAttached: Boolean, now: Long): List<RadioDiagSnapshot> =
        LANE_ORDER.filter { it != AdapterKind.LORA || loraAttached }.map { k ->
            byKind[k] ?: lane(transportOf(k), false, false, "not in this build", null, 0, null, LinkType.NONE, now) }
    /** The lane's reason line as shown on screen ("Radio unavailable: <reason>" when unavailable), or null for the normal detail line. */
    fun reasonLine(s: RadioDiagSnapshot): String? =
        if (s.state == RadioState.UNAVAILABLE || s.id == TransportId.NFC || s.unavailableReason != null)
            (if (s.state == RadioState.UNAVAILABLE) "Radio unavailable: " else "") + (s.unavailableReason ?: "") else null

    /** SPEC §2 state rule. */
    fun state(supported: Boolean, available: Boolean, perm: PermState, peers: Int, inFlight: Int, s: RadioStats?, nowMs: Long): RadioState = when {
        !supported -> RadioState.UNAVAILABLE
        !available || perm == PermState.DENIED -> RadioState.OFF
        s?.lastErrorMs?.let { nowMs - it < 30_000 } == true -> RadioState.FAILED
        s != null && ((s.flapUntilMs ?: 0) > nowMs || (s.demotedUntilMs ?: 0) > nowMs || s.missedAcks >= 1) -> RadioState.WARNING
        inFlight > 0 -> RadioState.SENDING
        peers > 0 -> RadioState.CONNECTED
        else -> RadioState.SCANNING }
    /** SPEC §3: n = clamp(round(log2(1 + KBps)), 1, 6); warning caps at 2; failure / no traffic = 0. */
    fun pulseCount(bytesPerSec: Float, state: RadioState): Int {
        if (state == RadioState.FAILED || bytesPerSec <= 0f) return 0
        val n = log2(1.0 + bytesPerSec / 1024.0).roundToInt().coerceIn(1, 6)
        return if (state == RadioState.WARNING) minOf(n, 2) else n }
    fun queueByPriority(node: Node?): Map<PrioGroup, Int> {
        val q = node?.queue?.toList().orEmpty()
        return mapOf(PrioGroup.SOS to q.count { it.prio == 0 }, PrioGroup.ALERT to q.count { it.prio == 1 }, PrioGroup.NORMAL to q.count { it.prio >= 2 }) }
}
