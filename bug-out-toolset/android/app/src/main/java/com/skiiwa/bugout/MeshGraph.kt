package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.BondUi
import com.skiiwa.bugout.mesh.SeenDevice
import kotlin.math.*

/** 0.6.40 Radio Diagnostics v4 data (Da Vinci SPEC v2 §9, trimmed to what this phone really measures).
 *  Nodes are REAL: classic BT discovery + bonded devices + BLE mesh peers. Nothing is invented: unmeasured speeds stay null. */
@JvmInline value class PeerId(val hex: String)
enum class NodeKind { PEER, RELAY, LORA, GATEWAY, UNKNOWN }
enum class NodeRole { NONE, FAMILY, POLICE, FIRE, EMS, SHELTER, HOSPITAL }
enum class TrustState { UNKNOWN, TRUSTED, BLOCKED }
enum class NodeCap { MESSAGE, FILE, PING, LOCATION, SOS, RELAY, PAIR, BT_SHARE, APP_LINK }
enum class RoutePref { NONE, PREFER, AVOID }
enum class LinkHealth { OK, WEAK, WARNING, FAILED }
/** 0.6.41 device type: BluetoothClass major class first, then name heuristics. */
enum class DevType(val tag: String, val glyph: String) { PHONE("Phone", "📱"), COMPUTER("Computer/tablet", "💻"), AUDIO("Audio", "🎧"), WEARABLE("Wearable", "⌚"),
    LIGHT("Light", "💡"), PLUG("Smart plug", "🔌"), POWER("Power station", "🔋"), SENSOR("Sensor", "🌡"), ROBOT("Robot", "🤖"), VR("VR headset", "🥽"), IOT("Smart home", "🏠"),
    BUGOUT("BugOutToolKit peer", "⬢"), OTHER("Other", "•") }
enum class MapFilter(val label: String) { PHONES("Phones"), BUGOUT("BugOutToolKit"), ALL("All") }
object DevClassify {
    // android.bluetooth.BluetoothClass.Device.Major values (kept as ints so this stays pure JVM)
    const val MAJOR_COMPUTER = 0x0100; const val MAJOR_PHONE = 0x0200; const val MAJOR_AUDIO_VIDEO = 0x0400; const val MAJOR_PERIPHERAL = 0x0500
    const val MAJOR_IMAGING = 0x0600; const val MAJOR_WEARABLE = 0x0700; const val MAJOR_TOY = 0x0800; const val MAJOR_HEALTH = 0x0900; const val MAJOR_UNCATEGORIZED = 0x1F00
    private val rules = listOf(
        Regex("(?i)^(ihoment_h508|gvh508|gvh5080|gvh5082|gvh5083|gvh5086|h508\\d)") to DevType.PLUG,      // Govee H508x plugs (Skippy table A)
        Regex("(?i)^(ihoment|gvh|govee|gbk_h6|h6\\d{3}|minger|triones|elk-bledom|qhm-|lednet|ledble|ble-led|hue)") to DevType.LIGHT,
        Regex("(?i)^(tuya|shelly|sonoff|tp-link|kasa|tapo|switchbot|wemo)") to DevType.PLUG,
        Regex("(?i)^(ef-|ecoflow|anker|jackery|bluetti|eco-worthy|el30v|ac180|ac200|ac300|eb3a|ep500)") to DevType.POWER,
        Regex("(?i)^(bt-th|th-|lywsd|mj_ht|mho-|atc_|thermo|kg-|sensor|inkbird|ibs-|tp3[59]|tp9[67]|sensorpush)") to DevType.SENSOR,
        Regex("(?i)(^luba-|^yuka-|^spino-|^rbsa|mammotion|roborock|roomba|irobot|deebot|eufy robo|dreame|mower|vacuum|^q38$|cleaning)") to DevType.ROBOT,
        Regex("(?i)(quest|oculus|pico )") to DevType.VR,
        Regex("(?i)^(iot|esp32|esp_|smart|gbk)") to DevType.IOT,
        Regex("(?i)(razr|moto|pixel|galaxy|iphone|oneplus|phone|sm-[a-z]\\d)") to DevType.PHONE,
        Regex("(?i)(desktop-|laptop|macbook|minime|-pc$)") to DevType.COMPUTER,
        Regex("(?i)(kinivo|bth240|jbl|bose|airpods|buds|headset|speaker|hd65|soundcore)") to DevType.AUDIO,
        Regex("(?i)(amazfit|fitbit|watch|band|t-rex)") to DevType.WEARABLE)
    /** 0.6.43 (Chris): clutter is HIDDEN ENTIRELY (map + device list): lights, plugs, sensors, smart-home other, power stations, robots, VR.
     *  Display only: send eligibility never depends on type. The only escape hatch is Settings › Mesh › Radios "Show all devices" (off, warns). */
    val CLUTTER = setOf(DevType.LIGHT, DevType.PLUG, DevType.SENSOR, DevType.IOT, DevType.OTHER, DevType.POWER, DevType.ROBOT, DevType.VR)
    /** Chips for the kept types only. */
    val CHIPS = listOf(DevType.PHONE, DevType.BUGOUT, DevType.COMPUTER, DevType.WEARABLE, DevType.AUDIO)
    val DEFAULT_SHOWN: Set<DevType> = DevType.entries.toSet() - CLUTTER
    fun chipOf(t: DevType) = t
    /** [showAll] = the Settings escape hatch; otherwise clutter never shows. Bonded phones always show. */
    fun showsSet(t: DevType, shown: Set<DevType>, bonded: Boolean = false, showAll: Boolean = false) =
        (t == DevType.PHONE && bonded) || (t in CLUTTER && showAll) || (t !in CLUTTER && t in shown)
    const val SHOW_ALL_WARN = "Shows lights, plugs, sensors, power stations, robots and VR headsets too: the map and list get busy."
    fun clutterWarning(showAll: Boolean): String? = if (showAll) SHOW_ALL_WARN else null
    fun visibleInList(t: DevType, bonded: Boolean, showAll: Boolean) = showAll || t !in CLUTTER || (t == DevType.PHONE && bonded)
    fun encode(shown: Set<DevType>) = shown.joinToString(",") { it.name }
    fun decode(s: String?): Set<DevType> = s?.split(",")?.mapNotNull { n -> runCatching { DevType.valueOf(n) }.getOrNull() }?.toSet() ?: DEFAULT_SHOWN
    fun classify(major: Int?, name: String?, bleMesh: Boolean): DevType {
        if (bleMesh) return DevType.BUGOUT
        if (major == MAJOR_PHONE) return DevType.PHONE   // 0.6.42: CoD PHONE always counts as a phone
        val n = name?.trim().orEmpty()
        rules.firstOrNull { n.isNotEmpty() && it.first.containsMatchIn(n) }?.second?.let { byName ->
            // a real PHONE class always wins over a name guess; a junk name beats an uncategorized class
            if (major == MAJOR_PHONE && byName != DevType.PHONE) return DevType.PHONE
            return byName }
        return when (major) { MAJOR_PHONE -> DevType.PHONE; MAJOR_COMPUTER -> DevType.COMPUTER; MAJOR_AUDIO_VIDEO -> DevType.AUDIO
            MAJOR_WEARABLE -> DevType.WEARABLE; MAJOR_HEALTH -> DevType.SENSOR; MAJOR_TOY, MAJOR_PERIPHERAL, MAJOR_IMAGING -> DevType.IOT; else -> DevType.OTHER } }
    fun shows(t: DevType, f: MapFilter) = when (f) { MapFilter.ALL -> true; MapFilter.BUGOUT -> t == DevType.BUGOUT; MapFilter.PHONES -> t == DevType.PHONE || t == DevType.BUGOUT }
    fun warning(f: MapFilter): String? = if (f == MapFilter.ALL) "All shows lights, power stations, sensors and other gadgets: the map gets busy." else null
}
/** 0.6.42 friendly labels for PAIRED devices only (Skippy table A + Saxon). Match name AND service UUID where the source
 *  gives one (Mammotion 0xFFFF); never chip-maker/company IDs alone. Names are hints, not trust (spoofable). */
