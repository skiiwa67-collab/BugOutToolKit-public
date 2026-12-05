package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.PairLog
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.90 #9 (Saxon + Sentinel): counted secure-flag hold, Vault safe across PiP, StarterTiles header never holds the point, no coords in PairLog. */
class V0690SecureTest {
    private fun src(p: String) = File("src/$p").readText()
    @Test fun pipExitWithVaultOpenKeepsSecure() { val c = SecureCount()
        assertTrue(c.hold("vault")); assertFalse(c.hold("pip"))
        assertFalse("PiP exit must not clear while the vault holds", c.release("pip"))
        assertTrue(c.has("vault")); assertTrue(c.release("vault")); assertEquals(0, c.count())
        assertFalse(c.release("pip"))   // double release is a no-op
    }
    @Test fun releaseBuildWiring() { val p = src("main/java/com/skiiwa/bugout/Pip.kt")
        assertFalse(p.contains("clearFlags")); assertTrue(p.contains("SecureHold.release(a, SecureHold.PIP)"))
        assertTrue(p.contains("!SecureHold.sensitive && !a.isFinishing"))
        assertFalse(src("main/java/com/skiiwa/bugout/VaultUi.kt").contains("window.clearFlags")); assertFalse(src("main/java/com/skiiwa/bugout/HistoryUi.kt").contains("window.clearFlags"))
        assertTrue(src("main/java/com/skiiwa/bugout/VaultUi.kt").contains("if (PipFeed.inPip) lock("))
        val m = src("main/java/com/skiiwa/bugout/MainActivity.kt"); assertEquals(2, Regex("Pip\\.resecure\\(this\\)").findAll(m).count())
        assertTrue(src("release/java/com/skiiwa/bugout/PipHooks.kt").contains("owned by SecureHold"))
    }
    @Test fun starterHeaderIsTileCenter() { val (a, b) = StarterTiles.z10Center(10.0, 20.0); val (a2, b2) = StarterTiles.z10Center(10.01, 20.01)
        assertEquals(a, a2, 1e-12); assertEquals(b, b2, 1e-12)   // same z10 tile -> same center
        assertNotEquals(10.0, a, 1e-6); assertTrue(Math.abs(a - 10.0) < 0.36 && Math.abs(b - 20.0) < 0.36)
        val box = StarterTiles.headerBox(10.0, 20.0, StarterTiles.RADIUS_MI)
        assertEquals(b, (box[0] + box[2]) / 2, 1e-9); assertEquals(a, (box[1] + box[3]) / 2, 1e-9)
        assertTrue(box[0] < 20.0 - 0.05 && box[2] > 20.0 + 0.05 && box[1] < 10.0 - 0.05 && box[3] > 10.0 + 0.05)
        assertFalse(src("main/java/com/skiiwa/bugout/StarterTiles.kt").contains("doubleArrayOf(lat, lon)"))
    }
    @Test fun pairLogNeverHoldsCoords() { PairLog.clear()
        PairLog.add(1, "Received pin_10.123456,20.654321.json: 1.2 MB [geo:10.5,20.5]")
        val l = PairLog.all().single().second; PairLog.clear()
        assertFalse(l, l.contains("10.123456") || l.contains("20.654321") || l.contains("geo:")); assertTrue(l.contains("1.2 MB"))
    }
}
