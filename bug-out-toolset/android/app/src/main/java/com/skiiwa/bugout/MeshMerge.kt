package com.skiiwa.bugout

/**
 * G2-6: after a mesh split heals, exactly one MAIN route per area: highest verified tier WITH jurisdiction there,
 * ties broken by lowest record id. Every other route stays as an ALTERNATE (never deleted). Decision is audit-logged.
 * Tier ranking is passed in (isolated) so the five-tier rework can swap it without touching this logic.
 */
data class AreaRoute(val id: String, val area: String, val tierRank: Int, val verified: Boolean, val jurisdictions: Set<String>,
                     val path: List<LatLon>, val timeMs: Long, val schemaVersion: Int = Schema.CURRENT)
object MeshMerge {
    data class Result(val area: String, val main: AreaRoute?, val alternates: List<AreaRoute>, val audit: String)
    fun eligible(r: AreaRoute, area: String) = r.verified && area in r.jurisdictions && Schema.readable(r.schemaVersion)
    fun merge(area: String, routes: List<AreaRoute>, rank: (AreaRoute) -> Int = { it.tierRank }): Result {
        val all = routes.filter { it.area == area }.distinctBy { it.id }
        val main = all.filter { eligible(it, area) }.sortedWith(compareByDescending<AreaRoute> { rank(it) }.thenBy { it.id }).firstOrNull()
        val alts = all.filter { it.id != main?.id }.sortedBy { it.id }
        val why = main?.let { "main=${it.id} (tier ${rank(it)}, verified, jurisdiction $area; ties -> lowest id)" } ?: "no verified route with jurisdiction; all kept as alternates"
        return Result(area, main, alts, "Mesh merge $area: $why; alternates=${alts.map { it.id }}")
    }
}

/** G8-3: every record carries schemaVersion. Unknown (newer) versions are shown read-only, never interpreted; relayed + stored unchanged. */
object Schema {
    const val CURRENT = 1
    const val NEWER_LABEL = "Newer format, update app"
    fun readable(v: Int) = v in 1..CURRENT
    fun display(d: SyncDelta) = if (readable(d.schemaVersion)) d.payload else NEWER_LABEL
    fun editable(d: SyncDelta) = readable(d.schemaVersion)
    /** Relay is byte-for-byte: the record object is forwarded as received. */
    fun relay(d: SyncDelta) = d
}