object Friendly {
    const val MAMMOTION_UUID = "0000ffff-0000-1000-8000-00805f9b34fb"
    data class Rule(val name: Regex, val label: String, val uuid: String? = null)
    val RULES = listOf(
        Rule(Regex("(?i)^ihoment_H5083"), "Govee H5083 smart plug"), Rule(Regex("(?i)^ihoment_H5082"), "Govee H5082 dual plug"),
        Rule(Regex("(?i)^ihoment_H5080"), "Govee H5080 smart plug"), Rule(Regex("(?i)^GVH5086"), "Govee H5086 energy plug"),
        Rule(Regex("(?i)^GBK_H6114"), "Govee H6114 car light strip"), Rule(Regex("(?i)^(Govee|GVH5)"), "Govee sensor"),
        Rule(Regex("(?i)^Luba-"), "Mammotion Luba mower", MAMMOTION_UUID), Rule(Regex("(?i)^Yuka-"), "Mammotion Yuka mower", MAMMOTION_UUID),
        Rule(Regex("(?i)^RBSA1"), "Mammotion RTK base"),
        Rule(Regex("(?i)^EF-D3"), "EcoFlow Delta 3"), Rule(Regex("(?i)^EF-"), "EcoFlow power station"),
        Rule(Regex("(?i)^EL30V2"), "BLUETTI Elite 30 V2"), Rule(Regex("(?i)^Anker SOLIX"), "Anker SOLIX"),
        Rule(Regex("(?i)^BT-TH-"), "Renogy BT module"), Rule(Regex("(?i)^Quest"), "Meta Quest"))
    /** null when not paired, no rule matches, or the rule needs a UUID we didn't see. */
    fun label(name: String?, paired: Boolean, uuids: Collection<String> = emptyList()): String? {
        if (!paired || name.isNullOrBlank()) return null
        val r = RULES.firstOrNull { it.name.containsMatchIn(name) } ?: return null
        if (r.uuid != null && uuids.none { it.equals(r.uuid, true) || it.equals("ffff", true) }) return null
        return r.label }
    /** Show only the last 2 bytes of a MAC: ••:••:••:••:A1:3A. */
    fun mask(mac: String?): String = if (mac == null || !MeshGraph.looksLikeMac(mac)) mac ?: "" else "••:••:••:••:" + mac.takeLast(5)
    /** EcoFlow app names live in EcoFlow's cloud/app, not in the BLE advert (the advert carries EF-<serial>), so we keep a LOCAL nickname per MAC instead. */
    const val ECOFLOW_NOTE = "EcoFlow app names are stored in EcoFlow's cloud, not broadcast over Bluetooth. Rename here to set a name on this phone only."
}
/** Display name priority: nickname > friendly (paired only) > raw name (non-clutter) > type tag. */
fun displayFor(raw: String?, type: DevType, paired: Boolean, nick: String?, uuids: Collection<String> = emptyList()): String =
    nick?.takeIf { it.isNotBlank() } ?: Friendly.label(raw, paired, uuids) ?: (if (type in DevClassify.CLUTTER) null else raw) ?: type.tag
enum class NodeRadio(val label: String) { CLASSIC("Classic Bluetooth"), BLE_MESH("BLE mesh"), BOTH("Classic Bluetooth + BLE mesh") }
data class MeshNode(val id: PeerId, val displayName: String?, val kind: NodeKind, val nodeRole: NodeRole = NodeRole.NONE, val verified: Boolean = false,
    val isFamily: Boolean = false, val trust: TrustState = TrustState.UNKNOWN, val hops: Int = 1, val viaPeerId: PeerId? = null, val reachableNow: Boolean,
    val lastSeenMs: Long, val bestRssiDbm: Int?, val loraSnrDb: Float? = null, val maxPayloadBytes: Int? = null, val capabilities: Set<NodeCap>,
    val routePref: RoutePref = RoutePref.NONE, val isSosSource: Boolean = false,
    /** classic BT MAC when known (needed for pair / share); BLE mesh peers may only have a mesh id. */
    val address: String?, val bond: BondUi?, val radio: NodeRadio, val type: DevType = DevType.OTHER)
data class MeshLink(val a: PeerId, val b: PeerId, val radio: NodeRadio, val txBytesPerSec: Float?, val rxBytesPerSec: Float?, val rssiDbm: Int?,
    val health: LinkHealth, val carriesSos: Boolean = false)
data class MeshGraphSample(val atMs: Long, val selfId: PeerId, val nodes: List<MeshNode>, val links: List<MeshLink>, val routes: Map<PeerId, List<PeerId>>)

