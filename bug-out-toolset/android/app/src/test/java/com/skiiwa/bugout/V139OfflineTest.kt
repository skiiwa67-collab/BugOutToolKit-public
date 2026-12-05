package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import com.skiiwa.bugout.OfflineArea.Ev

/** vc139 Skippy P1-1, P1-2, P2-5, P3-2, P3-3. */
class V139OfflineTest {
    private val s0 = OfflineMap137.S(busy = true)
    @Test fun localAndCachedAreTerminal_P1_1() {
        for (ev in listOf(Ev.Local("Local map dfw.pmtiles (used instead of online)"), Ev.Done("Saved area: home (cached)"), Ev.Done("Saved area: home (complete)"))) {
            val (n, retry) = OfflineMap137.next(s0, ev, 0); assertFalse(ev.text, n.busy); assertFalse(retry); assertTrue(ev.terminal) } }
    @Test fun progressKeepsBusyAndIsNotTerminal() { val (n, r) = OfflineMap137.next(s0, Ev.Progress("Saving 3/9"), 0); assertTrue(n.busy); assertFalse(r); assertFalse(Ev.Progress("x").terminal) }
    @Test fun failureCountedOnceAndRetriedOnce_P1_2() {
        val (a, r1) = OfflineMap137.next(s0, Ev.Failed("Offline save error: timeout"), 5); assertEquals(1, a.fails); assertTrue(r1); assertFalse(a.busy); assertNotNull(a.failMsg)
        val (b, r2) = OfflineMap137.next(a.copy(busy = true), Ev.Failed("Offline save error: timeout"), 5); assertEquals(2, b.fails); assertFalse("no third run", r2)
        val (c, _) = OfflineMap137.next(b, Ev.Done("Saved area: home (complete)"), 9); assertEquals(0, c.fails); assertNull(c.failMsg) }
    @Test fun oncePerRegion_P1_2_P3_3() { val o = OfflineArea.Once(); assertTrue(o.first()); repeat(5) { assertFalse(o.first()) } }
    @Test fun singleRegionHandleStoppedBeforeCreate_P1_2() { val s = File("src/main/java/com/skiiwa/bugout/Offline.kt").readText()
        assertTrue(s.indexOf("stopInFlight(); val my = ++gen") in 0 until s.indexOf("createOfflineRegion(def"))
        assertTrue(s.contains("STATE_INACTIVE") && s.contains("if (my != gen) return")) }
    @Test fun stateHoisted_P2_5() { val s = File("src/main/java/com/skiiwa/bugout/Vc137.kt").readText()
        assertFalse(s.contains("var busy by remember")); assertTrue(s.contains("var state by androidx.compose.runtime.mutableStateOf(S())")); assertTrue(s.contains("if (state.busy) return")) }
    @Test fun importFailureIsAnythingButSuccess_P3_2() { assertTrue(OfflineMap137.importOk("Starter roads imported (12 KB)."))
        for (t in listOf("Import failed: X", "No map tiles inside that file", "Could not read file", "")) assertFalse(t, OfflineMap137.importOk(t)) }
}
