package com.skiiwa.bugout

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.*

/** 0.6.40 starter tiles: minimal PMTiles v3 reader/writer (pure JVM, tested) so a sender can cut ~4 mi of its OWN offline
 *  roads around its GPS fix and ship them as starter-tiles.zip next to the app. A signed APK can't be changed at runtime,
 *  so the tiles travel as a second file; the receiver imports it (user picks it, with consent) and merges it over the
 *  built-in low-detail base. No network is used. */
object Pmtiles {
    data class Header(val rootOff: Long, val rootLen: Long, val metaOff: Long, val metaLen: Long, val leafOff: Long, val leafLen: Long,
        val dataOff: Long, val dataLen: Long, val internalComp: Int, val tileComp: Int, val tileType: Int, val minZ: Int, val maxZ: Int)
    data class Entry(val tileId: Long, val offset: Long, val length: Int, val runLength: Int)

    // ---- tile ids (Hilbert, PMTiles v3) ----
    fun zxyToId(z: Int, x: Long, y: Long): Long {
        var acc = 0L; for (i in 0 until z) acc += 1L shl (2 * i)
        val n = 1L shl z; var xx = x; var yy = y; var d = 0L; var s = n / 2
        while (s > 0) { val rx = if (xx and s > 0) 1L else 0L; val ry = if (yy and s > 0) 1L else 0L
            d += s * s * ((3 * rx) xor ry)
            if (ry == 0L) { if (rx == 1L) { xx = n - 1 - xx; yy = n - 1 - yy }; val t = xx; xx = yy; yy = t }
            s /= 2 }
        return acc + d }
    fun lonToX(lon: Double, z: Int) = floor((lon + 180) / 360 * (1 shl z)).toLong().coerceIn(0, (1L shl z) - 1)
    fun latToY(lat: Double, z: Int): Long { val r = Math.toRadians(lat)
        return floor((1 - ln(tan(r) + 1 / cos(r)) / PI) / 2 * (1 shl z)).toLong().coerceIn(0, (1L shl z) - 1) }
    /** All tile ids covering a [radiusMi] box around (lat, lon) for zooms [minZ]..[maxZ]. */
    fun idsAround(lat: Double, lon: Double, radiusMi: Double, minZ: Int, maxZ: Int): List<Long> {
        val dLat = radiusMi * 1.609 / 111.0; val dLon = dLat / cos(Math.toRadians(lat))
        return (minZ..maxZ).flatMap { z -> val x0 = lonToX(lon - dLon, z); val x1 = lonToX(lon + dLon, z); val y0 = latToY(lat + dLat, z); val y1 = latToY(lat - dLat, z)
            (x0..x1).flatMap { x -> (y0..y1).map { y -> zxyToId(z, x, y) } } }.distinct().sorted() }

    // ---- varint / directories ----
    private fun readVarint(b: ByteBuffer): Long { var v = 0L; var s = 0; while (true) { val c = b.get().toInt() and 0xFF; v = v or ((c and 0x7F).toLong() shl s); if (c < 0x80) return v; s += 7 } }
    private fun writeVarint(o: ByteArrayOutputStream, v0: Long) { var v = v0; while (v >= 0x80) { o.write(((v and 0x7F) or 0x80).toInt()); v = v ushr 7 }; o.write(v.toInt()) }
    fun gunzip(b: ByteArray) = GZIPInputStream(ByteArrayInputStream(b)).use { it.readBytes() }
    fun gzip(b: ByteArray) = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
    fun decodeDir(raw: ByteArray): List<Entry> { val b = ByteBuffer.wrap(raw); val n = readVarint(b).toInt()
        val ids = LongArray(n); var last = 0L; for (i in 0 until n) { last += readVarint(b); ids[i] = last }
        val runs = IntArray(n) { readVarint(b).toInt() }; val lens = IntArray(n) { readVarint(b).toInt() }
        val offs = LongArray(n); for (i in 0 until n) { val v = readVarint(b); offs[i] = if (v == 0L && i > 0) offs[i - 1] + lens[i - 1] else v - 1 }
        return List(n) { Entry(ids[it], offs[it], lens[it], runs[it]) } }
    fun encodeDir(es: List<Entry>): ByteArray { val o = ByteArrayOutputStream(); writeVarint(o, es.size.toLong())
        var last = 0L; es.forEach { writeVarint(o, it.tileId - last); last = it.tileId }
        es.forEach { writeVarint(o, it.runLength.toLong()) }; es.forEach { writeVarint(o, it.length.toLong()) }
        es.forEachIndexed { i, e -> if (i > 0 && e.offset == es[i - 1].offset + es[i - 1].length) writeVarint(o, 0) else writeVarint(o, e.offset + 1) }
        return o.toByteArray() }