object MeshGraph {
    val SELF = PeerId("you")
    const val WEAK_DBM = -85
    /** Heard within this window = linked on the map; paired-but-silent devices are drawn dim with no arc (never a fake link). */
    const val SEEN_MS = 120_000L
    fun shortId(s: String) = s.filter { it.isLetterOrDigit() }.takeLast(4).uppercase()

    /** Pure builder (tested). [classic] = Pair & test model devices; [blePeers] = MeshRuntime BLE peers; [lastSeen] keyed by address/peer id. */
    fun build(now: Long, classic: Collection<SeenDevice>, blePeers: Collection<String>, lastSeen: Map<String, Long>,
              majors: Map<String, Int> = emptyMap(), filter: MapFilter = MapFilter.ALL, shown: Set<DevType>? = null, showAll: Boolean = false,
              rssiNow: Map<String, Int> = emptyMap()): MeshGraphSample {
        val bleSet = blePeers.toSet()
        val all = classic.map { d -> val both = d.address in bleSet
            val caps = buildSet { add(NodeCap.PAIR); if (d.bond == BondUi.PAIRED) { add(NodeCap.BT_SHARE); add(NodeCap.FILE); add(NodeCap.APP_LINK) }; if (both) add(NodeCap.MESSAGE) }
            MeshNode(PeerId(d.address), d.name, NodeKind.PEER, reachableNow = both || (lastSeen[d.address]?.let { now - it < SEEN_MS } ?: false), lastSeenMs = lastSeen[d.address] ?: 0L,
                bestRssiDbm = rssiNow[d.address] ?: d.rssi, capabilities = caps, address = d.address, bond = d.bond, radio = if (both) NodeRadio.BOTH else NodeRadio.CLASSIC,
                type = DevClassify.classify(majors[d.address], d.name, both)) } +
            bleSet.filter { p -> classic.none { it.address == p } }.map { p ->
                MeshNode(PeerId(p), null, NodeKind.PEER, reachableNow = true, lastSeenMs = lastSeen[p] ?: now, bestRssiDbm = null, maxPayloadBytes = 512,
                    capabilities = setOf(NodeCap.MESSAGE), address = p.takeIf { looksLikeMac(it) }, bond = null, radio = NodeRadio.BLE_MESH, type = DevType.BUGOUT) }
        val merged = mergeSame(all)
        val nodes = merged.filter { n -> if (shown != null) DevClassify.showsSet(n.type, shown, n.bond == BondUi.PAIRED, showAll) else DevClassify.shows(n.type, filter) }
        // Only links we actually have: a bond, a live BLE peer, or a fresh discovery hit. Speeds are not measured per peer yet -> null.
        val links = nodes.filter { it.reachableNow }.map { n -> MeshLink(SELF, n.id, n.radio, null, null, n.bestRssiDbm,
            if ((n.bestRssiDbm ?: 0) < WEAK_DBM) LinkHealth.WEAK else LinkHealth.OK) }
        return MeshGraphSample(now, SELF, nodes, links, nodes.associate { it.id to listOf(it.id) })
    }
    /** 0.6.48: one node per physical device. Same normalized name ("MINIME" = "Mini-Me") where one entry is bonded and the
     *  types agree (computer/phone/…): the bonded entry survives, with the freshest heard status, best RSSI and both radios. */
    fun norm(n: String?) = n?.lowercase()?.filter { it.isLetterOrDigit() }?.takeIf { it.length >= 3 }
    /** Same physical device: same normalized name AND compatible type, AND one side is bonded or classic (phones rotate BLE
     *  addresses, so an unbonded BLE "razr" folds into the bonded/classic razr). An unclassified BLE twin of a phone counts as a phone. */
    fun sameDevice(a: MeshNode, b: MeshNode): Boolean { val na = norm(a.displayName) ?: return false; if (na != norm(b.displayName)) return false
        val typesOk = a.type == b.type || (setOf(a.type, b.type).let { DevType.PHONE in it && it.all { t -> t == DevType.PHONE || t == DevType.OTHER } })
        val anchor = a.bond == BondUi.PAIRED || b.bond == BondUi.PAIRED || DevType.PHONE in setOf(a.type, b.type)
        return typesOk && anchor }
    fun mergeSame(nodes: List<MeshNode>): List<MeshNode> {
        val out = ArrayList<MeshNode>(); val gone = HashSet<PeerId>()
        nodes.forEach { a -> if (a.id in gone) return@forEach
            val twins = nodes.filter { b -> b.id != a.id && b.id !in gone && sameDevice(a, b) }
            if (twins.isEmpty()) { out += a; return@forEach }
            val group = listOf(a) + twins; gone += twins.map { it.id }
            val keep = group.firstOrNull { it.bond == BondUi.PAIRED } ?: a
            out += keep.copy(reachableNow = group.any { it.reachableNow }, lastSeenMs = group.maxOf { it.lastSeenMs },
                bestRssiDbm = group.mapNotNull { it.bestRssiDbm }.maxOrNull(), capabilities = group.flatMap { it.capabilities }.toSet()) }
        return out }
    /** 0.6.48 tap: nearest node by its PROJECTED on-screen position, within [r] px (≥ 48dp). */
    fun hitTest(nodes: List<MeshNode>, pos: Map<PeerId, V3>, yaw: Float, zoom: Float, w: Float, top: Float, bottom: Float, tx: Float, ty: Float, r: Float): MeshNode? =
        nodes.mapNotNull { n -> pos[n.id]?.let { n to projectIn(it, yaw, zoom, w, top, bottom) } }.minByOrNull { (_, p) -> hypot(p.x - tx, p.y - ty) }
            ?.takeIf { (_, p) -> hypot(p.x - tx, p.y - ty) <= r }?.first
    /** Bonded but nothing heard: "paired, silent" (stays visible). */
    fun silentSuffix(n: MeshNode) = if (n.bond == BondUi.PAIRED && !n.reachableNow) "paired, silent" else if (!n.reachableNow) "not heard" else null
    /** 0.6.51: second label line = status (when not heard) + rate, so the name line never runs off screen. */
    /** Map label 2nd line: silent state, "sending… 12 s" while live, else the last measured rate (never "rate —"). */
    fun subLine(n: MeshNode, bps: Double?, live: Transfers.Live? = null, now: Long = 0L): String = listOfNotNull(silentSuffix(n),
        live?.takeIf { now - it.startMs in 0..FLOW_LIVE_MAX_MS }?.let { (if (it.out) "↑ sending " else "↓ receiving ") + Transfers.secs(now - it.startMs) },
        rateText(bps).takeIf { live == null && bps != null && !bps.isNaN() && bps > 0 && n.reachableNow }).joinToString(" · ")   // 0.6.55 (Da Vinci MM4): no rate beside "silent"
    /** 0.6.53: rate for a device = this session's measured rate, else the last successful transfer in history (survives restarts). */
    fun rateFor(mac: String?): Double? = mac?.let { BtPair.rates[Transfers.norm(it)] ?: Transfers.lastRate(Transfers.all, it) }
    /** Arrow speed = the CURRENT transfer's rate (the just-finished row), not the previous one. */
    fun currentBps(now: Long, recent: List<Xfer>): Double? = recent.firstOrNull { now - it.ts in 0..FLOW_RECENT_MS && it.ok }?.let { Transfers.rateOf(it) }
    /** Raw platform errors ("read failed, socket might closed…") never reach the UI. */
    fun plainMsg(s: String): String = if (Regex("socket|read ret|IOException|timeout|failed:", RegexOption.IGNORE_CASE).containsMatchIn(s)) Transfers.FAIL_TEXT else s
    fun freeOf(r: FloatArray, taken: List<FloatArray>) = taken.none { b -> r[0] < b[2] && b[0] < r[2] && r[1] < b[3] && b[1] < r[3] }
    fun looksLikeMac(s: String) = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(s)

