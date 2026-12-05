package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class Vc129Test {
    private val main = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    private fun tmp() = kotlin.io.path.createTempDirectory("vc129").toFile()

    /** Body of the BottomCenter chrome column (brace-matched). */
    private fun bottomColumn(): String { val a = main.indexOf("BlockIn { Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter)"); assertTrue(a >= 0)
        var i = main.indexOf('{', a); var d = 0; var q = false; val st = i
        while (true) { val c = main[i]
            if (q) { if (c == '\\') { i += 2; continue }; if (c == '"') q = false }
            else if (c == '"') q = true
            else if (main.startsWith("//", i)) { i = main.indexOf('\n', i); continue }
            else if (c == '{') d++ else if (c == '}') { d--; if (d == 0) break }
            i++ }
        return main.substring(st, i) }

    // HUD regression (Chris 9:26 jam-up + route-end blank HUD): full-size overlays must not be children of the bottom column.
    @Test fun fullSizeOverlaysNotInBottomColumn() { val col = bottomColumn()
        assertFalse("WeatherChip127 in bottom column", col.contains("WeatherChip127("))
        assertFalse("SatCredit127 in bottom column", col.contains("SatCredit127("))
        assertTrue(col.contains("Sat127.tick("))                       // tick stays put
        assertTrue(col.contains("NavSheet("))                          // nav sheet stays at the bottom
        assertTrue(col.contains("BrowseCluster("))                     // browse cluster stays in the column (on screen)
        val after = main.substringAfter(col)
        assertTrue(after.contains("SatCredit127(fix?.at)") && after.contains("WeatherChip127(fix?.at")) }
    @Test fun overlaysAreFullSize() { listOf("WeatherChip127", "SatCredit127").forEach { n ->
        val f = File("src/main/java/com/skiiwa/bugout").walk().first { it.isFile && it.readText().contains("fun $n(") }.readText()
        assertTrue("$n should be a full-size overlay (why it must not sit in a Column)", f.substringAfter("fun $n(").take(3000).contains("fillMaxSize")) } }

    @Test fun w1HostClosesOnIdleTimeout() { val ss = ServerSocket(0)
        val ok = WifiNet128.host(ss, "123456", emptyList(), idleMs = 200, confirm = { true })
        assertFalse(ok); assertTrue(ss.isClosed) }
    @Test fun w1HostClosesAfterTransfer() { val root = tmp(); File(root, "a.apk").writeText("x")
        val m = WifiNet128.manifest(listOf(WifiNet128.Item("app/a.apk", File(root, "a.apk")))); val ss = ServerSocket(0); var ok = false
        val t = thread { ok = WifiNet128.host(ss, "123456", m, confirm = { true }) }
        WifiNet128.join(InetSocketAddress("127.0.0.1", ss.localPort), "123456", tmp()) { true }; t.join(10_000)
        assertTrue(ok); assertTrue(ss.isClosed) }
    @Test fun w1ScreenExitClosesHost() { val ss = ServerSocket(0); var ok = true
        val t = thread { ok = WifiNet128.host(ss, "123456", emptyList(), confirm = { true }) }
        Thread.sleep(150); WifiNet128.closeHost(ss); t.join(5_000)
        assertFalse(t.isAlive); assertFalse(ok); assertTrue(ss.isClosed); WifiNet128.closeHost(ss) /* idempotent */ }
    @Test fun w1ScreenWiresClose() { val s = File("src/main/java/com/skiiwa/bugout/XferScreen128.kt").readText()
        assertTrue(s.contains("onDispose { nsd.stop(); WifiNet128.closeHost(server)")); assertTrue(s.contains("WifiNet128.closeHost(ss)")) }

    @Test fun w2Policy() {
        assertEquals(PeerSign129.Policy.CONFIRM, PeerSign129.policy(selfRelease = true, peerDebug = true))
        assertEquals(PeerSign129.Policy.REFUSE, PeerSign129.policy(true, null))
        assertEquals(PeerSign129.Policy.ALLOW, PeerSign129.policy(true, false))
        assertEquals(PeerSign129.Policy.ALLOW, PeerSign129.policy(false, true)) }
    @Test fun w2DebugSubject() { assertTrue(PeerSign129.isDebugSubject("CN=Android Debug,O=Android,C=US")); assertFalse(PeerSign129.isDebugSubject("CN=Chris Olsen,O=skiiwa")) }
    @Test fun w2ScreenGatesInstall() { val s = File("src/main/java/com/skiiwa/bugout/XferScreen128.kt").readText()
        assertTrue(s.contains("PeerSign129.policy(!BuildConfig.DEBUG")); assertTrue(s.contains("xfer:debugOk")) }
}
