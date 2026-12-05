package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

/** 0.6.86 (Chris): the limit sign is about half its 0.6.85 footprint; dp-based; text steps down to fit at any font scale. */
class V0686SignHalfTest {
    @Test fun halfArea() { val w85 = 54.6f; val w = Dial.signW(390f); val ratio = (w * Dial.signH(w)) / (w85 * w85 * 1.2f)
        assertTrue("ratio=$ratio", ratio in 0.45f..0.56f); assertEquals(34f, Dial.signW(200f), 0f); assertEquals(45f, Dial.signW(900f), 0f); assertTrue(Dial.signH(45f).toInt() <= Dial.SIGN_H) }
    @Test fun fontScaleSafe() { for (fs in listOf(1.0f, 1.3f, 1.5f, 2.0f)) for (w in listOf(34f, 45f)) {
        assertTrue(Dial.signNumSp(w, fs, 2) * fs * 0.62f * 2 <= w - 14f || Dial.signNumSp(w, fs, 2) == 6) } }
}