    /** Plain-words reason an action is greyed (SPEC §4: never silently missing). null = allowed. */
    fun reason(n: MeshNode, cap: NodeCap): String? = when {
        cap == NodeCap.PAIR && n.address == null -> "BLE mesh peer: no classic Bluetooth address to pair with"
        cap == NodeCap.PAIR && n.bond == BondUi.PAIRED -> "Already paired"
        cap == NodeCap.PAIR -> null
        n.address == null -> "BLE mesh peer only: file sends need classic Bluetooth"
        cap !in n.capabilities -> "Pair first"
        else -> null }

    /** 0.6.41: dim count = bonded devices not heard (was: every unheard node). */
    fun pairedNotHeard(nodes: List<MeshNode>) = nodes.count { it.bond == BondUi.PAIRED && !it.reachableNow }
    fun hiddenCount(now: Long, classic: Collection<SeenDevice>, ble: Collection<String>, seen: Map<String, Long>, majors: Map<String, Int>, f: MapFilter, shown: Set<DevType>? = null) =
        build(now, classic, ble, seen, majors, MapFilter.ALL).nodes.size - build(now, classic, ble, seen, majors, f, shown).nodes.size
    /** v5 §4 header: three independent counts; null = unknown (shown as —). App peers need BLE mesh on. */
    data class Counts(val heard: Int?, val appPeers: Int?, val paired: Int?)
    fun counts(all: List<MeshNode>, meshOn: Boolean, bondedKnown: Boolean) = Counts(all.count { it.reachableNow },
        if (meshOn) all.count { it.type == DevType.BUGOUT } else null, if (bondedKnown) all.count { it.bond == BondUi.PAIRED } else null)
    fun dash(v: Int?) = v?.toString() ?: "—"
    /** 0.6.43 (Da Vinci): one line from YOU per heard node, plus a dashed line per paired-but-silent node. */
    enum class LineStyle { PEER, OTHER, PAIRED_SILENT, SOS }
    data class LineSpec(val to: PeerId, val style: LineStyle, val widthDp: Float, val alpha: Float, val dash: FloatArray?, val dots: Boolean)
    fun lines(g: MeshGraphSample): List<LineSpec> = g.nodes.map { n -> val l = g.links.firstOrNull { it.b == n.id }
        when { l != null && l.carriesSos -> LineSpec(n.id, LineStyle.SOS, 3f, 1f, null, true)
            n.reachableNow && n.type == DevType.BUGOUT -> LineSpec(n.id, LineStyle.PEER, 3f, 1f, null, true)
            n.reachableNow -> LineSpec(n.id, LineStyle.OTHER, 3f, 1f, null, false)
            // not heard in the last 2 min (paired, or found earlier): still a line, dashed grey. Every visible node gets one, any filter.
            else -> LineSpec(n.id, LineStyle.PAIRED_SILENT, 3f, 0.90f, floatArrayOf(8f, 6f), false) } }
    /** Never a zero-size clip: fall back to the whole canvas. */
    fun clip(top: Float, bottom: Float, h: Float): Pair<Float, Float> = if (bottom - top < 1f || top.isNaN() || bottom.isNaN()) 0f to h else top to bottom
    fun lastSeenText(n: MeshNode, now: Long): String = when { n.lastSeenMs <= 0 -> if (n.bond == BondUi.PAIRED) "paired, silent" else "not seen yet"
        now - n.lastSeenMs < 60_000 -> "seen just now"; else -> "seen ${(now - n.lastSeenMs) / 60_000} min ago" }