    class Reader(f: File) : AutoCloseable {
        private val raf = RandomAccessFile(f, "r")
        val h: Header; val metaRaw: ByteArray
        private val root: List<Entry>
        init { val hb = ByteBuffer.wrap(read(0, 127)).order(ByteOrder.LITTLE_ENDIAN)
            require(String(hb.array(), 0, 7) == "PMTiles" && hb.get(7).toInt() == 3) { "not PMTiles v3" }
            hb.position(8); val l = LongArray(11) { hb.long }
            h = Header(l[0], l[1], l[2], l[3], l[4], l[5], l[6], l[7], hb.get(97).toInt(), hb.get(98).toInt(), hb.get(99).toInt(), hb.get(100).toInt(), hb.get(101).toInt())
            root = dir(h.rootOff, h.rootLen.toInt()); metaRaw = read(h.metaOff, h.metaLen.toInt()) }
        private fun read(off: Long, len: Int): ByteArray { val b = ByteArray(len); raf.seek(off); raf.readFully(b); return b }
        private fun dir(off: Long, len: Int) = decodeDir(read(off, len).let { if (h.internalCompSafe() == 2) gunzip(it) else it })
        private fun Header.internalCompSafe() = internalComp
        /** Raw (still tile-compressed) bytes of one tile, or null. */
        fun tile(id: Long): ByteArray? { var es = root
            repeat(4) { val e = find(es, id) ?: return null
                if (e.runLength > 0) return read(h.dataOff + e.offset, e.length)
                es = dir(h.leafOff + e.offset, e.length) }
            return null }
        private fun find(es: List<Entry>, id: Long): Entry? { var lo = 0; var hi = es.size - 1
            while (lo <= hi) { val m = (lo + hi) ushr 1; val c = es[m].tileId; if (c < id) lo = m + 1 else if (c > id) hi = m - 1 else return es[m] }
            if (hi >= 0) { val e = es[hi]; if (e.runLength == 0) return e; if (id - e.tileId < e.runLength) return e }
            return null }
        /** Every tile (id, bytes) in the archive: root + leaf directories, run-lengths expanded. For small archives. */
        fun all(): List<Pair<Long, ByteArray>> { val out = ArrayList<Pair<Long, ByteArray>>()
            fun walk(es: List<Entry>, depth: Int) { es.forEach { e -> if (e.runLength == 0) { if (depth < 4) walk(dir(h.leafOff + e.offset, e.length), depth + 1) }
                else { val b = read(h.dataOff + e.offset, e.length); for (k in 0 until e.runLength) out += (e.tileId + k) to b } } }
            walk(root, 0); return out }
        override fun close() = raf.close()
    }

    /** Write a single-directory PMTiles v3 file (fine for a few thousand tiles). [tiles] keyed by tile id, bytes as stored. */
    fun write(out: File, tiles: Map<Long, ByteArray>, like: Header, metaRaw: ByteArray, minZ: Int, maxZ: Int, bbox: DoubleArray /* w,s,e,n */, center: DoubleArray) {
        val ids = tiles.keys.sorted(); var off = 0L
        val es = ids.map { id -> val l = tiles.getValue(id).size; Entry(id, off, l, 1).also { off += l } }
        val root = encodeDir(es).let { if (like.internalComp == 2) gzip(it) else it }
        val rootOff = 127L; val metaOff = rootOff + root.size; val dataOff = metaOff + metaRaw.size
        val hb = ByteBuffer.allocate(127).order(ByteOrder.LITTLE_ENDIAN); hb.put("PMTiles".toByteArray()); hb.put(3)
        listOf(rootOff, root.size.toLong(), metaOff, metaRaw.size.toLong(), dataOff, 0L, dataOff, off, ids.size.toLong(), ids.size.toLong(), ids.size.toLong()).forEach { hb.putLong(it) }
        hb.put(1); hb.put(like.internalComp.toByte()); hb.put(like.tileComp.toByte()); hb.put(like.tileType.toByte()); hb.put(minZ.toByte()); hb.put(maxZ.toByte())
        bbox.forEach { hb.putInt((it * 1e7).roundToInt()) }; hb.put(((minZ + maxZ) / 2).toByte()); hb.putInt((center[1] * 1e7).roundToInt()); hb.putInt((center[0] * 1e7).roundToInt())
        out.outputStream().buffered().use { o -> o.write(hb.array()); o.write(root); o.write(metaRaw); ids.forEach { o.write(tiles.getValue(it)) } } }
}

