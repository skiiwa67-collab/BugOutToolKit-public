package com.skiiwa.bugout.mesh

/* 0.6.36 "Bluetooth pair & test" (first two-phone test, Moto G -> Razr). Pure state machine: the Android screen feeds it
 * system events (discovery, bond broadcasts, share launch, RFCOMM ack) and renders it. No Android types, so it is unit-tested
 * with fakes. Every step is logged to [PairLog], which Radio diagnostics shows. The APK never goes over BLE. */

enum class BondUi(val label: String) { NONE("Not paired"), PAIRING("Pairing…"), PAIRED("Paired"), FAILED("Failed") }
enum class SendUi { IDLE, HANDED_TO_SHARE, SENDING_APP, DELIVERED, FAILED }

data class SeenDevice(val address: String, val name: String?, val bond: BondUi, val classic: Boolean, val rssi: Int?)

/** Process-wide step log (newest last, capped). The diagnostics view reads it. */
object PairLog {
    var cap = 200
    private val lines = ArrayList<Pair<Long, String>>()
    /** 0.6.90 #9 (Sentinel): no coordinates in the pair log (decimal degrees with 4+ places, or geo: URIs). */
    private val COORD = Regex("geo:[^\\s]*|-?\\d{1,3}\\.\\d{4,}")
    fun noCoords(s: String) = COORD.replace(s, "(loc)")
    @Synchronized fun add(atMs: Long, msg: String) { lines += atMs to noCoords(msg); while (lines.size > cap) lines.removeAt(0) }
    @Synchronized fun all(): List<Pair<Long, String>> = lines.toList()
    @Synchronized fun clear() = lines.clear()
}

object PairRules {
    /** Quick Share / Nearby Share BLE adverts (service UUID 0xFE2C, RESEARCH-mesh "Quick Share"). Not pair targets. */
    const val QUICK_SHARE_UUID16 = 0xFE2C
    fun isQuickShare(uuids: List<String>): Boolean = uuids.any { it.lowercase().let { u -> u.startsWith("0000fe2c-") || u == "fe2c" } }
    /** Show a device unless it is a Quick Share advert, or an unnamed LE-only ad (unpairable noise). */
    fun show(name: String?, leOnly: Boolean, uuids: List<String>): Boolean = !isQuickShare(uuids) && !(leOnly && name.isNullOrBlank())
    /** Android BluetoothDevice.BOND_NONE/BONDING/BONDED = 10/11/12. Back to NONE from BONDING = the pairing failed or was cancelled. */
    fun bondUi(state: Int, prev: Int?): BondUi = when (state) { 12 -> BondUi.PAIRED; 11 -> BondUi.PAIRING
        else -> if (prev == 11) BondUi.FAILED else BondUi.NONE }
    fun testFileName(nowMs: Long): String = "bugout-test-${java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US)
        .apply { timeZone = java.util.TimeZone.getTimeZone("America/Chicago") }.format(java.util.Date(nowMs))}.txt"
    fun testFileBody(from: String, nowMs: Long): String = "BugOutToolKit Bluetooth test\nfrom: $from\nat: $nowMs (epoch ms)\nIf you can read this, pairing + Bluetooth share work.\n"
    const val MAX_TEST_BYTES = 1024
    const val APK_MIME = "application/vnd.android.package-archive"
    const val OCTET_MIME = "application/octet-stream"
    /** Some Bluetooth share builds refuse .apk: if the APK MIME does not resolve to the Bluetooth app, send octet-stream. */
    fun apkMime(bluetoothAcceptsApkMime: Boolean) = if (bluetoothAcceptsApkMime) APK_MIME else OCTET_MIME
    fun apkFileName(versionName: String) = "BugOutToolKit-$versionName.apk"
    /** Rough OPP time, shown instead of a progress bar (OPP gives third-party apps no progress). Classic BT OPP ≈ 100–300 KB/s. */
    fun oppEstimate(bytes: Long): String { val lo = bytes / 300_000 / 60; val hi = (bytes / 100_000 + 59) / 60
        return if (hi <= 1) "under a minute" else "about ${maxOf(1, lo)}–$hi minutes" }
}