    // ---- v4 3D layout + projection (SPEC v4: nodes 0.35 u above ground, link = 3D parabola apex 0.32 × length, tilt 42°) ----
    data class V3(val x: Float, val y: Float, val z: Float)
    data class P2(val x: Float, val y: Float, val scale: Float, val depth: Float)
    const val NODE_H = 0.35f; const val APEX = 0.32f; const val TILT_DEG = 42f
    /** 0.6.52: YOU sits at 42% of the viewport (was 55%): the far half is perspective-compressed, so this uses the empty top and gives the near half room. */
    const val CENTER_Y = 0.42f
    /** Ground position: stronger RSSI = closer ring; golden-angle spread so nodes never stack. */
    fun place(i: Int, rssi: Int?, inner: Boolean = false): V3 { if (inner) { val a = i * 2.39996f; return V3(1.0f * cos(a), 1.0f * sin(a), NODE_H) }
        val r = ringR(rssi ?: -75)
        val a = i * 2.39996f; return V3(r * cos(a), r * sin(a), NODE_H) }
    fun project(p: V3, yawDeg: Float, zoom: Float, w: Float, h: Float, tiltDeg: Float = TILT_DEG, camDist: Float = 6f): P2 {
        val yw = Math.toRadians(yawDeg.toDouble()); val t = Math.toRadians(tiltDeg.toDouble())
        val x1 = p.x * cos(yw) - p.y * sin(yw); val y1 = p.x * sin(yw) + p.y * cos(yw)
        // camera looks down at tilt t: depth axis = y1*cos(t) ... height mixes in
        val depth = (camDist + y1 * cos(t) - p.z * sin(t)).toFloat().coerceAtLeast(0.5f)
        val vy = (-y1 * sin(t) - p.z * cos(t)).toFloat()
        val f = min(w, h) * 0.9f * zoom
        val s = f / depth
        return P2(w / 2 + x1.toFloat() * s, h * MeshGraph.CENTER_Y + vy * s, s / (f / camDist), depth) }
    /** 0.6.44: project into the VISIBLE map viewport [top, bottom) instead of the full canvas (0.6.42/43 centred on the full
     *  screen at 55% height, which sat YOU behind the tall header, so links ran up into it). */
    fun projectIn(p: V3, yawDeg: Float, zoom: Float, w: Float, top: Float, bottom: Float): P2 {
        val vh = (bottom - top).let { if (it.isNaN() || it < 1f) 1f else it }
        val q = project(p, yawDeg, zoom, w, vh); return q.copy(y = q.y + top) }
    /** 0.6.52 collision auto-scaling (Da Vinci). Priority rank (lower = more important): selected, SOS, family, BugOut peers, phones, heard, not heard. */
    fun rank(n: MeshNode, sel: String?, sos: Boolean): Int = when { n.id.hex == sel -> 0; sos -> 1; n.nodeRole == NodeRole.FAMILY -> 2; n.type == DevType.BUGOUT -> 3
        n.type == DevType.PHONE -> 4; n.reachableNow -> 5; else -> 6 }
    /** Per circle (x, y, r at full size): how far it is pushed into a MORE important neighbour, as a fraction of its diameter (0..1). */
    fun overlaps(c: List<FloatArray>, rank: List<Int>): List<Float> = c.indices.map { i -> var m = 0f
        for (j in c.indices) if (j != i && (rank[j] < rank[i] || (rank[j] == rank[i] && j < i))) { val d = hypot(c[i][0] - c[j][0], c[i][1] - c[j][1])
            m = max(m, ((c[i][2] + c[j][2] - d) / (2 * c[i][2])).coerceIn(0f, 1f)) }
        m }
    const val SCALE_MIN = 0.6f; const val SHRINK_AT = 0.10f; const val EASE_MS = 150f
    /** Hysteresis + 150 ms ease: shrink when overlap > 10 %, grow back only at 0, hold in between. Pinned (YOU/selected/SOS) = 1. */
    fun nextScale(cur: Float, overlap: Float, dtMs: Long, pinned: Boolean): Float { if (pinned) return 1f
        val target = when { overlap > SHRINK_AT -> (1f - overlap).coerceIn(SCALE_MIN, 1f); overlap <= 0f -> 1f; else -> cur }
        val step = (1f - SCALE_MIN) * (dtMs.coerceAtLeast(0) / EASE_MS); val d = target - cur   // full 1.0↔0.6 travel in 150 ms
        return (cur + d.coerceIn(-step, step)).coerceIn(SCALE_MIN, 1f) }
    /** Label size 16 → 11 sp with scale; at the minimum and still crowded, the label is just the type icon. */
    fun labelSp(scale: Float) = max(16f, 11f + 5f * ((scale - SCALE_MIN) / (1f - SCALE_MIN)).coerceIn(0f, 1f))
    fun iconOnly(scale: Float, overlap: Float, pinned: Boolean) = !pinned && scale <= SCALE_MIN + 0.02f && overlap > 0.5f
    const val ICON_MIN_DP = 20f
    /** Arc points kept outside both end discs, so a link ends at the node edge instead of under it. */
    fun outside(px: Float, py: Float, ax: Float, ay: Float, ar: Float, bx: Float, by: Float, br: Float) = hypot(px - ax, py - ay) >= ar && hypot(px - bx, py - by) >= br
    /** Particle position along the arc: out lane runs YOU→node, in lane node→YOU, over the whole arc (0.06–0.94). */
    /** 0.6.52 #2: transfer flow on a link. [lanes] +1 = out (YOU→node), −1 = in; width grows with bytes, arrows loop [cycles]× per 2.4 s with throughput. */
    data class Flow(val lanes: Set<Int>, val widthDp: Float, val cycles: Int)
    const val FLOW_RECENT_MS = 20_000L; const val FLOW_LIVE_MAX_MS = 600_000L
    fun flowWidthDp(bytes: Long?): Float = 3f + (if (bytes == null || bytes <= 1000) 0f else log10(bytes / 1000.0).toFloat().coerceIn(0f, 4f)) * 1.25f
    fun arrowCycles(bps: Double?): Int = when { bps == null || bps.isNaN() || bps < 50_000 -> 1; bps < 200_000 -> 2; bps < 1_000_000 -> 3; else -> 4 }
    /** Arrows only while a transfer is live (≤ 10 min) or for 20 s after one finished; idle links stay still (no fake traffic). */
    fun flow(now: Long, live: Transfers.Live?, recent: List<Xfer>, bps: Double?): Flow? {
        val lv = live?.takeIf { now - it.startMs in 0..FLOW_LIVE_MAX_MS }; val rc = recent.filter { now - it.ts in 0..FLOW_RECENT_MS }
        val lanes = (listOfNotNull(lv?.out) + rc.map { it.out }).map { if (it) 1 else -1 }.toSet()
        if (lanes.isEmpty()) return null
        val bytes = (listOfNotNull(lv?.bytes) + rc.map { it.bytes }).maxOrNull()
        return Flow(lanes, flowWidthDp(bytes), arrowCycles(bps)) }
    /** Arrow k of n on a lane at clock t: position along the arc, moving in the lane's direction. */
    fun arrowT(t: Float, cycles: Int, k: Int, n: Int, lane: Int): Float = particleT((if (t.isNaN()) 0f else t) * cycles + k.toFloat() / n, lane)
    fun particleT(t: Float, lane: Int): Float { val u = (if (t.isNaN()) 0.5f else t).mod(1f); val v = if (lane > 0) u else 1f - u; return 0.06f + 0.88f * v }
    /** 0.6.44 label collision avoidance: greedy, nearest-first. Each label tries the centre-facing side, then the other side,
     *  then above/below, then nudged ±1–2 rows; if every slot overlaps a placed label it is dropped (glyph-only node). */
    data class Lbl(val x: Float, val y: Float, val w: Float, val h: Float, val r: Float, val faceLeft: Boolean, val centred: Boolean = false)
    /** 0.6.50: every label is placed (never dropped). Order of tries: full text beside/above/below its node → short (ellipsized)
     *  text in the same slots → short text further up/down the same side with a leader line → forced beside the node.
     *  No label rect may cross [avoid] (YOU's node), and a label never drifts horizontally away from its node. */
    data class Slot(val x: Float, val y: Float, val short: Boolean, val leader: Boolean)
    fun placeLabels(ls: List<Lbl>, minX: Float, maxX0: Float, minY: Float, maxY: Float, avoid: List<FloatArray> = emptyList(), shortW: List<Float>? = null, railTop: Float = Float.MAX_VALUE, fullMaxX: Float = maxX0): List<Slot> {
        val placed = ArrayList<FloatArray>(avoid)
        fun hits(a: FloatArray) = placed.any { b -> a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3] }
        return ls.mapIndexed { i, l -> val gap = l.r + 8f
            // 0.6.53 #2: the rail is bottom-right only: a label wholly above it may use the full width (DESKTOP at the right edge stays by its node)
            val maxX = if (l.y + l.h * 2 < railTop) fullMaxX else maxX0
            fun cands(w: Float, far: Boolean): List<Pair<Float, Float>> { val sA = if (l.faceLeft) l.x - gap - w else l.x + gap; val sB = if (l.faceLeft) l.x + gap else l.x - gap - w
                val ks = if (far) (3..12).flatMap { listOf(it, -it) } else listOf(0, -1, 1)   // 0.6.53: beside (3 rows), then above/below, then forced
                val near = if (far) emptyList() else if (l.centred) listOf(l.x - w / 2 to l.y + gap, l.x - w / 2 to l.y - gap - l.h) else listOf(l.x - w / 2 to l.y + gap, l.x - w / 2 to l.y - gap - l.h)
                return (if (l.centred && !far) near else ks.flatMap { k -> listOf(sA to l.y - l.h / 2 + k * l.h * 1.1f, sB to l.y - l.h / 2 + k * l.h * 1.1f) } + near) }
            fun tryAt(w: Float, far: Boolean): Pair<Float, Float>? { for ((cx, cy) in cands(w, far)) { val x = cx.coerceIn(minX, (maxX - w).coerceAtLeast(minX))
                    val above = kotlin.math.abs(cx - (l.x - w / 2)) < 0.5f   // centred above/below: may slide along the edge as long as it still spans the node
                    if (cy < minY || cy + l.h > maxY || (!far && !above && kotlin.math.abs(x - cx) > l.r + 24f) || (above && (x > l.x + l.r || x + w < l.x - l.r))) continue   // far slots get a leader line, so they may shift
                    val rect = floatArrayOf(x - 2f, cy - 2f, x + w + 2f, cy + l.h + 2f); if (!hits(rect)) { placed += rect; return x to cy } }; return null }
            val sw = shortW?.getOrNull(i) ?: l.w
            // 0.6.53 #2: no far slots / leader lines: a label stays anchored next to its node (forced beside it as a last resort)
            tryAt(l.w, false)?.let { Slot(it.first, it.second, false, false) }
                ?: tryAt(sw, false)?.let { Slot(it.first, it.second, true, false) }
                ?: run { val sA = if (l.faceLeft) l.x - gap - sw else l.x + gap; val sB = if (l.faceLeft) l.x + gap else l.x - gap - sw
                    val x = (if (sA >= minX && sA + sw <= maxX) sA else if (sB >= minX && sB + sw <= maxX) sB else sA).coerceIn(minX, (maxX - sw).coerceAtLeast(minX))   // flip inward at the edge
                    // scan the whole viewport height on this column for a free row before forcing
                    var y = (l.y - l.h / 2).coerceIn(minY, (maxY - l.h).coerceAtLeast(minY))
                    // 0.6.53: forced label still never sits on YOU / another label: step down (then up) past whatever it hits
                    run { val y0 = y; for (k in 0..12) { val yy = if (k % 2 == 0) y0 + (k / 2) * l.h * 1.1f else y0 - ((k + 1) / 2) * l.h * 1.1f
                        if (yy < minY || yy + l.h > maxY) continue; if (!hits(floatArrayOf(x - 2f, yy - 2f, x + sw + 2f, yy + l.h + 2f))) { y = yy; return@run } }
                        avoid.firstOrNull { b -> x < b[2] && b[0] < x + sw && y < b[3] && b[1] < y + l.h }?.let { b -> y = b[3] + 2f } }   // never across YOU
                    placed += floatArrayOf(x, y, x + sw, y + l.h); Slot(x, y, true, false) } } }
    /** 0.6.53 #1: a label faces away from YOU (left of YOU → text on the left). */
    fun faceLeft(nodeX: Float, youX: Float) = nodeX < youX
    /** 0.6.53 #5: YOU's label rect, centred under the dot (gap 2 px below its ring). */
    fun youLabelRect(x: Float, y: Float, ringR: Float, w: Float, h: Float) = floatArrayOf(x - w / 2, y + ringR + 2f, x + w / 2, y + ringR + 2f + h)
    /** 0.6.45: last measured rate this session (bytes/s) or "rate —". No speed test. */
    /** 0.6.53 #9: card shows " · ~x KB/s" only once a rate is measured, never "rate —". */
    fun cardRate(bps: Double?): String = if (bps == null || bps.isNaN() || bps <= 0) "" else " · " + rateText(bps)
    /** 0.6.53 #11: non-breaking spaces so the distance stays on one line. */
    fun noWrap(t: String) = t.replace(' ', '\u00A0')
    fun rateText(bps: Double?): String = when { bps == null || bps.isNaN() || bps <= 0 -> "rate —"
        bps >= 1_000_000 -> "~%.1f MB/s".format(bps / 1_000_000); bps >= 1000 -> "~%.0f KB/s".format(bps / 1000); else -> "~%.0f B/s".format(bps) }
    const val NODE_MIN_DP = 40f; const val TAP_DP = 48f; const val ICON_DP = 24f
    /** Every line gets a soft glow under it (0.6.46). */
    const val GLOW_EXTRA_DP = 4f; const val GLOW_ALPHA = 0.22f
    /** 0.6.46 floor (Da Vinci v4: subtle perspective grid, fades radially). Rings sit at the radii place() uses for these RSSIs,
     *  so a ring label is a signal band, not a measured distance (we don't measure distance). */
    /** 0.6.52 art pass: one small ring label (approx. distance, US units); dBm lives on the card only. */
    val RINGS = listOf(-50 to "", -70 to "mid", -90 to "")
    /** The middle ring's label, approx. distance in the user's units (card bucket: −75…−60 dBm ≈ 9 m). */
    fun ringLabel(key: String): String = if (key == "mid") "~" + Us.scale(9.0) else ""
    const val R_MIN = 2.0f; const val R_MAX = 3.9f   // 0.6.52 device check: 1.3 still put a −53 dBm node on YOU's label
    /** 0.6.52: log-distance radius (path loss n=2, −59 dBm at 1 m, 0.3–60 m) mapped to [R_MIN, R_MAX]: never on top of YOU, spreads far nodes out. */
    fun ringR(rssi: Int): Float { val d = 10.0.pow((-59.0 - rssi.coerceIn(-110, -30)) / 20.0).coerceIn(0.3, 60.0)
        val f = ((log10(d) - log10(0.3)) / (log10(60.0) - log10(0.3))).toFloat().coerceIn(0f, 1f); return R_MIN + f * (R_MAX - R_MIN) }
    const val GRID_ALPHA = 0.30f; const val RING_ALPHA = 0.45f
    fun gridAlpha(dist: Float) = (GRID_ALPHA * (1f - (dist / 4.2f)).coerceIn(0f, 1f)).let { if (it.isNaN()) 0f else it }
    /** Bearing ticks around YOU (ground plane: north = +y, east = +x). Every 30°, N longest. */
    const val TICK_R = 0.62f
    fun bearing(deg: Float, r: Float, z: Float = 0f): V3 { val a = Math.toRadians(deg.toDouble()); return V3((r * sin(a)).toFloat(), (r * cos(a)).toFloat(), z) }
    /** Screen angle (clockwise from up) of map north for a given yaw. */
    fun needleDeg(yawDeg: Float) = -yawDeg
    /** 0.6.53 #4: cardinal letters ride just outside the outer signal ring. */
    fun compassR(): Float = ringR(RINGS.last().first) + 0.3f
    const val DEGREES_SHOW_MS = 1500L
    fun showDegrees(now: Long, rotAt: Long) = rotAt > 0 && now - rotAt in 0..DEGREES_SHOW_MS
    /** Map heading readout: which bearing is "up" on screen, e.g. "Heading 30° NE". */
    fun headingText(yawDeg: Float): String { val h = ((-yawDeg).roundToInt() % 360 + 360) % 360
        val c = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[((h + 22) % 360) / 45]; return "Heading $h° $c" }
    fun tickLabel(deg: Int) = when (deg) { 0 -> "N"; 90 -> "E"; 180 -> "S"; 270 -> "W"; else -> "$deg°" }
    /** 0.6.47 dome lanes: (+1 out, −1 in) → colour. SOS overrides both lanes with red-orange. */
    const val DOME_OUT = 0xFF56B4E9; const val DOME_IN = 0xFFB39DFF; const val DOME_SOS = 0xFFD55E00
    /** 0.6.53 #3 (Da Vinci): an idle link is ONE grey line (dashed when paired but not heard); cyan/violet lanes only while a transfer flows. */
    const val LINK_IDLE = 0xFF8A9099
    fun linkLanes(style: LineStyle, traffic: Boolean): List<Pair<Int, Long>> = if (style == LineStyle.SOS || traffic) domeLanes(style) else listOf(0 to LINK_IDLE)
    fun domeLanes(style: LineStyle): List<Pair<Int, Long>> = if (style == LineStyle.SOS) listOf(1 to DOME_SOS, -1 to DOME_SOS) else listOf(1 to DOME_OUT, -1 to DOME_IN)
    /** N/Fit: largest zoom (≤ 1.6) that keeps YOU + every node inside the viewport with a margin; only YOU (radius 0) or NaN → 1. */
    /** 0.6.51: ring from the smoothed best RSSI (max over ~10 s); no RSSI → outer ring. −50 dBm ≈ the strong ring. */
    fun ringRssi(smoothed: Int?): Int = smoothed ?: -100
    /** Smoothed max RSSI over the last [windowMs]. */
    fun smoothMax(samples: List<Pair<Long, Int>>, now: Long, windowMs: Long = 10_000): Int? = samples.filter { now - it.first in 0..windowMs }.maxOfOrNull { it.second }
    /** 0.6.52: open/N-Fit zoom: fit everything, then back off so the farthest node sits at ~70–80% of the room (labels fit), never past 2.5×. */
    fun spreadZoom(pts: List<V3>, yawDeg: Float, w: Float, top: Float, bottom: Float, margin: Float, railRect: FloatArray?): Float =
        (fitZoom(pts, yawDeg, w, top, bottom, margin, railRect = railRect, maxZ = 3f) * 0.8f).coerceIn(0.5f, 2.5f)
    /** 0.6.53 #7: zoom while a card is open: the user's zoom, reduced just enough that YOU and the selected node sit inside [top, bottom]. */
    fun cardZoom(zoom: Float, you: V3, selected: V3, yawDeg: Float, w: Float, top: Float, bottom: Float, margin: Float): Float {
        var z = zoom; while (z > 0.35f) { if (listOf(you, selected).all { val q = projectIn(it, yawDeg, z, w, top, bottom); q.x in margin..(w - margin) && q.y in (top + margin)..(bottom - margin) }) return z; z /= 1.08f }
        return 0.35f }
    fun fitZoom(pts: List<V3>, yawDeg: Float, w: Float, top: Float, bottom: Float, margin: Float, rightReserve: Float = 0f, railRect: FloatArray? = null, maxZ: Float = 1.6f): Float {
        val r = pts.maxOfOrNull { sqrt(it.x * it.x + it.y * it.y) } ?: 0f
        if (r.isNaN() || r < 1e-3f || w < 1f || bottom - top < 1f) return 1f
        var z = maxZ
        while (z > 0.5f) { val ok = pts.all { val q = projectIn(it, yawDeg, z, w, top, bottom)
                !q.x.isNaN() && !q.y.isNaN() && q.x in margin..(w - margin - rightReserve) && q.y in (top + margin)..(bottom - margin) &&
                (railRect == null || !(q.x > railRect[0] - margin && q.y > railRect[1] - margin)) }   // 0.6.51: never under the rail (untappable)
            if (ok) return z; z /= 1.08f }
        return 0.5f }
    /** Point on the 3D parabola from a to b at t (apex = 0.32 × ground length). [lane] offsets sideways: +1 = out lane, -1 = in lane. */
    fun arc(a: V3, b: V3, t: Float, lane: Int = 0, laneGap: Float = 0.06f): V3 {
        val dx = b.x - a.x; val dy = b.y - a.y; val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-3f)
        val nx = -dy / len * laneGap * lane; val ny = dx / len * laneGap * lane
        val h = APEX * len * 4 * t * (1 - t)
        return V3(a.x + dx * t + nx, a.y + dy * t + ny, a.z + (b.z - a.z) * t + h) }
}

