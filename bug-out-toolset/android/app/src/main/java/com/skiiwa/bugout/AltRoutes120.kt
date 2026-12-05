package com.skiiwa.bugout

import androidx.compose.ui.layout.onSizeChanged

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * vc120 Alt Routes (davinci-alt-routes-vc120-v1 11bbce50 + v1-b 086a1cc1 placement + v1-c 1234258f rulings), Saxon gates
 * a9449abf (G-1..G-3), 817d7cd5 (H-1, H-2), c374f156 (C.4).
 * One tap = one batch of on-device router calls (Valhalla, the existing RouteReq / costing; no new provider). No auto-refresh.
 * Options: Fastest, No tolls (use_tolls=0), Fewer turns (maneuver_penalty 45 s, other costing unchanged), Trucker (truck costing).
 * vc121 F-2 (v1-d 2742a40a + copy f292f7bd, Saxon a760280c; replaces v1-c Rulings 1 and 3): warn, don't block. No tolls on a hazmat load
 * runs hazmat costing + use_tolls=0; Trucker with no saved profile runs a car route; FLAGGED/HIDDEN alternates are drawn and choosable.
 * Each carries an [F2.Tag]; "Use" on a tagged card asks once ([F2Confirm121Dialog]).
 * Every request carries the trip's truck / hazmat / restriction costing (G-2). Logs: counts and option names only (G-3).
 */
object Alt120 {
    enum class Kind(val label: String, val key: String, val code: Char, val dash: List<Float>) {
        FASTEST("Fastest", "F120", 'F', listOf(2f, 1.5f)), NO_TOLLS("No tolls", "T120", 'T', listOf(1f, 1f)),
        FEWER_TURNS("Fewer turns", "W120", 'W', listOf(4f, 1.5f)), TRUCKER("Trucker", "K120", 'K', listOf(3f, 1f, 1f, 1f)) }
    enum class Phase { IDLE, GENERATING, RESULTS }
    enum class St { LOADING, READY, SAME, FAILED, HAZ_OFF, SET_TRUCK, SAME_FAST, SAME_F124 }   // vc122 K-1: SAME_FAST = slim car-route Trucker row

    const val MANEUVER_PENALTY_S = 45; const val TIMEOUT_MS = 10_000L; const val EXPIRE_MS = 5 * 60_000L; const val EXPIRE_KM = 2.0
    const val DUP_FRAC = 0.95; const val NEAR_M = 30.0; const val SAMPLES = 200
    const val GAP_BELOW_TAB_DP = 12f; const val RING_DP = 2.5f; const val GLYPH_DP = 24f; const val SWATCH_DP = 24f; const val CASING_EXTRA_DP = 2f
    const val CORE_MINUS_DP = 2f; const val PREVIEW_MINUS_DP = 0f   // vc123 (v1-b): previewed = solid at the active core (6dp at z16)
    const val ID_PREFIX = "v120:"

    const val HEADER = "Alternate routes"; const val CURRENT = "Current"; const val USE = "Use this route"; const val TOLLS = "Tolls"
    const val SAME = "Same as current"; const val NONE = "No better routes found"; const val FAIL = "Couldn't get this route · Retry"
    const val OFFLINE = "Alternates need a connection"; const val HAZ_OFF = "Not available with hazmat load"; const val SET_TRUCK = "Set truck size"
    const val SAME_FAST = "Same as Fastest · $SET_TRUCK"   // vc122 K-1 (Saxon f3ff4d01)
    const val FLAGGED = "◆ Not verified for this load"
    const val TB_NONE = "Alt routes, unavailable, set a destination"; const val TB_IDLE = "Alt routes"; const val TB_GEN = "Alt routes, generating, tap to cancel"
    fun tbResults(n: Int) = "Alt routes, $n options"

    // ---- settings (Settings › Map & Routing › Route options) ----
    val DEFAULT = Kind.values().toList()
    var enabled by mutableStateOf(DEFAULT)
    fun encode(ks: List<Kind>) = ks.joinToString("") { it.code.toString() }
    fun decode(s: String?): List<Kind> = if (s == null) DEFAULT else Kind.values().filter { s.contains(it.code) }
    fun load(ctx: android.content.Context) { enabled = Tolls124.load(ctx.getSharedPreferences("alt120", 0)) }   // vc124: + the "Tolls" switch (migrated once)
    fun save(ctx: android.content.Context, ks: List<Kind>) { enabled = Kind.values().filter { it in ks }; ctx.getSharedPreferences("alt120", 0).edit().putString("opts", encode(enabled)).apply() }

