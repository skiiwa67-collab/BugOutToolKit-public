package com.skiiwa.bugout

import java.io.File

/**
 * vc127 remote-peers policy (Da Vinci mesh-remote-peers v1, Saxon M-1..M-7, Legal 2026-11-03).
 * MP-3: everything relay/remote stays hidden until RELAY_SHIPPED. Remote reach defaults OFF.
 * MP-4 / M-4: location share OFF by default, per-peer opt-in, ONE-SHOT only (no live/continuous, no aggregation tier),
 *   each send needs an explicit confirm, an indicator shows while a share is pending.
 * Tester consent text is intentionally NOT wired (awaiting Chris).
 */
object Remote127 {
    val relayShipped get() = Presence127.RELAY_SHIPPED

    /** Legal-approved first-share disclosure (exact text, 2026-11-03 8:47). */
    const val FIRST_SHARE_DISCLOSURE = "Encrypted end to end. Sent directly to [peer] when possible; if a direct link fails, it passes through our relay, which can't read it and deletes it after delivery or 72h. To connect, your phone and [peer]'s phone see each other's internet address."
    fun disclosure(peer: String) = FIRST_SHARE_DISCLOSURE.replace("[peer]", peer)

    data class Settings(val remoteReach: Boolean = false, val alwaysRelay: Boolean = false, val locationOptIn: Set<String> = emptySet(), val disclosed: Set<String> = emptySet())

    /** Which remote/relay controls are visible at all (MP-3). */
    fun showRemoteUi() = MeshUi127.relayUiVisible()
    fun showAlwaysRelayToggle() = MeshUi127.relayUiVisible()

    sealed class Share { object Off : Share(); class NeedsDisclosure(val text: String) : Share(); class NeedsConfirm(val peer: String) : Share(); class Sending(val peer: String) : Share() }

    /** Steps to share location ONCE with [peer]. Never returns a repeating/continuous mode. */
    fun shareStep(s: Settings, peer: String, confirmed: Boolean): Share = when {
        peer !in s.locationOptIn -> Share.Off
        peer !in s.disclosed -> Share.NeedsDisclosure(disclosure(peer))
        !confirmed -> Share.NeedsConfirm(peer)
        else -> Share.Sending(peer)
    }
    fun indicator(state: Share): String? = (state as? Share.Sending)?.let { "Sharing location once with ${it.peer}" }

    /** Unpair: drop opt-ins, disclosure ack; caller also wipes E2E keys (E2eKeys127.wipe). */
    fun unpair(s: Settings, peer: String, keys: E2eKeys127?): Settings { keys?.wipe(); return s.copy(locationOptIn = s.locationOptIn - peer, disclosed = s.disclosed - peer) }

    /** In-app "Delete all chats" (Legal). Returns files removed. */
    fun deleteAllChats(chatDir: File): Int = chatDir.listFiles()?.count { it.deleteRecursively() } ?: 0

    /** Log line policy: never payloads or coordinates. */
    fun logLine(event: String, peer: String, bytes: Int) = "e2e $event peer=${peer.take(8)} bytes=$bytes"
}