/** 0.6.44 Da Vinci v6: compact header + filters. Each device counted ONCE; BugOut (handshake) wins over its BT type. */
enum class RadioType(val label: String, val types: Set<DevType>) { PHONE("Phones", setOf(DevType.PHONE)), BUGOUT_PEER("BugOutToolKit peers", setOf(DevType.BUGOUT)),
    COMPUTER("Computers", setOf(DevType.COMPUTER)), WEARABLE("Wearables", setOf(DevType.WEARABLE)), AUDIO("Audio", setOf(DevType.AUDIO)),
    OTHER("Other radios", DevClassify.CLUTTER) }
object MeshV6 {
    const val ROW1_DP = 40; const val ROW2_DP = 32; const val STRIP_DP = 40; const val PILL_DP = 24; const val SHEET_FRAC = 0.40f; const val RAIL_DP = 56; const val RAIL_BTNS = 5
    val DEFAULT = RadioType.entries.toSet() - RadioType.OTHER   // Chris 0.6.43: clutter stays hidden unless the Settings escape hatch is on
    fun of(n: MeshNode): RadioType = if (n.type == DevType.BUGOUT) RadioType.BUGOUT_PEER else RadioType.entries.firstOrNull { n.type in it.types } ?: RadioType.OTHER
    /** One count per device (dedupe by MAC when known, else id); a device that is also an app peer counts only as BugOut. */
    fun counts(nodes: List<MeshNode>): Map<RadioType, Int> { val one = LinkedHashMap<String, RadioType>()
        nodes.forEach { n -> val k = n.address ?: n.id.hex; val t = of(n); if (one[k] != RadioType.BUGOUT_PEER) one[k] = t }
        return RadioType.entries.associateWith { t -> one.values.count { it == t } } }
    fun shownTypes(f: Set<RadioType>): Set<DevType> = f.flatMap { it.types }.toSet()
    /** n in "Filter · n" = number of filters turned off from the default; 0 = everything allowed is shown. */
    fun active(f: Set<RadioType>) = DEFAULT.count { it !in f } + (if (RadioType.OTHER in f) 1 else 0)
    fun pill(f: Set<RadioType>, shown: Int, hidden: Int): String? = if (active(f) == 0) null else
        RadioType.entries.filter { it in f }.joinToString(" · ") { it.label.removeSuffix(" peers").removeSuffix(" radios") }.ifEmpty { "Nothing" } + " ($shown shown, $hidden hidden)"
    fun encode(f: Set<RadioType>) = f.joinToString(",") { it.name }
    fun decode(s: String?): Set<RadioType> = s?.split(",")?.mapNotNull { runCatching { RadioType.valueOf(it) }.getOrNull() }?.toSet() ?: DEFAULT
    /** 0.6.48 header chip, e.g. "4 shown · 43 hidden ▾". */
    const val COUNT_HOLD_MS = 2000L
    fun chip(shown: Int, hidden: Int) = "$shown shown · $hidden hidden ▾"
    const val HINT = "Tip: tap a node for options."
    const val HELP = "Speed shows beside a device after a transfer with it. Long-press a node to rename it. App peers need Mesh on in Settings › Mesh › Radios on both phones."
}

