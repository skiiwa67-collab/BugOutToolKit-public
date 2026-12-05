package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.MsgType
import com.skiiwa.bugout.mesh.PRIO
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.78 scope (Ada 12:32): each item proven by logic or by source. */
class V0678Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()

    @Test fun p0FamilyTextOwnTypeAndNeverPlaintext() {
        assertEquals(7, MsgType.FAMILY_TEXT); assertNotEquals(MsgType.CHECKIN_OK, MsgType.FAMILY_TEXT); assertTrue(MsgType.FAMILY_TEXT in PRIO)
        val r = src("MeshRuntime.kt"); val fn = r.substringAfter("fun sendFamilyText").substringBefore("fun anyRadioUp")
        assertFalse(fn.contains("CHECKIN_OK")); assertFalse(fn.contains("text.toByteArray(), \"\""))      // no plaintext payload
        assertTrue(fn.contains("MsgType.FAMILY_TEXT, seal(text.toByteArray())") && fn.contains("enc = 1"))
        assertTrue(fn.indexOf("FamilyMeshKey.sealer ?: return MeshSend.NO_KEY") < fn.indexOf("n.send(e)"))  // refused before any radio
        assertNull(FamilyMeshKey.sealer)
        assertEquals(MeshSend.QUEUED_NO_KEY, MeshSend.status(MeshSend.NO_KEY)); assertFalse(MeshSend.reached(MeshSend.NO_KEY)) }

    @Test fun p0CreditsAboveMeasuredStrip() { val v = src("MapView.kt")
        assertFalse(v.contains("LOGO_W_DP")); assertTrue(v.contains("fun measure(v: MapView")); assertTrue(src("MainActivity.kt").contains("MapAttr.chromeDp = "))
        assertEquals(128f, MapAttr.bottomDp(48f, 120f)); assertEquals(56f, MapAttr.bottomDp(48f, 0f))
        assertEquals(128f + 20f + 4f, MapAttr.overlayBottomDp(48f, 120f, 20f)); assertEquals(8f + 70f + 4f, MapAttr.attrLeftDp(70f)) }

    @Test fun notReachedOnlyOnReply() { val sf = StoreForward(); val th = MessageThread("Kid")
        th.send("hi", sf); sf.contact("mesh"); assertNotNull(sf.lastSentMs); assertNull(sf.lastHeardMs)
        assertTrue(ReachRule.notReached(Danger.HIGH, sf.lastHeardMs, System.currentTimeMillis()))
        th.receive("ok", th.msgs[0].id, sf); assertNotNull(sf.lastHeardMs); assertFalse(ReachRule.notReached(Danger.HIGH, sf.lastHeardMs, System.currentTimeMillis()))
        assertTrue(src("MainActivity.kt").contains("ReachRule.notReached(t.danger, q(mem.name).lastHeardMs,")) }

    @Test fun retryNoDuplicatesAndSaysQueued() { val sf = StoreForward(); val th = MessageThread("Kid")
        val a = th.sendOnce("Safe", sf); val b = th.sendOnce("Safe", sf); assertEquals(a.id, b.id); assertEquals(1, sf.queued); assertEquals(1, th.msgs.size)
        th.sendOnce("Other", sf); assertEquals(2, sf.queued)
        assertTrue(MeshSend.status(0)!!.startsWith("Queued")); assertNull(MeshSend.status(2)); assertNull(MeshSend.status(null))
        assertTrue(src("MainActivity.kt").contains("{ b -> th.sendOnce(b, q(mem.name))")) }

    @Test fun rotationSafeStartAndDialog() { val m = src("MainActivity.kt")
        assertTrue(m.contains("var famStartPick by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = Saves.LATLON)"))
        assertTrue(m.contains("var confirmSet by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = Saves.PLACE)")); assertFalse(m.contains("() -> Unit>?>(null)")) }

    @Test fun clearAsksAndLongPressAsks() { val m = src("MainActivity.kt")
        assertFalse(m.contains("home?.let { { HomeStore.clear(ctx)")); assertTrue(m.contains("confirmSet = Place(HomeWork.CLEAR_HOME, h)"))
        assertTrue(m.contains("confirmSet = Place(HomeWork.CLEAR_WORK, p.at)")); assertTrue(m.contains("} else lpMenu = LongPressMenu.pending(ll, LongPressMenu.lastYou) }"))   // vc113 item 3: long-press opens the menu; Set as Home still confirms via setHome
        assertEquals("Clear Home?", HomeWork.dialogTitle(HomeWork.CLEAR_HOME, true)); assertEquals("Clear", HomeWork.confirmLabel(HomeWork.CLEAR_WORK, true))
        assertEquals("Set Home here?", HomeWork.dialogTitle("Home", false)); assertEquals("Replace", HomeWork.confirmLabel("Home", true)) }

    @Test fun tabBarNoLoopAndAdaptiveIndent() { val m = src("MainActivity.kt")
        assertFalse(m.contains("heightIn(min = NavBar.HEIGHT)")); assertFalse(m.contains("padding(start = 36.dp)")); assertTrue(m.contains("below?.invoke()")) }

    @Test fun meshTipAndRailWrapWords() { val m = src("MeshMapScreen.kt")
        assertTrue(m.contains("Text(\"Got it\", color = MeshMap.TrafficIn, fontSize = 16.sp, maxLines = 1, softWrap = false)")); assertTrue(m.contains("width(IntrinsicSize.Max).widthIn(min = MeshV6.RAIL_DP.dp)"))
        assertTrue(m.contains("PlainTooltip")); assertFalse(m.contains("Text(MeshV6.HINT + \"  \"")) }
}
