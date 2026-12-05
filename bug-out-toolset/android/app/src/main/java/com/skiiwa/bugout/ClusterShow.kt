package com.skiiwa.bugout

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** 0.6.90 #2 (Chris drive test: speedometer + heading vanished when the route ended). The nav sheet docks the cluster while guiding;
 *  everywhere else on the map it renders on its own whenever there is a GPS fix. Hidden only under a sheet, pin mode, the route preview or the art view. */
object ClusterShow {
    const val TAG = "browse:cluster"
    fun browse(map: Boolean, navActive: Boolean, hasFix: Boolean, noSheet: Boolean, pinMode: Boolean, preview: Boolean, art: Boolean) =
        map && !navActive && hasFix && noSheet && !pinMode && !preview && !art
    /** Browse rose follows the map camera (3D) or north-up (2D); the heading readout is the held ladder heading. */
    fun roseBearing(view3d: Boolean, mapBearing: Double?): Double = if (view3d) mapBearing ?: 0.0 else 0.0
}

/** The browse cluster: the same protected [SpeedDialCluster] (live speed, held heading, limit), kept out of App() (JVM method size). */
@Composable fun BrowseCluster(l88: LandUi, mph: Double?, limit: Int?, onFoot: Boolean, course: Double?, view3d: Boolean, src: Any?, onRoseTap: (() -> Unit)? = null, onRoseDouble: (() -> Unit)? = null) =
    Row(Modifier.fillMaxWidth().padding(start = NavSpec.CLUSTER_GAP_DP.dp, bottom = NavSpec.CLUSTER_GAP_DP.dp).testTag(ClusterShow.TAG), verticalAlignment = Alignment.Bottom) {
        ScaledCluster(l88.on, l88.availDp) { SpeedDialCluster(mph, null, limit, onFoot, course, false, ClusterShow.roseBearing(view3d, Places.mapCam?.bearing),
            pitch = Places.mapCam?.tilt?.takeIf { view3d && it > 0.0 }, headSrc = src, onRoseTap = onRoseTap, onRoseDouble = onRoseDouble) } }