    // ---- requests ----
    /** The trip as the host sees it. [from] = where you are now (or the route start); current = what is left of the active route. */
    data class Trip(val key: String, val from: LatLon, val to: LatLon, val mode: TravelMode, val excludes: List<Hazard>, val hz: Hazmat.Trip?,
                    val engine: RoadEngine, val curPath: List<LatLon>, val curKm: Double, val curMin: Double, val curSteps: Int,
                    val curTolls: Boolean, val truckSaved: Boolean, val verified: Boolean) {
        val online get() = engine !== StraightLineFallback }
    sealed interface Pre { data class Run(val req: RouteReq) : Pre; data class Off(val st: St) : Pre }
    fun base(t: Trip): RouteReq = Hazmat.req(RouteReq(listOf(t.from, t.to), t.mode, t.excludes), t.hz)
    fun pre(k: Kind, t: Trip): Pre { val b = base(t); return when (k) {
        Kind.FASTEST -> Pre.Run(b)
        Kind.NO_TOLLS -> Pre.Run(b.copy(extra = mapOf("use_tolls" to 0)))   // vc121 F-2 R1-d: hazmat costing (from base) + use_tolls=0, tagged
        Kind.FEWER_TURNS -> Pre.Run(b.copy(extra = mapOf("maneuver_penalty" to MANEUVER_PENALTY_S)))                  // v1-c ruling 2
        Kind.TRUCKER -> if (!t.truckSaved) Pre.Run(Hazmat.req(RouteReq(listOf(t.from, t.to), TravelMode.ENGINE, t.excludes), t.hz))   // vc121 F-2 R3-d: car route, tagged
            else Pre.Run(Hazmat.req(RouteReq(listOf(t.from, t.to), TravelMode.SEMI, t.excludes), t.hz)) } }
    /** Merged into the request's costing options by [ValhallaJson.routeRequest]. vc121 F-2 R1-d: No tolls rides a hazmat request too (tagged). */
    fun mergeExtra(o: JSONObject, r: RouteReq) { r.extra.forEach { (k, v) -> o.put(k, v) } }

    // ---- result rules (A4) ----
    /** Share of [a]'s length (sampled) that lies within [NEAR_M] of [b]. */
    fun overlap(a: List<LatLon>, b: List<LatLon>): Double { if (a.isEmpty() || b.isEmpty()) return 0.0
        val step = maxOf(1, a.size / SAMPLES); val pts = a.indices.step(step).map { a[it] } + a.last()
        return pts.count { RouteAhead.distM(it, b) <= NEAR_M }.toDouble() / pts.size }
    fun same(a: List<LatLon>, b: List<LatLon>) = overlap(a, b) >= DUP_FRAC
    /** Fraction along [a] of the point furthest from [b] (the callout spot). */
    fun spot(a: List<LatLon>, b: List<LatLon>): Double { if (a.size < 2 || b.isEmpty()) return 0.5
        val step = maxOf(1, a.size / SAMPLES); val i = a.indices.step(step).maxBy { RouteAhead.distM(a[it], b) }; return i.toDouble() / (a.size - 1) }

    fun etaDelta(dMin: Double): String = Other124.eta(dMin)   // vc124 M.3: "Same time" under 0.5 min, "+1 h 12 min" from 60
    fun distDelta(dKm: Double): String { val v = if (Us.metric) dKm else dKm * Us.MI_PER_KM; val u = if (Us.metric) "km" else "mi"
        val r = (v * 10).roundToInt() / 10.0; return when { r == 0.0 -> "same distance"; r > 0 -> "+%.1f %s".format(r, u); else -> "−%.1f %s".format(-r, u) } }

    data class Card(val kinds: List<Kind>, val st: St, val route: RoadRoute? = null, val show: AltRoutes.Show = AltRoutes.Show.CHOOSABLE,
                    val eta: String = "", val dist: String = "", val tolls: Boolean = false, val spot: Double = 0.5,
                    val tag: F2.Tag? = null, val car: Boolean = false,
                    /** vc124: 1 / 2 = a Valhalla alternate of the Fastest request ("Via <road>" card, [Other124]); 0 = a named option. */
                    val other: Int = 0, val label: String? = null, val line2: String? = null) {
        val kind get() = kinds.first(); val dashKey get() = if (other > 0) Other124.key(other) else kind.key; val id get() = ID_PREFIX + dashKey
        /** E-2: a car-route Trucker is named "Trucker (car route)" everywhere (card, TalkBack, callout). */
        val name get() = label ?: kinds.joinToString(" · ") { if (it == Kind.TRUCKER && car) F2.CAR_TRUCKER else it.label }
        /** vc121 F-2 G-2-d: FLAGGED / HIDDEN ready routes are drawn and choosable, always with their tag. */
        val drawn get() = st == St.READY && route != null
        val usable get() = drawn
        val callout get() = (if (tag != null) "⚠ " else "") + "$name $eta"
        val text get() = when (st) { St.LOADING -> "…"; St.READY -> line2 ?: listOf(eta, dist).joinToString(" · ")
            St.SAME -> SAME; St.FAILED -> FAIL; St.HAZ_OFF -> HAZ_OFF; St.SET_TRUCK -> SET_TRUCK; St.SAME_FAST -> SAME_FAST; St.SAME_F124 -> Other124.SAME_FAST } }

