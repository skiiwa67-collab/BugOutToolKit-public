package com.skiiwa.bugout.mesh

/* 0.6.33: MESH-PLAN §12 / SPEC §3g. Five adapters share RadioAdapter (frames only; no routing): Nearby, BLE, Wi-Fi Aware,
 * Wi-Fi Direct, LoRa. Only BLE is implemented in this slice; the rest are declared so the core and diagnostics already fit them. */
enum class AdapterKind(val wire: String, val cost: Double, val defaultMaxPayload: Int, val implemented: Boolean) {
    NEARBY("NEARBY", 2.0, 32 * 1024, false), BLE("BLE", 1.0, 512, true), WIFI_AWARE("WIFI", 3.0, 4096, false),
    WIFI_DIRECT("WIFI_DIRECT", 3.0, 4096, false), LORA("LORA", 0.5, 200, false) }

/** Emergency mode (default ON): auto-activate the mesh in a dire situation. Each trigger is a setting with a safe default. */
data class EmergencyTriggers(val gridDownArea: Boolean = true, val highThreatHeadingAtUser: Boolean = true,
                             val officialLifeThreatForArea: Boolean = true, val ownSos: Boolean = true)
data class EmergencyInputs(val gridDownArea: Boolean = false, val highThreatHeadingAtUser: Boolean = false,
                           val officialLifeThreatForArea: Boolean = false, val ownSos: Boolean = false)
object EmergencyMode {
    var enabled = true; var triggers = EmergencyTriggers()
    fun warnings(): Set<String> = buildSet { if (!enabled) add("mesh.emergency_off"); if (!triggers.ownSos) add("mesh.emergency_sos_trigger_off") }
    /** Which triggers fire now (empty = stay in normal mode, where a radio is used only when the user has it on). */
    fun active(i: EmergencyInputs, t: EmergencyTriggers = triggers, on: Boolean = enabled): List<String> = if (!on) emptyList() else buildList {
        if (t.gridDownArea && i.gridDownArea) add("grid-down in your area"); if (t.highThreatHeadingAtUser && i.highThreatHeadingAtUser) add("threat heading your way")
        if (t.officialLifeThreatForArea && i.officialLifeThreatForArea) add("official life-threat alert"); if (t.ownSos && i.ownSos) add("your SOS") }
    /** §12 battery: in emergency, tiers keep BLE + periodic Wi-Fi awake one tier lower than normal; SOS works at every level. */
    fun radios(batteryPct: Int, charging: Boolean, prio: Int, present: List<String>, emergency: Boolean): List<String> =
        energyRadios(if (emergency && batteryPct in 5 until 50) batteryPct + 30 else batteryPct, charging, prio, present)
    /** API 33+ limit (stated plainly): the app cannot switch Bluetooth/Wi-Fi on itself; it can only ask the user. */
    fun canSelfEnableRadios(sdk: Int) = sdk < 33
}

/** 0.6.35 (SPEC §3g): honest placeholders for the radios not built yet. They report unavailable with a reason,
 *  see no peers, never send and drop nothing they did not get. The core can hold them like any RadioAdapter. */
abstract class UnavailableAdapter(val kind: AdapterKind, val reason: String) : RadioAdapter {
    override val name get() = kind.wire
    override val cost get() = kind.cost
    override val maxPayload get() = kind.defaultMaxPayload
    override fun isAvailable() = false
    override fun peersVisible(): List<String> = emptyList()
    override fun send(frame: ByteArray, peer: String) = false
    override fun onReceive(frame: ByteArray, now: Long) {}
}
class NearbyAdapter : UnavailableAdapter(AdapterKind.NEARBY, "no Nearby adapter in this build yet")
class WifiAwareAdapter : UnavailableAdapter(AdapterKind.WIFI_AWARE, "no Wi-Fi Aware adapter in this build yet")
class WifiDirectAdapter : UnavailableAdapter(AdapterKind.WIFI_DIRECT, "no Wi-Fi Direct adapter in this build yet")
/** 0.6.35 EA4: LoRa (Meshtastic) stub. Used only when the mesh.lora.enabled toggle is ON *and* a radio is attached
 *  (a [driver]); otherwise it reports unavailable and is never picked. No driver ships yet, so today it is always unavailable. */
