package com.skiiwa.bugout

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.ServerSocket
import kotlin.concurrent.thread

/**
 * vc128 Wi-Fi transfer screen (Da Vinci v1 §6 + v1-a C5). Home: Settings > Mesh > Share the app.
 * Role chooser -> Pick (sender) -> Connect (6-digit code, 32sp) -> Progress -> Verify -> Result / Receiver finish.
 * Failures use PeerOff + plain text (never red/amber). Keep-awake while open. Install and Import are user taps, never automatic.
 */
object Xfer128 {
    const val IN_DIR = "xfer_in"
    data class Group(val id: String, val label: String, val note: String? = null, val locked: Boolean = false)
    val GROUPS = listOf(Group("app", "App", locked = true), Group("maps", "Offline maps/tiles"))
    /** Never listed (spec): keys, vault, Takeout, logs. Places/Routes/Settings/Family live in app storage that also holds keys, so they are not sent in this build. */
    val NOT_SENT = "Never sent: keys, vault, Takeout, logs, settings."
    val STEPS = listOf("Both phones on the same Wi-Fi.", "On the new phone, enter the code.", "Keep both screens on until it says Done.")
    /** Debug APKs carry developer keys: say so before one is sent to anyone else. */
    const val DEBUG_WARN = "Developer build: this copy holds developer keys. Send a release build to anyone outside the team."
    const val NOT_FOUND = "Can't see the other phone. Check you're on the same Wi-Fi, then tap Retry."
    const val WRONG = "That code didn't match. Check the sending phone."
    const val DROPPED = "Connection lost. Move closer and tap Retry."
    const val INSTALL_BLOCKED = "Allow installs from BugOutToolKit in Android settings"
    /** vc139 Sentinel H1: in-person check shown on BOTH phones before any bytes move. */
    const val SAS_ASK = "Check both phones show the same 4 digits."
    const val SAS_NO = "The 4 digits didn't match on both phones. Nothing was sent. Tap Retry."
    const val HOST_TIMEOUT = "No phone connected. Tap Retry to show a new code."
    fun hashFail(n: Int) = "$n files didn't verify and were not kept. Retry those files."

    fun items(ctx: Context, picks: Set<String>): List<WifiNet128.Item> {
        val out = mutableListOf(WifiNet128.Item("app/BugOutToolKit.apk", File(ctx.applicationInfo.sourceDir)))
        if ("maps" in picks) { val ext = ctx.getExternalFilesDir(null)
            if (ext != null) { out += WifiNet128.Item("ext/$PMTILES_NAME", File(ext, PMTILES_NAME)); out += WifiNet128.Item("ext/valhalla/tiles.tar", File(ext, "valhalla/tiles.tar")) }
            out += WifiNet128.Item("files/${StarterTiles.FILE}", File(ctx.filesDir, StarterTiles.FILE)) }
        return out }
    /** vc139 (Skippy P2-1, Sentinel M3): the only paths a receiver will write or import, exactly what [items] sends. */
    val ALLOWED = setOf("app/BugOutToolKit.apk", "ext/$PMTILES_NAME", "ext/valhalla/tiles.tar", "files/${StarterTiles.FILE}", Compose139.MSG_PATH)   // vc139 item 5: one composed message
    const val MAX_BYTES = 8L shl 30   // per file
    /** Import received data (not the APK) into place. Only the exact [ALLOWED] data paths; anything else is ignored. */
    fun importTargets(ctx: Context, received: List<String>): List<Pair<File, File>> { val inDir = File(ctx.filesDir, IN_DIR)
        return received.filter { it in ALLOWED }.mapNotNull { r -> when { r.startsWith("ext/") -> ctx.getExternalFilesDir(null)?.let { File(it, r.removePrefix("ext/")) }
            r.startsWith("files/") -> File(ctx.filesDir, r.removePrefix("files/")); r == Compose139.MSG_PATH -> Compose139.inboxFile(ctx); else -> null }?.let { File(inDir, r) to it } } }
}

