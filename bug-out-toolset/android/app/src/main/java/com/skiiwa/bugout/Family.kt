package com.skiiwa.bugout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/*
 * Day-one family logic (Chris, 2026-10-13):
 * - Family lines are ON by default for logged-in family members; a parent sees each member's spot and route.
 * - Reunion priority: when the parent chooses it, the parent's route to a child may override FEMA / fire /
 *   authority routing. The override is logged in the AuditLog. Both routes are shown.
 * - A blocked reunion path always says WHY, and offers the best alternative or a meet-point.
 */
enum class FamilyRole { PARENT, CHILD, ADULT, PET }
enum class Danger(val label: String) { LOW("Low"), MED("Medium"), HIGH("High") }
data class FamilyMember(val name: String, val role: FamilyRole, val at: LatLon, val place: String, val loggedIn: Boolean = true,
                        val isDog: Boolean = false, val alone: Boolean? = null, val mode: TravelMode = TravelMode.FOOT,
                        val danger: Danger = Danger.LOW, val lastSeenMs: Long = System.currentTimeMillis())

const val FAMILY_COLOR = "#CC79A7"   // v3 palette family; reserved (no category uses it)
const val ME_ID = "Chris (me)"

/** Last-seen age label; old badges keep showing their age (no fading). */
fun ageLabel(lastSeenMs: Long, now: Long = System.currentTimeMillis()): String { val m = ((now - lastSeenMs) / 60000).coerceAtLeast(0); return if (m >= 60) "${m / 60}h" else "${m}m" }

/** "Last updated" clock time on every member photo: latest of location or message. Photos never fade. */
fun lastUpdatedMs(m: FamilyMember, th: MessageThread?) = maxOf(m.lastSeenMs, th?.msgs?.filter { it.from == m.name }?.maxOfOrNull { it.ms } ?: 0L)
fun clockLabel(ms: Long, tz: java.util.TimeZone = java.util.TimeZone.getDefault()): String =
    java.text.SimpleDateFormat("H:mm", java.util.Locale.US).apply { timeZone = tz }.format(java.util.Date(ms))

object SampleFamily {
    // SAMPLE members separated across DFW at real places (coords approximate).
    val members = listOf(
        FamilyMember("Mia (child)", FamilyRole.CHILD, LatLon(32.7299, -97.1197), "Arlington High School, Arlington", alone = false, mode = TravelMode.FOOT, danger = Danger.MED, lastSeenMs = System.currentTimeMillis() - 3 * 60_000L),
        FamilyMember("Noah (child)", FamilyRole.CHILD, LatLon(33.0450, -96.7280), "Plano Senior High, Plano", alone = true, mode = TravelMode.BIKE, danger = Danger.HIGH, lastSeenMs = System.currentTimeMillis() - 12 * 60_000L),
        FamilyMember("Mom (Ruth)", FamilyRole.PARENT, Dfw.SUNDANCE, "Sundance Square, Fort Worth", alone = true, mode = TravelMode.ENGINE, danger = Danger.LOW, lastSeenMs = System.currentTimeMillis() - 3 * 60_000L),
        FamilyMember("Dad (Tom)", FamilyRole.PARENT, LatLon(32.9343, -97.0781), "Main St, Grapevine", alone = true, mode = TravelMode.FOOT, danger = Danger.HIGH, lastSeenMs = System.currentTimeMillis() - 12 * 60_000L),
        FamilyMember("Biscuit (dog)", FamilyRole.PET, LatLon(32.8270, -96.7250), "White Rock Lake, Dallas", isDog = true, alone = true, mode = TravelMode.FOOT, danger = Danger.MED, lastSeenMs = System.currentTimeMillis() - 60 * 60_000L),
    )
    /** Display/sync priority: kids first (top for both parents), then parents, adults, pets. */
    fun ordered(ms: List<FamilyMember>) = ms.sortedBy { when (it.role) { FamilyRole.CHILD -> 0; FamilyRole.PARENT -> 1; FamilyRole.ADULT -> 2; FamilyRole.PET -> 3 } }
}

