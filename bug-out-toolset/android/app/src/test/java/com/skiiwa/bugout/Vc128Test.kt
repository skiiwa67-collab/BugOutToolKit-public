package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.DataInputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class Vc128Test {
    private fun tmp() = kotlin.io.path.createTempDirectory("vc128").toFile()

    private fun src(root: File): List<WifiNet128.Item> {
        File(root, "app.apk").writeBytes(ByteArray(3_000_000) { (it % 251).toByte() })
        File(root, "tiles").mkdirs(); File(root, "tiles/a.pmtiles").writeText("tiles")
        File(root, "tiles/Takeout").mkdirs(); File(root, "tiles/Takeout/x.zip").writeText("personal")
        File(root, "tiles/local.properties").writeText("k=v"); File(root, "tiles/run.log").writeText("log")
        return listOf(WifiNet128.Item("app/BugOutToolKit.apk", File(root, "app.apk")), WifiNet128.Item("ext/tiles", File(root, "tiles")))
    }

    @Test fun loopbackTransferVerifiesAndExcludes() {
        val root = tmp(); val dest = tmp(); val m = WifiNet128.manifest(src(root))
        assertEquals(listOf("app/BugOutToolKit.apk", "ext/tiles/a.pmtiles"), m.map { it.first.path }.sorted())
        val ss = ServerSocket(0); var ok = false
        val t = thread { ok = WifiNet128.host(ss, "123456", m, confirm = { true }) }
        val r = WifiNet128.join(InetSocketAddress("127.0.0.1", ss.localPort), "123456", dest) { true }; t.join(10_000)
        assertTrue(ok)   // vc139 Sentinel M3: receiver keeps only Xfer128.ALLOWED paths; ext/tiles/a.pmtiles is refused, not written
        assertEquals(listOf("app/BugOutToolKit.apk"), r.ok); assertEquals(listOf("ext/tiles/a.pmtiles"), r.rejected.map { it.substringBefore(" ") })
        assertFalse(File(dest, "ext/tiles/a.pmtiles").exists())
        assertEquals(WifiXfer127.sha256(File(root, "app.apk")), WifiXfer127.sha256(File(dest, "app/BugOutToolKit.apk")))
    }

    @Test fun wrongCodeSendsNothingAndHostStopsAfterMaxTries() {
        val root = tmp(); val dest = tmp(); val m = WifiNet128.manifest(src(root)); val ss = ServerSocket(0); var ok: Boolean? = null; var tries = 0
        val t = thread { ok = WifiNet128.host(ss, "111111", m, onWrong = { tries = it }, confirm = { true }) }
        repeat(WifiNet128.MAX_TRIES) { assertThrows(WifiNet128.WrongCode::class.java) { WifiNet128.join(InetSocketAddress("127.0.0.1", ss.localPort), "222222", dest) { true } } }
        t.join(10_000); assertEquals(false, ok); assertEquals(WifiNet128.MAX_TRIES, tries); assertTrue(ss.isClosed)
        assertFalse(File(dest, "app/BugOutToolKit.apk").exists())
    }

    @Test fun transportLineStyles() {
        val id = PeerId("ab"); val peer = MeshGraph.LineSpec(id, MeshGraph.LineStyle.PEER, 3f, 1f, null, true)
        val silent = MeshGraph.LineSpec(id, MeshGraph.LineStyle.PAIRED_SILENT, 3f, 0.9f, floatArrayOf(8f, 6f), false)
        assertArrayEquals(floatArrayOf(1f, 2f), Lines128.styled(listOf(peer))[0].dash!!, 0f)
        Lines128.active["ab"] = MeshUi127.Transport.WIFI; assertNull(Lines128.styled(listOf(peer))[0].dash)
        Lines128.active["ab"] = MeshUi127.Transport.CELL; assertArrayEquals(floatArrayOf(4f, 2f), Lines128.styled(listOf(peer))[0].dash!!, 0f)
        assertArrayEquals(floatArrayOf(8f, 6f), Lines128.styled(listOf(silent))[0].dash!!, 0f); Lines128.active.clear()
    }

    @Test fun settingsMeshRules() {
        assertFalse(MeshSettings128.visibleSections().any { it.n == 3 })   // MP-3
        assertEquals(5, MeshSettings128.visibleSections().size); assertFalse(RemoteReachGate.RELAY_SHIPPED); assertFalse(Presence127.RELAY_SHIPPED)
        val c = MeshSettings128.confirmText("Sam"); assertTrue(c.contains("once")); assertFalse(c.contains("until you turn it off"))
        val all = MeshSettings128.HELPERS.values.flatten() + c + Xfer128.STEPS + Xfer128.NOT_SENT + Xfer128.DEBUG_WARN
        assertTrue(all.none { Regex("(?i)\\b(safe|demo)\\b").containsMatchIn(it) })
        val ui = File("src/main/java/com/skiiwa/bugout/MeshSettings128.kt").readText() + File("src/main/java/com/skiiwa/bugout/XferScreen128.kt").readText()
        assertFalse(ui.contains("12.sp") || ui.contains("14.sp"))
        val app = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertEquals(1, Regex("MeshSettings128\\(\\)").findAll(app).count()); assertEquals(1, Regex("DevMeshRow128\\(\\)").findAll(app).count())
    }
}