    /** Router results -> cards in Settings order: same-as-current, Fewer-turns-must-have-fewer (C.2), mutual duplicates merged, restriction class. */
    fun resolve(t: Trip, got: List<Pair<Kind, RoadRoute?>>, off: List<Pair<Kind, St>>, order: List<Kind>, others: List<RoadRoute> = emptyList()): List<Card> {
        val routes = got.toMap().toMutableMap()
        val fast = routes[Kind.FASTEST]; val few = routes[Kind.FEWER_TURNS]
        val fewIntoFast = fast != null && few != null && few.steps.size > fast.steps.size   // C.2: more maneuvers than Fastest = no better than Fastest
        val main = AltRoutes.Option("cur", t.curMin, t.curKm, tolls = t.curTolls)
        val cards = ArrayList<Card>()
        order.forEach { k ->
            off.firstOrNull { it.first == k }?.let { cards += Card(listOf(k), it.second); return@forEach }
            if (got.none { it.first == k }) return@forEach
            val r = routes[k]
            if (r == null) { cards += Card(listOf(k), St.FAILED); return@forEach }
            val hzOn = t.hz?.on == true; val car = k == Kind.TRUCKER && !t.truckSaved; val o = AltRoutes.of(k.key, r)
            val show = if (t.verified) AltRoutes.Show.FLAGGED   // online-verified hazmat main: an offline alternate is not verified for this load
                else AltRoutes.plan(main, listOf(o), hzOn).firstOrNull()?.show ?: AltRoutes.Show.HIDDEN
            val tag = F2.tag(k, hzOn, car, show != AltRoutes.Show.CHOOSABLE, (hzOn && o.hazmat != null) || t.verified, o.truckBreak != null)
            if (k == Kind.FEWER_TURNS && fewIntoFast) { cards.firstOrNull { Kind.FASTEST in it.kinds }?.let { c -> cards[cards.indexOf(c)] = c.copy(kinds = c.kinds + k, tag = F2.worse(c.tag, tag)); return@forEach } }
            if (same(r.path, t.curPath)) { cards += Card(listOf(k), St.SAME); return@forEach }
            // vc124 M.2: toll and no-toll never share a card; No tolls keeps its own card ("Same as Fastest" when the paths match).
            val dup = cards.indexOfFirst { c -> c.st == St.READY && c.route != null && Other124.dup(r, c.route.path, c.route.tolls == true) }
            if (k == Kind.NO_TOLLS && dup >= 0) { cards += if (Kind.FASTEST in cards[dup].kinds) Card(listOf(k), St.SAME_F124)
                else Card(listOf(k), St.READY, r, show, etaDelta(r.min - t.curMin), distDelta(r.km - t.curKm), r.tolls == true, spot(r.path, t.curPath), tag, car); return@forEach }
            // vc122 K-1: a no-profile (car-route) Trucker identical to Fastest folds into a slim "Same as Fastest · Set truck size" row;
            // Fastest is a car route on a car trip, so it keeps its own (no) tag. On a hazmat load the car Trucker's HAZMAT tag still merges (worse-wins).
            if (dup >= 0 && K1.fold(car, tag, cards[dup].kinds)) { cards += Card(listOf(k), St.SAME_FAST); return@forEach }
            if (dup >= 0) { cards[dup] = cards[dup].copy(kinds = cards[dup].kinds + k, tag = F2.worse(cards[dup].tag, tag), car = cards[dup].car || car); return@forEach }
            cards += Card(listOf(k), St.READY, r, show, etaDelta(r.min - t.curMin), distDelta(r.km - t.curKm), r.tolls == true, spot(r.path, t.curPath), tag, car) }
        return cards + Other124.cards(t, routes[Kind.FASTEST], others, cards) }
    /** All options duplicates of the current route (A4): one line, button back to idle. */
    fun allSame(cards: List<Card>) = cards.isNotEmpty() && cards.any { it.st == St.SAME } && cards.none { it.st == St.READY || it.st == St.FAILED }

