package com.skiiwa.bugout

/*
 * Core rule (Chris, 2026-10-13): authority is NEVER hard-locked.
 * Higher tiers get priority in queue order and bandwidth, never exclusive access, and may override
 * individual routing. Every tier always has an override path, and every override is logged and auditable.
 * Nothing is ever blocked silently.
 */
/**
 * 0.6.15 (Chris answer 10, Perseus spec): ONE five-level authority system. Priority only, never exclusive; overrides logged.
 * Old enums map onto it (AuthorityTier below, ATier codes via [AuthLevel.fromCode]). Pending Chris (Perseus Q1/Q2): A5 when not
 * federal IC, and whether individuals are a separate level 0. Defaults below are Perseus's table; marked TODO-LANE(Perseus).
 */
enum class AuthLevel(val level: Int, val label: String) {
    FAMILY(1, "Family / individual"), LOCAL(2, "Local (city/county EM, fire, EMS, police)"), STATE(3, "State"),
    FEMA(4, "FEMA"), NATIONAL_GUARD(5, "National Guard");
    companion object {
        /** Old ATier codes + AuthorityTier names + new names (backward-compatible decode). */
        fun fromCode(code: String?): AuthLevel? = when (code) {
            null -> null
            "A0", "A1", "A2", "CIVILIAN" -> FAMILY          // A0 individual -> FAMILY: TODO-LANE(Perseus Q2)
            "A3", "A4", "FIRE_EMS" -> LOCAL                  // A4 state agency -> STATE needs the agency; not in old data
            "A5" -> if (AlertTreeParams.a5MapsToFema) FEMA else LOCAL   // 0.6.23 Q2: Settings checkbox, default FEMA (Perseus)
            "FEMA_IC" -> FEMA
            else -> entries.firstOrNull { it.name == code } }
    }
}
enum class Verification { TIER1, PROVISIONAL, NONE }

enum class AuthorityTier(val label: String, val priority: Int, val level: AuthLevel) {
    FEMA_IC("FEMA / incident command", 4, AuthLevel.FEMA), FIRE_EMS("Fire / EMS", 2, AuthLevel.LOCAL), CIVILIAN("Civilian", 1, AuthLevel.FAMILY);
}

/** Audit entity: who, tier, what was overridden, when, where, optional reason. */
data class Override(val id: String, val who: String, val authority: AuthorityTier, val what: String,
                    val overriddenAuthority: AuthorityTier?, val timeMs: Long, val at: LatLon?, val reason: String? = null) {
    val priority get() = authority.priority
}

/** Append-only audit log. Overrides are always accepted for every tier; there is no rejecting path. */
class AuditLog {
    private val entries = mutableListOf<Override>()
    val all: List<Override> get() = entries.toList()
    fun override(who: String, authority: AuthorityTier, what: String, overridden: AuthorityTier? = null,
                 at: LatLon? = null, reason: String? = null, now: Long = System.currentTimeMillis()): Override =
        Override(newId(), who, authority, what, overridden, now, at, reason).also { entries += it }
    /** Never hard-locked: any tier may override any tier (it is logged, not blocked). */
    fun canOverride(actor: AuthorityTier, target: AuthorityTier) = true
}

/** Sync delta carried over cell / mesh / radio. Tier + priority ride on every delta. */
data class SyncDelta(val entity: String, val entityId: String, val op: String, val payload: String,
                     val authority: AuthorityTier, val timeMs: Long, val origin: String, val drill: Boolean = false,
                     val schemaVersion: Int = Schema.CURRENT) {
    val priority get() = authority.priority
}

object SyncQueue {
    /** Queue order: higher priority first, then oldest first. Lower tiers still drain (see shares). */
    fun order(pending: List<SyncDelta>) = pending.sortedWith(compareByDescending<SyncDelta> { it.priority }.thenBy { it.timeMs })
    /** Bandwidth shares, weighted by priority, with a floor so no tier is ever starved or excluded. */
    fun bandwidthShares(pending: List<SyncDelta>, floor: Double = 0.15): Map<AuthorityTier, Double> {
        val tiers = pending.map { it.authority }.distinct()
        if (tiers.isEmpty()) return emptyMap()
        if (tiers.size == 1) return mapOf(tiers[0] to 1.0)
        val f = floor.coerceAtMost(1.0 / tiers.size)
        val rest = 1.0 - f * tiers.size; val w = tiers.sumOf { it.priority }.toDouble()
        return tiers.associateWith { f + rest * it.priority / w }
    }
    // 0.6.14 (tinkabot 1-3): one shared versioned JSON encoder; keeps tier, source, location, who and what was overridden.
    // 0.6.15: priority = AuthLevel.level (five-level system, Chris answer 10).
    fun fromReport(r: Report, origin: String) = SyncDelta("Report", r.target + "@" + r.timeMs, "upsert",
        SyncPayload.encode("status" to r.status, "headcount" to r.headcount, "staffing" to r.staffing, "tier" to r.tier, "source" to r.source,
            "target" to r.target, "lat" to r.at?.lat, "lng" to r.at?.lng, "note" to r.note), r.authority, r.timeMs, origin, r.drill)
    fun fromOverride(o: Override, origin: String) = SyncDelta("Override", o.id.toString(), "append",
        SyncPayload.encode("who" to o.who, "what" to o.what, "reason" to o.reason, "overridden" to o.overriddenAuthority?.name,
            "authority" to o.authority.name, "lat" to o.at?.lat, "lng" to o.at?.lng), o.authority, o.timeMs, origin)
}

/** Shared versioned payload encoder (JSON, schemaVersion; nulls omitted; unknown fields ignored by readers). No '|' packing. */
object SyncPayload {
    const val SCHEMA = 3   // 0.6.15: adds "level" (1-5); old "tier"/"authority" codes still read via AuthLevel.fromCode
    fun encode(vararg kv: Pair<String, Any?>): String = org.json.JSONObject().apply { put("schemaVersion", SCHEMA)
        kv.forEach { (k, v) -> if (v != null) put(k, v) }
        (kv.firstOrNull { it.first == "tier" || it.first == "authority" }?.second as? String)?.let { AuthLevel.fromCode(it)?.let { l -> put("level", l.level) } } }.toString()
    fun decode(s: String): Map<String, Any?>? = runCatching { val o = org.json.JSONObject(s); o.keys().asSequence().associateWith { o.get(it) } }.getOrNull()
}

/** A-tier badge labels (PROGRAM-LOGIC.md). */
enum class ATier(val badge: String) {
    A0("A0 individual"), A1("A1 family"), A2("A2 trusted"), A3("A3 emergency vehicle"), A4("A4 sworn"), A5("A5 incident command");
    companion object { fun label(code: String) = entries.firstOrNull { it.name == code }?.badge ?: code }
}
