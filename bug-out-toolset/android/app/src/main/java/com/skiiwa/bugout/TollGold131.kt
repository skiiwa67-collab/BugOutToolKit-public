package com.skiiwa.bugout

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * vc131 item 15: alt-route toll gold, Da Vinci deb602e6, Saxon ce3f1d87 SOFT-PASS (Chris direct ask).
 * The "$ / To / lls" badge is gone; the toll road name is gold + NBSP + "$$" (same gold/weight), read as "Via <road>, toll road".
 * TG-1: gold is picked from the CARD SURFACE luminance, never from Day/Night mode.
 * Routing gives a route-level toll flag only, so on a "Via <road>" card the named road carries the gold; on a named option card
 * (Fastest, Trucker...) the name stays card ink and only the gold "$$" follows it. Routing logic is untouched.
 */
object TollGold131 {
    /** THE toll gold pair (Chris 10:29): final per Saxon gate faf314ee (Da Vinci 1c19b469); swap the hex here only. */
    const val TOLL_GOLD_DARK = 0xFFE6C45C; const val TOLL_GOLD_LIGHT = 0xFF8A6400; const val NBSP = '\u00A0'; const val MARK = "$$"; const val SAYS = "toll road"
    fun gold(surfaceLuminance: Float): Long = if (surfaceLuminance < 0.5f) TOLL_GOLD_DARK else TOLL_GOLD_LIGHT
    /** faf314ee: dark surface = 1dp black shadow at 60%; light surface = none. (dp->px at ~2.6 density is handled by the 1px offset+blur budget below.) */
    fun shadow(surface: Color): androidx.compose.ui.graphics.Shadow? = if (surface.luminance() < 0.5f) androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.6f), androidx.compose.ui.geometry.Offset(0f, SHADOW_PX), SHADOW_PX) else null
    const val SHADOW_PX = 2.6f
    fun gold(surface: Color): Long = gold(surface.luminance())
    /** Plain text of the line (for tests): "Via SH 183 TEXpress\u00A0$$". */
    fun line(name: String, tolls: Boolean) = if (tolls) "$name$NBSP$MARK" else name
    fun says(name: String, tolls: Boolean) = if (tolls) "$name, $SAYS" else name
    fun styled(name: String, tolls: Boolean, ink: Color, surface: Color): AnnotatedString = buildAnnotatedString {
        if (!tolls) { withStyle(SpanStyle(color = ink)) { append(name) }; return@buildAnnotatedString }
        val g = Color(gold(surface)); val sh = shadow(surface)
        val via = Other124.VIA + " "
        if (name.startsWith(via)) { withStyle(SpanStyle(color = ink)) { append(via) }; withStyle(SpanStyle(color = g, fontWeight = FontWeight.Bold, shadow = sh)) { append(name.removePrefix(via)) } }
        else withStyle(SpanStyle(color = ink)) { append(name) }
        withStyle(SpanStyle(color = g, fontWeight = FontWeight.Bold, shadow = sh)) { append(NBSP); append(MARK) } }
}
