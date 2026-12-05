package com.skiiwa.bugout

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * 0.6.81 #13: Google Takeout SAVED PLACES import ("Saved Places.json" GeoJSON + saved-list CSVs). Pure, local, no network.
 * 0.6.82: ON. Home/Work only via the Import screen switch + explicit confirm (ImportUi).
 */
object TakeoutImport {
    const val ENABLED = true   // 0.6.82: Chris 2:23 CT "business locs are public" → ON; Places stay in plain prefs
    const val MAX_BYTES = 20L * 1024 * 1024; const val MAX_PLACES = 5000; const val MAX_DEPTH = 32
    const val MAX_ZIP_ENTRIES = 2000; const val MAX_RATIO = 100L
    const val NAME_MAX = 80; const val NOTE_MAX = 500
    data class Item(val name: String, val at: LatLon, val note: String = "", val looksHome: Boolean = false, val looksWork: Boolean = false, val savedMs: Long = 0L)
    /** vc121: [skipped] = rows with no usable location or name ([noName] of them had no name); [notList] = CSVs inside a zip that are not saved lists. */
    data class Result(val places: List<Item>, val skipped: Int, val dupes: Int, val error: String? = null, val notList: Int = 0, val noName: Int = 0) {
        val noLocation get() = skipped - noName
        /** Counts only (logs and summary never carry coordinates or names). */
        val summary get() = error ?: "Imported ${places.size} places · $dupes duplicates · $skipped skipped"
    }
    class Bad(msg: String) : Exception(msg)

    fun clean(s: String, max: Int) = s.filterNot { it.isISOControl() || it in "\u200E\u200F\u202A\u202B\u202C\u202D\u202E\u2066\u2067\u2068\u2069" }.trim().take(max)
    fun okLatLng(la: Double?, lo: Double?) = la != null && lo != null && la.isFinite() && lo.isFinite() && la in -90.0..90.0 && lo in -180.0..180.0 && !(la == 0.0 && lo == 0.0)
    /** vc121: [why] gets told whether a skipped row had no location or no name (counts only). */
    private inline fun item(name: String?, la: Double?, lo: Double?, note: String?, why: (Boolean) -> Unit): Item? { if (!okLatLng(la, lo)) { why(false); return null }
        val n = clean(name.orEmpty(), NAME_MAX).ifBlank { why(true); return null }
        return Item(n, LatLon(la!!, lo!!), clean(note.orEmpty(), NOTE_MAX), n.equals("home", true), n.equals("work", true)) }
    /** Items plus skip counts by reason. */
    data class Parsed(val items: List<Item>, val skipped: Int, val noName: Int)