/** Route home with auto-reroute around blocking hazards (one detour waypoint per hazard, beyond its radius). */
data class HomeRoute(val path: List<LatLon>, val km: Double, val min: Double, val rerouted: List<String>, val atMs: Long,
                     val stillCrosses: List<String> = emptyList(), val steps: List<Step> = emptyList(), val engine: String = "", val estimate: Boolean = false) {
    val clear get() = stillCrosses.isEmpty()
    val makesIt get() = min <= MAX_MINUTES && clear
    fun status(): String = (if (!clear) "No road route avoiding closures" else if (rerouted.isEmpty()) "En route · direct" else "En route · rerouted around " + rerouted.joinToString(", ")) +
        (if (clear) " · ${Us.dist(km)} ~${min.toInt()} min" else "") + " · " + java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(atMs)) +
        (if (estimate) " · ESTIMATE (straight line, no road engine)" else " · $engine")
}
/** Route home = the road engine's route with verified closures as hard excludes. No custom pathfinding. */
object Router {
    fun home(from: LatLon, home: LatLon, mode: TravelMode, hazards: List<Hazard>, engine: RoadEngine = StraightLineFallback,
             walkKmh: Double? = null, now: Long = System.currentTimeMillis()): HomeRoute {
        val near = hazards.filter { crossesHazard(from, home, it) }.map { it.name.substringBefore(" (").removePrefix("Bridge: ") }
        val r = engine.route(RouteReq(listOf(from, home), mode, hazards, walkKmh))
            ?: return HomeRoute(listOf(from, home), haversineKm(from, home) * ROAD_FACTOR, Double.MAX_VALUE, near, now,
                listOf("no ${ValhallaJson.costing(mode)} route avoiding closures"), engine = engine.name)
        // The fallback can't route around anything, so its straight line is still "crossing" those hazards.
        val still = if (r.estimate) hazards.filter { crossesHazard(from, home, it) }.map { it.name.substringBefore(" (") } else emptyList()
        return HomeRoute(r.path, r.km, r.min, if (r.estimate) emptyList() else near, now, still, r.steps, r.engine, r.estimate)
    }
}

/** Two-way location sharing: every logged-in member (and me) sees every other. Location syncs first, kids first. */
// 0.6.14 (Helios/Perseus/tinkabot): ETA travels as numbers in a versioned JSON payload (EtaPayload v2); no display string, no '|' packing.
data class LocationShare(val who: String, val at: LatLon, val timeMs: Long, val child: Boolean, val etaMin: Double? = null, val etaSrc: String? = null, val etaAtMs: Long? = null)
object FamilySync {
    fun visibleTo(viewer: String, all: List<String>) = all.filter { it != viewer }
    /** 0.6.20: family public key (EC P-256). When set, location deltas are sealed with VaultCore.sealTo.
     *  TODO(PR #1 B1): nothing provisions/distributes this key yet, so by default payloads are still plaintext (see report). */
    @Volatile var familyPub: java.security.PublicKey? = null
    const val SEALED_PREFIX = "sealed1:"
    const val HELD_NOTICE = "Family location held: no family key yet (never sent unsealed)"
    /** 0.6.26 (tinkabot gap 3): the ONLY send path for family location. Sealed when sealedFamilySharing is ON (default) and the
     *  family key exists; with no key it returns null (HELD) and the caller keeps it for later. Never returns an unsealed payload.
     *  sealedFamilySharing OFF = no family location goes out (user's choice, warned). */
    fun outgoingLocation(s: LocationShare): SyncDelta? {
        if (!LifeSafety.sealedFamilySharing || familyPub == null) return null
        return locationDelta(s).takeIf { it.payload.startsWith(SEALED_PREFIX) } }
    /** Latest held share per member; flushed through [outgoingLocation] once a key arrives. */
    val held = java.util.concurrent.ConcurrentHashMap<String, LocationShare>()
    fun sendOrHold(member: String, s: LocationShare): SyncDelta? = outgoingLocation(s).also { if (it == null) held[member] = s else held.remove(member) }
    /** Encoder only (tests / opening). App code must send through [outgoingLocation]. */
    fun locationDelta(s: LocationShare): SyncDelta {
        val plain = EtaPayload.encode(EtaPayload(s.at.lat, s.at.lng, s.etaMin, s.etaMin?.let { s.etaSrc }, s.etaMin?.let { s.etaAtMs ?: s.timeMs }))
        val pub = familyPub
        val payload = if (pub != null) SEALED_PREFIX + java.util.Base64.getEncoder().encodeToString(VaultCore.sealTo(pub, plain.toByteArray(Charsets.UTF_8))) else plain
        return SyncDelta("Location", s.who, "upsert", payload, AuthorityTier.CIVILIAN, s.timeMs, s.who) }
    fun openLocation(me: java.security.PrivateKey, payload: String): String? = if (!payload.startsWith(SEALED_PREFIX)) payload
        else runCatching { String(VaultCore.openFrom(me, java.util.Base64.getDecoder().decode(payload.removePrefix(SEALED_PREFIX))), Charsets.UTF_8) }.getOrNull()
    val SOS_KINDS = setOf("SOS", "Help request")
    /** SOS/help first, then location, then kids, then authority priority, then oldest (audit #8). */
    fun order(d: List<SyncDelta>, kids: Set<String>) = d.sortedWith(compareBy<SyncDelta>({ when (it.entity) { in SOS_KINDS -> 0; "Location" -> 1; else -> 2 } },
        { if (it.entityId in kids || it.origin in kids) 0 else 1 }, { -it.priority }, { it.timeMs }))
}

