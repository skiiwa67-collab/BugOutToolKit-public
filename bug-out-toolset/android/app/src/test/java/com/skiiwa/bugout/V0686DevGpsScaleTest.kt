package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0686DevGpsScaleTest {
    @Test fun mapping() { assertEquals(10_000L, DevGpsScale.intervalMs(0)); assertEquals(500L, DevGpsScale.intervalMs(100)); assertTrue(DevGpsScale.intervalMs(75) < DevGpsScale.intervalMs(50)); assertEquals(11, DevGpsScale.TABLE.size); assertEquals(100, DevGpsScale.step(100, 1)) }
    @Test fun neverMadeUp() { assertEquals(DevGpsScale.MEASURING, DevGpsScale.hours(80, 2.0, 5 * 60_000)); assertEquals(DevGpsScale.MEASURING, DevGpsScale.hours(80, null, 3_600_000)); assertEquals("≈ 8.0 h battery", DevGpsScale.hours(80, 10.0, 3_600_000)) }
    @Test fun csv() { assertEquals(5, DevGpsScale.csvRow(75, null, "moto,g", 1).split(",").size) }
}