    /** vc121 F-1 (pure): follow pauses only while a drawn preview is selected in the results. */
    fun holds(preview: String?, phase: Phase) = preview != null && phase == Phase.RESULTS
    // ---- session ----
    val session = Session(CoroutineScope(SupervisorJob() + Dispatchers.Default))
    class Session(private val scope: CoroutineScope, private val log: (String) -> Unit = { m -> BLog.i("BugOutAlt") { m } }) {
        var phase by mutableStateOf(Phase.IDLE); private set
        var cards by mutableStateOf<List<Card>>(emptyList()); private set
        var note by mutableStateOf<String?>(null); private set
        var preview by mutableStateOf<String?>(null); private set
        var sheet by mutableStateOf(false); private set
        var fitTick by mutableIntStateOf(0); private set
        /** vc121 F-2: the card id waiting on the one confirm (null = no dialog). */
        var confirm by mutableStateOf<String?>(null); private set
        private val okd = HashSet<String>(); private var okKey: String? = null
        var hasRoute by mutableStateOf(false)
        var trip: Trip? = null
        var onUse: (RoadRoute) -> Unit = {}; var onTruck: () -> Unit = {}; var onSearch: () -> Unit = { Wire86.open = "search" }
        val inFlight = AtomicInteger(0); val calls = AtomicInteger(0)
        private var job: Job? = null; private var gen = 0
        private var bornAt = 0L; private var bornWhere: LatLon? = null; private var bornKey: String? = null
        private var lastTrip: Trip? = null; private val reqs = HashMap<Kind, RouteReq>()
        val count get() = cards.count { it.drawn }
        fun talkback() = when { !hasRoute -> TB_NONE; phase == Phase.GENERATING -> TB_GEN; phase == Phase.RESULTS -> tbResults(count); else -> TB_IDLE }

        /** The button. Generating: a second tap cancels. Results: re-shows the sheet. No route: opens Search. Never more than one batch per tap. */
        fun tap(now: Long = System.currentTimeMillis()) { when {
            phase == Phase.GENERATING -> cancel()
            phase == Phase.RESULTS -> sheet = true
            else -> { val t = trip; if (t == null || !hasRoute) { onSearch(); return }; start(t, now) } } }

        private fun start(t: Trip, now: Long) { clear(); val my = ++gen; lastTrip = t
            if (!t.online) { note = OFFLINE; sheet = true; return }
            val order = enabled; val off = ArrayList<Pair<Kind, St>>(); reqs.clear()
            order.forEach { k -> when (val p = pre(k, t)) { is Pre.Off -> off += k to p.st; is Pre.Run -> reqs[k] = p.req } }
            bornAt = now; bornWhere = t.from; bornKey = t.key
            if (reqs.isEmpty()) { finish(t, emptyList(), off, order); return }
            phase = Phase.GENERATING
            val batch = reqs.toList()
            log("alternates: ${batch.size} requests")
            job = scope.launch { var others = emptyList<RoadRoute>()   // vc124: the Fastest request asks for Other124.ALTS alternates (same batch, G-3)
                val got = batch.map { (k, r) -> if (k == Kind.FASTEST) { val all = fetchAll(t.engine, r.copy(alternates = Other124.ALTS)); others = all.drop(1); k to all.firstOrNull() } else k to fetch(t.engine, r) }
                if (my == gen) finish(t, got, off, order, others) } }
        private fun finish(t: Trip, got: List<Pair<Kind, RoadRoute?>>, off: List<Pair<Kind, St>>, order: List<Kind>, others: List<RoadRoute> = emptyList()) {
            val cs = resolve(t, got, off, order, others)
            log("alternates: ${cs.count { it.drawn }} drawn, ${cs.count { it.st == St.FAILED }} failed")
            if (allSame(cs)) { cards = emptyList(); note = NONE; phase = Phase.IDLE; sheet = true; return }
            cards = cs; phase = Phase.RESULTS; sheet = true }
        private suspend fun fetchAll(e: RoadEngine, r: RouteReq): List<RoadRoute> { inFlight.incrementAndGet(); calls.incrementAndGet()
            return try { withTimeoutOrNull(TIMEOUT_MS) { runInterruptible(Dispatchers.IO) { e.routes(r) } }.orEmpty().filter { RoadOnly.isRoad(it) }.map { it.copy(mode = r.mode) } }
                catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (x: Exception) { emptyList() }
                finally { inFlight.decrementAndGet() } }
        private suspend fun fetch(e: RoadEngine, r: RouteReq): RoadRoute? { inFlight.incrementAndGet(); calls.incrementAndGet()
            return try { withTimeoutOrNull(TIMEOUT_MS) { runInterruptible(Dispatchers.IO) { e.route(r) } }?.takeIf { RoadOnly.isRoad(it) }?.copy(mode = r.mode) }
                catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (x: Exception) { null }
                finally { inFlight.decrementAndGet() } }

