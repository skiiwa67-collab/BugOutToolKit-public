package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0686MeshGroupsTest {
    private val ds = listOf(MeshGroups.Dev("a1", "4371", "Lights"), MeshGroups.Dev("f", "Mom", "Family"), MeshGroups.Dev("u", null, null, -70), MeshGroups.Dev("p", "Pixel", "Phones"), MeshGroups.Dev("z", "Z", "Drones"))
    @Test fun orderFamilyFirstUnknownLastNewKept() { assertEquals(listOf("Family", "Phones", "Lights", "Drones", "Unknown"), MeshGroups.groups(ds).map { it.first }) }
    @Test fun labels() { assertEquals("Light · 4371", MeshGroups.label(ds[0])); assertEquals("Unknown device · -70 dBm", MeshGroups.label(ds[2])); assertEquals("Switch · 0001", MeshGroups.label(MeshGroups.Dev("x", "0001", "Switches"))) }
    @Test fun neverHiddenAndClusters() { assertTrue(MeshGroups.visible(ds[1], mapOf("Family" to false))); assertFalse(MeshGroups.visible(ds[0], mapOf("Lights" to false))); assertTrue(MeshGroups.clusters(listOf(ds[0]), 21)); assertFalse(MeshGroups.clusters(listOf(ds[1]), 50)); assertEquals("All of these", MeshGroups.chips(ds)[0]); assertTrue(MeshGroups.expandedByDefault("Phones")) }
}