/** Store-and-forward: queue while no link; deliver everything on the next satellite or mesh contact. */
class StoreForward {
    // Each item stays until an END-TO-END ack with its id arrives; a relay handoff alone never deletes it (audit #5).
    private val q = mutableListOf<SyncDelta>()
    private val handedOff = mutableMapOf<String, Int>()      // entityId -> handoff attempts
    var lastSentMs: Long? = null; private set
    var lastVia: String? = null; private set
    /** 0.6.78 #3: last time a REAL reply from this member arrived. Only this clears NOT REACHED; a local radio write never does. */
    var lastHeardMs: Long? = null; private set
    fun heard(now: Long = System.currentTimeMillis()) { lastHeardMs = now }
    val queued get() = q.size
    val awaitingAck get() = q.count { (handedOff[it.entityId] ?: 0) > 0 }
    fun enqueue(d: SyncDelta) { q += d }
    /** Replace any pending item with the same entity + id (no spam for updates), then queue. */
    fun upsert(d: SyncDelta) { q.removeAll { it.entity == d.entity && it.entityId == d.entityId }; q += d }
    fun pending(): List<SyncDelta> = q.toList()
    /** Hand a copy of everything pending to the relay (fire truck, phone, Starlink). Items stay queued for retry. */
    fun contact(via: String, kids: Set<String> = emptySet(), now: Long = System.currentTimeMillis()): List<SyncDelta> {
        val out = FamilySync.order(q.toList(), kids); out.forEach { handedOff[it.entityId] = (handedOff[it.entityId] ?: 0) + 1 }
        if (out.isNotEmpty()) { lastSentMs = now; lastVia = via }; return out
    }
    /** End-to-end delivery confirmation for one id: only now is it removed. */
    fun ack(entityId: String): Boolean { handedOff.remove(entityId); return q.removeAll { it.entityId == entityId } }
    fun attempts(entityId: String) = handedOff[entityId] ?: 0
    /** 0.6.54 (Perseus): plain words. "Last check-in: never", plus what is still waiting, if anything. */
    fun status(): String = "Last check-in: " + (lastSentMs?.let {
        java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(it)) + " via $lastVia" } ?: "never") +
        (if (queued > 0) " · $queued waiting to send" + (if (awaitingAck > 0) " ($awaitingAck not yet confirmed)" else "") else "")
}

/** Two-way family thread over the SAME store-and-forward queue (cache-and-relay). */
/** 0.6.77 #3: "relayed" only when a radio actually handed the frame to at least one peer. */
object MeshSend { const val NO_PEERS = "Not sent: no mesh peers nearby"; fun reached(peers: Int) = peers > 0
    /** 0.6.78 P0: returned when no family mesh key is set; nothing went to any radio. */
    const val NO_KEY = -1
    const val QUEUED_NO_PEERS = "Queued · not sent yet: no BugOutToolKit phone nearby"
    const val QUEUED_NO_KEY = "Queued · not sent: family mesh key not set. Mesh would reach every nearby BugOutToolKit phone, so family text stays on this phone. Use Share instead."
    fun status(r: Int?): String? = when { r == null || r > 0 -> null; r == NO_KEY -> QUEUED_NO_KEY; else -> QUEUED_NO_PEERS } }
