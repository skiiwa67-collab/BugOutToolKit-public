package com.skiiwa.bugout

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.6.97 W3: themes live only under Layers. vc113 item 2: the picker is always shown under a "Theme · <name>" heading. */
class V0697ThemeRowTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()

    @Test fun layersThemePickerAlwaysShown() {   // vc113 item 2 (AT2.3): the d750154 fold is undone
        val l = src("LayersSheet.kt")
        assertFalse(l.contains("themesOpen"))
        assertTrue(l.contains("            ThemeStrip130(themes, theme, k, onTheme, swatch, Modifier.row(2))"))
        assertFalse(l.contains("if (themesOpen) BoxWithConstraints("))
        assertTrue(src("LayersTheme130.kt").contains("testTag(\"layers:themes\")"))
        assertTrue(l.contains("Text(LayersTheme130.HEADER, color = sec"))   // vc130 §1: header "Theme"
        assertTrue(l.contains(".semantics { heading() }.testTag(\"layers:themeRow\")"))
        assertFalse(Regex("Theme · \\\$theme [›⌄]").containsMatchIn(l))
    }

    @Test fun settingsHasNoThemeBlock() {
        val m = src("MainActivity.kt")
        assertFalse(m.contains("SubHead(\"Theme\")"))
        assertFalse(m.contains("Themes.choose(ctx, t); Toast"))
        assertFalse(m.contains("Themes.current?.name ?: \"Theme\"} · offline area"))
    }

    @Test fun rejectedThemeListIsDevOnly() {
        val m = src("MainActivity.kt")
        val i = m.indexOf("failed the theme check, not listed")
        assertTrue(i > 0)
        assertTrue(m.lastIndexOf("if (BuildConfig.DEBUG) Themes.loaded?.rejected", i) > 0)
        assertTrue(m.indexOf("SettingsSection(SettingsGroups.DEBUG") in 1 until i)
    }
}
