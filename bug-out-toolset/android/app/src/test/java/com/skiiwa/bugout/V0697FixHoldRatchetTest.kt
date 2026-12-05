package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

/** vc113 (Saxon 4:10 PM CT confirms the strictly-better accept): a bad first fix is replaced by a tighter one, then jitter is held.
 *  FixHold code unchanged from vc112. Synthetic points only (0,0 origin). */
class V0697FixHoldRatchetTest {
    private val m = 1.0 / 111_320.0
    private fun fx(north: Double, t: Long, acc: Double) = GpsFix(LatLon(north * m, 0.0), t, null, acc)
    @Test fun badFirstFixReplacedThenJitterHeld() {
        var held: GpsFix? = null
        fun offer(f: GpsFix, gps: Boolean = true): Boolean = FixHold.take(held, f, gps).also { if (it) held = f }
        assertTrue(offer(fx(0.0, 0, 100.0)))                       // held null: the bad 100 m first fix is shown
        assertTrue(offer(fx(50.0, 1_000, 40.0)))                   // 40 m < 100 m: strictly tighter, accepted
        assertEquals(40.0, held!!.accM!!, 0.0)
        for (i in 1..30) assertFalse("jitter $i", offer(fx(50.0 + (if (i % 2 == 0) 85.0 else -85.0), 1_000L + i * 1_000L, 90.0)))   // 90 m jitter held
        assertEquals(50.0 * m, held!!.at.lat, 1e-12); assertEquals(40.0, held!!.accM!!, 0.0)
    }
}