/** 0.6.78 P0: the family mesh key. None is provisioned anywhere in the app yet (Vault's family key protects backups only and no
 *  member keys are exchanged), so this stays null and family text is never put on the mesh, sealed or plain. */
object FamilyMeshKey { @Volatile var sealer: ((ByteArray) -> ByteArray)? = null }
enum class MsgStatus(val label: String) { QUEUED("queued"), RELAYED("relayed, no reply yet"), DELIVERED("delivered, no reply yet"), REPLIED("replied"), RECEIVED("") }
data class Msg(val id: String, val from: String, val text: String, val ms: Long, val status: MsgStatus, val via: String? = null, val inReplyTo: String? = null)
fun newId(): String = java.util.UUID.randomUUID().toString()
class MessageThread(val with: String) {
    val msgs = mutableListOf<Msg>()
    fun send(text: String, sf: StoreForward, now: Long = System.currentTimeMillis()): Msg {
        val id = newId()   // UUID: no collisions across sends or phones (audit #8)
        sf.enqueue(SyncDelta("Message", id, "append", text, AuthorityTier.CIVILIAN, now, ME_ID))
        return Msg(id, ME_ID, text, now, MsgStatus.QUEUED).also { msgs += it }
    }
    /** 0.6.78 #4: Send again with the same text reuses the message still queued: no duplicate copies. */
    fun sendOnce(text: String, sf: StoreForward, now: Long = System.currentTimeMillis()): Msg =
        msgs.lastOrNull { it.from == ME_ID && it.status == MsgStatus.QUEUED && it.text == text && sf.pending().any { d -> d.entityId == it.id } } ?: send(text, sf, now)
    /** A relay in reach (fire truck, phone, Starlink) carried copies onward. Still queued until acked. */
    fun relayed(out: List<SyncDelta>, via: String) {
        val ids = out.filter { it.entity == "Message" }.map { it.entityId }.toSet()
        msgs.replaceAll { if (it.id in ids && it.status == MsgStatus.QUEUED) it.copy(status = MsgStatus.RELAYED, via = via) else it }
    }
    /** End-to-end ack from the recipient's phone. */
    fun acked(id: String, sf: StoreForward) { sf.ack(id); msgs.replaceAll { if (it.id == id && it.status in setOf(MsgStatus.QUEUED, MsgStatus.RELAYED)) it.copy(status = MsgStatus.DELIVERED) else it } }
    /** Only the message named by inReplyTo becomes REPLIED (audit #6). A reply also proves delivery of that one. */
    fun receive(text: String, inReplyTo: String?, sf: StoreForward? = null, now: Long = System.currentTimeMillis()) {
        if (inReplyTo != null) { sf?.ack(inReplyTo); msgs.replaceAll { if (it.id == inReplyTo && it.from == ME_ID) it.copy(status = MsgStatus.REPLIED) else it } }
        msgs += Msg(newId(), with, text, now, MsgStatus.RECEIVED, inReplyTo = inReplyTo); sf?.heard(now)
    }
}

data class ReunionCheck(val ok: Boolean, val reasons: List<String>, val km: Double, val min: Double,
                        val alternative: String?, val meetPoint: Hotspot?)

