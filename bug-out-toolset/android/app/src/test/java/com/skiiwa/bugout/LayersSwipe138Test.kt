package com.skiiwa.bugout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** vc138 (replaces the string-only V136Test.layersBodyScrollsToLastChip / V137Test.layersBodyBoundedAndAboveBar scroll checks):
 *  a real finger swipeUp on layers:body must bring layers:themeRow on screen, at 1.0x and 1.5x font, through sheetSwallow131. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34]) @GraphicsMode(GraphicsMode.Mode.NATIVE)
class LayersSwipe138Test {
    // ui-test-manifest's ComponentActivity is not merged into the unit-test manifest here, so register it with Robolectric first
    // (test-only; the app manifest is untouched).
    private val register = object : org.junit.rules.ExternalResource() { override fun before() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val cn = android.content.ComponentName(app, androidx.activity.ComponentActivity::class.java)
        val pm = org.robolectric.Shadows.shadowOf(app.packageManager); pm.addActivityIfNotPresent(cn)
        pm.addIntentFilterForActivity(cn, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER) }) } }
    val rule = createComposeRule()
    @get:Rule val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(register).around(rule)

    private fun swipeShowsThemes(font: Float) {
        rule.setContent { val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, font)) {
                Box(Modifier.height(340.dp)) {
                    LayersSheetContent(LayersSheet.MapType.values().first(), listOf("Day", "Night", "Night Ops"), "Day", emptyMap(), {}, {}, {}, {}, {},
                        halfDp = 340f, fullDp = 340f) } } }
        val row = { rule.onNodeWithTag("layers:themeRow", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot }
        val before = row().top
        // a short, smooth real-finger drag (many small moves, like a thumb): the old Final-pass consume-all cancelled exactly this
        rule.onNodeWithTag("layers:body", useUnmergedTree = true).performTouchInput { swipeUp(startY = centerY + 40f, endY = centerY - 40f, durationMillis = 800) }
        rule.waitForIdle()
        assertTrue("body did not scroll at ${font}x: themeRow top $before -> ${row().top}", row().top < before - 20f)
        rule.onNodeWithTag("layers:themeRow", useUnmergedTree = true).assertIsDisplayed()
    }
    @Test fun swipeUpShowsThemeRowAt1x() = swipeShowsThemes(1.0f)
    @Test fun swipeUpShowsThemeRowAt1_5x() = swipeShowsThemes(1.5f)
}
