package com.skiiwa.bugout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** vc139 item 1 (Chris: no public hosting): routing data side-loaded into the app's own external files dir
 *  (Android/data/<pkg>/files, adb-pushable, no permission) loads on first run with no file picker.
 *  - valhalla/tiles.tar: the routing engine already reads it in place (ValhallaEngine.tilesFile).
 *  - starter-roads.zip: imported once through the existing starter importer, then left in place. */
object AutoLoad139 {
    const val STARTER_DROP = "starter-roads.zip"
    var done by mutableIntStateOf(0)
    @Volatile private var started = false
    /** Import only when the drop exists and no starter map is installed yet (idempotent). */
    fun needsStarter(ext: File?, filesDir: File) = ext != null && File(ext, STARTER_DROP).isFile && !File(filesDir, StarterTiles.FILE).exists()
    fun start(ctx: android.content.Context) { if (started) return; started = true; val app = ctx.applicationContext
        Thread { runCatching { val ext = app.getExternalFilesDir(null)
            if (needsStarter(ext, app.filesDir)) { val st = MapTiles.importStarter(app, android.net.Uri.fromFile(File(ext, STARTER_DROP)))
                android.util.Log.i("BTK", "auto-load starter: " + st.take(80)) } }
            android.os.Handler(android.os.Looper.getMainLooper()).post { done++ } }.apply { name = "btk-autoload"; isDaemon = true }.start() }
}
