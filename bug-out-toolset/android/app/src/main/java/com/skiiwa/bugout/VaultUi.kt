package com.skiiwa.bugout

import androidx.compose.ui.platform.testTag
import android.graphics.BitmapFactory
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Local-only vault log (never synced; no document names leave the vault). */
object VaultLog {
    fun add(ctx: android.content.Context, what: String) { val p = ctx.getSharedPreferences("vault", 0)
        p.edit().putString("log", (p.getString("log", "") + "${clockLabel(System.currentTimeMillis())} · $what\n").takeLast(4000)).apply() }
    fun all(ctx: android.content.Context) = ctx.getSharedPreferences("vault", 0).getString("log", "")!!.lines().filter { it.isNotBlank() }
}

/** Process-wide vault session: survives the activity being recreated while the camera/picker is up. RAM only. */
object VaultSession { var vmk: ByteArray? = null; var lastAct = 0L; var graceUntil = 0L; val inbox = VaultInbox()
    fun log(s: String) = BLog.i("BugOutVault") { s } }   // 0.6.15 (Helios review): debug-only logger

@Composable
fun VaultScreen() {
    val ctx = LocalContext.current; val act = ctx as FragmentActivity; val scope = rememberCoroutineScope()
    val store = remember { VaultStore(ctx) }
    val words = remember { ctx.assets.open("bip39-english.txt").bufferedReader().readLines().filter { it.isNotBlank() } }
    var vmkState by remember { mutableStateOf(VaultSession.vmk) }
    fun setVmk(v: ByteArray?) { vmkState = v; VaultSession.vmk = v }
    var plain by remember { mutableStateOf<Map<String, VaultCore.Plain>>(emptyMap()) }   // decrypted, RAM only
    var viewing by remember { mutableStateOf<String?>(null) }
    var inboxN by remember { mutableStateOf(VaultSession.inbox.size) }
    var msg by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    val shareDir = remember { File(ctx.cacheDir, "vshare") }
    fun inGrace() = System.currentTimeMillis() < VaultSession.graceUntil
    fun lock(why: String) { if (vmkState != null) VaultLog.add(ctx, "locked ($why)"); VaultSession.log("lock: $why")
        VaultCore.zero(vmkState); setVmk(null); plain.values.forEach { VaultCore.zero(it.bytes) }; plain = emptyMap(); viewing = null; shareDir.deleteRecursively() }
    fun touch() { VaultSession.lastAct = System.currentTimeMillis() }
    fun decryptAll(k: ByteArray) { plain = store.docs().associate { it.id to VaultCore.readDoc(k, it) } }
    fun drainInbox(k: ByteArray) { if (VaultSession.inbox.size == 0) return
        val (ok, errs) = VaultSession.inbox.drain(k) { store.save(it) }; inboxN = VaultSession.inbox.size
        repeat(ok) { VaultLog.add(ctx, "added document") }; VaultSession.log("inbox drained: saved=$ok failed=${errs.size}")
        if (errs.isNotEmpty()) { msg = "Couldn't save ${errs.size} item(s): ${errs.first().message}. Still held in memory — tap Retry save."; VaultLog.add(ctx, "add FAILED (${errs.size}), kept in memory") }
        else msg = if (ok == 1) "Saved and encrypted." else "Saved and encrypted $ok items."
        decryptAll(k); touch() }

    // No screenshots, no recents snapshot, while the vault screen is up. Lock + zeroize on leave.
    DisposableEffect(Unit) {
        SecureHold.hold(act, SecureHold.VAULT); if (Build.VERSION.SDK_INT >= 33) act.setRecentsScreenshotEnabled(false)   // FLAG_SECURE via counted hold (0.6.90 #9)
        onDispose { if (!inGrace()) lock("left vault") else VaultSession.log("dispose during picker grace: kept unlocked"); SecureHold.release(act, SecureHold.VAULT); if (Build.VERSION.SDK_INT >= 33) act.setRecentsScreenshotEnabled(true) }
    }
    LaunchedEffect(PipFeed.inPip) { if (PipFeed.inPip) lock("picture-in-picture") }   // 0.6.90 #9: never show an unlocked vault in PiP
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) { val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) { if (inGrace()) VaultSession.log("ON_STOP during vault camera/picker: lock suspended") else lock("app in background") } }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    LaunchedEffect(vmkState) { while (vmkState != null) { delay(5000); if (VaultLock.shouldLock(VaultSession.lastAct, System.currentTimeMillis(), true, VaultSession.graceUntil)) lock(if (VaultSession.graceUntil > 0 && System.currentTimeMillis() >= VaultSession.graceUntil) "camera/picker grace over" else "2 min idle") } }

    fun prompt(title: String, cipher: javax.crypto.Cipher, pinOnly: Boolean = false, ok: (javax.crypto.Cipher) -> Unit) {
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle("Owner only")
            .setAllowedAuthenticators(if (pinOnly) DEVICE_CREDENTIAL else BIOMETRIC_STRONG or DEVICE_CREDENTIAL).build()
        BiometricPrompt(act, ContextCompat.getMainExecutor(ctx), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { r.cryptoObject?.cipher?.let(ok) }
            override fun onAuthenticationError(code: Int, s: CharSequence) { msg = "Not unlocked: $s" }
        }).authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }
    fun unlock() { val pinOnce = store.biometricSetChanged()
        runCatching { prompt(if (pinOnce) "Fingerprints changed: enter your PIN" else "Unlock documents", store.cipherForUnwrap(), pinOnce) { c ->
            val k = store.unwrap(c); if (pinOnce) store.resetCanary(); setVmk(k); touch(); decryptAll(k); VaultLog.add(ctx, "unlocked" + if (pinOnce) " (PIN after fingerprint change)" else "") } }
            .onFailure { msg = "Can't unlock: ${it.message}" } }
    fun create(newVmk: ByteArray, after: (ByteArray) -> Unit = {}) = runCatching { prompt("Create documents vault", store.cipherForWrap()) { c ->
        store.storeWrapped(c, newVmk); store.resetCanary(); setVmk(newVmk); touch(); after(newVmk); decryptAll(newVmk); VaultLog.add(ctx, "vault created on this phone (${store.keyLevel()})") } }
        .onFailure { msg = "Can't create vault: ${it.message}" }

    // 0.6.9 add flow: camera -> app-private temp file (encrypted, then securely deleted); picker -> bytes copied at once.
    // Items wait in memory (VaultSession.inbox) if the vault locked meanwhile; owner authenticates, then they are encrypted. Never dropped.
    val tmpDir = remember { File(ctx.filesDir, "vault_tmp").apply { mkdirs() } }
    var unlockAsked by remember { mutableStateOf(false) }
    fun intake(p: VaultCore.Plain?, src: String) { VaultSession.graceUntil = 0; touch()
        VaultSession.log("result handler reached ($src): ${if (p == null) "nothing returned" else "${p.bytes.size} bytes"}; unlocked=${vmkState != null}")
        if (p == null) return
        VaultSession.inbox.put(p); inboxN = VaultSession.inbox.size
        val k = vmkState; if (k != null) drainInbox(k) else { msg = "1 item waiting in memory — unlock to save it."; unlockAsked = false } }
    fun sweepTmp() { tmpDir.listFiles()?.forEach { f -> val r = runCatching { if (f.length() > 0) VaultCore.Plain("Photo ${clockLabel(f.lastModified())}", "image/jpeg", f.readBytes()) else null }
        val gone = secureDelete(f); VaultSession.log("camera temp ${if (gone) "securely deleted" else "DELETE FAILED"}")
        r.onFailure { msg = "Couldn't read the photo: ${it.message}"; VaultLog.add(ctx, "add FAILED (camera read)") }
        r.getOrNull()?.let { intake(it, "camera") } } }
    var camFile by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        VaultSession.log("camera result: ok=$ok"); camFile = null
        if (!ok) { VaultSession.graceUntil = 0; tmpDir.listFiles()?.forEach { secureDelete(it) }; msg = "No photo taken." } else sweepTmp() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        VaultSession.log("picker result: uri=${uri != null}")
        if (uri == null) { VaultSession.graceUntil = 0; msg = "No file picked."; return@rememberLauncherForActivityResult }
        val r = runCatching {   // copy NOW while we hold the URI grant
            val name = ctx.contentResolver.query(uri, null, null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME)) else null } ?: "Document"
            VaultCore.Plain(name, ctx.contentResolver.getType(uri) ?: "application/octet-stream", ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }) }
        r.onFailure { VaultSession.graceUntil = 0; msg = "Couldn't read that file: ${it.message}"; VaultLog.add(ctx, "add FAILED (file read)"); VaultSession.log("picker read failed: ${it.javaClass.simpleName}") }
        r.getOrNull()?.let { intake(it, "file") } }
    fun launchCamera() { runCatching { val f = File(tmpDir, "cap_${System.currentTimeMillis()}.jpg"); camFile = f.name
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".vaultshare", f)
        VaultSession.graceUntil = VaultLock.graceFrom(System.currentTimeMillis()); camera.launch(uri) }
        .onFailure { VaultSession.graceUntil = 0; msg = "Couldn't open the camera: ${it.message}" } }
    fun launchPicker() { VaultSession.graceUntil = VaultLock.graceFrom(System.currentTimeMillis())
        runCatching { picker.launch(arrayOf("image/*", "application/pdf")) }.onFailure { VaultSession.graceUntil = 0; msg = "Couldn't open the file picker: ${it.message}" } }
    // Leftover camera temp (e.g. app process was killed while the camera was up): pick it up, never drop it.
    LaunchedEffect(Unit) { if (camFile == null || VaultSession.graceUntil == 0L) sweepTmp() }
    LaunchedEffect(Unit) { vmkState?.let { if (plain.isEmpty()) runCatching { decryptAll(it) } } }   // session survived recreation
    LaunchedEffect(vmkState, inboxN) { val k = vmkState; if (k != null) drainInbox(k) else if (inboxN > 0 && store.isSetUp && !unlockAsked) { unlockAsked = true; unlock() } }
    var sealFamily by remember { mutableStateOf(store.prefs.getBoolean("sealFamily", false)) }
    fun familyPub(): java.security.PublicKey { val s = store.prefs.getString("familyPubSample", null)
        val enc = s?.let { java.util.Base64.getDecoder().decode(it) } ?: VaultCore.familyKeyPair().public.encoded.also { store.prefs.edit().putString("familyPubSample", java.util.Base64.getEncoder().encodeToString(it)).apply() }
        return java.security.KeyFactory.getInstance("EC").generatePublic(java.security.spec.X509EncodedKeySpec(enc)) }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> val k = vmkState ?: return@rememberLauncherForActivityResult
        if (uri != null) { val j = store.backupJson(k, if (sealFamily && Fakes.on()) familyPub() else null) ?: return@rememberLauncherForActivityResult   // 0.6.87 no-fakes #6: sample family key only in debug + Demo
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(j.toByteArray()) }; msg = "Backup saved where you chose."; VaultLog.add(ctx, "backup file saved by owner" + if (sealFamily && Fakes.on()) " (+ sealed to family key)" else "") } }
    var restoreJson by remember { mutableStateOf<String?>(null) }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) restoreJson = ctx.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) } }
    var phraseShown by remember { mutableStateOf<List<String>?>(null) }
    var panicOn by remember { mutableStateOf(store.prefs.getBoolean("panicWipe", false)) }
    var confirmWipe by remember { mutableStateOf(false) }
    var confirmArm by remember { mutableStateOf(false) }   // 0.6.55: arming panic wipe asks first (warn, don't block); turning it off is instant

    @Composable fun T(s: String, c: Color = Fg, sz: Int = 15, b: Boolean = false) = Text(s, color = c, fontSize = sz.sp, fontWeight = if (b) FontWeight.Bold else FontWeight.Normal)
    Column(Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T("Documents vault", sz = 22, b = true)
        T("Owner only · encrypted on this phone · never sent over the mesh, to family, or to any tier · not part of emergency shares.", Color.LightGray, 12)
        msg?.let { T(it, Color(0xFFFFE082), 13) }
        val k = vmkState
        when {
            restoreJson != null -> { var typed by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
                T("Restore: type your 24 recovery words", b = true)
                RecoveryWordsInput { OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth().testTag("vault:recoveryWords"), label = { Text("24 words, spaces between") },
                    keyboardOptions = RecoveryIme.KEYBOARD) }
                Button({ busy = true; scope.launch { val r = withContext(Dispatchers.Default) { runCatching {
                        val b = VaultCore.fromJson(restoreJson!!); val ph = typed.trim().split(Regex("\\s+"))
                        val e = VaultCore.entropy(ph, words) ?: return@runCatching null
                        val key = VaultCore.argon2id(e, b.salt, b.kdf); VaultCore.zero(e)
                        val v = runCatching { VaultCore.open(key, b.vmkByPhrase, "backup-vmk".toByteArray()) }.getOrNull() ?: return@runCatching null
                        Triple(b, v, key) }.getOrNull() }
                    busy = false
                    if (r == null) msg = "Wrong words or not a vault backup." else { val (b, v, key) = r
                        create(v) { nv -> b.docs.forEach(store::save); store.storePhraseKey(nv, b.salt, key, b.kdf); VaultCore.zero(key); restoreJson = null; VaultLog.add(ctx, "restored ${b.docs.size} documents from backup; re-wrapped under this phone's hardware key") } } } }, enabled = !busy) { Text(if (busy) "Checking…" else "Restore") }
                TextButton({ restoreJson = null }) { Text("Cancel") } }
            !store.isSetUp -> {
                T("Without a backup, a lost or destroyed phone means these documents are GONE. Recovery is optional and you set it up after creating the vault.", Color(0xFFFF8A80), 14, true)
                Button({ create(VaultCore.random(32)) }, Modifier.fillMaxWidth()) { Text("Create vault (fingerprint or PIN)") }
                OutlinedButton({ openBackup.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("Restore from a backup file") } }
            k == null -> {
                store.hardwareWarning()?.let { T(it, Color(0xFFFFB74D), 13, true) }
                if (store.biometricSetChanged()) T("Your fingerprints changed. Enter your PIN once; then fingerprint works again.", Color(0xFFFFE082), 13)
                if (inboxN > 0) T("$inboxN item(s) waiting in memory (not saved yet). Unlock to encrypt and save.", Color(0xFFFFE082), 14, true)
                Button({ unlock() }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(if (inboxN > 0) "Unlock to save" else "Unlock (fingerprint or PIN)", fontSize = 18.sp) }
                T("Locks after 2 minutes or when you leave the app.", Color.Gray, 12)
                if (panicOn) OutlinedButton({ confirmWipe = true }) { Text("Panic wipe…", color = Red) } }
            else -> {
                store.hardwareWarning()?.let { T(it, Color(0xFFFFB74D), 13, true) }
                T("Unlocked · key in ${store.keyLevel()} · auto-lock 2 min", Color(0xFFA5D6A7), 12)
                val pad = PaddingValues(horizontal = 8.dp, vertical = 8.dp)   // all three fit on one line at Moto G width
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button({ touch(); launchCamera() }, Modifier.weight(1f), contentPadding = pad) { Text("Add photo", maxLines = 1, softWrap = false) }
                    Button({ touch(); launchPicker() }, Modifier.weight(1f), contentPadding = pad) { Text("Add file", maxLines = 1, softWrap = false) }
                    OutlinedButton({ lock("owner") }, Modifier.weight(0.7f), contentPadding = pad) { Text("Lock", maxLines = 1, softWrap = false) } }
                if (inboxN > 0) OutlinedButton({ drainInbox(k) }) { Text("Retry save ($inboxN waiting)") }
                if (plain.isEmpty()) T("No documents yet. Add your license, insurance cards, birth certificates…", Color.Gray, 13)
                plain.forEach { (id, p) -> Column(Modifier.fillMaxWidth().background(Color(0xFF1B2230)).padding(8.dp)) {
                    T(p.name, b = true); T("${p.mime} · ${p.bytes.size / 1024} KB", Color.Gray, 12)
                    Row { TextButton({ touch(); viewing = if (viewing == id) null else id }) { Text(if (viewing == id) "Hide" else "View") }
                        TextButton({ touch(); runCatching { prompt("Share \"${p.name}\"", store.cipherForUnwrap()) { c -> VaultCore.zero(store.unwrap(c))   // fresh auth for every share
                            shareDir.mkdirs(); val f = File(shareDir, p.name.replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "document" }); f.writeBytes(p.bytes)
                            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".vaultshare", f)
                            ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType(p.mime)
                                .putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share one document"))
                            VaultLog.add(ctx, "OWNER SHARED one document (${p.mime})") } }.onFailure { msg = "Share failed: ${it.message}" } }) { Text("Share…") }
                        var askDel by remember { mutableStateOf(false) }   // 0.6.75 (FULL-PASS P0-3): Delete always asks first
                        TextButton({ touch(); askDel = true }) { Text("Delete", color = Red) }
                        if (askDel) AlertDialog({ askDel = false }, properties = ShotPolicy.SECURE_DIALOG, confirmButton = { TextButton({ touch(); askDel = false; store.remove(id); plain = plain - id; VaultLog.add(ctx, "owner deleted a document") }) { Text("Delete", color = Red) } },
                            dismissButton = { TextButton({ askDel = false }) { Text("Keep it") } }, title = { Text("Delete \"${p.name}\"?") },
                            text = { Text("This erases the document from the vault on this phone. It can't be undone.") }) }
                    if (viewing == id && p.mime.startsWith("image/")) BitmapFactory.decodeByteArray(p.bytes, 0, p.bytes.size)?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth()) }
                } }
                HorizontalDivider()
                T("Recovery (optional)", b = true)
                if (!store.hasRecovery()) {
                    val ph = phraseShown
                    if (ph == null) Button(modifier = Modifier.fillMaxWidth(), onClick = { touch(); val e = VaultCore.random(32); phraseShown = VaultCore.phrase(e, words)
                        scope.launch { withContext(Dispatchers.Default) { val salt = VaultCore.random(16); val p = VaultCore.KdfParams(); val key = VaultCore.argon2id(e, salt, p); store.storePhraseKey(k, salt, key, p); VaultCore.zero(key); VaultCore.zero(e) } }
                        VaultLog.add(ctx, "recovery phrase created (shown once)") }) { Text("Create 24-word recovery phrase") }
                    else { T("Write these 24 words on paper NOW. They are shown only once.", Color(0xFFFFE082), 14, true)
                        ph.chunked(4).forEachIndexed { r, row -> T(row.mapIndexed { i, w -> "${r * 4 + i + 1}. $w" }.joinToString("   "), Color.White, 16) }
                        Button({ phraseShown = null; touch() }) { Text("I wrote them down") } }
                } else {
                    if (Fakes.on()) Row(verticalAlignment = Alignment.CenterVertically) { T("Also seal backup to Dad (Tom)'s family key (SAMPLE key)", sz = 13); Spacer(Modifier.weight(1f))
                        Switch(sealFamily, { sealFamily = it; store.prefs.edit().putBoolean("sealFamily", it).apply(); touch() }) }
                    else T(Fakes.FAMILY_KEY_UNSET, Color.Gray, 16)
                    Button({ touch(); saveBackup.launch("bugout-vault-backup.json") }, Modifier.fillMaxWidth()) { Text("Save backup file (SD card, USB, PC…)") }
                    T("The backup goes only where you pick. Never the mesh. Cloud only if you choose it.", Color.Gray, 12)
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) { T("Enable panic wipe (off by default)", sz = 13); Spacer(Modifier.weight(1f))
                    Switch(panicOn, { on -> if (on) confirmArm = true else { panicOn = false; store.prefs.edit().putBoolean("panicWipe", false).apply(); touch() } }, Modifier.testTag("vault:panicSwitch")) }
                if (panicOn) OutlinedButton({ confirmWipe = true }) { Text("Panic wipe…", color = Red) }
                T("Vault log (this phone only)", b = true); VaultLog.all(ctx).takeLast(8).forEach { T(it, Color.Gray, 11) }
            }
        }
    }
    if (confirmArm) AlertDialog({ confirmArm = false }, properties = ShotPolicy.SECURE_DIALOG, title = { Text(PanicArm.TITLE) }, text = { Text(PanicArm.BODY) },
        confirmButton = { TextButton({ panicOn = true; store.prefs.edit().putBoolean("panicWipe", true).apply(); VaultLog.add(ctx, "panic wipe armed by owner"); confirmArm = false; touch() }) { Text(PanicArm.ARM, color = Red) } },
        dismissButton = { TextButton({ confirmArm = false }) { Text("Cancel") } })
    if (confirmWipe) AlertDialog({ confirmWipe = false }, properties = ShotPolicy.SECURE_DIALOG, title = { Text("Wipe the vault?") }, text = { Text("Deletes the key and every document on this phone. Only a backup file can bring them back.") },
        confirmButton = { TextButton({ lock("panic wipe"); store.wipe(); VaultSession.inbox.clear(); inboxN = 0; confirmWipe = false; msg = "Vault wiped."; VaultLog.add(ctx, "PANIC WIPE by owner"); tick++ }) { Text("Wipe now", color = Red) } },
        dismissButton = { TextButton({ confirmWipe = false }) { Text("Cancel") } })
}