    // ---- minimal JSON parser with a depth cap (input already size-capped) ----
    private class P(val s: String) { var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun v(d: Int): Any? { if (d > MAX_DEPTH) throw Bad("File is nested too deeply"); ws(); if (i >= s.length) throw Bad("File ended early")
            return when (s[i]) { '{' -> obj(d); '[' -> arr(d); '"' -> str(); 't' -> lit("true", true); 'f' -> lit("false", false); 'n' -> lit("null", null); else -> num() } }
        fun lit(w: String, r: Any?): Any? { if (!s.startsWith(w, i)) throw Bad("Not a Takeout file"); i += w.length; return r }
        fun num(): Double { val st = i; while (i < s.length && s[i] in "+-0123456789.eE") i++; return s.substring(st, i).toDoubleOrNull() ?: throw Bad("Not a Takeout file") }
        fun str(): String { val b = StringBuilder(); i++
            while (true) { if (i >= s.length) throw Bad("File ended early"); val c = s[i++]
                when (c) { '"' -> return b.toString(); '\\' -> { val e = s[i++]; when (e) { 'n' -> b.append('\n'); 't' -> b.append('\t'); 'r', 'b', 'f' -> {}; 'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }; else -> b.append(e) } }; else -> b.append(c) } } }
        fun obj(d: Int): Map<String, Any?> { val m = HashMap<String, Any?>(); i++; ws(); if (s.getOrNull(i) == '}') { i++; return m }
            while (true) { ws(); if (s.getOrNull(i) != '"') throw Bad("Not a Takeout file"); val k = str(); ws(); if (s.getOrNull(i++) != ':') throw Bad("Not a Takeout file"); m[k] = v(d + 1); ws()
                when (s.getOrNull(i++)) { ',' -> {}; '}' -> return m; else -> throw Bad("Not a Takeout file") } } }
        fun arr(d: Int): List<Any?> { val l = ArrayList<Any?>(); i++; ws(); if (s.getOrNull(i) == ']') { i++; return l }
            while (true) { l += v(d + 1); if (l.size > MAX_PLACES * 2) throw Bad("Too many places (max $MAX_PLACES)"); ws()
                when (s.getOrNull(i++)) { ',' -> {}; ']' -> return l; else -> throw Bad("Not a Takeout file") } } }
    }
    fun parseJsonTree(s: String): Any? = P(s).v(0)

    /** "Saved Places.json": FeatureCollection; geometry.coordinates = [lng, lat]; properties.location.name / Title / address. */
    fun fromGeoJson(text: String): Pair<List<Item>, Int> = geo(text).let { it.items to it.skipped }
    /** vc121: also "Maps (your places)/Reviews.json" (properties.location.name/address) and "My labeled places/Labeled places.json" (properties.name/address). */
    fun geo(text: String): Parsed { val root = parseJsonTree(text) as? Map<*, *> ?: throw Bad("Not a Takeout file")
        val fs = root["features"] as? List<*> ?: throw Bad("Not a Takeout file"); var skip = 0; var noName = 0
        val out = fs.mapNotNull { f -> val m = f as? Map<*, *>; val c = (m?.get("geometry") as? Map<*, *>)?.get("coordinates") as? List<*>
            val p = m?.get("properties") as? Map<*, *>; val loc = p?.get("location") as? Map<*, *>
            item((loc?.get("name") ?: p?.get("Title") ?: p?.get("name")) as? String, c?.getOrNull(1) as? Double, c?.getOrNull(0) as? Double,
                (p?.get("Comment") ?: loc?.get("address") ?: p?.get("address")) as? String) { nn -> skip++; if (nn) noName++ }?.let { it.copy(savedMs = Added126.parse((p?.get("date") ?: p?.get("Published") ?: p?.get("Updated")) as? String)) } }
        return Parsed(out, skip, noName) }

    /** RFC-4180-ish CSV (quoted fields, doubled quotes, newlines in quotes). */
    fun csvRows(s: String): List<List<String>> { val rows = ArrayList<List<String>>(); var row = ArrayList<String>(); val f = StringBuilder(); var q = false; var i = 0
        while (i < s.length) { val c = s[i]
            if (q) { if (c == '"') { if (s.getOrNull(i + 1) == '"') { f.append('"'); i++ } else q = false } else f.append(c) }
            else when (c) { '"' -> q = true; ',' -> { row += f.toString(); f.clear() }; '\r' -> {}; '\n' -> { row += f.toString(); f.clear(); rows += row; row = ArrayList() }; else -> f.append(c) }
            i++ }
        if (f.isNotEmpty() || row.isNotEmpty()) { row += f.toString(); rows += row }
        return rows }
    /** 0.6.82: names are kept as typed ("+Depot", "-40 Lot"); only notes are neutralised. Formula-looking cells stay plain text (never evaluated; leading =+-@ is neutralised for any later export). */
    fun plain(cell: String) = if (cell.isNotEmpty() && cell[0] in "=+-@") "'" + cell else cell
    private val AT = Regex("""[@/](-?\d{1,3}\.\d+),(-?\d{1,3}\.\d+)""")
    /** Saved-list CSV: Title, Note, URL, Comment. Coordinates only from a maps URL already in the file (never fetched). */
    fun fromCsv(text: String): Pair<List<Item>, Int> = csv(text).let { it.items to it.skipped }
    /** vc121: a saved list has both Title and URL columns (others, e.g. followed places or feedback, are not lists). */
    fun isSavedList(text: String): Boolean { val h = csvRows(text.substringBefore('\n')).firstOrNull().orEmpty().map { it.trim().trimStart('\uFEFF').lowercase() }
        return "title" in h && "url" in h }
    fun csv(text: String): Parsed { val rows = csvRows(text); if (rows.isEmpty()) return Parsed(emptyList(), 0, 0)
        val h = rows[0].map { it.trim().trimStart('\uFEFF').lowercase() }; val ti = h.indexOf("title"); val ni = h.indexOf("note"); val ui = h.indexOf("url"); var skip = 0; var noName = 0
        if (ti < 0 || ui < 0) throw Bad("Not a Takeout saved-list CSV")
        val out = rows.drop(1).filter { r -> r.any { it.isNotBlank() } }.mapNotNull { r -> val m = AT.find(r.getOrNull(ui).orEmpty())
            item(r.getOrNull(ti), m?.groupValues?.get(1)?.toDoubleOrNull(), m?.groupValues?.get(2)?.toDoubleOrNull(), r.getOrNull(ni)?.let(::plain)) { nn -> skip++; if (nn) noName++ }?.let { it.copy(savedMs = Added126.csvDate(h, r)) } }
        return Parsed(out, skip, noName) }

    /** Named entries read in memory only; caps on entry count, total size and compression ratio. Nothing written to disk. */
    fun unzip(bytes: ByteArray): Map<String, String> { if (bytes.size > MAX_BYTES) throw Bad("File too big (max 20 MB)"); val out = LinkedHashMap<String, String>(); var n = 0; var total = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { z -> while (true) { val e = z.nextEntry ?: break
            if (++n > MAX_ZIP_ENTRIES) throw Bad("Archive has too many files")
            if (e.isDirectory || !wanted(e.name)) continue
            val buf = java.io.ByteArrayOutputStream(); val b = ByteArray(8192)
            while (true) { val r = z.read(b); if (r < 0) break; total += r; buf.write(b, 0, r)
                if (total > MAX_BYTES) throw Bad("Archive unpacks too big (max 20 MB)")
                if (total > 1_000_000 && total > bytes.size * MAX_RATIO) throw Bad("Archive looks unsafe (compression ratio)") }
            out[e.name.replace("..", "_")] = buf.toString("UTF-8") } }
        return out }

    const val REVIEWS = "Maps (your places)/Reviews.json"; const val LABELED = "My labeled places/Labeled places.json"
    /** Zip entries read: Saved Places.json, Reviews.json, Labeled places.json and CSVs (non-list CSVs are counted, not read as lists). */
    fun wanted(path: String): Boolean { val p = path.replace('\\', '/'); val name = p.substringAfterLast('/')
        return name == "Saved Places.json" || p.endsWith(REVIEWS) || p.endsWith(LABELED) || name.endsWith(".csv", true) }

    /** Dedupe on name (case-insensitive) or within ~60 m, across every file in one import (Saved vs Reviews vs Labeled) and against
     *  existing saves, so a re-import of the same zip adds 0. Never sets Home/Work: those need "Use as Home?".
     *  vc121: inside a zip ([inZip]) a CSV that is not a saved list is skipped as "not a saved list"; a single picked CSV still errors. */
    fun import(files: Map<String, String>, existing: List<Place>, inZip: Boolean = false): Result = try {
        var skip = 0; var noName = 0; var notList = 0; val all = ArrayList<Item>()
        for ((n, t) in files) { if (t.length > MAX_BYTES) throw Bad("File too big (max 20 MB)")
            if (!n.endsWith(".json", true) && inZip && !isSavedList(t)) { notList++; continue }
            val p = if (n.endsWith(".json", true)) geo(t) else csv(t); all += p.items; skip += p.skipped; noName += p.noName
            if (all.size > MAX_PLACES) throw Bad("Too many places (max $MAX_PLACES)") }
        var dupes = 0; val kept = ArrayList<Item>(); val seen = ArrayList<Place>(existing)
        for (p in all) { if (Places.duplicateOf(seen, p.name, p.at) != null) dupes++ else { kept += p; seen += Place(p.name, p.at) } }
        Result(kept, skip, dupes, null, notList, noName)
    } catch (e: Bad) { Result(emptyList(), 0, 0, e.message) } catch (e: Throwable) { Result(emptyList(), 0, 0, "Couldn't read that file") }

    /** Places to save directly: everything except Home/Work labels, which go to a separate confirmation. */
    fun toSave(r: Result) = r.places.filterNot { it.looksHome || it.looksWork }
    fun needsConfirm(r: Result) = r.places.filter { it.looksHome || it.looksWork }
}