object StarterTiles {
    /** 0.6.53 (tinkabot): move a finished file into place; true only if dst now holds src's bytes. Falls back to copy when rename fails. */
    fun commit(src: java.io.File, dst: java.io.File): Boolean { val n = src.length(); if (!src.exists() || n == 0L) return false
        if (src.renameTo(dst)) return dst.length() == n
        return runCatching { src.copyTo(dst, overwrite = true); dst.length() == n }.getOrDefault(false) }
    /** 0.6.53 (tinkabot): received starter zip is untrusted; cap the unpacked size (zip-bomb / storage fill). */
    const val MAX_IMPORT_BYTES = 64L * 1024 * 1024
    fun copyCapped(i: java.io.InputStream, o: java.io.OutputStream, max: Long = MAX_IMPORT_BYTES): Long { val b = ByteArray(64 * 1024); var n = 0L
        while (true) { val r = i.read(b); if (r < 0) return n; n += r; if (n > max) throw java.io.IOException("starter entry over $max bytes"); o.write(b, 0, r) } }
    const val ZIP_NAME = "starter-tiles.zip"
    const val ENTRY = "starter.pmtiles"
    const val FILE = "starter.pmtiles"          // receiver: filesDir/starter.pmtiles (starter area merged over the built-in base)
    const val RADIUS_MI = 4.0
    /** 0.6.90 #9 (Saxon): the header center is the center of the z10 tile holding the point, never the point itself. */
    fun z10Center(lat: Double, lon: Double): Pair<Double, Double> { val n = 1024.0
        val x = floor((lon + 180) / 360 * n).coerceIn(0.0, n - 1); val la = Math.toRadians(lat.coerceIn(-85.0, 85.0))
        val y = floor((1 - ln(tan(la) + 1 / cos(la)) / PI) / 2 * n).coerceIn(0.0, n - 1)
        return Math.toDegrees(atan(sinh(PI * (1 - 2 * (y + 0.5) / n)))) to ((x + 0.5) / n * 360 - 180) }
    /** Header bbox: symmetric around [z10Center], half a z10 tile plus the cut radius each way, so it still covers every tile cut. */
    fun headerBox(lat: Double, lon: Double, radiusMi: Double): DoubleArray { val (cLat, cLon) = z10Center(lat, lon)
        val d = radiusMi * 1.609 / 111.0; val hLon = 180.0 / 1024 + d / cos(Math.toRadians(cLat)); val hLat = 180.0 / 1024 + d
        return doubleArrayOf(cLon - hLon, cLat - hLat, cLon + hLon, cLat + hLat) }
    const val MAX_BYTES = 2_500_000L

    /** Cut ~[radiusMi] around (lat, lon) from [src], highest zoom first dropped until under [maxBytes]. Returns the zoom used, or null if nothing found. */
    fun cut(src: File, lat: Double, lon: Double, out: File, radiusMi: Double = RADIUS_MI, maxBytes: Long = MAX_BYTES): Int? =
        Pmtiles.Reader(src).use { r ->
            var maxZ = min(14, r.h.maxZ)
            while (maxZ >= r.h.minZ) {
                val tiles = LinkedHashMap<Long, ByteArray>(); var size = 0L
                for (id in Pmtiles.idsAround(lat, lon, radiusMi, r.h.minZ, maxZ)) { val t = r.tile(id) ?: continue; tiles[id] = t; size += t.size; if (size > maxBytes) break }
                if (tiles.isNotEmpty() && size <= maxBytes) { val (cLat, cLon) = z10Center(lat, lon); val b = headerBox(lat, lon, radiusMi)   // 0.6.90 #9: no exact point in the file header
                    Pmtiles.write(out, tiles, r.h, r.metaRaw, r.h.minZ, maxZ, b, doubleArrayOf(cLat, cLon)); return maxZ }
                if (tiles.isEmpty()) return null
                maxZ-- }
            null }

    /** Receiver: starter tiles win; the built-in DFW base fills everything else. */
    fun merge(base: File, starter: File, out: File) {
        Pmtiles.Reader(base).use { b -> Pmtiles.Reader(starter).use { s ->
            val all = HashMap<Long, ByteArray>()
            // base: walk its own ids (z0..maxZ over its bounds is unknown here) -> collect via root/leaf scan
            scanAll(b).forEach { (id, bytes) -> all[id] = bytes }
            scanAll(s).forEach { (id, bytes) -> all[id] = bytes }
            Pmtiles.write(out, all, b.h, b.metaRaw, min(b.h.minZ, s.h.minZ), max(b.h.maxZ, s.h.maxZ), doubleArrayOf(-97.84, 31.97, -96.24, 33.26), doubleArrayOf(32.6, -97.0)) } } }
    private fun scanAll(r: Pmtiles.Reader) = r.all()
}