/** 0.6.55: confirm text shown before panic wipe is armed. */
object PanicArm { const val TITLE = "Arm panic wipe?"
    const val BODY = "This adds a Panic wipe button here. Using it deletes the vault key and every document on this phone, and only a backup file can bring them back. Make a backup first. You can turn this off at any time."
    const val ARM = "Arm panic wipe" }

/** 0.6.96 (Sentinel 5iii): the 24 recovery words must never reach the keyboard's learning or suggestions. The IME window is
 *  not covered by FLAG_SECURE, so the field asks for no suggestions, no autocorrect and no personalized learning. */
object RecoveryIme {
    val KEYBOARD = androidx.compose.foundation.text.KeyboardOptions(autoCorrectEnabled = false, keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None, imeAction = androidx.compose.ui.text.input.ImeAction.Done)
    /** Pure: the EditorInfo bits added on top of what Compose sets. */
    fun imeOptions(base: Int) = base or android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
    fun inputType(base: Int) = base or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable fun RecoveryWordsInput(content: @Composable () -> Unit) =
    androidx.compose.ui.platform.InterceptPlatformTextInput(interceptor = { request, next ->
        next.startInputMethod(object : androidx.compose.ui.platform.PlatformTextInputMethodRequest {
            override fun createInputConnection(outAttributes: android.view.inputmethod.EditorInfo): android.view.inputmethod.InputConnection {
                val ic = request.createInputConnection(outAttributes)
                outAttributes.imeOptions = RecoveryIme.imeOptions(outAttributes.imeOptions); outAttributes.inputType = RecoveryIme.inputType(outAttributes.inputType)
                return ic } }) }, content = content)
