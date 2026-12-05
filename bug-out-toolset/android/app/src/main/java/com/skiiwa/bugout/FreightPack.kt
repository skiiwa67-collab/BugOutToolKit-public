package com.skiiwa.bugout

import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.*

/** 0.6.80 #4: Texas freight pack tx-2026-10 (HANDOFF-ada-texas-freight-pack-v2). Read-only; ODbL and open data stay in separate files. */
object FreightPack {
    const val ID = "tx-2026-10"
    val FILES = listOf("base-poi-odbl.sqlite", "base-poi-odbl.pmtiles", "poi-odbl.sqlite", "freight-odbl.pmtiles", "poi-open.sqlite", "freight-open.pmtiles", "manifest.json")
    val ATTRIBUTION = listOf(
        "Map/routing/POI data © OpenStreetMap contributors, ODbL 1.0 (https://www.openstreetmap.org/copyright).",
        "Truck parking: USDOT BTS/FHWA NTAD Truck Stop Parking (public domain).",
        "Bridge clearances: FHWA National Bridge Inventory 2025. FHWA: not for route clearance; obey posted signs.",
        "Routing engine: Valhalla (MIT).",
        CARRIER_CREDIT)
    /** 0.6.82 Estes (HANDOFF-ada-estes-terminals): optional OSM file in the pack dir, never in [FILES], so it never changes pack status. */
    const val CARRIER = "carrier-terminals-odbl.sqlite"
    const val CARRIER_CREDIT = "Carrier terminals (Estes Express Lines): © OpenStreetMap contributors, ODbL 1.0."
    const val TERMINAL = "freight_terminal"
    fun carrierFile(ctx: android.content.Context) = File(dir(ctx), CARRIER).takeIf { it.exists() }
    /** Pack files to read: main files only when the pack checks out; the carrier file whenever it exists, in every mode. */
    fun readFiles(mainOk: Boolean, truck: Boolean, carrier: Boolean) = (if (mainOk) files(truck) else emptyList()) + if (carrier) listOf(CARRIER) else emptyList()
    const val FHWA = "FHWA: not for route clearance; obey posted signs"
    const val NEVER_SAFE = "Clearance warnings are not a guarantee. Watch for low bridges and obey posted signs."
    fun dir(ctx: android.content.Context) = File(ctx.getExternalFilesDir(null), "packs/$ID")

    /** Size check against manifest.json (sha256 is done once at import, off-device). Plain-words status. */
    data class Check(val ok: Boolean, val text: String)
    fun check(sizes: Map<String, Long?>, manifest: String?): Check {
        if (manifest == null) return Check(false, "Texas freight pack not installed")
        val files = runCatching { JSONObject(manifest).getJSONObject("files") }.getOrNull() ?: return Check(false, "Texas freight pack is damaged (bad manifest). Truck layers off.")
        val bad = FILES.filter { it != "manifest.json" }.filter { f -> val want = files.optJSONObject(f)?.optLong("bytes", -1) ?: -1; sizes[f] == null || sizes[f] != want }
        return if (bad.isEmpty()) Check(true, "Texas freight pack $ID ready") else Check(false, "Texas freight pack is incomplete (${bad.size} file${if (bad.size == 1) "" else "s"} missing or the wrong size). Truck layers off.")
    }
    @Volatile var status: Check = Check(false, "Texas freight pack not checked"); private set
    fun check(ctx: android.content.Context): Check { val d = dir(ctx)
        val m = File(d, "manifest.json").takeIf { it.exists() }?.readText()
        return check(FILES.associateWith { File(d, it).takeIf { f -> f.exists() }?.length() }, m).also { status = it; BLog.i("BugOutFreight") { "pack: ${it.text}" } } }

