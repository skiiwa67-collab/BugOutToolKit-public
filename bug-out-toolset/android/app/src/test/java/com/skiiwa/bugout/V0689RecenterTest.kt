package com.skiiwa.bugout

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.6.89 #3 Re-center icon button; 0.6.97 F53' (gate e6f §5 item 1): every ◎ recenter (pill, MapControls, 2D slot after a pan) is withdrawn. */
class V0689RecenterTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun noRecenterButtonOnTheMap() {
        File("src/main/java/com/skiiwa/bugout").listFiles()!!.filter { it.extension == "kt" }.forEach { f -> val t = f.readText()
            assertFalse("${f.name}: nav:recenter", t.contains("\"nav:recenter")); assertFalse("${f.name}: RecenterPill", t.contains("RecenterPill(")) }
        val mc = src("NavGuide.kt").substringAfter("@Composable fun MapControls(").substringBefore("@Composable fun NavSheet(")
        assertFalse(mc.contains("B(\"◎\"")); assertFalse(mc.contains("onRecenter")) }
    @Test fun roseIsTheRecenter() { val m = src("MainActivity.kt")
        assertTrue(m.contains("LocatePolicy.target(fix?.at)?.let { navCam = CamCmd(CamCmd.FOCUS, it) } ?: run { noFix = true; Toast.makeText(ctx, LocatePolicy.NO_FIX, Toast.LENGTH_SHORT).show() } }"))
        assertTrue(m.contains("onRoseTap = roseRecenter, onRoseDouble = roseSwitch")); assertTrue(m.contains("BrowseCluster(l88, navMph, speedLimit, navOnFoot, dialCourse, view3d, dialSrc, roseRecenter, roseSwitch)")) }
}
