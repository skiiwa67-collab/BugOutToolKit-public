package com.skiiwa.bugout

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp

/**
 * vc130 (Chris, Legal cleared): the USGS satellite credit leaves the map and is shown in the map flyout under Tools › Data ages.
 * The MapLibre/OpenStreetMap (i) attribution on the map is untouched. Any non-USGS imagery source keeps its on-map credit,
 * placed above the measured bottom chrome (MapAttr.overlayBottom) so it never covers End, the tab bar or a sheet.
 */
object SatCredit130 {
    const val DATA_AGES = "Imagery: USDA, USGS The National Map: Orthoimagery (USDA Farm Service Agency NAIP)"
    /** vc133 (Chris 11:30 via Saxon): NO on-map satellite credit for any source; the link-form credit lives only in the arrowed pop-out (Data ages). */
    @Suppress("UNUSED_PARAMETER") fun onMap(src: Sat127.Src) = false
    /** vc131: the Data ages line for the imagery actually on screen (null = satellite off). */
    fun agesLine(satOn: Boolean, src: Sat127.Src): String? = if (!satOn) null else if (src == Sat127.Src.USGS) DATA_AGES else Sat127.EOX_CREDIT + " · " + Sat127.EOX_LICENSE
}

@Composable fun ImageryCredit130() = Text(SatCredit130.DATA_AGES, color = Color.White, fontSize = 16.sp, modifier = Modifier.testTag("ages:imageryCredit"))

/** vc131 (Skippy 3, Sentinel): USGS line only with USGS satellite on; EOX line when EOX is in use; nothing when satellite is off. */
@Composable fun ImageryCredit131(satOn: Boolean, src: Sat127.Src) { val l = SatCredit130.agesLine(satOn, src) ?: return
    Text(l, color = Color.White, fontSize = 16.sp, modifier = Modifier.testTag(if (src == Sat127.Src.USGS) "ages:imageryCredit" else "ages:imageryCredit:eox")) }

/** vc132: the satellite credit as MapLibre source attribution. MapLibre's (i) dialog only lists linked (<a href>) attributions,
 *  so a plain-text credit was dropped and the dialog showed only OpenStreetMap. */
object SatAttrib132 {
    const val USGS_LINK = "https://www.usgs.gov/the-national-map"
    const val EOX_LINK = "https://cloudless.eox.at"
    fun link(src: Sat127.Src) = if (src == Sat127.Src.USGS) USGS_LINK else EOX_LINK
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    fun html(src: Sat127.Src): String = "<a href=\"${link(src)}\" target=\"_blank\">${esc(src.credit)}</a>" +
        if (src == Sat127.Src.EOX) " <a href=\"${Sat127.EOX_LICENSE_URL}\" target=\"_blank\">${Sat127.EOX_LICENSE}</a>" else ""
}
