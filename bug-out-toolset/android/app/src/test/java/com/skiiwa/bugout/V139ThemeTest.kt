package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc139 item 9: a theme pick swaps the map style too; Panels % persists across theme changes. */
class V139ThemeTest {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun darkThemeSwapsOnlineStyle() { assertEquals(StyleSwap137.DARK_URL, StyleSwap137.url(true, true, darkTheme = true)); assertEquals(STYLE_URL, StyleSwap137.url(true, true, false))
        assertEquals(STYLE_URL, StyleSwap137.url(true, online = false, darkTheme = true)); assertFalse(StyleSwap137.darkTheme(null))
        assertEquals(2, Regex("darkTheme\\(Themes.now\\(\\)\\)").findAll(s("MapView.kt")).count()); assertTrue(s("MapView.kt").contains("LaunchedEffect(themeFile, map)")) }
    @Test fun panelsSurviveThemeSwap() { Panels135.reset(); Panels135.setPct(false, 40); Panels135.setPct(true, 60)
        assertEquals(40, Panels135.pct(false)); assertEquals(60, Panels135.pct(true))   // stored per day/night family, not per theme file
        assertTrue(s("AppTheme.kt").contains("Panels135.load(ctx)")); assertFalse(Regex("fun choose[^\\n]*Panels135").containsMatchIn(s("AppTheme.kt"))); Panels135.reset() }
}
