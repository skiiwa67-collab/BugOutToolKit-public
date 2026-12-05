package com.skiiwa.bugout.mesh

import java.net.InetAddress

/** Remote-reach connection tiers (Sentinel 10.1 / 10.5). Order: local radio -> direct P2P (IPv6 first, then IPv4 hole punch)
 *  -> MiniME relay -> second Chris-owned relay (slot, design only). The status label always reflects the path that
 *  actually connected (Saxon R-6). No weaker fallback: if no relay is available it says "Remote relay unavailable". */
enum class Tier(val label: String) { LOCAL_RADIO("Local radio"), DIRECT_V6("Direct"), DIRECT_V4("Direct"), RELAY_PRIMARY("Relayed"), RELAY_SECONDARY("Relayed") }

data class RelayEndpoint(val name: String, val host: String, val port: Int, val spkiPin: String, val available: Boolean)

data class ReachSettings(val remoteReach: Boolean = false, val alwaysRelay: Boolean = false)

data class PeerCandidates(val localRadio: Boolean, val v6: List<String> = emptyList(), val v4: List<String> = emptyList(), val sameNetwork: Boolean = false)

data class Attempt(val tier: Tier, val target: String)

sealed class LinkStatus(val label: String) {
    class Up(val tier: Tier) : LinkStatus(tier.label)
    object Off : LinkStatus("Remote reach off")
    object RelayDisabled : LinkStatus("Remote relay off")
    object Unavailable : LinkStatus("Remote relay unavailable")
    object NoRoute : LinkStatus("Not reachable")
}

object ConnectionTiers {
    /** Private / LAN / link-local / ULA candidates go to remote peers only when both phones are on the same network (section 9). */
    fun isPrivate(ip: String): Boolean = runCatching {
        val a = InetAddress.getByName(ip.substringBefore('%').trim('[', ']'))
        val b = a.address
        a.isSiteLocalAddress || a.isLinkLocalAddress || a.isLoopbackAddress || a.isAnyLocalAddress ||
            (b.size == 16 && (b[0].toInt() and 0xfe) == 0xfc) || (b.size == 4 && b[0].toInt() == 100 && (b[1].toInt() and 0xc0) == 64) // ULA, CGNAT 100.64/10
    }.getOrDefault(true)

    fun plan(s: ReachSettings, peer: PeerCandidates, relays: List<RelayEndpoint>, relayOffFlag: Boolean): List<Attempt> {
        val out = ArrayList<Attempt>()
        if (peer.localRadio) out += Attempt(Tier.LOCAL_RADIO, "radio")
        if (!s.remoteReach) return out
        val ok = { ip: String -> peer.sameNetwork || !isPrivate(ip) }
        if (!s.alwaysRelay) {
            peer.v6.filter(ok).forEach { out += Attempt(Tier.DIRECT_V6, it) }
            peer.v4.filter(ok).forEach { out += Attempt(Tier.DIRECT_V4, it) }
        }
        if (!relayOffFlag) relays.take(2).forEachIndexed { i, r ->
            if (r.available) out += Attempt(if (i == 0) Tier.RELAY_PRIMARY else Tier.RELAY_SECONDARY, "${r.host}:${r.port}") }
        return out
    }

    /** Runs attempts in order; [tryConnect] must complete the authenticated PeerHandshake before returning true. */
    fun connect(s: ReachSettings, peer: PeerCandidates, relays: List<RelayEndpoint>, relayOffFlag: Boolean, tryConnect: (Attempt) -> Boolean): LinkStatus {
        val plan = plan(s, peer, relays, relayOffFlag)
        plan.firstOrNull { tryConnect(it) }?.let { return LinkStatus.Up(it.tier) }
        return when {
            !s.remoteReach -> if (peer.localRadio) LinkStatus.NoRoute else LinkStatus.Off
            relayOffFlag -> LinkStatus.RelayDisabled
            relays.none { it.available } -> LinkStatus.Unavailable
            else -> LinkStatus.NoRoute
        }
    }

    /** App-wide kill switch 3: signed relay-off flag from the relay (relay/relay/server.go MakeOffFlag). Unsigned/bad => ignored. */
    fun relayOff(flagJson: String?, relayPub: ByteArray): Boolean? {
        if (flagJson.isNullOrBlank()) return null
        val m = runCatching { FlatJson.read(flagJson) }.getOrNull() ?: return null
        val off = m["off"] as? Boolean ?: return null; val ts = m["ts"] as? Long ?: return null
        val sig = runCatching { java.util.Base64.getDecoder().decode(m["sig"] as String) }.getOrNull() ?: return null
        val msg = "btk-relay-off-v1".toByteArray() + byteArrayOf(if (off) 1 else 0) + java.nio.ByteBuffer.allocate(8).putLong(ts).array()
        return if (Ed.verify(relayPub, msg, sig)) off else null
    }
}