class PairTestModel(private val clock: () -> Long = System::currentTimeMillis) {
    val devices = LinkedHashMap<String, SeenDevice>()
    var scanning = false; private set
    var discoverableUntilMs: Long? = null; private set
    var send = SendUi.IDLE; private set
    var sendText: String? = null; private set
    private fun log(m: String) = PairLog.add(clock(), m)

    fun permissions(granted: Boolean, missing: List<String>) = log(if (granted) "Bluetooth permissions granted" else "Bluetooth permissions missing: ${missing.joinToString()}")
    fun discoverable(resultSeconds: Int) { if (resultSeconds > 0) { discoverableUntilMs = clock() + resultSeconds * 1000L; log("Discoverable for $resultSeconds s") }
        else { discoverableUntilMs = null; log("Discoverable request declined") } }
    fun scanStarted(ok: Boolean) { scanning = ok; log(if (ok) "Scan started (classic discovery)" else "Scan could not start") }
    fun scanFinished() { scanning = false; log("Scan finished: ${devices.size} device(s)") }
    /** Returns false when the advert is filtered (Quick Share / unnamed LE). */
    fun found(address: String, name: String?, bonded: Boolean, leOnly: Boolean, uuids: List<String> = emptyList(), rssi: Int? = null): Boolean {
        if (!PairRules.show(name, leOnly, uuids)) { if (PairRules.isQuickShare(uuids)) log("Ignored Quick Share advert $address"); return false }
        val old = devices[address]
        devices[address] = SeenDevice(address, name ?: old?.name, if (bonded) BondUi.PAIRED else old?.bond ?: BondUi.NONE, !leOnly, rssi ?: old?.rssi)
        if (old == null) log("Found ${name ?: address}" + if (bonded) " (paired)" else ""); return true }
    /** 0.6.37: already-paired devices go to the top (no scan needed); a device unpaired elsewhere drops back to Not paired. */
    fun syncBonded(bonded: List<Triple<String, String?, Boolean>>) {
        val addrs = bonded.map { it.first }.toSet(); val rest = devices.filterKeys { it !in addrs }
        val top = LinkedHashMap<String, SeenDevice>()
        bonded.forEach { (a, n, le) -> val old = devices[a]; top[a] = SeenDevice(a, n ?: old?.name, BondUi.PAIRED, !le, old?.rssi)
            if (old?.bond != BondUi.PAIRED) log("Paired device listed: ${n ?: a}") }
        rest.forEach { (a, d) -> top[a] = if (d.bond == BondUi.PAIRED) d.copy(bond = BondUi.NONE) else d }
        devices.clear(); devices.putAll(top) }
    fun bondRequested(address: String, started: Boolean) { val d = devices[address] ?: return
        devices[address] = d.copy(bond = if (started) BondUi.PAIRING else BondUi.FAILED)
        log(if (started) "Pair request sent to ${d.name ?: address}: check the six-digit code on both phones" else "Pair request to ${d.name ?: address} failed to start") }
    fun bondChanged(address: String, name: String?, state: Int, prev: Int?) {
        val ui = PairRules.bondUi(state, prev); val d = devices[address]
        devices[address] = (d ?: SeenDevice(address, name, ui, true, null)).copy(bond = ui)
        log("${name ?: d?.name ?: address}: ${ui.label}") }
    fun name(address: String) = devices[address]?.name ?: address
    /** OPP (system Bluetooth share): we can only hand the file over; the receiver accepts on their phone. */
    fun handedToShare(address: String, file: String, bytes: Int, ok: Boolean, how: String) {
        if (!ok) { send = SendUi.FAILED; sendText = "Could not open Bluetooth share"; log("Bluetooth share unavailable ($how)"); return }
        send = SendUi.HANDED_TO_SHARE; sendText = "Sent to ${name(address)}, accept it on the ${name(address)}"
        log("Handed $file ($bytes B) to Bluetooth share via $how for ${name(address)}") }
    /** The real 0.6.36 goal: hand the signed APK to Bluetooth share (classic OBEX/OPP, never BLE). */
    fun apkHandedToShare(address: String, file: String, bytes: Long, mime: String, ok: Boolean, how: String) {
        if (!ok) { send = SendUi.FAILED; sendText = "Could not open Bluetooth share for the app"; log("APK share unavailable ($how)"); return }
        send = SendUi.HANDED_TO_SHARE
        sendText = "Sending app to ${name(address)}, ${PairRules.oppEstimate(bytes)} (${bytes / 1_000_000} MB). Accept it on the ${name(address)}" +
            (if (mime == PairRules.OCTET_MIME) ". If it saves without .apk, rename it to $file" else "")
        log("Handed $file (${bytes / 1_000_000} MB, $mime) to Bluetooth share via $how for ${name(address)}") }
    fun appSendStarted(address: String, file: String) { send = SendUi.SENDING_APP; sendText = "Sending to ${name(address)} (app link)…"; log("RFCOMM send $file to ${name(address)}") }
    fun appSendResult(address: String, ack: RfcommAck?, err: String?) {
        if (ack != null && ack.ok) { send = SendUi.DELIVERED; sendText = "Delivered ✓ to ${name(address)}"; log("Delivered ✓ ${ack.file} to ${name(address)}") }
        else { send = SendUi.FAILED; sendText = "No BugOut app answered on ${name(address)}: use Bluetooth share"; log("RFCOMM to ${name(address)} failed: ${err ?: ack?.reason ?: "no ack"}") } }
    fun received(fromName: String, file: String, bytes: Int) = log("Received $file ($bytes B) from $fromName, ack sent")
}