/** v5 §7 / 03b pairing stepper. */
enum class PairStep(val label: String) { DISCOVERABLE("Discoverable"), CODE_SHOWN("Code"), HANDSHAKE("Handshake"), CONNECTED("Connected"), TRANSFERRING("Transfer") }
object PairSteps {
    fun step(bond: BondUi?, codeShown: Boolean, sending: Boolean) = when { sending -> PairStep.TRANSFERRING; bond == BondUi.PAIRED -> PairStep.CONNECTED
        bond == BondUi.PAIRING && codeShown -> PairStep.HANDSHAKE; codeShown -> PairStep.CODE_SHOWN; else -> PairStep.DISCOVERABLE }
    /** "482913" -> "482 913"; longer codes grouped in 4s. */
    fun group(code: String) = if (code.length == 6) code.take(3) + " " + code.drop(3) else code.chunked(4).joinToString(" ")
}
/** v2 §9 hooks. Only what exists is wired; the rest answer honestly ("not in this build yet"). */
object MeshHooks {
    fun estimateSend(n: MeshNode, bytes: Long): String = if (n.address == null) "BLE mesh: ${bytes / 1000} KB is too big for 512-byte frames"
        else "Classic Bluetooth share: ~${(bytes / 1000 / 60).coerceAtLeast(1)} min at ~60 KB/s (typical OPP)"
    suspend fun ping(@Suppress("UNUSED_PARAMETER") id: PeerId): Int? = null           // no per-peer ping in the mesh core yet
    fun setRoutePreference(@Suppress("UNUSED_PARAMETER") id: PeerId, @Suppress("UNUSED_PARAMETER") pref: RoutePref) {}
    /** vc139: persists via the pinned-key store; TRUSTED needs an in-person SAS pairing (Trust139.pair). */
    fun setTrust(id: PeerId, t: TrustState): Boolean = Trust139.set(id, t)
    fun bestRoute(id: PeerId): List<PeerId> = listOf(MeshGraph.SELF, id)
    const val NOT_YET = "not in this build yet"
}