        /** "Couldn't get this route · Retry": re-runs only that option. */
        fun retry(k: Kind) { val t = lastTrip ?: return; val r = reqs[k] ?: return; if (phase != Phase.RESULTS || job?.isActive == true) return
            cards = cards.map { if (it.kind == k && it.st == St.FAILED) it.copy(st = St.LOADING) else it }; val my = gen
            job = scope.launch { val got = fetch(t.engine, r); if (my != gen) return@launch
                val fresh = resolve(t, listOf(k to got), emptyList(), listOf(k)).firstOrNull()
                cards = cards.map { if (it.kind == k && it.st == St.LOADING) fresh ?: it.copy(st = St.FAILED) else it } } }
        fun cancel() { gen++; job?.cancel(); job = null; clearState(); log("alternates: cancelled") }
        fun clear() { gen++; job?.cancel(); job = null; clearState() }
        private fun clearState() { cards = emptyList(); note = null; preview = null; sheet = false; phase = Phase.IDLE; confirm = null }
        fun pick(id: String) { val c = cards.firstOrNull { it.id == id } ?: return; if (!c.drawn) return; preview = id; fitTick++ }
        /** "Use this route": swaps the active route, clears every alternate. vc121 F-2: a tagged card first opens the one confirm
         *  (false = not swapped yet), unless it was already confirmed for this trip and destination (E-3). */
        fun use(id: String, now: Long = System.currentTimeMillis()): Boolean { val c = cards.firstOrNull { it.id == id } ?: return false; if (!c.usable) return false
            if (c.tag != null && id !in okd) { confirm = id; return false }
            return swap(c, now) }
        /** Dialog "Use": one tap swaps and resumes follow. */
        fun confirmUse(now: Long = System.currentTimeMillis()): Boolean { val c = confirm?.let { id -> cards.firstOrNull { it.id == id } } ?: run { confirm = null; return false }
            confirm = null; okd += c.id; okKey = bornKey; return swap(c, now) }
        /** Dialog "Cancel" or Back: the active route is unchanged. */
        fun cancelConfirm() { if (confirm != null) log("alternates: confirm cancelled"); confirm = null }
        private fun swap(c: Card, now: Long): Boolean { val r = c.route ?: return false
            if (c.tag != null) log("alternates: use ${c.id} tag ${c.tag.name} at $now")   // local only, for the drill review
            clear(); onUse(r); return true }
        fun close() = clear()
        /** vc121 F-1: a selected preview holds the 3D follow like a manual pan; Close, Back, Use (and expiry) clear it and follow resumes. */
        val holdsFollow get() = holds(preview, phase)
        /** 5 min or 2 km after the results were made, or a new destination: clear only, never refetch. */
        fun tick(now: Long, at: LatLon?, key: String?) {
            if (okd.isNotEmpty() && key != okKey) okd.clear()   // E-3: trip ended or new destination resets the once-per-route skip
            if (phase == Phase.IDLE && note == null) return
            if (key != bornKey || now - bornAt > EXPIRE_MS || (at != null && bornWhere != null && haversineKm(at, bornWhere!!) > EXPIRE_KM)) clear() }
        /** Lines for the map: previewed first (it wins callout collisions), then Settings order. */
        fun mapAlts(): List<AltRoutes.MapAlt> = cards.filter { it.drawn }.sortedBy { if (it.id == preview) 0 else 1 }
            .map { c -> AltRoutes.MapAlt(c.id, c.route!!.path, c.callout, "", null, c.dashKey, c.id == preview, c.spot) }
    }
    /** The map's alternates: vc120 results when there are any, else the existing preview alternates. */
    fun draw(old: List<AltRoutes.MapAlt>): List<AltRoutes.MapAlt> = if (session.phase == Phase.RESULTS) session.mapAlts() else old
    fun mine(id: String) = id.startsWith(ID_PREFIX)

