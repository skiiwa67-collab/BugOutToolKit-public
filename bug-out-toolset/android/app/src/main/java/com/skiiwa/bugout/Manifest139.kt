package com.skiiwa.bugout

import java.io.File

/** vc139 Sentinel M1: routing/map data is only accepted when its sha256 is in a manifest signed by the build machine's
 *  Ed25519 key. The PUBLIC key is pinned here; the private key never leaves the build machine (untracked, not in git).
 *  assets/data-manifest.json (+ .sig) lists path, size, sha256 and version. No valid signature = nothing is trusted. */
object Manifest139 {
    const val PINNED_PUB_B64 = "GrZqwQPSvomtF9jPqqiSXc13cbzmetAdFvMYsVxrd3E="
    const val ASSET = "data-manifest.json"; const val SIG = "data-manifest.sig"
    const val REFUSED = "Not imported: this data isn't in the signed BugOutToolKit data list."
    data class Entry(val path: String, val size: Long, val sha256: String)
    class Signed(val version: String, val files: List<Entry>)
    @Volatile var active: Signed? = null

    /** Verifies [sig] over the exact [body] bytes with [pub]; returns null on any failure. */
    fun verify(body: ByteArray, sigB64: String, pub: ByteArray): Signed? = runCatching {
        com.google.crypto.tink.subtle.Ed25519Verify(pub).verify(java.util.Base64.getDecoder().decode(sigB64.trim()), body)
        val j = org.json.JSONObject(String(body, Charsets.UTF_8)); val a = j.getJSONArray("files")
        Signed(j.getString("version"), (0 until a.length()).map { val o = a.getJSONObject(it); Entry(o.getString("path"), o.getLong("size"), o.getString("sha256").lowercase()) })
    }.getOrNull()
    fun pinned(): ByteArray = java.util.Base64.getDecoder().decode(PINNED_PUB_B64)
    fun load(ctx: android.content.Context) { active = runCatching {
        verify(ctx.assets.open(ASSET).use { it.readBytes() }, ctx.assets.open(SIG).use { String(it.readBytes()) }, pinned()) }.getOrNull() }
    /** Data file types that need a signed entry. */
    fun guarded(name: String) = name.endsWith(".tar") || name.endsWith(".pmtiles")
    /** True only when [f]'s size and sha256 match an entry with the same file name in the active signed manifest. */
    fun allows(name: String, f: File, m: Signed? = active): Boolean { val s = m ?: return false
        val cands = s.files.filter { it.path.substringAfterLast('/') == name && it.size == f.length() }; if (cands.isEmpty()) return false
        val h = WifiXfer127.sha256(f); return cands.any { it.sha256 == h } }
}
