package com.skiiwa.bugout

/** Per-device-type steps for sending to / receiving from a device over Bluetooth (device card, numbered).
 *  0.6.53 (tinkabot 1/2/14, Saxon 6): iOS unsupported, Windows only when the name says so, Linux/Mac/unknown computers get their own steps,
 *  whole-word "tab" (not "Portable"), .apk.zip note only where Bluetooth receive works, phone Bluetooth/discoverable checklist. */
object SendHelp {
    enum class Kind(val title: String, val canReceive: Boolean = true) { WINDOWS("Windows PC"), MAC("Mac"), LINUX("Linux PC"), COMPUTER("Computer"),
        CHROMEBOOK("Chromebook", false), QUEST("Meta Quest", false), IOS("iPhone / iPad", false), PHONE("Android phone or tablet"), GENERIC("This device") }
    private val TAB = Regex("""\btab\b""")
    fun kind(type: DevType, name: String?): Kind { val n = name.orEmpty().lowercase()
        return when {
            type == DevType.VR || "quest" in n -> Kind.QUEST
            listOf("iphone", "ipad", "ipod").any { it in n } -> Kind.IOS
            "chromebook" in n || "chrome os" in n -> Kind.CHROMEBOOK
            listOf("macbook", "imac", "mac mini", "mac pro", "mac studio").any { it in n } -> Kind.MAC
            listOf("linux", "ubuntu", "fedora", "debian", "linuxmint", "archlinux", "pop-os", "raspberrypi").any { it in n } -> Kind.LINUX
            n.startsWith("desktop-") || n.startsWith("laptop-") || "windows" in n || "surface" in n -> Kind.WINDOWS
            type == DevType.PHONE || type == DevType.BUGOUT || TAB.containsMatchIn(n) || "galaxy tab" in n -> Kind.PHONE
            type == DevType.COMPUTER -> Kind.COMPUTER
            else -> Kind.GENERIC } }
    private val WIN_SEND = "Windows: Settings › Bluetooth & devices › Send or receive files via Bluetooth › Receive files (keep that window open)."
    private val MAC_SEND = "Mac: System Settings › General › Sharing › turn on Bluetooth Sharing."
    private val LINUX_SEND = "Linux: Settings › Bluetooth (or Sharing) › allow receiving files; keep the Bluetooth screen open."
    fun send(k: Kind): List<String> = when (k) {
        Kind.WINDOWS -> listOf(WIN_SEND.removePrefix("Windows: ").let { "On the PC: $it" }, "Tap a Send button here and pick the PC.", "Windows saves it to the folder it shows (usually Documents).")
        Kind.MAC -> listOf(MAC_SEND.removePrefix("Mac: ").let { "On the Mac: $it" }, "Tap a Send button here and accept on the Mac.", "Files land in Downloads.")
        Kind.LINUX -> listOf(LINUX_SEND.removePrefix("Linux: ").let { "On the PC: $it" }, "Tap a Send button here and accept on the PC.", "Files usually land in Downloads.")
        Kind.COMPUTER -> listOf("Make the computer ready to receive:", "  $WIN_SEND", "  $MAC_SEND", "  $LINUX_SEND", "Tap a Send button here, then accept on the computer.")
        Kind.CHROMEBOOK -> listOf("Chromebooks can't receive Bluetooth file transfers. Use Quick Share or a USB cable instead.")
        Kind.QUEST -> listOf("Quest headsets can't receive Bluetooth file transfers. Use the Meta Quest app or a USB cable.")
        Kind.IOS -> listOf("iPhone and iPad can't receive files over Bluetooth (no Bluetooth file transfer on iOS). Use AirDrop from a Mac, a cable, or the internet.")
        Kind.PHONE -> listOf("Checklist on the other phone: ☐ Bluetooth on  ☐ paired with this phone  ☐ discoverable (stay on its Bluetooth screen)  ☐ notifications visible.",
            "Tap a Send button here.", "Tap Accept on the incoming-file prompt there (pull down notifications if you don't see it).")
        Kind.GENERIC -> listOf("Turn Bluetooth on there and put it in receive / discoverable mode.", "Tap a Send button here and accept the prompt on it.") }
    fun receive(k: Kind): List<String> = when (k) {
        Kind.WINDOWS -> listOf("To get a file from the PC: Send or receive files via Bluetooth › Send files › pick this phone, then accept here.")
        Kind.MAC -> listOf("To get a file from the Mac: Bluetooth File Exchange › pick the file › this phone, then accept here.")
        Kind.LINUX, Kind.COMPUTER -> listOf("To get a file from it: use its Bluetooth \"Send files\" option, pick this phone, then accept here.")
        Kind.CHROMEBOOK, Kind.QUEST, Kind.IOS -> listOf("Receiving from it over Bluetooth isn't supported either.")
        Kind.PHONE -> listOf("To get a file from it: Share › Bluetooth › pick this phone there, then accept here.")
        Kind.GENERIC -> listOf("To get a file from it: use its Bluetooth send/share option, pick this phone, then accept here.") }
    /** Numbered lines for the card ("1. …"); indented sub-lines keep a bullet. */
    fun numbered(lines: List<String>): List<String> { var i = 0; return lines.map { if (it.startsWith("  ")) "    • " + it.trim() else "${++i}. $it" } }
    /** Only where a Bluetooth receive can happen (not iOS / Chromebook / Quest). */
    fun showApkNote(k: Kind) = k.canReceive
    fun apkNote(ver: String) = "Android blocks .apk files over Bluetooth, so the app is sent as BugOutToolKit-$ver.apk.zip. On the other device rename it back to .apk (delete the .zip ending), then open it to install."
}