object Reunion {
    private fun reasonFor(h: Hazard): String {
        val n = h.name
        return when {
            n.startsWith("Bridge: ") -> "Bridge down: " + n.removePrefix("Bridge: ").substringBeforeLast(" (")
            n.contains("Bridge", ignoreCase = true) -> "Bridge down: " + n.substringBefore(" (")
            else -> "Road damaged: " + n.substringBefore(" (")
        }
    }
    fun check(from: LatLon, to: LatLon, tier: TravelMode, hazards: List<Hazard>, hasFuel: Boolean,
              hot: List<Hotspot> = emptyList(), road: RoadRoute? = null, engineUp: Boolean = false, meet: Hotspot? = null): ReunionCheck {
        val km = road?.km ?: (haversineKm(from, to) * ROAD_FACTOR); val min = road?.min ?: if (engineUp) Double.MAX_VALUE else km / tier.kmh * 60
        val reasons = mutableListOf<String>()
        if (road == null && engineUp) reasons += "No ${ValhallaJson.costing(tier)} road route avoiding closures"
        if (road == null || road.estimate) hazards.filter { crossesHazard(from, to, it) }.forEach { reasons += reasonFor(it) }
        if (min > MAX_MINUTES && min != Double.MAX_VALUE) reasons += "Not reachable ${when (tier) { TravelMode.FOOT -> "on foot"; TravelMode.BIKE -> "by bike"; TravelMode.ENGINE -> "by car"; TravelMode.SEMI -> "by semi" }} (${Us.dist(km)}, ~${min.toInt()} min${if (road?.estimate != false) " est." else ""})"
        if ((tier == TravelMode.ENGINE || tier == TravelMode.SEMI) && !hasFuel) reasons += "No fuel"
        if (reasons.isEmpty()) return ReunionCheck(true, emptyList(), km, min, null, null)
        val faster = TravelMode.entries.firstOrNull { it.kmh > tier.kmh && (it != TravelMode.ENGINE || hasFuel) }
        val alt = when {
            road != null && !road.estimate && faster != null && reasons.all { it.startsWith("Not reachable") } -> "Try ${faster.label} (re-route to check time)"
            road == null && faster != null && reasons.all { it.startsWith("Not reachable") } && km / faster.kmh * 60 <= MAX_MINUTES -> "Switch to ${faster.label}: ~${(km / faster.kmh * 60).toInt()} min est."
            reasons.any { it == "No fuel" } -> "Go by bike instead"
            else -> null
        }
        return ReunionCheck(false, reasons, km, min, alt, meet ?: if (road == null || road.estimate) meetPoint(from, to, hot, hazards) else null)
    }
    /** Meet point from the engine: candidate public places, matrix times from both sides, minimise the longer leg. */
    fun meetPointRoad(engine: RoadEngine, a: LatLon, b: LatLon, mode: TravelMode, hot: List<Hotspot>, excludes: List<Hazard>): Hotspot? {
        val mid = LatLon((a.lat + b.lat) / 2, (a.lng + b.lng) / 2)
        val cand = hot.filter { it.cat in Tunables.meetCats }.sortedBy { haversineKm(mid, it.at) }.take(Tunables.meetCandidates)   // 0.6.15 item 6
        if (cand.isEmpty()) return null
        val m = engine.matrix(listOf(a, b), cand.map { it.at }, mode, excludes) ?: return null
        return cand.indices.mapNotNull { j -> val ta = m[0][j]; val tb = m[1][j]; if (ta == null || tb == null) null else j to maxOf(ta, tb) }.minByOrNull { it.second }?.let { cand[it.first] }
    }
    /** Meet-point: a public place both sides can approach without crossing a hazard, minimising the longer leg. */
    fun meetPoint(a: LatLon, b: LatLon, hot: List<Hotspot>, hazards: List<Hazard>): Hotspot? =
        hot.asSequence().filter { it.cat in setOf("nss_shelter", "community", "fire", "police", "rec", "hospital", "bigbox") }
            .filter { h -> hazards.none { crossesHazard(a, h.at, it) || crossesHazard(b, h.at, it) } }
            .minByOrNull { maxOf(haversineKm(a, it.at), haversineKm(b, it.at)) }
}

/** Map overlay item: a line (2+ points) or a point (1 point, optional member id for tap menus). */
data class Ov(val path: List<LatLon>, val color: String, val dashed: Boolean = false, val label: String = "", val member: String? = null,
              val icon: String = "person", val badge: String = "", val badgeColor: String = "#1B5E20", val stamp: String = "",
              /** 0.6.56: route kind + variant (member index / plan rank) -> RouteStyles hook. null = legacy colour/dash. */
              val kind: RouteKind? = null, val variant: Int = 0) {
    fun style(): RouteStyle = kind?.let { RouteStyles.of(it, variant) }
        ?: RouteStyle("legacy", color, RouteClass.CONTEXT, RouteStyle.Dash.OTHER)   // 0.6.57: unkinded lines draw as thin errand-style lines
}