/** Tiny RFCOMM test-file protocol used only when both phones run BugOutToolKit:
 *  "BOTF1\n<name>\n<len>\n<bytes>" -> "ACK <name> <len> <sha256-hex>\n". Size capped at MAX_TEST_BYTES. */
data class RfcommAck(val ok: Boolean, val file: String, val reason: String?)
object RfcommTest {
    val SERVICE_UUID: java.util.UUID = java.util.UUID.fromString("b0b0d1e5-6b75-4f2e-9a43-0d36b0700001")
    const val SERVICE_NAME = "BugOutToolKit test"
    fun sha(b: ByteArray) = java.security.MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    fun encode(name: String, body: ByteArray): ByteArray { require(body.size <= PairRules.MAX_TEST_BYTES && '\n' !in name)
        return "BOTF1\n$name\n${body.size}\n".toByteArray() + body }
    /** Server side: read one frame; returns (name, body) or null on any malformed / oversized input. */
    fun decode(input: java.io.InputStream): Pair<String, ByteArray>? {
        fun line(): String? { val sb = StringBuilder(); while (sb.length < 200) { val c = input.read(); if (c < 0) return null; if (c == '\n'.code) return sb.toString(); sb.append(c.toChar()) }; return null }
        if (line() != "BOTF1") return null; val name = line()?.takeIf { it.isNotBlank() && '/' !in it && '\\' !in it } ?: return null
        val len = line()?.toIntOrNull()?.takeIf { it in 0..PairRules.MAX_TEST_BYTES } ?: return null
        val b = ByteArray(len); var off = 0; while (off < len) { val n = input.read(b, off, len - off); if (n < 0) return null; off += n }
        return name to b }
    fun ackLine(name: String, body: ByteArray) = "ACK $name ${body.size} ${sha(body)}\n"
    fun checkAck(line: String?, name: String, body: ByteArray): RfcommAck =
        if (line?.trim() == ackLine(name, body).trim()) RfcommAck(true, name, null) else RfcommAck(false, name, if (line == null) "no ack" else "ack mismatch")
}