    // ---- look ----
    fun lineColor(f: Fam119.F): String = when (f) { Fam119.F.LIGHT -> "#5A6270"; Fam119.F.DARK -> "#9AA4B2"; Fam119.F.NIGHT -> AltLook.NIGHT_COLOR }
    fun casing(f: Fam119.F): String = when (f) { Fam119.F.LIGHT -> "#FFFFFF"; Fam119.F.DARK -> "#0E1116"; Fam119.F.NIGHT -> "#0D0904" }
    fun ring(f: Fam119.F): Long = when (f) { Fam119.F.LIGHT -> 0xFF0072B2; Fam119.F.DARK -> 0xFFFFF6C4; Fam119.F.NIGHT -> 0xFF6FA0FF }
    data class Pill(val fill: Long, val text: Long, val outline: Long?)
    fun pill(f: Fam119.F): Pill = when (f) { Fam119.F.LIGHT -> Pill(0xFF0072B2, 0xFFFFFFFF, null); Fam119.F.DARK -> Pill(0xFF56B4E9, 0xFF000000, null)
        Fam119.F.NIGHT -> Pill(0xFF285066, 0xFFD9B98C, 0xFFD9B98C) }
    /** Alternate core widths (dp): the nav core − 2, previewed − 1, at each NAV zoom stop. */
    fun widths(pv: Boolean): List<Pair<Float, Float>> = RouteWidth.STOPS.getValue(RouteClass.NAV).map { (z, w) -> z to w - if (pv) PREVIEW_MINUS_DP else CORE_MINUS_DP }
    /** Map feature: R-a colour (alpha 1), own dash key per option, 1dp casing, preview flag. */
    fun mark(ft: org.maplibre.geojson.Feature, key: String, pv: Boolean, f: Fam119.F, anyPreview: Boolean = session.preview != null): org.maplibre.geojson.Feature { val p = ft.properties() ?: return ft; if (!p.has("rid")) return ft
        val k = RouteCol123.kindOf(key)   // vc123 (v1-b): own colour per option, 1dp casing white / black, others at 0.5 while one is previewed
        p.remove("altcase"); ft.addStringProperty("color", k?.let { RouteCol123.line(it, f) } ?: Other124.line(key, f) ?: lineColor(f)); ft.addNumberProperty("dimf", RouteCol123.alpha(pv, anyPreview))
        ft.addStringProperty("altdash", key); ft.addStringProperty("a120case", if (k != null || Other124.n(key) != null) RouteCol123.casing(f) else casing(f)); ft.addNumberProperty("pv", if (pv) 1 else 0); return ft }
    fun argb(hex: String): Long = 0xFF000000 or hex.removePrefix("#").toLong(16)

    // ---- placement (v1-b): search, ‹ tab, then Alt Routes 12dp below the tab; the rail starts 12dp below Alt Routes ----
    data class Stack(val searchTop: Float, val searchBottom: Float, val tabBottom: Float, val altTop: Float, val altBottom: Float)
    fun stack(topDp: Float, sizeDp: Float = 48f, gapDp: Float = 8f, layers: Boolean = false): Stack {
        val sb = topDp + sizeDp; val lb = if (layers) sb + gapDp + sizeDp else sb; val tb = lb + gapDp + 48f
        val at = tb + GAP_BELOW_TAB_DP; return Stack(topDp, sb, tb, at, at + sizeDp) }
    /** H-1: a tap at the button while the tools panel is open belongs to the panel (closes it); no router call. */
    fun tapWithPanel(open: Boolean, closePanel: () -> Unit) { if (open) closePanel() else session.tap() }
}

/** Split-arrow glyph + state ring. Lives in the right stack (nav) and the button column (browse / preview). */
@Composable fun AltRoutesBtn120(panelOpen: Boolean, onClosePanel: () -> Unit, modifier: Modifier = Modifier) {
    val s = Alt120.session; val fam = Fam119.current(); val k = MapRail119.ink(Themes.current?.id, layersSkin()); val sec = Color(layersSkin().sec)
    val has = s.hasRoute; val ink = if (has) Color(k.glyph) else sec; val ring = Color(Alt120.ring(fam))
    val spinT = androidx.compose.animation.core.rememberInfiniteTransition(label = "alt120")
    val spinA by spinT.animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.LinearEasing)), label = "spin")
    val spin = if (s.phase == Alt120.Phase.GENERATING) spinA else null
    Box(modifier.size(48.dp).let { if (has) it.background(Color(k.fill), CircleShape) else it }.border(1.dp, if (has) TC.chipBorder else sec, CircleShape)
        .clickable { Alt120.tapWithPanel(panelOpen, onClosePanel) }.semantics { contentDescription = s.talkback(); role = Role.Button }.testTag("map:altRoutes"),
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(48.dp)) { val r = Alt120.RING_DP.dp.toPx(); val inset = r / 2 + 1.dp.toPx()
            val tl = Offset(inset, inset); val sz = androidx.compose.ui.geometry.Size(size.width - 2 * inset, size.height - 2 * inset)
            when { spin != null -> drawArc(ring, spin, 90f, false, tl, sz, style = Stroke(r, cap = StrokeCap.Round))
                s.phase == Alt120.Phase.RESULTS -> drawArc(ring, 0f, 360f, false, tl, sz, style = Stroke(r)) }
            val g = Alt120.GLYPH_DP.dp.toPx(); val ox = (size.width - g) / 2; val oy = (size.height - g) / 2
            fun p(x: Float, y: Float) = Offset(ox + g * x, oy + g * y)
            drawLine(ink, p(0.5f, 0.95f), p(0.5f, 0.55f), 3.dp.toPx(), StrokeCap.Round)                 // stem
            drawLine(ink, p(0.5f, 0.55f), p(0.82f, 0.15f), 3.dp.toPx(), StrokeCap.Round)                // right branch 3dp
            drawLine(ink, p(0.5f, 0.55f), p(0.18f, 0.15f), 2.5.dp.toPx(), StrokeCap.Round)              // left branch 2.5dp
            drawLine(ink, p(0.82f, 0.15f), p(0.62f, 0.15f), 3.dp.toPx(), StrokeCap.Round); drawLine(ink, p(0.82f, 0.15f), p(0.82f, 0.35f), 3.dp.toPx(), StrokeCap.Round)
            drawLine(ink, p(0.18f, 0.15f), p(0.38f, 0.15f), 2.5.dp.toPx(), StrokeCap.Round); drawLine(ink, p(0.18f, 0.15f), p(0.18f, 0.35f), 2.5.dp.toPx(), StrokeCap.Round) } }
}