/** 0.6.54 (Skippy 3): "NOT REACHED" rule. Setting: minutes since last check-in before a High-danger member is flagged (default 10). */
object ReachRule {
    var staleMin = 10.0; set(v) { field = v; Tunables.warnRange("family.notReachedMin", v, 1.0, 120.0) }
    /** 0.6.78 #3: pass the member's last REPLY time (StoreForward.lastHeardMs), never the last local send. */
    fun notReached(d: Danger, lastHeardMs: Long?, now: Long) = d == Danger.HIGH && (lastHeardMs == null || now - lastHeardMs > staleMin * 60_000)
    fun banner(name: String, meshOn: Boolean) = "NOT REACHED: $name" + if (meshOn) " · no check-in yet" else " · no check-in yet (mesh is off; Settings › Mesh › Radios)"
}

/** 0.6.76 (Chris 11:34/11:35): sample/demo data (SeedRepository routes A-D, sample family) appears ONLY when Demo mode is ON.
 *  Default OFF, labelled in Settings. */
object DemoMode {
    const val PREF = "demoMode"
    var on by androidx.compose.runtime.mutableStateOf(false)
    fun load(c: android.content.Context) { on = c.getSharedPreferences("general", 0).getBoolean(PREF, false) }
    fun set(c: android.content.Context, v: Boolean) { on = v; c.getSharedPreferences("general", 0).edit().putBoolean(PREF, v).apply() }
}

/** 0.6.76 (Chris 11:37): member types picked when adding someone by hand. */
enum class MemberType(val label: String, val role: FamilyRole, val dog: Boolean = false) {
    MOM("Mom", FamilyRole.PARENT), DAD("Dad", FamilyRole.PARENT), DAUGHTER("Daughter", FamilyRole.CHILD), SON("Son", FamilyRole.CHILD),
    SPOUSE("Spouse", FamilyRole.ADULT), GRANDPARENT("Grandparent", FamilyRole.ADULT), DOG("Dog", FamilyRole.PET, true), CAT("Cat", FamilyRole.PET),
    OTHER_PET("Other pet", FamilyRole.PET), SHELTER("Shelter", FamilyRole.ADULT), FRIEND("Friend", FamilyRole.ADULT), CUSTOM("Custom", FamilyRole.ADULT) }
data class StoredMember(val name: String, val type: MemberType, val lat: Double? = null, val lng: Double? = null, val place: String = "",
                        val atMs: Long = 0L, val seeded: Boolean = false,
                        // vc126c item 3 B (f8fc1170): nullable so old Gson rows load; read through Fam126 for defaults. On-device only (C-3).
                        val rel: String? = null, val trust: Int? = null, val pickup: Boolean? = null, val emergency: Boolean? = null, val maxMi: Int? = null)

/** 0.6.76: user-added family (prefs "family"). Empty by default; family routing OFF by default and only switchable on the Family
 *  screen. Nothing family (cards, routes, startup routing) runs until routing is ON and there is at least one member. */
