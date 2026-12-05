package com.skiiwa.bugout

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.6.91 #1b: the GPS age chip clears the cluster, the top chip row and the road pill; the 0.6.89 single-box lift is unchanged. Synthetic px only. */
class V0691GpsRoomTest {
    private val chip = Rect(20f, 1000f, 400f, 1060f)
    private val cluster = Rect(20f, 1080f, 300f, 1500f)
    private val clusterOver = Rect(20f, 1040f, 300f, 1500f)
    private fun moved(off: Int) = Rect(chip.left, chip.top - off, chip.right, chip.bottom - off)
    private fun clear(a: Rect, b: Rect) = a.right <= b.left || a.left >= b.right || a.bottom <= b.top || a.top >= b.bottom

    @Test fun nothingInTheWayStays() { assertEquals(0, GpsAgeChip.liftClear(chip, listOf(cluster), 8f)) }

    @Test fun clusterOnlyMatchesOldLift() { assertEquals(GpsAgeChip.lift(chip, clusterOver, 8f), GpsAgeChip.liftClear(chip, listOf(clusterOver), 8f)) }

    @Test fun clearsRoadPillAfterCluster() { val road = Rect(300f, 930f, 600f, 1000f)
        val off = GpsAgeChip.liftClear(chip, listOf(clusterOver, road), 8f)
        assertTrue(clear(moved(off), clusterOver)); assertTrue(clear(moved(off), road)) }

    @Test fun neverAboveBannerBottom() { val chips = Rect(0f, 400f, 1080f, 990f)
        val off = GpsAgeChip.liftClear(chip, listOf(clusterOver, chips), 8f, minTop = 500f)
        assertTrue(moved(off).top >= 500f) }

    @Test fun clusterBoxStillUnion() { val u = GpsAgeChip.clusterBox(Rect(0f, 100f, 10f, 200f), Rect(5f, 50f, 30f, 90f))!!
        assertEquals(Rect(0f, 50f, 30f, 200f), u) }
}
