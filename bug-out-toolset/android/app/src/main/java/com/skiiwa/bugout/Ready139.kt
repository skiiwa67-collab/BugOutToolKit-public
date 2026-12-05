package com.skiiwa.bugout

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import java.io.File

/** vc139 item 6: Ready check + Settings › Map & Routing data lines. Each map/routing file says whether it matches the signed
 *  data list (Sentinel M1), so adb-pushed or copied data is visibly checked. The hash runs once per size+date, off the main thread. */
object Ready139 {
    enum class St(val word: String) { MISSING("not on this phone"), CHECKING("checking…"), OK("✓ matches the signed data list"), BAD("✗ not on the signed data list") }
    data class Pack(val label: String, val name: String, val f: File)
    fun packs(ctx: Context) = listOfNotNull(ctx.getExternalFilesDir(null)?.let { Pack("Routing tiles", "tiles.tar", File(it, "valhalla/tiles.tar")) },
        ctx.getExternalFilesDir(null)?.let { Pack("Map extract", PMTILES_NAME, File(it, PMTILES_NAME)) }, Pack("Starter map", StarterTiles.FILE, File(ctx.filesDir, StarterTiles.FILE)))
    fun size(b: Long) = if (b >= 1_000_000_000L) "%.1f GB".format(b / 1e9) else "%.0f MB".format(b / 1e6)
    fun key(f: File) = "${f.absolutePath}|${f.length()}|${f.lastModified()}"
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    fun known(f: File): St = if (!f.isFile) St.MISSING else cache[key(f)]?.let { if (it) St.OK else St.BAD } ?: St.CHECKING
    /** Blocking (call off the main thread). */
    fun check(p: Pack, m: Manifest139.Signed? = Manifest139.active): St { if (!p.f.isFile) return St.MISSING
        return cache.getOrPut(key(p.f)) { Manifest139.allows(p.name, p.f, m) }.let { if (it) St.OK else St.BAD } }
    fun line(p: Pack, st: St) = "${p.label} · " + (if (p.f.isFile) size(p.f.length()) + " · " else "") + st.word
}

@Composable fun DataLines139(tag: String) { val ctx = LocalContext.current; val packs = remember { Ready139.packs(ctx) }
    var st by remember { mutableStateOf(packs.map { Ready139.known(it.f) }) }
    LaunchedEffect(Unit) { st = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { packs.map { Ready139.check(it) } } }
    Column(Modifier.testTag(tag)) { packs.forEachIndexed { i, p -> Text("• " + Ready139.line(p, st[i]), color = if (st[i] == Ready139.St.BAD) Color(0xFFFFB300) else Color.LightGray, fontSize = 16.sp) } }
}