object FamilyStore {
    private const val P = "family"; const val ROUTING = "routingOn"; const val EVER = "everActivated"; const val MEMBERS = "members"
    val SAMPLE_NAMES = setOf("Mia (child)", "Noah (child)", "Mom (Ruth)", "Dad (Tom)", "Biscuit (dog)", "Ruth")
    var members by androidx.compose.runtime.mutableStateOf<List<StoredMember>>(emptyList())
    var routingOn by androidx.compose.runtime.mutableStateOf(false)
    private val gson = com.google.gson.Gson()
    fun decode(s: String?): List<StoredMember> = runCatching { gson.fromJson(s ?: "[]", Array<StoredMember>::class.java).toList() }.getOrDefault(emptyList())
    /** Upgrade rule (Chris 11:35): drop identifiable seeded samples ONLY if a family pathing setup was never activated. No prompt. */
    fun migrate(ms: List<StoredMember>, everActivated: Boolean): List<StoredMember> =
        if (everActivated) ms else ms.filterNot { it.seeded || it.name in SAMPLE_NAMES }
    fun load(c: android.content.Context) { val p = c.getSharedPreferences(P, 0)
        val ever = p.getBoolean(EVER, false); val raw = decode(p.getString(MEMBERS, null)); val m = migrate(raw, ever)
        if (m.size != raw.size) p.edit().putString(MEMBERS, gson.toJson(m)).apply()
        members = m; routingOn = p.getBoolean(ROUTING, false) }
    fun save(c: android.content.Context) { c.getSharedPreferences(P, 0).edit().putString(MEMBERS, gson.toJson(members)).apply() }
    fun setRouting(c: android.content.Context, on: Boolean) { routingOn = on
        c.getSharedPreferences(P, 0).edit().putBoolean(ROUTING, on).apply { if (on) putBoolean(EVER, true) }.apply() }
    fun add(c: android.content.Context, m: StoredMember) { members = members.filterNot { it.name.equals(m.name, true) } + m; save(c) }
    fun remove(c: android.content.Context, name: String) { members = members.filterNot { it.name == name }; save(c) }
    fun active(ms: List<StoredMember> = members, on: Boolean = routingOn) = on && ms.isNotEmpty()
    /** Members that can be drawn/routed: active setup + a known spot. */
    fun live(ms: List<StoredMember> = members, on: Boolean = routingOn): List<FamilyMember> = if (!active(ms, on)) emptyList() else ms.mapNotNull { s ->
        if (s.lat == null || s.lng == null) null else FamilyMember("${s.name} (${s.type.label.lowercase()})", s.type.role, LatLon(s.lat, s.lng), s.place.ifBlank { "last known spot" },
            isDog = s.type.dog, alone = null, lastSeenMs = if (s.atMs > 0) s.atMs else System.currentTimeMillis()) }
}

/** 0.6.76 (Skippy P1): never route from Home/DFW center by accident, and label old member spots. */
/** 0.6.77 #6/#7: Home/Work set and replace wording. */
object HomeWork { const val SET_HOME = "🏠 Set as Home"; const val SET_WORK = "💼 Set as Work"
    const val MOVE_HOME = "🏠 Move Home here"; const val MOVE_WORK = "💼 Move Work here"   // vc113 item 3 (long-press menu)
    fun needsConfirm(alreadySet: Boolean) = alreadySet
    /** vc113 MF3.1: the menu label uses the same predicate as the confirm, so "Move" always means the Replace dialog comes next. */
    fun homeLabel(alreadySet: Boolean) = if (needsConfirm(alreadySet)) MOVE_HOME else SET_HOME
    fun workLabel(alreadySet: Boolean) = if (needsConfirm(alreadySet)) MOVE_WORK else SET_WORK
    fun title(what: String) = "Replace $what?"
    fun body(what: String) = "$what is already set. Replace it with this place?"
    /** 0.6.78 #5/#6: one rotation-safe pending choice (a Place, never a lambda). Clearing asks too, like Replace. */
    const val CLEAR_HOME = "clear:Home"; const val CLEAR_WORK = "clear:Work"
    fun isClear(kind: String) = kind.startsWith("clear:")
    fun what(kind: String) = kind.removePrefix("clear:")
    fun dialogTitle(kind: String, exists: Boolean) = if (isClear(kind)) "Clear ${what(kind)}?" else if (exists) title(kind) else "Set $kind here?"
    fun dialogBody(kind: String, exists: Boolean) = if (isClear(kind)) "${what(kind)} will be removed. Routes that start from ${what(kind)} will need a new start."
        else if (exists) body(kind) else "Make this place $kind?"
    fun confirmLabel(kind: String, exists: Boolean) = if (isClear(kind)) "Clear" else if (exists) "Replace" else "Set $kind" }
object FamilyStart {
    const val NO_FIX = "No GPS fix: choose where to start"
    /** 0.6.77 #5: shown instead of any minutes/miles that would need my position. */
    const val NO_FIX_DASH = "— (no GPS fix)"
    fun reachLine(hasStart: Boolean, min: Double): String = when { !hasStart -> NO_FIX_DASH; min == Double.MAX_VALUE || min.isNaN() -> "— no road route"; else -> "~${min.toInt()} min by road" }
    const val STALE_MIN = 10
    fun staleLabel(lastSeenMs: Long, now: Long = System.currentTimeMillis()): String? { val m = ((now - lastSeenMs) / 60000).toInt()
        return if (m > STALE_MIN) "from last known spot, $m min old" else null }
}
