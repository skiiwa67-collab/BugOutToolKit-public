package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files

/** vc139: Skippy P1-3/P1-4/P2-1/P2-2, Sentinel M1(partial)/M2/M3. */
class V139XferTest {
    private val k = ByteArray(32) { it.toByte() }
    private fun raw(block: DataOutputStream.() -> Unit) = DataInputStream(ByteArrayInputStream(ByteArrayOutputStream().also { DataOutputStream(it).apply(block).flush() }.toByteArray()))
    private fun dir() = Files.createTempDirectory("v139").toFile()
    private fun fails(f: () -> Unit) = try { f(); false } catch (e: WifiXfer127.Bad) { true }

    @Test fun hugeOrNegativeChunkLengthAborts() { for (len in listOf(0x7fffffff, -1, 0, WifiXfer127.CHUNK + WifiXfer127.TAG + 1)) {
        val i = raw { writeInt(1); writeUTF("tiles/a"); writeLong(5); writeUTF("x"); writeInt(1); writeInt(len) }
        val d = dir(); assertTrue("len $len", fails { WifiXfer127.receive(i, k, d) }); assertFalse(d.resolve("tiles/a.part").exists()) } }
    @Test fun fileCountCapped() { assertTrue(fails { WifiXfer127.receive(raw { writeInt(WifiXfer127.MAX_FILES + 1) }, k, dir()) })
        assertTrue(fails { WifiXfer127.receive(raw { writeInt(-1) }, k, dir()) }) }
    @Test fun declaredSizeMustMatchChunkCount() {
        assertTrue(fails { WifiXfer127.receive(raw { writeInt(1); writeUTF("a"); writeLong(3L shl 20); writeUTF("x"); writeInt(1) }, k, dir()) })
        assertTrue(fails { WifiXfer127.receive(raw { writeInt(1); writeUTF("a"); writeLong(-5); writeUTF("x"); writeInt(0) }, k, dir()) }) }
    @Test fun diskCapEnforced() { assertTrue(fails { WifiXfer127.receive(raw { writeInt(1); writeUTF("a"); writeLong(10); writeUTF("x"); writeInt(1) }, k, dir(), free = { 1000 }) }) }
    @Test fun traversalCheckedBeforeDiskAndDrained() { val root = dir(); val d = File(root, "in").also { it.mkdirs() }
        val i = raw { writeInt(2); writeUTF("../escape"); writeLong(4); writeUTF("x"); writeInt(1); writeInt(20); write(ByteArray(20))
            writeUTF("ext/other.bin"); writeLong(0); writeUTF("x"); writeInt(0) }
        val r = WifiXfer127.receive(i, k, d, Xfer128.ALLOWED)
        assertEquals(listOf("../escape", "ext/other.bin"), r.rejected); assertFalse(File(root, "escape.part").exists()); assertFalse(File(d, "ext").exists()) }
    @Test fun allowListIsExactlyWhatIsSent() { assertEquals(setOf("app/BugOutToolKit.apk", "ext/$PMTILES_NAME", "ext/valhalla/tiles.tar", "files/${StarterTiles.FILE}", Compose139.MSG_PATH), Xfer128.ALLOWED)   // vc139 item 5 adds the one message path
        assertFalse(WifiXfer127.pathOk(dir(), "files/alerts/keys.json", Xfer128.ALLOWED)); assertFalse(WifiXfer127.pathOk(dir(), "files/feeds/x", Xfer128.ALLOWED))
        assertTrue(WifiXfer127.pathOk(dir(), "ext/valhalla/tiles.tar", Xfer128.ALLOWED)) }

    private fun tar(name: String, body: ByteArray): ByteArray { val h = ByteArray(512); name.toByteArray().copyInto(h)
        "%011o\u0000".format(body.size).toByteArray().copyInto(h, 124); "ustar\u0000".toByteArray().copyInto(h, 257)
        val pad = ByteArray(((body.size + 511) / 512) * 512); body.copyInto(pad); return h + pad + ByteArray(1024) }
    @Test fun tarStructureChecked() { val d = dir()
        assertTrue(Import139.tarOk(File(d, "g.tar").apply { writeBytes(tar("valhalla/2/000/1.gph", ByteArray(700) { 1 })) }))
        assertFalse(Import139.tarOk(File(d, "r.tar").apply { writeBytes(ByteArray(4096) { (it * 31).toByte() }) }))
        assertFalse(Import139.tarOk(File(d, "t.tar").apply { writeBytes(tar("../../etc/x", ByteArray(3))) }))
        assertFalse(Import139.tarOk(File(d, "s.tar").apply { writeBytes(tar("a", ByteArray(3)).copyOf(600)) })) }
    @Test fun importRefusesJunkTarAndKeepsOld() { val d = dir(); val dst = File(d, "valhalla/tiles.tar").apply { parentFile.mkdirs(); writeBytes(tar("old", ByteArray(5))) }
        val old = dst.readBytes(); val junk = File(d, "junk").apply { writeBytes(ByteArray(2048) { 7 }) }
        assertTrue(Import139.install(junk, dst) is Import139.Out.Refused); assertArrayEquals(old, dst.readBytes())
        val good = File(d, "good").apply { writeBytes(tar("new", ByteArray(9))) }
        assertTrue(Import139.install(good, dst) is Import139.Out.Refused)   // M1: not in a signed manifest yet
        Manifest139.active = V139M1Test.signedFor("valhalla/tiles.tar" to good)
        try { assertTrue(Import139.install(good, dst) is Import139.Out.Ok); assertArrayEquals(good.readBytes(), dst.readBytes())
        assertTrue(Import139.rollback(dst)); assertArrayEquals(old, dst.readBytes()) } finally { Manifest139.active = null } }
    @Test fun importRunsOffMainThread() { val s = File("src/main/java/com/skiiwa/bugout/XferScreen128.kt").readText()
        assertFalse(s.contains("a.copyTo(b, overwrite = true)")); assertTrue(s.contains("withContext(kotlinx.coroutines.Dispatchers.IO) { data.map { (a, b) -> Import139.install(a, b) } }")) }
}
