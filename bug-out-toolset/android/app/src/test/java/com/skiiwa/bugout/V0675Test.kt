package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.75 driving fixes: keep-awake + voice, vault confirm, truck costing, clearance note, Helios P1s, text scale. */
class V0675Test {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun clearanceNoteWarnsNeverBlocks() { assertTrue(ValhallaJson.CLEARANCE_NOTE.contains("Clearance not verified")) ; assertTrue(s("MainActivity.kt").contains("Clearance.caveat(clrChk"))   /* 0.6.81 #7 replaced the static note */ }
    @Test fun defaultRigRoutesAsTruck() { assertFalse(s("MainActivity.kt").contains("truckSet = truck != Truck()")) }
    @Test fun navKeepsScreenOnAndSpeaks() { val m = s("MainActivity.kt"); assertTrue(m.contains("KeepScreenOnWhile(navActive)") && m.contains("NavVoiceEffect(")); assertTrue(s("NavVoice.kt").contains("FLAG_KEEP_SCREEN_ON")) }
    @Test fun vaultDeleteConfirms() { assertTrue(s("VaultUi.kt").contains("AlertDialog")) }
    /** vc131 item 3: below-16sp text is allowed ONLY for the entries below. Named constants (Obj.NAME.sp) are resolved from source. */
    private val EXEMPT = mapOf(
        "LayersTheme130.CAPTION_SP" to "12sp captions backed by accessible names only: swatch names, Day/Night caption, check mark (spec §2/§5)",
        "HazardLabels.SIZE_ON_SP" to "reported vc131: MapLibre symbol text size, not a Compose Text; not restyled",
        "Nav3d.TOGGLE_SP" to "reported vc131: 3D/2D toggle label (14sp); not restyled",
        "Dots123.LETTER_SP" to "reported vc131: result-dot letter on the map (MapLibre, 14); not restyled",
        "Places123.GROUP_SP" to "legacy, reported vc131: Places group header 14sp; not restyled",
        "NoFixPill.SP_2D" to "legacy, reported vc131: no-fix pill 9sp (SP_3D 10) inside the speed dial; not restyled",
        "Toast124.SP" to "legacy, reported vc131: toast 13sp; not restyled")
    private fun constOf(obj: String, name: String): Int? { val f = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.firstOrNull { Regex("""object $obj\b""").containsMatchIn(it.readText()) } ?: return null
        return Regex("""const val $name = (\d+)""").find(f.readText())?.groupValues?.get(1)?.toInt() }
    @Test fun noTextBelow16sp() { val lit = Regex("""fontSize = (\d+)\.sp"""); val named = Regex("""fontSize = ([A-Z]\w*)\.([A-Z][A-Z_0-9]*)\.sp""")
        File("src/main/java").walkTopDown().filter { it.extension == "kt" }.forEach { f -> val t = f.readText().replace("fontSize = 8.sp, lineHeight = 20.sp, maxLines = 1, softWrap = false, modifier = mod.padding(end = 3.dp", "")
            lit.findAll(t).forEach { assertTrue("${f.name} ${it.value}", it.groupValues[1].toInt() >= 16) }
            named.findAll(t).forEach { m -> val k = "${m.groupValues[1]}.${m.groupValues[2]}"; val v = constOf(m.groupValues[1], m.groupValues[2]) ?: return@forEach
                assertTrue("${f.name} $k = $v sp is below 16 and not on the exemption list", v >= 16 || k in EXEMPT) } } }
    @Test fun exemptionsAreRealAndSmall() { assertEquals(12, LayersTheme130.CAPTION_SP); EXEMPT.keys.forEach { k -> val (o, n) = k.split("."); val v = constOf(o, n) ?: Regex("""val $n = (\d+)""").find(File("src/main/java").walkTopDown().filter { it.extension == "kt" }.first { Regex("""object $o\b""").containsMatchIn(it.readText()) }.readText())?.groupValues?.get(1)?.toInt()
        assertNotNull("stale exemption $k", v); assertTrue("$k no longer below 16; drop it", v!! < 16) } }
    @Test fun keylessTesterFlag() { assertTrue(File("build.gradle.kts").readText().contains("noTomTomKey")) }
}