object LoraSettings {
    var enabled = false                                                     // mesh.lora.enabled, default OFF
    fun warnings(): Set<String> = if (enabled) setOf("mesh.lora.enabled") else emptySet() }
class LoraAdapter(private val driver: RadioAdapter? = null, private val enabled: () -> Boolean = { LoraSettings.enabled }) : RadioAdapter {
    override val name = AdapterKind.LORA.wire
    override val cost get() = driver?.cost ?: AdapterKind.LORA.cost
    override val maxPayload get() = driver?.maxPayload ?: AdapterKind.LORA.defaultMaxPayload
    val attached get() = driver != null
    val reason: String get() = when { !attached -> "no LoRa radio attached"; !enabled() -> "LoRa is off (Settings › Mesh › Radios)"; driver?.isAvailable() != true -> "LoRa radio not responding"; else -> "" }
    override fun isAvailable() = enabled() && driver?.isAvailable() == true
    override fun peersVisible(): List<String> = if (isAvailable()) driver!!.peersVisible() else emptyList()
    override fun send(frame: ByteArray, peer: String) = isAvailable() && driver!!.send(frame, peer)
    override fun onReceive(frame: ByteArray, now: Long) { if (isAvailable()) driver!!.onReceive(frame, now) }
}

/** 0.6.35 EA3: emergency enter/exit without flapping. Exit only after every trigger has been clear for [exitAfterMin]
 *  (default 30); after an exit, ordinary triggers cannot re-enter for [reentryHoldMin] (default 10). Your own SOS always
 *  enters (life-safety; RESEARCH-asks 0.6.35). Settings warn, never clamp. [id] counts emergencies (one prompt each, EA2). */
class EmergencySession(var exitAfterMin: Int = 30, var reentryHoldMin: Int = 10) {
    var active = false; private set
    var id = 0; private set
    var reasons: List<String> = emptyList(); private set
    private var clearSinceMs: Long? = null; private var exitedAtMs: Long? = null
    fun warnings(): Set<String> = buildSet {
        if (exitAfterMin < 5) add("mesh.emergency_exit_short"); if (exitAfterMin > 240) add("mesh.emergency_exit_long")
        if (reentryHoldMin < 1) add("mesh.emergency_hold_short"); if (reentryHoldMin > 60) add("mesh.emergency_hold_long") }
    fun update(firing: List<String>, nowMs: Long): Boolean {
        if (firing.isNotEmpty()) {
            clearSinceMs = null; reasons = firing
            if (!active) { val held = exitedAtMs?.let { nowMs - it < reentryHoldMin * 60_000L } == true
                if (!held || "your SOS" in firing) { active = true; id++ } }
        } else if (active) {
            val since = clearSinceMs ?: nowMs.also { clearSinceMs = it }
            if (nowMs - since >= exitAfterMin * 60_000L) { active = false; exitedAtMs = nowMs; clearSinceMs = null; reasons = emptyList() }
        }
        return active }
}

/** 0.6.35 EA2: on Android 13+ (API 33) the app cannot switch a radio on itself, so it asks once: at most one
 *  enable prompt per radio per emergency, and only while that radio is off. Below 33 no prompt is needed. */
class EnablePrompts {
    private val asked = HashSet<Pair<String, Int>>()
    fun shouldAsk(radio: String, sdk: Int, emergencyId: Int, radioOn: Boolean): Boolean {
        if (radioOn || emergencyId <= 0 || EmergencyMode.canSelfEnableRadios(sdk)) return false
        return asked.add(radio to emergencyId) }
}
