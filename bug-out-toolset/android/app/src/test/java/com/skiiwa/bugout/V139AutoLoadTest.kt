package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc139 item 1: side-loaded routing data loads on first run, no picker, no permission. */
class V139AutoLoadTest {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun starterDropImportsOnceWithoutPicker() { val t = kotlin.io.path.createTempDirectory().toFile(); val ext = File(t, "ext").apply { mkdirs() }; val fd = File(t, "files").apply { mkdirs() }
        assertFalse(AutoLoad139.needsStarter(ext, fd)); File(ext, AutoLoad139.STARTER_DROP).writeText("z"); assertTrue(AutoLoad139.needsStarter(ext, fd))
        File(fd, StarterTiles.FILE).writeText("p"); assertFalse(AutoLoad139.needsStarter(ext, fd)); assertFalse(AutoLoad139.needsStarter(null, fd))
        val a = s("AutoLoad139.kt"); assertFalse(a.contains("OpenDocument")); assertFalse(a.contains("Manifest.permission")); assertTrue(a.contains("getExternalFilesDir(null)")) }
    @Test fun wiredAtLaunchAndMapRefreshes() { assertEquals(2, Regex("AutoLoad139.start\\(this\\)").findAll(s("MainActivity.kt")).count()); assertTrue(s("MapView.kt").contains("LaunchedEffect(AutoLoad139.done)")) }
    @Test fun tilesTarReadInPlaceFromAppStorage() { assertTrue(s("RoutingAndroid.kt").contains("File(ctx.getExternalFilesDir(null), \"valhalla/tiles.tar\")")) }
}