    // ---- POI rows (one DB per file, merged in memory, each row keeps its own src/lic) ----
    data class Poi(val file: String, val src: String, val lic: String, val kind: String, val name: String?, val at: LatLon, val extra: JSONObject?,
                   val truckAccess: String? = null, val pullThrough: String? = null, val direction: String? = null, val amenities: Map<String, String?> = emptyMap(), val srcUpdated: String? = null) {
        val clearFtIn: String? get() = extra?.optString("clear_ft_in")?.takeIf { it.isNotEmpty() }
        val clearFt: Double? get() = extra?.optDouble("clear_ft")?.takeIf { !it.isNaN() }
        fun lines(): List<String> = buildList {
            if (kind.startsWith("low_clearance")) { add("Low clearance " + (clearFtIn ?: "unknown")); extra?.optString("feature")?.takeIf { it.isNotEmpty() }?.let { add("Over/under: $it") }; add(FHWA) }
            if (kind == "rest_stop") { add("Direction: " + (direction ?: "unknown")); add("Amenities: " + amenities.entries.joinToString { (k, v) -> "$k ${v ?: "unknown"}" }) }
            if (file.startsWith("poi-") && !kind.startsWith("low_clearance")) { if (truckAccess == "unverified") add("Truck access unverified"); add("Pull-through: " + (pullThrough ?: "unknown")) }
            if (src == "ntad_tsp") add("Source data: 2019") }
        val isTerminal: Boolean get() = kind == TERMINAL || extra?.optString("icon") == TERMINAL
        /** Estes card subtitle; the address only when the row has one (never synthesized). */
        fun terminalSubtitle(): String = listOfNotNull("Estes Express Lines · freight terminal · © OpenStreetMap contributors",
            extra?.takeIf { it.has("address") && !it.isNull("address") }?.optString("address")?.takeIf { it.isNotBlank() }).joinToString(" · ")
    }
    /** FTS5 query: user text quoted per word, last word gets a prefix wildcard. "love" -> "love"*  ;  "rest area" -> "rest" "area"* */
    fun ftsQuery(q: String): String? { val w = q.replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (w.isEmpty()) return null; return w.mapIndexed { i, t -> "\"$t\"" + if (i == w.lastIndex) "*" else "" }.joinToString(" ") }
    private fun open(f: File) = android.database.sqlite.SQLiteDatabase.openDatabase(f.absolutePath, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY)
    private fun col(c: android.database.Cursor, n: String): String? = c.getColumnIndex(n).takeIf { it >= 0 && !c.isNull(it) }?.let { c.getString(it) }
    private fun rows(file: String, c: android.database.Cursor): List<Poi> = buildList { while (c.moveToNext()) add(Poi(file, col(c, "src") ?: "?", col(c, "lic") ?: "?", col(c, "kind") ?: "?",
        col(c, "name"), LatLon(c.getDouble(c.getColumnIndexOrThrow("lat")), c.getDouble(c.getColumnIndexOrThrow("lon"))), col(c, "extra")?.let { runCatching { JSONObject(it) }.getOrNull() },
        col(c, "truck_access"), col(c, "pull_through"), col(c, "direction"), listOf("toilets", "drinking_water", "picnic", "wifi").filter { c.getColumnIndex(it) >= 0 }.associateWith { col(c, it) }, col(c, "src_updated"))) }
    private fun files(truck: Boolean) = listOf("base-poi-odbl.sqlite") + if (truck) listOf("poi-odbl.sqlite", "poi-open.sqlite") else emptyList()
    /** Offline text search (Dispatchers.IO, never on the Nominatim gate). Rest stops in every mode; truck files only in Semi. */
    fun search(ctx: android.content.Context, q: String, truck: Boolean, limit: Int = 50, near: LatLon? = null): List<Poi> { if (!status.ok) check(ctx)
        val fq = ftsQuery(q) ?: return emptyList()
        val lk = likeQuery(q) ?: return emptyList()
        return readFiles(status.ok, truck, carrierFile(ctx) != null).flatMap { f -> runCatching { open(File(dir(ctx), f)).use { db ->
            runCatching { db.rawQuery("SELECT p.* FROM poi_fts JOIN poi p ON p.rid=poi_fts.rowid WHERE poi_fts MATCH ? LIMIT $limit", arrayOf(fq)).use { rows(f, it) } }
                .getOrElse { e -> if (!ftsMissing(e.message)) throw e   // 0.6.81 #3: platform SQLite without FTS5 -> plain LIKE on the poi table
                    BLog.i("BugOutFreight") { "search $f: no fts5, LIKE fallback" }
                    db.rawQuery("SELECT * FROM poi WHERE ${lk.first}${likeOrder(near)} LIMIT $limit", lk.second.toTypedArray()).use { rows(f, it) } } } }
            .getOrElse { BLog.i("BugOutFreight") { "search $f failed: ${it.message}" }; emptyList() } } }
    /** Skippy 0.6.81: LIKE fallback results nearest first (planar, lon scaled by cos lat; numbers only, no user text). */
    fun likeOrder(near: LatLon?): String = near?.let { n -> val k = cos(Math.toRadians(n.lat)).let { it * it }
        " ORDER BY ((lat-(${n.lat}))*(lat-(${n.lat}))+$k*(lon-(${n.lng}))*(lon-(${n.lng})))" } ?: ""
    fun ftsMissing(msg: String?) = msg != null && (msg.contains("fts5") || msg.contains("no such table: poi_fts"))
    /** 0.6.81 #3: LIKE fallback, every word must appear in the name (case-insensitive ASCII, % and _ escaped). */
    fun likeQuery(q: String): Pair<String, List<String>>? { val w = q.replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (w.isEmpty()) return null
        return w.joinToString(" AND ") { "name LIKE ? ESCAPE '\\'" } to w.map { "%" + it.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%" } }
    fun nearby(ctx: android.content.Context, s: Double, n: Double, w: Double, e: Double, truck: Boolean, kinds: Set<String>? = null): List<Poi> { if (!status.ok) check(ctx)
        return readFiles(status.ok, truck, carrierFile(ctx) != null && (kinds == null || TERMINAL in kinds)).flatMap { f -> runCatching { open(File(dir(ctx), f)).use { db ->
            db.rawQuery("SELECT p.* FROM poi_rtree r JOIN poi p ON p.rid=r.rid WHERE r.minlat<=?2 AND r.maxlat>=?1 AND r.minlon<=?4 AND r.maxlon>=?3",
                arrayOf(s.toString(), n.toString(), w.toString(), e.toString())).use { rows(f, it) } } }.getOrDefault(emptyList()) }.filter { kinds == null || it.kind in kinds } }
    fun terminals(ctx: android.content.Context): List<Poi> = nearby(ctx, -90.0, 90.0, -180.0, 180.0, false, setOf(TERMINAL))
    fun clearancePoints(ctx: android.content.Context): List<Poi> = nearby(ctx, -90.0, 90.0, -180.0, 180.0, true, setOf("low_clearance_under", "low_clearance_over"))
    fun restStops(ctx: android.content.Context): List<Poi> = nearby(ctx, -90.0, 90.0, -180.0, 180.0, false, setOf("rest_stop"))

    /** On-route clearance warnings: OSM ways (freight-odbl restrictions) + NBI points within ~30 m, clearance <= rig + 3 in. Never "safe". */
    /** 0.6.81 #6: [checked] false = no clearance data (pack missing/damaged or read failed); [unknown] = structures on route with no usable height. */
    data class RouteCheck(val checked: Boolean, val low: List<Clearance.Warn>, val unknown: Int)
    /** Skippy (b): the clearance pack covers Texas only; a route leaving this box is "not checked", never "none found". */
    const val COVER_S = 25.8; const val COVER_N = 36.6; const val COVER_W = -106.7; const val COVER_E = -93.4
    fun covers(path: List<LatLon>) = path.all { it.lat in COVER_S..COVER_N && it.lng in COVER_W..COVER_E }
    fun routeWarnings(ctx: android.content.Context, path: List<LatLon>, rigFt: Double): RouteCheck { if (!status.ok) check(ctx); if (!status.ok || path.size < 2 || !covers(path)) return RouteCheck(false, emptyList(), 0)
        val t0 = System.currentTimeMillis()
        val samples = Clearance.densify(path, 20.0)
        val osm = runCatching { PackTiles(File(dir(ctx), "freight-odbl.pmtiles")).use { pm -> Clearance.tilesFor(samples, Clearance.Z).flatMap { (x, y) ->
            pm.features(Clearance.Z, x, y, "restrictions").mapNotNull { f -> if (f.props["maxheight_ft"] == null && f.props["maxheight"] == null && f.props["maxheight_label"] == null) return@mapNotNull null
                val (ft, lbl) = Clearance.osmHeight(f.props["maxheight_ft"], (f.props["maxheight"] ?: f.props["maxheight_label"]) as? String)   // 0.6.81 #6: null/unparseable = unknown, never clear
                Clearance.Item("osm", lbl ?: (f.props["maxheight_label"] as? String) ?: "unknown", ft, (f.props["name"] as? String) ?: if (f.props["tunnel"] != null) "tunnel" else "bridge", f.lines, false) } } } }
            .getOrElse { BLog.i("BugOutFreight") { "restrictions read failed: ${it.message}" }; return RouteCheck(false, emptyList(), 0) }
        val nbi = clearancePoints(ctx).map { p -> val ft = p.clearFt?.takeIf { it.isFinite() && it > 0 }   // 0.6.81 #6: no height = unknown
            Clearance.Item("nbi", p.clearFtIn ?: "unknown", ft, listOfNotNull(p.name, p.extra?.optString("feature")?.takeIf { it.isNotEmpty() }).joinToString(" / "), listOf(listOf(p.at)), true) }
        val w = Clearance.warnings(samples, osm + nbi, rigFt); val unk = Clearance.unknown(samples, osm + nbi)
        BLog.i("BugOutFreight") { "route clearance: ${w.size} warning(s), $unk unknown, lowest ${w.minByOrNull { it.ft }?.label ?: "-"}, osm=${osm.size} nbi=${nbi.size}, ${System.currentTimeMillis() - t0} ms" }
        return RouteCheck(true, w, unk)
    }
}

/** Pure clearance logic (unit-tested). */
object Clearance {
    const val Z = 14; const val NEAR_M = 30.0; const val MARGIN_FT = 0.25
    data class Item(val src: String, val label: String, val ft: Double?, val name: String, val lines: List<List<LatLon>>, val fhwa: Boolean)
    data class Warn(val label: String, val ft: Double, val name: String, val src: String, val km: Double, val at: LatLon) {
        val text get() = "⚠ Low clearance $label · $name" + if (src.contains("nbi")) " · ${FreightPack.FHWA}" else "" }
    fun mPerDegLon(lat: Double) = 111_320.0 * cos(Math.toRadians(lat))
    fun distM(a: LatLon, b: LatLon): Double { val dx = (a.lng - b.lng) * mPerDegLon((a.lat + b.lat) / 2); val dy = (a.lat - b.lat) * 110_574.0; return sqrt(dx * dx + dy * dy) }
    fun segDistM(p: LatLon, a: LatLon, b: LatLon): Double { val k = mPerDegLon(p.lat)
        val ax = (a.lng - p.lng) * k; val ay = (a.lat - p.lat) * 110_574.0; val bx = (b.lng - p.lng) * k; val by = (b.lat - p.lat) * 110_574.0
        val dx = bx - ax; val dy = by - ay; val l2 = dx * dx + dy * dy; val t = if (l2 == 0.0) 0.0 else ((-ax * dx - ay * dy) / l2).coerceIn(0.0, 1.0)
        val x = ax + t * dx; val y = ay + t * dy; return sqrt(x * x + y * y) }
    data class Sample(val at: LatLon, val km: Double)
    fun densify(path: List<LatLon>, stepM: Double): List<Sample> = buildList { var km = 0.0; add(Sample(path[0], 0.0))
        for (i in 1 until path.size) { val a = path[i - 1]; val b = path[i]; val d = distM(a, b); val n = max(1, ceil(d / stepM).toInt())
            for (j in 1..n) { val t = j.toDouble() / n; add(Sample(LatLon(a.lat + (b.lat - a.lat) * t, a.lng + (b.lng - a.lng) * t), km + d * t / 1000)) }; km += d / 1000 } }
    fun tile(p: LatLon, z: Int): Pair<Int, Int> { val n = 1 shl z; val x = ((p.lng + 180) / 360 * n).toInt()
        val y = ((1 - asinh(tan(Math.toRadians(p.lat))) / PI) / 2 * n).toInt(); return x.coerceIn(0, n - 1) to y.coerceIn(0, n - 1) }
    fun tilesFor(s: List<Sample>, z: Int) = s.map { tile(it.at, z) }.distinct()
    /** Each item within NEAR_M of the route and <= rig + 3 in becomes a warning; items within NEAR_M of each other keep the lower value. */
    fun warnings(samples: List<Sample>, items: List<Item>, rigFt: Double): List<Warn> {
        val grid = samples.groupBy { gridKey(it.at) }
        val hits = mutableListOf<Warn>()
        for (it0 in items) { val ft0 = it0.ft ?: continue; if (ft0 > rigFt + MARGIN_FT) continue
            var best: Sample? = null; var bd = Double.MAX_VALUE
            for (line in it0.lines) { val segs = if (line.size == 1) listOf(line[0] to line[0]) else line.zipWithNext()
                for ((a, b) in segs) for (k in cells(a, b)) { val ss = grid[k] ?: continue
                    for (sm in ss) { val d = segDistM(sm.at, a, b); if (d < bd) { bd = d; best = sm } } } }
            val bs = best; if (bs != null && bd <= NEAR_M) hits += Warn(it0.label, ft0, it0.name, it0.src, bs.km, bs.at) }
        val out = mutableListOf<Warn>()
        hits.sortedBy { it.ft }.forEach { w -> val i = out.indexOfFirst { distM(it.at, w.at) <= NEAR_M }
            if (i < 0) out += w else out[i] = out[i].copy(src = (out[i].src + "+" + w.src).split("+").distinct().joinToString("+")) }
        return out.sortedBy { it.km } }
    /** 0.6.81 #6: structures on the route whose height is null/unparseable (deduped like warnings). */
    fun unknown(samples: List<Sample>, items: List<Item>): Int = warnings(samples, items.filter { it.ft == null }.map { it.copy(ft = 0.0) }, Double.MAX_VALUE / 2).size
    /** OSM height: a number wins; anything else (incl. "below_default", low but not posted) is unknown (null), never a conflict (vc126, Chris). */
    fun osmHeight(ftProp: Any?, raw: String?): Pair<Double?, String?> { (ftProp as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0 }?.let { return it to null }
        return null to (if (raw?.trim() == "below_default") "height not posted" else "clearance unknown") }
    private const val CELL = 0.002   // ~200 m
    private fun gridKey(p: LatLon) = floor(p.lat / CELL).toLong() * 1_000_003L + floor(p.lng / CELL).toLong()
    private fun cells(a: LatLon, b: LatLon): List<Long> { val la0 = floor(min(a.lat, b.lat) / CELL).toLong() - 1; val la1 = floor(max(a.lat, b.lat) / CELL).toLong() + 1
        val lo0 = floor(min(a.lng, b.lng) / CELL).toLong() - 1; val lo1 = floor(max(a.lng, b.lng) / CELL).toLong() + 1
        if ((la1 - la0) * (lo1 - lo0) > 40_000) return emptyList()
        return buildList { for (la in la0..la1) for (lo in lo0..lo1) add(la * 1_000_003L + lo) } }
    /** Summary for the amber caveat chip. Never says safe. */
    /** 0.6.81 #7: caveat chip. Low clearances first, then not checked > unknown > none found. Never says safe. */
    enum class Kind { LOW, KEPT, NOT_CHECKED, UNKNOWN, NONE }
    data class Caveat(val kind: Kind, val long: String, val short: String, val tiny: String) { val warn get() = kind != Kind.NONE }
    /** vc126c item 4 L-1 (Saxon be27210a): with [rigFt] the chip uses Clear126's rule (posted > 0 and < rig, no +3 in margin), so chip and popup agree. */
    fun caveat(chk: FreightPack.RouteCheck?, kept: Boolean = false, confirmed: Boolean = true, rigFt: Double? = null): Caveat { val low = chk?.low.orEmpty().let { l -> if (rigFt == null) l else Clear126.conflicts(l, rigFt) }
        return when {
            kept -> Caveat(Kind.KEPT, "⚠ Low bridge ahead · kept route", "⚠ Low bridge ahead · kept route", "⚠ Low bridge · kept")
            chk != null && chk.checked && low.isNotEmpty() -> chip(low).let { Caveat(Kind.LOW, it, "⚠ ${low.size} low clearance${if (low.size == 1) "" else "s"} · ${low.minBy { w -> w.ft }.label}", "⚠ ${low.size} low") }
            chk == null || !chk.checked || !confirmed -> Caveat(Kind.NOT_CHECKED, "⚠ No clearance data loaded · bridges not checked", "⚠ Clearances not checked", "⚠ Not checked")
            chk.unknown > 0 -> Caveat(Kind.UNKNOWN, "⚠ ${chk.unknown} bridge${if (chk.unknown == 1) "" else "s"} with unknown clearance on route", "⚠ ${chk.unknown} clearance${if (chk.unknown == 1) "" else "s"} unknown", "⚠ ${chk.unknown} unknown")
            else -> Caveat(Kind.NONE, "✓ No low clearances in data · follow posted signs", "✓ None found in data", "✓ None found in data") } }
    fun form(c: Caveat, i: Int) = when (i) { 0 -> c.long; 1 -> c.short; else -> c.tiny }
    fun chip(w: List<Warn>): String = if (w.isEmpty()) ValhallaJson.CLEARANCE_NOTE else "⚠ ${w.size} low clearance${if (w.size == 1) "" else "s"} on route · lowest ${w.minBy { it.ft }.label}"
}

/** Minimal PMTiles v3 reader + MVT decoder (read-only). */
class PackTiles(f: File) : java.io.Closeable {
    private val raf = RandomAccessFile(f, "r")
    private val h = read(0, 127)
    private fun u64(o: Int): Long { var v = 0L; for (i in 7 downTo 0) v = (v shl 8) or (h[o + i].toLong() and 0xFF); return v }
    val rootOff = u64(8); val rootLen = u64(16); val leafOff = u64(40); val dataOff = u64(56)
    val internalComp = h[97].toInt(); val tileComp = h[98].toInt()
    init { require(String(h, 0, 7) == "PMTiles" && h[7].toInt() == 3) { "not PMTiles v3" } }
    private fun read(off: Long, len: Int): ByteArray { val b = ByteArray(len); raf.seek(off); raf.readFully(b); return b }
    private fun gunzip(b: ByteArray, comp: Int) = if (comp == 2) java.util.zip.GZIPInputStream(b.inputStream()).readBytes() else b
    data class Entry(val id: Long, val off: Long, val len: Int, val run: Long)
    private val dirCache = HashMap<Long, List<Entry>>()
    private fun dir(off: Long, len: Long): List<Entry> = dirCache.getOrPut(off) { val b = gunzip(read(off, len.toInt()), internalComp); val r = Pb(b)
        val n = r.varint().toInt(); val ids = LongArray(n); var last = 0L; for (i in 0 until n) { last += r.varint(); ids[i] = last }
        val runs = LongArray(n) { r.varint() }; val lens = LongArray(n) { r.varint() }; val offs = LongArray(n)
        for (i in 0 until n) { val v = r.varint(); offs[i] = if (v == 0L && i > 0) offs[i - 1] + lens[i - 1] else v - 1 }
        List(n) { Entry(ids[it], offs[it], lens[it].toInt(), runs[it]) } }
    fun tile(z: Int, x: Int, y: Int): ByteArray? { val id = tileId(z, x, y); var off = rootOff; var len = rootLen
        repeat(4) { val es = dir(off, len); var lo = 0; var hi = es.size - 1; var hit = -1
            while (lo <= hi) { val m = (lo + hi) ushr 1; if (es[m].id <= id) { hit = m; lo = m + 1 } else hi = m - 1 }
            if (hit < 0) return null; val e = es[hit]
            if (e.run == 0L) { off = leafOff + e.off; len = e.len.toLong() } else return if (id < e.id + e.run) gunzip(read(dataOff + e.off, e.len), tileComp) else null }
        return null }
    data class Feat(val props: Map<String, Any?>, val lines: List<List<LatLon>>)
    fun features(z: Int, x: Int, y: Int, layer: String): List<Feat> = tile(z, x, y)?.let { Mvt.decode(it, layer, z, x, y) } ?: emptyList()
    override fun close() = raf.close()
    companion object {
        fun tileId(z: Int, x: Int, y: Int): Long { var acc = 0L; for (i in 0 until z) acc += 1L shl (2 * i)
            val n = 1L shl z; var tx = x.toLong(); var ty = y.toLong(); var d = 0L; var s = n / 2
            while (s > 0) { val rx = if (tx and s > 0) 1L else 0L; val ry = if (ty and s > 0) 1L else 0L; d += s * s * ((3 * rx) xor ry)
                if (ry == 0L) { if (rx == 1L) { tx = s - 1 - tx; ty = s - 1 - ty }; val t = tx; tx = ty; ty = t }; s /= 2 }
            return acc + d }
    }
}

/** Protobuf reader (varint, length-delimited, fixed32/64). */
class Pb(private val b: ByteArray, var pos: Int = 0, private val end: Int = b.size) {
    fun more() = pos < end
    fun varint(): Long { var r = 0L; var s = 0; while (true) { val x = b[pos++].toInt() and 0xFF; r = r or ((x and 0x7F).toLong() shl s); if (x < 0x80) return r; s += 7 } }
    fun bytes(): Pb { val n = varint().toInt(); val p = Pb(b, pos, pos + n); pos += n; return p }
    fun string(): String { val n = varint().toInt(); val s = String(b, pos, n, Charsets.UTF_8); pos += n; return s }
    fun fixed32(): Int { var v = 0; for (i in 0 until 4) v = v or ((b[pos + i].toInt() and 0xFF) shl (8 * i)); pos += 4; return v }
    fun fixed64(): Long { var v = 0L; for (i in 0 until 8) v = v or ((b[pos + i].toLong() and 0xFF) shl (8 * i)); pos += 8; return v }
    fun skip(wt: Int) { when (wt) { 0 -> varint(); 1 -> pos += 8; 2 -> pos += varint().toInt(); 5 -> pos += 4; else -> error("wire $wt") } }
    fun packed(): LongArray { val p = bytes(); val out = ArrayList<Long>(); while (p.more()) out += p.varint(); return out.toLongArray() }
}

object Mvt {
    fun decode(tile: ByteArray, want: String, z: Int, tx: Int, ty: Int): List<PackTiles.Feat> { val r = Pb(tile); val out = mutableListOf<PackTiles.Feat>()
        while (r.more()) { val k = r.varint(); if ((k shr 3).toInt() == 3 && (k and 7).toInt() == 2) layer(r.bytes(), want, z, tx, ty)?.let { out += it } else r.skip((k and 7).toInt()) }
        return out }
    private fun value(p: Pb): Any? { var v: Any? = null; while (p.more()) { val k = p.varint(); when ((k shr 3).toInt()) {
        1 -> v = p.string(); 2 -> v = java.lang.Float.intBitsToFloat(p.fixed32()).toDouble(); 3 -> v = java.lang.Double.longBitsToDouble(p.fixed64())
        4 -> v = p.varint(); 5 -> v = p.varint(); 6 -> p.varint().let { v = (it ushr 1) xor -(it and 1) }; 7 -> v = p.varint() != 0L; else -> p.skip((k and 7).toInt()) } }; return v }
    private fun layer(p: Pb, want: String, z: Int, tx: Int, ty: Int): List<PackTiles.Feat>? {
        var name = ""; val keys = mutableListOf<String>(); val vals = mutableListOf<Any?>(); val raw = mutableListOf<Pb>(); var extent = 4096
        while (p.more()) { val k = p.varint(); when ((k shr 3).toInt()) { 1 -> name = p.string(); 2 -> raw += p.bytes(); 3 -> keys += p.string(); 4 -> vals += value(p.bytes()); 5 -> extent = p.varint().toInt(); else -> p.skip((k and 7).toInt()) } }
        if (name != want) return null
        return raw.map { f -> var tags = LongArray(0); var geom = LongArray(0)
            while (f.more()) { val k = f.varint(); when ((k shr 3).toInt()) { 2 -> tags = f.packed(); 4 -> geom = f.packed(); else -> f.skip((k and 7).toInt()) } }
            val props = HashMap<String, Any?>(); var i = 0; while (i + 1 < tags.size) { props[keys[tags[i].toInt()]] = vals[tags[i + 1].toInt()]; i += 2 }
            PackTiles.Feat(props, lines(geom, extent, z, tx, ty)) } }
    private fun lines(g: LongArray, extent: Int, z: Int, tx: Int, ty: Int): List<List<LatLon>> { val out = mutableListOf<List<LatLon>>(); var cur = mutableListOf<LatLon>()
        var x = 0L; var y = 0L; var i = 0; val n = (1 shl z).toDouble()
        fun ll() = LatLon(Math.toDegrees(atan(sinh(PI * (1 - 2 * (ty + y.toDouble() / extent) / n)))), (tx + x.toDouble() / extent) / n * 360 - 180)
        while (i < g.size) { val c = g[i++]; val id = (c and 7).toInt(); val cnt = (c shr 3).toInt()
            when (id) { 1 -> repeat(cnt) { if (cur.isNotEmpty()) { out += cur; cur = mutableListOf() }; x += zz(g[i++]); y += zz(g[i++]); cur += ll() }
                2 -> repeat(cnt) { x += zz(g[i++]); y += zz(g[i++]); cur += ll() }
                7 -> cur.firstOrNull()?.let { cur += it } } }
        if (cur.isNotEmpty()) out += cur; return out }
    private fun zz(v: Long) = (v ushr 1) xor -(v and 1)
}

/** 0.6.80 #4: pack rows as Places hits, listed before online results (works offline). */
object FreightSearch {
    /** Generic freight-terminal glyph (no brand logo). */
    const val TERMINAL_ICON = "🏭\uFE0E"
    fun hits(ctx: android.content.Context, q: String, here: LatLon?, truck: Boolean): List<Places.Hit> = FreightPack.search(ctx, q, truck, near = here).map { p ->
        Places.Hit(Place(p.name ?: p.kind.replace('_', ' '), p.at),
            if (p.isTerminal) TERMINAL_ICON + " " + p.terminalSubtitle() else (listOf(p.kind.replace('_', ' ')) + p.lines().take(2)).joinToString(" · "), here?.let { haversineKm(it, p.at) * 1000 }) }
        .sortedBy { it.meters ?: Double.MAX_VALUE }.take(25)
    fun merge(pack: List<Places.Hit>, online: List<Places.Hit>): List<Places.Hit> = pack + online.filter { o -> pack.none { Clearance.distM(it.place.at, o.place.at) < 50 } }
}
