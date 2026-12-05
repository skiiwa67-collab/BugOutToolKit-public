package com.skiiwa.bugout

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.skiiwa.bugout.mesh.LinkStatus
import com.skiiwa.bugout.mesh.ReachSettings

/** Settings > Mesh > Remote reach (vc128 relay). MP-3: the whole section is hidden until RELAY_SHIPPED.
 *  Remote reach is OFF by default; "Always use relay (hide my IP)" (Legal nice-to-have) is OFF by default.
 *  The status line shows the real path ("Direct" / "Relayed" / "Local radio" / "Remote relay unavailable"). */
object RemoteReachGate {
    const val RELAY_SHIPPED = false
    fun visible() = RELAY_SHIPPED
}

@Composable
fun RemoteReachSection(s: ReachSettings, status: LinkStatus?, onChange: (ReachSettings) -> Unit) {
    if (!RemoteReachGate.visible()) return
    Column(Modifier.padding(16.dp)) {
        Text("Remote reach")
        Row { Text("Reach paired phones away from home"); Switch(checked = s.remoteReach, onCheckedChange = { onChange(s.copy(remoteReach = it)) }) }
        if (s.remoteReach) {
            Row { Text("Always use relay (hide my IP)"); Switch(checked = s.alwaysRelay, onCheckedChange = { onChange(s.copy(alwaysRelay = it)) }) }
            Text(status?.label ?: "Not connected")
        }
    }
}
