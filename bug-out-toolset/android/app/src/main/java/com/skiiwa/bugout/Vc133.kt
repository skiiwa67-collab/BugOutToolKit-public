package com.skiiwa.bugout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc133: toll roads whose names never say "toll" (Chisholm Trail Pkwy / CTP, turnpikes). The engine's per-maneuver toll flag
 *  (Valhalla maneuvers[].toll -> Step.toll) is the primary signal; this name list is the fallback. */
object Toll133 {
    private val NAMES = Regex("""(?i)\b(chisholm\s+trail\s+(pkwy|parkway)|CTP|turnpike|tpke|tpk|sam\s+rayburn|president\s+george\s+bush|pgbt|dallas\s+north\s+tollway|dnt)\b""")
    fun named(text: String) = NAMES.containsMatchIn(text)
}

/** vc133 EE-3: the steps sheet's big standalone exit badge on every row whose step names an exit (was the current row only). */
object Sheet133 { fun exit(stepText: String?): String? = Direction126.exitOf(stepText) }

/** vc133 (Chris 11:30 via Saxon): the satellite credit lives ONLY in the arrowed pop-out (Data ages), in link form; never on the map. */
object SatLinks133 {
    data class L(val label: String, val url: String)
    fun links(satOn: Boolean, src: Sat127.Src): List<L> = if (!satOn) emptyList() else when (src) {
        Sat127.Src.USGS -> listOf(L("usgs.gov/the-national-map", SatAttrib132.USGS_LINK))
        Sat127.Src.EOX -> listOf(L("cloudless.eox.at", SatAttrib132.EOX_LINK), L(Sat127.EOX_LICENSE, Sat127.EOX_LICENSE_URL)) }
}

@Composable fun ImageryCredit133(satOn: Boolean, src: Sat127.Src) { if (!satOn) return
    val uri = LocalUriHandler.current
    Column { ImageryCredit131(satOn, src)
        SatLinks133.links(satOn, src).forEach { l -> Text(l.label, color = Color(0xFF8FB8D8), fontSize = 16.sp, textDecoration = TextDecoration.Underline,
            modifier = Modifier.heightIn(min = 48.dp).clickable { runCatching { uri.openUri(l.url) } }.testTag("ages:satLink:${l.label}")) } } }
