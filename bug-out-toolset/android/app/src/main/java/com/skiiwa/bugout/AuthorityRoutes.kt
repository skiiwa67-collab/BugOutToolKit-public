package com.skiiwa.bugout

import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature

/*
 * Authority route = a DEFAULT, never a lock (Helios/Chris 2026-10-13).
 * - Signed (ECDSA P-256) with an HLC time and an expiry; replays arrive stale.
 * - Only a verified pass from an equal-or-higher tier with jurisdiction over the same area replaces the default.
 * - Anyone may pick another route for themselves: local only, logged, warned, never blocked.
 * - Default goes 'STALE, VERIFY' after the TTL or when newer verified hazard data intersects it. Unverified reports only add a flag.
 * - A stale/expired route NEVER disappears: it stays drawn (faded, hatched) until a verified replacement arrives.
 * Tier ranking is an Int passed in (isolated for the pending five-tier rework).
 */
data class Hlc(val wallMs: Long, val counter: Int, val node: String) : Comparable<Hlc> {
    override fun compareTo(other: Hlc) = compareValuesBy(this, other, { it.wallMs }, { it.counter }, { it.node })
    override fun toString() = "$wallMs.$counter@$node"
}
object HlcClock {
    fun next(last: Hlc?, now: Long, node: String) = if (last == null || now > last.wallMs) Hlc(now, 0, node) else Hlc(last.wallMs, last.counter + 1, node)
    fun receive(local: Hlc?, remote: Hlc, now: Long, node: String): Hlc { val w = maxOf(now, remote.wallMs, local?.wallMs ?: 0)
        val c = when { w == remote.wallMs && w == local?.wallMs -> maxOf(remote.counter, local.counter) + 1; w == remote.wallMs -> remote.counter + 1; w == local?.wallMs -> local.counter + 1; else -> 0 }
        return Hlc(w, c, node) }
}

data class AuthRoute(val id: String, val area: String, val tierRank: Int, val issuer: String, val jurisdictions: Set<String>,
                     val path: List<LatLon>, val hlc: Hlc, val expiresMs: Long, val keyId: String, val sig: ByteArray? = null,
                     val schemaVersion: Int = Schema.CURRENT) {
    fun canonical(): ByteArray = listOf("v$schemaVersion", id, area, tierRank, issuer, jurisdictions.sorted().joinToString(","),
        path.joinToString(";") { "%.6f,%.6f".format(java.util.Locale.US, it.lat, it.lng) }, hlc, expiresMs, keyId).joinToString("|").toByteArray()
}
object AuthSig {
    fun sign(key: PrivateKey, r: AuthRoute): AuthRoute = r.copy(sig = Signature.getInstance("SHA256withECDSA").run { initSign(key); update(r.canonical()); sign() })
    fun verify(trusted: Map<String, PublicKey>, r: AuthRoute): Boolean { val pub = trusted[r.keyId] ?: return false; val s = r.sig ?: return false
        return runCatching { Signature.getInstance("SHA256withECDSA").run { initVerify(pub); update(r.canonical()); verify(s) } }.getOrDefault(false) }
}
/** TTL placeholders (configurable). */
object RouteTtl { var NEAR_FRONT_MS = 30 * 60_000L; var NORMAL_MS = 2 * 3_600_000L; var FRONT_KM = 2.0 }

data class DefaultRoute(val route: AuthRoute, val verifiedAtMs: Long)
object RouteDefaults {
    enum class Outcome(val accepted: Boolean) { REPLACED(true), REFRESHED(true), UNSIGNED(false), EXPIRED(false), LOWER_TIER(false), NO_JURISDICTION(false), OLDER(false) }
    /** Offer a received authority route for an area. Rejected offers never change the default (unsigned/unverified -> flag only). */
    fun offer(cur: DefaultRoute?, new: AuthRoute, trusted: Map<String, PublicKey>, now: Long): Pair<Outcome, DefaultRoute?> {
        val o = when {
            !AuthSig.verify(trusted, new) -> Outcome.UNSIGNED
            now > new.expiresMs -> Outcome.EXPIRED
            new.area !in new.jurisdictions -> Outcome.NO_JURISDICTION
            cur != null && new.tierRank < cur.route.tierRank -> Outcome.LOWER_TIER
            cur != null && new.hlc <= cur.route.hlc -> Outcome.OLDER
            cur != null && cur.route.id == new.id -> Outcome.REFRESHED
            else -> Outcome.REPLACED
        }
        return o to if (o.accepted) DefaultRoute(new, new.hlc.wallMs) else cur
    }
    data class Status(val stale: Boolean, val reason: String, val ageMs: Long, val ttlMs: Long)
    fun near(path: List<LatLon>, z: Hazard, extraKm: Double) = path.zipWithNext().any { (p, q) -> HotspotFilter.distToSegmentKm(z.at, p, q) <= z.radiusKm + extraKm }
    /** verified = scenario + A3+ hazards (with timeMs). Unverified hazards never make a route stale. */
    fun status(d: DefaultRoute, now: Long, verified: List<Hazard>): Status {
        val age = (now - d.verifiedAtMs).coerceAtLeast(0)
        val front = verified.any { near(d.route.path, it, RouteTtl.FRONT_KM) }
        val ttl = if (front) RouteTtl.NEAR_FRONT_MS else RouteTtl.NORMAL_MS
        val crossing = verified.filter { (it.timeMs ?: 0) > d.verifiedAtMs && near(d.route.path, it, 0.0) }
        return when {
            crossing.isNotEmpty() -> Status(true, "verified hazard crosses it: " + crossing.joinToString { it.name.substringBefore(" (") }, age, ttl)
            now > d.route.expiresMs -> Status(true, "expired", age, ttl)
            age > ttl -> Status(true, "not re-verified in ${ttl / 60000} min" + if (front) " (near hazard front)" else "", age, ttl)
            else -> Status(false, "", age, ttl)
        }
    }
    /** Unverified reports near the route: counted as flags only. */
    fun flags(path: List<LatLon>, unverified: List<Hazard>) = unverified.count { near(path, it, RouteVetting.MARGIN_KM) }
    fun personalPickAudit(routeId: String, area: String, defaultId: String?) =
        "Personal route pick (this phone only): $routeId instead of authority default ${defaultId ?: "none"} in $area — warning shown, not blocked"
}

/** Map styling for any route. Expiry changes ONLY style/confidence, never visibility. */
object RouteRender {
    data class Style(val path: List<LatLon>, val color: String, val dashed: Boolean, val stale: Boolean, val opacity: Float, val label: String)
    fun styles(routes: List<RouteInfo>): List<Style> = routes.filter { it.path.size >= 2 }.map { r ->
        Style(r.path, r.state.color, r.state.dashed, r.stale, if (r.stale) 0.45f else 1f, if (r.stale) r.staleLabel else r.state.label) }
}