/** 24dp dash swatch for a card / callout. */
@Composable fun AltSwatch120(k: Alt120.Kind?, color: Color, modifier: Modifier = Modifier, dash: List<Float>? = k?.dash) = Canvas(modifier.size(Alt120.SWATCH_DP.dp, 8.dp)) {
    val w = 4.dp.toPx(); val y = size.height / 2
    drawLine(color, Offset(0f, y), Offset(size.width, y), w, pathEffect = dash?.let { PathEffect.dashPathEffect(it.map { u -> u * w }.toFloatArray()) }) }

/** Host: keeps the trip context current, expires results, draws the results sheet. Lives in the map Box (BlockIn), never in App(). */
@Composable fun androidx.compose.foundation.layout.BoxScope.Alt120Host(shown: Boolean, route: RoadRoute?, to: LatLon?, from: LatLon?, mode: TravelMode, excludes: List<Hazard>,
        hz: Hazmat.Trip?, engine: RoadEngine, at: LatLon?, verified: Boolean, onUse: (RoadRoute) -> Unit, onTruck: () -> Unit) {
    val s = Alt120.session; val ctx = LocalContext.current
    LaunchedEffect(Unit) { Alt120.load(ctx) }
    val key = to?.let { "${it.lat},${it.lng}" }
    SideEffect { s.onUse = onUse; s.onTruck = onTruck; s.hasRoute = route != null && to != null
        s.trip = if (route == null || to == null) null else { val start = at ?: from ?: route.path.firstOrNull()
            start?.let { a -> val p = Nav.progress(route, a); val (km, min) = NavSpec.remaining(route, p)
                Alt120.Trip(key!!, a, to, mode, excludes, hz, engine, RouteAhead.remaining(route.path, at) ?: route.path, km, min,
                    route.steps.size - (p?.stepIndex ?: 0), route.tolls == true, ValhallaJson.truckConfirmed, verified) } } }
    LaunchedEffect(key, at, route == null) { s.tick(System.currentTimeMillis(), at, if (route == null) null else key) }
    if (!shown || !s.sheet) return
    BackHandler { if (s.confirm != null) s.cancelConfirm() else s.close() }
    val fam = Fam119.current(); val core = Color(Alt120.argb(Fam119.core(fam)))
    val pill = Alt120.pill(fam); val hDp = LocalConfiguration.current.screenHeightDp; val dnA = androidx.compose.ui.platform.LocalDensity.current.density
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { AltCam134.sheetDp = 0f } }
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = (hDp * NavSpec.HALF_FRAC).dp)
        .onSizeChanged { AltCam134.sheetDp = it.height / dnA }   // vc134 item 2: measured sheet height for the alt fit
        .background(TC.panel, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).clickable(enabled = false) {}.windowInsetsPadding(WindowInsets.navigationBars).testTag("alt120:sheet")) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Alt120.HEADER, color = TC.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            SheetClose(Alt120.HEADER, TC.ink, TC.panel) { s.close() } }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.note?.let { Text(it, color = TC.ink, fontSize = 16.sp, modifier = Modifier.padding(8.dp).testTag("alt120:note")) }
            if (s.cards.isNotEmpty()) AltCard120(Alt120.CURRENT, null, core, "", false, false, false, null, {}, null)
            s.cards.forEach { c -> val sel = c.id == s.preview
                AltCard120(c.name, c.kind, Color(Alt120.argb(if (c.other > 0) Other124.slate(fam) else RouteCol123.edge(c.kind, fam))), c.text, c.tolls && c.st == Alt120.St.READY, sel, c.st == Alt120.St.READY || c.st == Alt120.St.SET_TRUCK || c.st == Alt120.St.SAME_FAST || c.st == Alt120.St.FAILED,
                    if (sel && c.usable) pill else null, { when (c.st) { Alt120.St.READY -> s.pick(c.id); Alt120.St.SET_TRUCK, Alt120.St.SAME_FAST -> { s.close(); s.onTruck() }
                        Alt120.St.FAILED -> s.retry(c.kind); else -> {} } }, { s.use(c.id) }, c.tag.takeIf { c.st == Alt120.St.READY },
                    if (c.car && c.st == Alt120.St.READY) ({ s.close(); s.onTruck() }) else null, if (c.other > 0) Other124.dash(c.other) else c.kind.dash, c.dashKey) }
            Spacer(Modifier.height(8.dp)) } }
    s.confirm?.let { id -> s.cards.firstOrNull { it.id == id }?.tag?.let { t -> F2Confirm121Dialog(t, { s.cancelConfirm() }, { s.confirmUse() }) } }
}

