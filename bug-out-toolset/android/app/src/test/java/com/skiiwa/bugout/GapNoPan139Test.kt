package com.skiiwa.bugout

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** vc139 gap no-pan: a real swipe that starts in the gap between two Map details chips never pans the map underneath. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34]) @GraphicsMode(GraphicsMode.Mode.NATIVE)
class GapNoPan139Test {
    private val register = object : org.junit.rules.ExternalResource() { override fun before() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val cn = android.content.ComponentName(app, androidx.activity.ComponentActivity::class.java)
        val pm = org.robolectric.Shadows.shadowOf(app.packageManager); pm.addActivityIfNotPresent(cn)
        pm.addIntentFilterForActivity(cn, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER) }) } }
    val rule = createComposeRule()
    @get:Rule val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(register).around(rule)

    @Test fun swipeFromChipGapDoesNotPanMap() { var pans = 0
        rule.setContent { Box(Modifier.height(600.dp)) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectDragGestures { c, _ -> c.consume(); pans++ } })   // stands in for MapView
            LayersSheetContent(LayersSheet.MapType.values().first(), listOf("Day"), "Day", emptyMap(), {}, {}, {}, {}, {}, Modifier.align(Alignment.BottomCenter),
                halfDp = 460f, fullDp = 460f, startFull = true) } }
        rule.waitForIdle()
        rule.onNodeWithTag("layers:chip:bld3d", useUnmergedTree = true).performScrollTo(); rule.waitForIdle()
        val a = rule.onNodeWithTag("layers:chip:traffic", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val b = rule.onNodeWithTag("layers:chip:bld3d", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("chips side by side: $a $b", b.left > a.right)
        val gap = Offset((a.right + b.left) / 2f, a.center.y)
        rule.onRoot().performTouchInput { swipe(gap, gap + Offset(-300f, 40f), 400) }; rule.waitForIdle()
        rule.onRoot().performTouchInput { swipe(gap, gap + Offset(300f, -40f), 400) }; rule.waitForIdle()
        assertEquals("map panned from a chip gap", 0, pans)
        // control: a swipe outside the sheet does pan
        rule.onRoot().performTouchInput { swipe(Offset(centerX, 5f), Offset(centerX - 200f, 5f), 300) }; rule.waitForIdle(); assertTrue("harness: map pans outside the sheet", pans > 0)
    }
}
