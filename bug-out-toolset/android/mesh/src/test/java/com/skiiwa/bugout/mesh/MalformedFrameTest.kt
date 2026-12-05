package com.skiiwa.bugout.mesh

import com.skiiwa.bugout.mesh.MsgType.SOS
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer

/** 0.6.74 Sentinel P0-1: malformed or hostile frame headers are dropped; nothing throws or allocates past the caps. */
class MalformedFrameTest {
    private fun hdr(off: Int, total: Int, body: Int = 4, id: Byte = 1) = ByteBuffer.allocate(16 + body).put(ByteArray(8) { id }).putInt(off).putInt(total).put(ByteArray(body)).array()
    private fun node() = Node("A", null)
    private fun reasons(n: Node) = n.dropped.map { it.second }

    @Test fun negativeTotalDropped() { val n = node(); n.onFrame("BLE", hdr(0, -5), 100); assertEquals(listOf("total_out_of_range"), reasons(n)); assertEquals(0, n.partialCount) }
    @Test fun hugeTotalDropped() { val n = node(); n.onFrame("BLE", hdr(0, Int.MAX_VALUE), 100); assertEquals(listOf("total_out_of_range"), reasons(n)); assertEquals(0, n.partialCount) }
    @Test fun zeroTotalDropped() { val n = node(); n.onFrame("BLE", hdr(0, 0, 0), 100); assertEquals(listOf("total_out_of_range"), reasons(n)) }
    @Test fun negativeOffsetDropped() { val n = node(); n.onFrame("BLE", hdr(-1, 100), 100); assertEquals(listOf("offset_out_of_range"), reasons(n)); assertEquals(0, n.partialCount) }
    @Test fun offsetPastEndDropped() { val n = node(); n.onFrame("BLE", hdr(100, 100), 100); assertEquals(listOf("offset_out_of_range"), reasons(n)) }
    @Test fun chunkPastEndDropped() { val n = node(); n.onFrame("BLE", hdr(98, 100, 4), 100); assertEquals(listOf("chunk_past_end"), reasons(n)) }
    @Test fun shortFrameDropped() { val n = node(); n.onFrame("BLE", ByteArray(5), 100); n.onFrame("BLE", ByteArray(0), 100); assertEquals(listOf("malformed", "malformed"), reasons(n)) }
    @Test fun oversizeFrameDropped() { val n = node(); n.onFrame("BLE", ByteArray(FrameCaps.MAX_FRAME + 1), 100); assertEquals(listOf("frame_size"), reasons(n)) }
    @Test fun partialCountCapped() { val n = node()
        for (i in 0 until FrameCaps.MAX_PARTIALS + 10) n.onFrame("BLE", ByteBuffer.allocate(20).put(ByteBuffer.allocate(8).putLong(i.toLong()).array()).putInt(0).putInt(1000).put(ByteArray(4)).array(), 100)
        assertEquals(FrameCaps.MAX_PARTIALS, n.partialCount); assertEquals(10, reasons(n).count { it == "too_many_partials" }) }
    @Test fun partialBytesCapped() { val n = node()
        for (i in 0 until 30) n.onFrame("BLE", ByteBuffer.allocate(20).put(ByteBuffer.allocate(8).putLong(i.toLong()).array()).putInt(0).putInt(FrameCaps.MAX_ENVELOPE).put(ByteArray(4)).array(), 100)
        assertTrue(n.partialCount.toLong() * FrameCaps.MAX_ENVELOPE <= FrameCaps.MAX_PARTIAL_BYTES); assertTrue("too_many_partials" in reasons(n)) }
    @Test fun capsCheckPure() { assertNull(FrameCaps.check(20, 0, 4)); assertNull(FrameCaps.check(16 + 512, 0, 60_000)); assertEquals("total_out_of_range", FrameCaps.check(20, 0, FrameCaps.MAX_ENVELOPE + 1)) }
    @Test fun goodMessageStillDelivered() { val N = Net(); val a = Node("A", N); val b = Node("B", N)
        val e = make(a.key, SOS, ByteArray(1500) { 7 }, "c", N.now)
        frames(e, 512).forEach { b.onFrame("BLE", it.bytes, N.now) }
        assertEquals(1, b.delivered.size); assertTrue(b.dropped.isEmpty()) }
    @Test fun garbageNeverThrows() { val n = node(); val r = java.util.Random(7)
        repeat(2000) { val f = ByteArray(r.nextInt(80)); r.nextBytes(f); n.onFrame("BLE", f, 100) }
        assertTrue(n.partialCount <= FrameCaps.MAX_PARTIALS) }
}
