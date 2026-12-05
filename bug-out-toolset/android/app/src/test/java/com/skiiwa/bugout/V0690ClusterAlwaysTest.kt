package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.90 #2: end nav -> the dial and the heading are still shown (live GPS speed + held heading). */
class V0690ClusterAlwaysTest {
    private val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    @Test fun endNavKeepsDialAndHeading() {
        // nav: docked in the nav sheet; after endNav (pin cleared -> navActive false) with a fix: the browse cluster takes over
        assertFalse(ClusterShow.browse(true, true, true, true, false, false, false))
        assertTrue(ClusterShow.browse(true, false, true, true, false, false, false))
        assertFalse(ClusterShow.browse(true, false, false, true, false, false, false))   // no fix: nothing to show
        // heading after the trip: the ladder keeps the last COG (no route needed)
        val l = HeadingLadder.Ladder(); l.gps(95.0, true, 4.0, 13.4, 0); l.gps(0.0, false, null, 0.0, 1000)
        assertEquals(95.0, l.pick(120_000, null, false).deg!!, 0.0) }
    @Test fun wiredWithoutARoute() {
        assertTrue(m.contains("if (ClusterShow.browse(screen == Screen.MAP, navActive, fix != null, sheet == MapSheet.NONE, pinMode, navPreview, showArt))"))
        assertTrue(m.contains("BrowseCluster(l88, navMph, speedLimit, navOnFoot, dialCourse, view3d, dialSrc, roseRecenter, roseSwitch)")   /* 0.6.97 F53' rose taps */); assertTrue(java.io.File("src/main/java/com/skiiwa/bugout/ClusterShow.kt").readText().contains("SpeedDialCluster(mph, null, limit, onFoot, course, false, ClusterShow.roseBearing(view3d, Places.mapCam?.bearing)"))
        assertTrue(m.contains("LaunchedEffect(navActive) { if (navActive) headSensor.start()")); assertFalse(m.contains("if (navActive) GpsHub.addRaw(l)"))
        assertTrue(m.contains("if ((!navActive && fix == null) || navOnFoot) { speedLimit = null")) }
    @Test fun roseFlatSignUpright() { assertEquals(0.0, ClusterShow.roseBearing(false, 40.0), 0.0); assertEquals(40.0, ClusterShow.roseBearing(true, 40.0), 0.0) }
}
