package com.skiiwa.bugout

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V0683Test {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map { java.io.File(it) }.first { it.exists() }.readText()
    @Test fun versionInFlow() { val m = src("MainActivity.kt")
        assertFalse(m.contains("VersionTag(Modifier.align(")); assertTrue(m.contains("TextButton({ dotMenu = true }, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)"))
        assertTrue(src("SettingsPage.kt").contains("item(key = \"h:version\") { VersionTag() }")) }
}

class V0683ChipsTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map { java.io.File(it) }.first { it.exists() }.readText()
    @Test fun chipsInsetAndFlow() { val m = src("MainActivity.kt")
        assertTrue(m.contains("FlowRow(Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))"))
        assertTrue(m.contains(".onSizeChanged { navBannerPx = it.height }")); assertFalse(m.contains("(NavSpec.BANNER_TOP_DP + NavSpec.BANNER_DP + 12).dp")) }
}

class V0683WrapTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map { java.io.File(it) }.first { it.exists() }.readText()
    @Test fun navTextWraps() { val n = src("NavGuide.kt") + src("BannerUi132.kt")   // vc132: banner body in BannerUi132
        assertFalse(n.contains(".height(NavSpec.BANNER_DP.dp)")); assertFalse(n.contains(".height(NavSpec.BTN_DP.dp)")); assertFalse(n.contains("maxLines = if (long) 2 else 1")); assertFalse(n.contains("fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)"))
        assertTrue(n.contains(".heightIn(min = NavSpec.BANNER_DP.dp)"))
        assertTrue(src("Truck80.kt").contains("Text(LowBridge.bannerLine1(w, aheadKm), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)")) }
}

class V0683PreviewTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map { java.io.File(it) }.first { it.exists() }.readText()
    @Test fun gpsStartShowsPreview() { val m = src("MainActivity.kt")
        assertTrue(m.contains("val navActive = screen == Screen.MAP && pinD != null && !pinMode && !navPreview"))
        assertTrue(m.contains("navFrom = from; navFromHome = false; navPreview = !Start122.guidanceAtOnce(from == null);"))   // one begin() for GPS, history and address; vc122 #2 (Chris 9:49 CT): GPS start = guidance at once, others keep the preview
        assertTrue(m.contains("StartFromSheet(dp0, fix?.at != null, Places.load(ctx), home, { begin(null, \"GPS\") }"))
        assertTrue(m.contains("onStart = { navPreview = false }")); assertTrue(m.contains("fun endNav() { navPreview = false;")) }
}
