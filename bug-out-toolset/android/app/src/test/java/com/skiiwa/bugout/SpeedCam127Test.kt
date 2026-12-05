package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SpeedCam127Test {
    @Test fun table() { assertEquals(30.0, SpeedCam127.pitch(10.0), 1e-9); assertEquals(17.0, SpeedCam127.zoom(15.0), 1e-9); assertEquals(0.65, SpeedCam127.youFrac(0.0), 1e-9)
        assertEquals(60.0, SpeedCam127.pitch(80.0), 1e-9); assertEquals(16.5, SpeedCam127.zoom(60.0), 1e-9); assertEquals(0.80, SpeedCam127.youFrac(70.0), 1e-9)
        assertEquals(53.33, SpeedCam127.pitch(50.0), 0.01); assertEquals(16.61, SpeedCam127.zoom(50.0), 0.01); assertEquals(0.767, SpeedCam127.youFrac(50.0), 0.001) }
    @Test fun monotonic() { var p = 0.0; var z = 99.0; for (v in 0..90) { assertTrue(SpeedCam127.pitch(v.toDouble()) >= p); assertTrue(SpeedCam127.zoom(v.toDouble()) <= z); p = SpeedCam127.pitch(v.toDouble()); z = SpeedCam127.zoom(v.toDouble()) } }
    @Test fun noPumping40to43() { val s = SpeedCam127.State(); var t = 0L; repeat(60) { s.step(40.0, t); t += 1000 }
        val base = s.out!!; repeat(60) { i -> s.step(if (i % 2 == 0) 42.0 else 40.0, t); t += 1000 }
        assertEquals(base.pitch, s.out!!.pitch, 1.0) }
    @Test fun rateLimited() { val s = SpeedCam127.State(); s.step(0.0, 0); val o = s.step(90.0, 1000)
        assertTrue(o.pitch - SpeedCam127.pitch(0.0) <= SpeedCam127.MAX_PITCH_PER_S + 1e-9); assertTrue(17.0 - o.zoom <= SpeedCam127.MAX_ZOOM_PER_S + 1e-9) }
    @Test fun pausedByPinchAndPip() { assertFalse(SpeedCam127.active(15.0, false)); assertFalse(SpeedCam127.active(null, true)); assertTrue(SpeedCam127.active(null, false)) }
    @Test fun neverTouchesGpsHubOrRose() { val s = File("src/main/java/com/skiiwa/bugout/SpeedCam127.kt").readText().substringAfter("object SpeedCam127")
        assertFalse(s.contains("GpsHub")); assertFalse(s.contains("RoseTap")) }
}