@Composable private fun AltCard120(name: String, k: Alt120.Kind?, swatch: Color, text: String, tolls: Boolean, selected: Boolean, enabled: Boolean,
                                   pill: Alt120.Pill?, onTap: () -> Unit, onUse: (() -> Unit)?, tag: F2.Tag? = null, onTruck: (() -> Unit)? = null,
                                   dash: List<Float>? = k?.dash, key: String? = k?.key) {
    val shape = RoundedCornerShape(12.dp); val ink = if (enabled || k == null) TC.ink else TC.ink2
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).border(if (selected) 2.dp else 1.dp, TC.chipBorder, shape).background(TC.panel, shape)
        .clickable(enabled = enabled, onClick = onTap).testTag("alt120:card:" + (key ?: "current")).semantics(mergeDescendants = true) {}) {
        Box(Modifier.width(4.dp).height(56.dp).background(swatch, RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)))
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) { AltSwatch120(k, swatch, dash = dash); Spacer(Modifier.width(8.dp))
                Text(TollGold131.styled(name, tolls, ink, TC.panel), fontSize = 16.sp, fontWeight = FontWeight.Bold, softWrap = true,   // vc131 item 15: toll gold + NBSP $$ (badge removed)
                    modifier = Modifier.weight(1f, fill = false).semantics { contentDescription = TollGold131.says(name, tolls) }.testTag("alt120:name")) }
            if (text.isNotEmpty()) Text(text, color = if (enabled) TC.ink else TC.ink2, fontSize = 16.sp)
            if (tag != null) Row(verticalAlignment = Alignment.CenterVertically) { F2Tag121(tag); if (onTruck != null) { Spacer(Modifier.width(8.dp)); F2TruckLink121(onTruck) } }   // vc121 F-2
            if (pill != null && onUse != null) Box(Modifier.padding(top = 8.dp).heightIn(min = 48.dp).background(Color(pill.fill), RoundedCornerShape(24.dp))
                .let { m -> pill.outline?.let { m.border(1.dp, Color(it), RoundedCornerShape(24.dp)) } ?: m }.clickable(onClick = onUse).padding(horizontal = 20.dp)
                .testTag("alt120:use"), contentAlignment = Alignment.Center) { Text(Alt120.USE, color = Color(pill.text), fontSize = 16.sp, fontWeight = FontWeight.Bold) } } }
}

/** Settings › Map & Routing › Route options: which options a tap on Alt Routes runs. */
@Composable fun AltRoutesSettings120() { val ctx = LocalContext.current; LaunchedEffect(Unit) { Alt120.load(ctx) }
    val ink = Color(Other124.settingsInk(Fam119.current()))   // vc124 N-1: the Settings skin ink, not the map-sheet ink (M.4)
    Text("Route options", color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
    Alt120.Kind.values().forEach { k -> val tl = k == Alt120.Kind.NO_TOLLS; val on = if (tl) Tolls124.ok(Alt120.enabled) else k in Alt120.enabled
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings:alt120:" + k.key), verticalAlignment = Alignment.CenterVertically) {
            Text((if (tl) Tolls124.LABEL else k.label) + if (k == Alt120.Kind.TRUCKER && !ValhallaJson.truckConfirmed) " · ${Alt120.SET_TRUCK}" else "", color = ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Switch(on, { v -> if (tl) Tolls124.save(ctx, v) else Alt120.save(ctx, if (v) Alt120.enabled + k else Alt120.enabled - k) }, colors = blueSwitch()) } }
    MapData134() }   // vc135 PC-9: satellite streaming lives in Route options

/** vc123 (v1-b): gold "$ Tolls" chip, 16sp (Light #7A5C00 + white; Dark / Night Ops gold + #0D0904). */
@Composable fun TollChip123() { val c = RouteCol123.tollChip(Fam119.current())
    Text(RouteCol123.TOLL_CHIP, color = Color(c.text), fontSize = 16.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(Color(c.fill), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp).testTag("alt120:tolls")) }