private sealed class XStage { object Role : XStage(); object Pick : XStage(); class Hosting(val code: String) : XStage(); object Join : XStage()
    class Sas(val digits: String, val answer: java.util.concurrent.ArrayBlockingQueue<Boolean>) : XStage()
    class Moving(val line: String, val frac: Float) : XStage(); class Done(val text: String, val got: List<String>) : XStage(); class Fail(val text: String) : XStage() }

@Composable
fun XferScreen128(message: File? = null, onBack: () -> Unit) {   // vc139 item 5: message != null sends only that composed message
    val ctx = LocalContext.current; val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    var st by remember { mutableStateOf<XStage>(if (message != null) XStage.Pick else XStage.Role) }
    var picks by remember { mutableStateOf(setOf("app")) }
    var code by remember { mutableStateOf("") }
    val nsd = remember { XferNsd128(ctx) }
    var server by remember { mutableStateOf<ServerSocket?>(null) }
    DisposableEffect(Unit) { onDispose { nsd.stop(); WifiNet128.closeHost(server); server = null } }   // vc129 W-1: screen exit closes the hosting socket
    val txt = Color(0xFFE0E0E0); val off = Presence127.PeerOff; val live = Presence127.PeerLive
    val hdr = MeshUi127.SECTIONS.first { it.n == 5 }
    fun post(s: XStage) { view.post { st = s } }
    /** vc139 Sentinel H1: blocks the transfer thread until this phone's user says the 4 digits match (or not / timeout). */
    fun askSas(d: String): Boolean { val q = java.util.concurrent.ArrayBlockingQueue<Boolean>(1); post(XStage.Sas(d, q))
        return q.poll(WifiNet128.SAS_TIMEOUT_MS.toLong(), java.util.concurrent.TimeUnit.MILLISECONDS) == true }
    fun cancel() { nsd.stop(); WifiNet128.closeHost(server); server = null; st = XStage.Role }

    Column(Modifier.fillMaxSize().background(Color(0xFF121212)).verticalScroll(rememberScrollState()).padding(16.dp).testTag("xfer128")) {
        Row(verticalAlignment = Alignment.CenterVertically) { TextButton({ cancel(); onBack() }, Modifier.heightIn(min = 48.dp)) { Text("‹ Back", color = txt, fontSize = 16.sp) }
            Text(if (message != null) "Send message" else "Share the app", color = txt, fontSize = 20.sp, fontWeight = FontWeight.Medium) }
        MeshHeader127(hdr, night = true)
        Xfer128.STEPS.forEachIndexed { i, s -> Text("${i + 1}. $s", color = txt, fontSize = 16.sp, modifier = Modifier.heightIn(min = 48.dp)); HorizontalDivider(color = Color(MeshUi127.DIVIDER_NIGHT)) }
        Spacer(Modifier.height(8.dp))
        when (val s = st) {
            XStage.Role -> { Button({ st = XStage.Pick }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("xfer:send")) { Text("Send from this phone", fontSize = 16.sp) }
                Spacer(Modifier.height(8.dp)); OutlinedButton({ code = ""; st = XStage.Join }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("xfer:recv")) { Text("Receive on this phone", color = txt, fontSize = 16.sp) } }
            XStage.Pick -> { val m = remember(picks) { WifiNet128.manifest(if (message != null) listOf(WifiNet128.Item(Compose139.MSG_PATH, message)) else Xfer128.items(ctx, picks)) }
                if (message == null) Xfer128.GROUPS.forEach { g -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(g.id in picks, { v -> if (!g.locked) picks = if (v) picks + g.id else picks - g.id }, enabled = !g.locked)
                    Text(g.label + (g.note?.let { " · $it" } ?: ""), color = txt, fontSize = 16.sp) } }
                if (message == null) Text(Xfer128.NOT_SENT, color = txt, fontSize = 16.sp)
                if (BuildConfig.DEBUG && message == null) Text(Xfer128.DEBUG_WARN, color = txt, fontSize = 16.sp)
                Text("Total: ${WifiNet128.mb(m.sumOf { it.first.size })} MB · ${m.size} files · Same Wi-Fi", color = txt, fontSize = 16.sp)
                Button({ val c = WifiXfer127.newCode(); val ss = ServerSocket(0); server = ss; nsd.advertise(ss.localPort); st = XStage.Hosting(c)
                    val total = m.sumOf { it.first.size }; val t0 = System.nanoTime()
                    thread(name = "xfer128-host") { val ok = runCatching { WifiNet128.host(ss, c, m, { d -> val sec = (System.nanoTime() - t0) / 1e9
                            post(XStage.Moving(WifiNet128.progressLine(d, total, d / sec.coerceAtLeast(0.001)), if (total > 0) d.toFloat() / total else 1f)) },
                        { n -> if (n >= WifiNet128.MAX_TRIES) post(XStage.Fail("${Xfer128.WRONG} Too many tries; start again.")) }, confirm = { d -> askSas(d) }) }.getOrDefault(false)
                        if (!ok && (st is XStage.Hosting || st is XStage.Sas)) post(XStage.Fail(if (st is XStage.Sas) Xfer128.SAS_NO else Xfer128.HOST_TIMEOUT))
                        nsd.stop(); WifiNet128.closeHost(ss); view.post { if (server === ss) server = null }; val sec = (System.nanoTime() - t0) / 1e9   // vc129 W-1: after transfer / tries / timeout
                        if (ok) { Transfers128.log(ctx, total, sec); post(XStage.Done("Done. ${WifiNet128.mb(total)} MB in ${sec.toInt()} s · ${"%.1f".format(total / 1e6 / sec.coerceAtLeast(0.001))} MB/s average", emptyList())) } } },
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("xfer:start")) { Text("Show code", fontSize = 16.sp) } }
            is XStage.Hosting -> { Text("Enter this code on the new phone", color = txt, fontSize = 16.sp)
                Text(s.code.chunked(3).joinToString(" "), color = txt, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("xfer:code"))
                Text("Waiting for the other phone…", color = txt, fontSize = 16.sp)
                OutlinedButton({ cancel() }, Modifier.heightIn(min = 48.dp)) { Text("Cancel", color = txt, fontSize = 16.sp) } }
            XStage.Join -> { OutlinedTextField(code, { v -> code = v.filter { it.isDigit() }.take(6) }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("xfer:codeIn"),
                    label = { Text("Match code", fontSize = 16.sp) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                Button({ val c = code; st = XStage.Moving("Looking for the sending phone…", 0f); var started = false
                    val dest = File(ctx.filesDir, Xfer128.IN_DIR).also { it.mkdirs() }
                    nsd.discover { addr -> synchronized(nsd) { if (started) return@discover; started = true }; nsd.stop()
                        thread(name = "xfer128-join") { post(XStage.Moving("Receiving… keep both screens on.", 0.5f))
                            val r = runCatching { WifiNet128.join(addr, c, dest) { d -> askSas(d) } }
                            post(r.fold({ res -> if (res.rejected.isNotEmpty()) XStage.Fail(Xfer128.hashFail(res.rejected.size)) else XStage.Done("All ${res.ok.size} files verified", res.ok) },
                                { e -> XStage.Fail(when (e) { is WifiNet128.WrongCode -> Xfer128.WRONG; is WifiNet128.SasMismatch -> Xfer128.SAS_NO; else -> Xfer128.DROPPED }) })) } }
                    view.postDelayed({ if (!started && st is XStage.Moving) { nsd.stop(); st = XStage.Fail(Xfer128.NOT_FOUND) } }, 20_000) },
                    Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = code.length == 6) { Text("Connect", fontSize = 16.sp) } }
            is XStage.Sas -> { Text(Xfer128.SAS_ASK, color = txt, fontSize = 16.sp)
                Text(s.digits.chunked(2).joinToString(" "), color = txt, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("xfer:sas"))
                Button({ s.answer.offer(true); st = XStage.Moving("Checking the other phone…", 0f) }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("xfer:sasYes")) { Text("They match", fontSize = 16.sp) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton({ s.answer.offer(false); st = XStage.Fail(Xfer128.SAS_NO) }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("xfer:sasNo")) { Text("They don't match", color = txt, fontSize = 16.sp) } }
            is XStage.Moving -> { LinearProgressIndicator({ s.frac }, Modifier.fillMaxWidth().height(8.dp), color = live)
                Text(s.line, color = txt, fontSize = 16.sp); OutlinedButton({ cancel() }, Modifier.heightIn(min = 48.dp)) { Text("Cancel", color = txt, fontSize = 16.sp) } }
            is XStage.Done -> { Text(s.text, color = txt, fontSize = 16.sp, modifier = Modifier.testTag("xfer:done"))
                val apk = s.got.firstOrNull { it.endsWith(".apk") }
                if (apk != null) { val f = File(File(ctx.filesDir, Xfer128.IN_DIR), apk)
                    val pol = remember(apk) { PeerSign129.policy(!BuildConfig.DEBUG, PeerSign129.apkIsDebugSigned(ctx, f)) }   // vc129 W-2 (Saxon)
                    var ok by remember { mutableStateOf(false) }
                    if (pol == PeerSign129.Policy.REFUSE) Text(PeerSign129.REFUSED, color = txt, fontSize = 16.sp)
                    else if (pol == PeerSign129.Policy.CONFIRM && !ok) { Text(PeerSign129.CONFIRM_TEXT, color = txt, fontSize = 16.sp)
                        OutlinedButton({ ok = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("xfer:debugOk")) { Text("Install developer build anyway", color = txt, fontSize = 16.sp) } }
                    else Button({ installApk(ctx, f) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Install app", fontSize = 16.sp) } }
                val data = Xfer128.importTargets(ctx, s.got)
                if (data.isNotEmpty()) { Text("Import adds: " + data.joinToString(", ") { it.second.name }, color = txt, fontSize = 16.sp)
                    var imported by remember { mutableStateOf<String?>(null) }; val scope = rememberCoroutineScope()   // vc139 P2-2: copy off the UI thread
                    Button({ imported = "Importing…"; scope.launch { val outs = withContext(kotlinx.coroutines.Dispatchers.IO) { data.map { (a, b) -> Import139.install(a, b) } }
                            val refused = outs.filterIsInstance<Import139.Out.Refused>()
                            imported = if (refused.isEmpty()) "Imported" else "Not imported (not valid data): " + refused.joinToString { it.name } } },
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("xfer:import"), enabled = imported == null) {
                        Text(imported ?: "Import data", fontSize = 16.sp) } } }
            is XStage.Fail -> { Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(12.dp).background(off)); Spacer(Modifier.width(8.dp)); Text(s.text, color = txt, fontSize = 16.sp) }
                Button({ cancel() }, Modifier.heightIn(min = 48.dp)) { Text("Retry", fontSize = 16.sp) } }
        }
    }
}

/** System installer; user taps. If installs from this app are blocked, open the Android setting instead (user acts). */
fun installApk(ctx: Context, apk: File) {
    if (android.os.Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return }
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.vaultshare", apk)
    ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Result card log line (no paths, no addresses). */
object Transfers128 { fun log(ctx: Context, bytes: Long, sec: Double) = runCatching {
    ctx.getSharedPreferences("xfer128", 0).edit().putString("last", "via=Wi-Fi bytes=$bytes sec=${"%.1f".format(sec)}").apply() } }
