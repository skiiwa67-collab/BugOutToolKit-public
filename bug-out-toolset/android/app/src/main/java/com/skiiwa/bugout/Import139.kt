package com.skiiwa.bugout

import java.io.File

/** vc139 (Skippy P1-3/P2-2, Sentinel M1 partial): received data is checked and swapped in safely, off the main thread.
 *  tiles.tar must be a well-formed tar (ustar headers, relative names without "..", sane sizes) before it replaces the routing graph.
 *  The copy goes to a .tmp, the old file is kept as .bak, then an atomic rename; [rollback] restores the .bak.
 *  vc139 Sentinel M1: .tar / .pmtiles must also be listed in the Ed25519-signed data manifest (Manifest139). */
object Import139 {
    const val MAX_ENTRIES = 200_000
    fun tarOk(f: File): Boolean = try { scan(f) } catch (e: Exception) { false }
    private fun scan(f: File): Boolean {
        f.inputStream().buffered().use { i -> val h = ByteArray(512); var entries = 0; var pos = 0L; val len = f.length()
            while (true) { if (i.readNBytes(h, 0, 512) < 512) return false; pos += 512
                if (h.all { it.toInt() == 0 }) return entries > 0
                if (String(h, 257, 5, Charsets.US_ASCII) != "ustar") return false
                val name = String(h, 0, 100, Charsets.UTF_8).substringBefore('\u0000'); val prefix = String(h, 345, 155, Charsets.UTF_8).substringBefore('\u0000')
                val full = if (prefix.isEmpty()) name else "$prefix/$name"
                if (full.isEmpty() || full.startsWith("/") || full.split('/').any { it == ".." }) return false
                val size = String(h, 124, 12, Charsets.US_ASCII).trim('\u0000', ' ').ifEmpty { "0" }.toLong(8)
                if (size < 0 || pos + size > len) return false
                val skip = (size + 511) / 512 * 512; i.skipNBytes(skip); pos += skip
                if (++entries > MAX_ENTRIES) return false } } }
    sealed class Out { data class Ok(val name: String) : Out(); data class Refused(val name: String) : Out() }
    /** Blocking: call on Dispatchers.IO. */
    fun install(src: File, dst: File): Out {
        if (dst.name.endsWith(".btkmsg") && Compose139.read(src) == null) return Out.Refused(dst.name)   // vc139 item 5: strict message read
        if (Manifest139.guarded(dst.name) && !Manifest139.allows(dst.name, src)) return Out.Refused(dst.name)   // vc139 Sentinel M1
        if (dst.name.endsWith(".tar") && !tarOk(src)) return Out.Refused(dst.name)
        dst.parentFile?.mkdirs(); val tmp = File(dst.path + ".tmp"); val bak = File(dst.path + ".bak")
        src.copyTo(tmp, overwrite = true)
        if (dst.exists()) { bak.delete(); if (!dst.renameTo(bak)) { tmp.delete(); return Out.Refused(dst.name) } }
        if (!tmp.renameTo(dst)) { bak.renameTo(dst); tmp.delete(); return Out.Refused(dst.name) }
        return Out.Ok(dst.name) }
    fun rollback(dst: File): Boolean { val bak = File(dst.path + ".bak"); if (!bak.exists()) return false; dst.delete(); return bak.renameTo(dst) }
}
