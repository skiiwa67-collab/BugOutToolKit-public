package com.skiiwa.bugout.mesh

import org.junit.Assert.*
import org.junit.Test

class WifiPeerFilterTest {
    @Test fun nonBtkDeviceExcluded() {
        assertFalse(WifiDirectRadio.btkPeer("7-0050F204-1", false))   // displays (TCL Roku TV)
        assertFalse(WifiDirectRadio.btkPeer(null, false)); assertFalse(WifiDirectRadio.btkPeer("3-0050F204-1", false))   // printer
        assertTrue(WifiDirectRadio.btkPeer("10-0050F204-5", false)); assertTrue(WifiDirectRadio.btkPeer("7-0050F204-1", true)) }
    @Test fun filterWiredInPeerList() { val s = java.io.File("src/main/java/com/skiiwa/bugout/mesh/WifiDirectRadio.kt").readText()
        assertTrue(s.contains("deviceList?.filter { d -> btkPeer(d.primaryDeviceType, d.deviceAddress in bugoutAddrs) }")) }
}

/** vc139 Sentinel L1 / Skippy P3-1: btkPeer is display-only and never feeds trust. */
class WifiPeerFilterDisplayOnlyTest {
    private val root = java.io.File("..")
    @Test fun documentedDisplayOnly() { assertTrue(java.io.File("src/main/java/com/skiiwa/bugout/mesh/WifiDirectRadio.kt").readText().contains("DISPLAY-ONLY")) }
    @Test fun neverFeedsTrust() { val src = root.walkTopDown().filter { it.isFile && it.extension == "kt" && "/src/main/" in it.path }.toList()
        val uses = src.filter { "btkPeer(" in it.readText() }.map { it.name }.toSet(); assertEquals(setOf("WifiDirectRadio.kt"), uses)
        val w = java.io.File("src/main/java/com/skiiwa/bugout/mesh/WifiDirectRadio.kt").readText()
        w.lines().filter { "btkPeer(" in it && "fun btkPeer" !in it }.forEach { l -> assertFalse(l, Regex("(?i)trust|verif|pair|key|accept").containsMatchIn(l)) } }
}
