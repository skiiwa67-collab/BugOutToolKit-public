package com.skiiwa.bugout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

/*
 * 0.6.15 A9 (Perseus spec): photo sharing pipeline LOGIC. Sharing is ON by default after a one-time consent screen.
 * Never sends an unblurred photo: if face detection is unavailable or errors, the photo is HELD.
 * tinkabot/photoshare-faces: [PhotoShare.detector] = [TimedFaceDetector] around [MlKitFaceDetector] (bundled on-device model,
 * set in MainActivity). No faces -> READY; faces -> blur path (FaceBlurrer still Missing, so HELD); error/timeout/missing -> HELD.
 * Plate blur = Perseus Q4 (open).
 */
/** ASK = zero faces found, waiting on the user ("No faces found, share as-is?"); default answer is Hold. Not sendable. */
/** ASK_UNBLURRED = faces found, not blurred, verified level 4-5 with allowUnblurredShareTopLevel ON: user must confirm this share. */
enum class PhotoState { HELD, READY, SENT, OFF, ASK, ASK_UNBLURRED }
data class SharedPhoto(val id: String, val state: PhotoState, val faceCount: Int = 0, val cell: LatLon? = null, val note: String? = null, val exifStripped: Boolean = false, val blurred: Boolean = false)

/** 0.6.20: blurs face boxes; null = could not blur. No implementation is wired yet (ML Kit pending), so faces => HELD. */
interface FaceBlurrer { fun blur(jpeg: ByteArray, faces: List<IntArray>): ByteArray?
    object Missing : FaceBlurrer { override fun blur(jpeg: ByteArray, faces: List<IntArray>): ByteArray? = null } }
interface FaceDetector { /** Face boxes, or null when the detector is missing/failed. */ fun faces(jpeg: ByteArray): List<IntArray>?
    object Missing : FaceDetector { override fun faces(jpeg: ByteArray): List<IntArray>? = null } }

/** Fail-safe wrapper: any exception, a null, or no answer within [timeoutMs] -> null (= HELD). Runs [inner] on a worker thread. */
class TimedFaceDetector(private val inner: FaceDetector, private val timeoutMs: Long = DEFAULT_TIMEOUT_MS) : FaceDetector {
    companion object { var DEFAULT_TIMEOUT_MS = 3_000L; set(v) { field = v; Tunables.warnRange("faceDetectTimeoutMs", v.toDouble(), 500.0, 15_000.0) }
        private val pool = java.util.concurrent.Executors.newCachedThreadPool { r -> Thread(r, "face-detect").apply { isDaemon = true } } }
    override fun faces(jpeg: ByteArray): List<IntArray>? {
        val f = pool.submit(java.util.concurrent.Callable { inner.faces(jpeg) })
        return try { f.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (t: Throwable) { f.cancel(true); null } } }

/**
 * Session health of the on-device detector (Chris 9:22, fresh never-activated phone). [load] builds the detector and catches
 * Throwable (UnsatisfiedLinkError, NoClassDefFoundError, unsupported ABI, OutOfMemoryError, GMS missing...). On failure the
 * detector is UNAVAILABLE for this session only, a one-time notice is queued, and the user's useFaceDetection setting is NOT
 * changed. [onAppStart] clears the session flag so the next app start retries.
 */
object FaceDetectorHealth {
    const val UNAVAILABLE_NOTICE = "Face detection unavailable on this phone, photos with people will be held"
    @Volatile var unavailable = false; private set
    @Volatile var lastError: String? = null; private set
    private var noticeShown = false
    fun onAppStart() { unavailable = false; lastError = null; noticeShown = false }
    /** Returns the detector, or [FaceDetector.Missing] (= every photo HELD) if it can't load. Never throws. */
    fun load(factory: () -> FaceDetector): FaceDetector = try { factory().also { unavailable = false } }
        catch (t: Throwable) { markUnavailable(t); FaceDetector.Missing }
    fun markUnavailable(t: Throwable) { unavailable = true; lastError = t.javaClass.simpleName }
    /** The notice to show now, once per session; null afterwards or when healthy. */
    fun takeNotice(): String? = if (unavailable && !noticeShown) { noticeShown = true; UNAVAILABLE_NOTICE } else null
}

/**
 * Chris 9:23: face-detection default by trust level 0-5 (tunable table). Every level defaults ON. Levels <= [prominentMaxLevel]
 * show the toggle prominently; higher levels show it lower down. Detection OFF at any level means hold every photo.
 * The only unblurred path is PhotoShare.allowUnblurredShareTopLevel (verified 4-5, per-share confirm; Chris BLUR-1 B).
 */
object FaceDetectionLevels {
    var faceDetectionDefaultByLevel: Map<Int, Boolean> = DEFAULTS
    var prominentMaxLevel = 3
    val DEFAULTS get() = (0..5).associateWith { true }
    fun defaultFor(level: Int) = faceDetectionDefaultByLevel[level.coerceIn(0, 5)] ?: true
    fun prominent(level: Int) = level <= prominentMaxLevel
    fun reset() { faceDetectionDefaultByLevel = DEFAULTS; prominentMaxLevel = 3 }
}

object PhotoShare {
    var shareDefaultOn = LaneFeed.photosDefaultOn
    var consentShown = false
    /** 0.6.23 Settings (Chris 9:21 CT), default ON: any photo with detected faces is held, even if blurred. */
    var holdAllPhotosWithPeople = true
    const val NO_DETECTION_NOTE = "Held: face detection is off"   // 0.6.23 name kept; same text as DETECTION_OFF_NOTE
    const val PEOPLE_HELD_NOTE = "Held: photo shows people (Settings: hold all photos with people)"
    /** Live detector (MainActivity sets the ML Kit one). Tests pass a fake through [prepare]. */
    @Volatile var detector: FaceDetector = FaceDetector.Missing
    /** Reporter trust level 0-5. Out-of-range values collapse to 0. Only a VERIFIED level can unlock the unblurred share. */
    var trustLevel = 0; set(v) { field = if (v in 0..5) v else 0 }
    /** Set only by the trust/auth layer that actually verified the level (never from user input, prefs or a report).
     *  0.6.24: there is no reliable self-verification in AuthLevel yet, so this stays false and the unblurred path stays locked. */
    var trustLevelVerified = false
        internal set   // module-only; no UI/prefs writer
    /** Maps the user's AuthLevel onto the 0-5 photo trust scale. Does NOT set [trustLevelVerified] (no reliable verifier yet). */
    fun syncTrustLevel(level: AuthLevel?) { trustLevel = level?.level ?: 0 }
    /** Only a real auth verifier may call this. Until one exists, leave it false. */
    fun setTrustLevelVerifiedForTests(v: Boolean) { trustLevelVerified = v }
    /** Chris BLUR-1 (9:25, option B). Default OFF = always blur or hold. Hidden and ignored at levels 0-3. */
    var allowUnblurredShareTopLevel = false
    val unblurredShareAvailable get() = trustLevelVerified && trustLevel in 4..5
    val unblurredShareEffective get() = allowUnblurredShareTopLevel && unblurredShareAvailable
    const val UNBLURRED_CONFIRM = "Faces not blurred. Share this photo unblurred?"
    /** User's choice; null = follow FaceDetectionLevels default for [trustLevel]. OFF = hold every photo (old safe path). */
    var useFaceDetectionSetting: Boolean? = null
    /** 0.6.24: Settings toggle; set = the user's explicit choice (OFF = skip ML Kit, hold every photo that may show people). */
    var useFaceDetection: Boolean get() = useFaceDetectionSetting ?: FaceDetectionLevels.defaultFor(trustLevel)
        set(v) { useFaceDetectionSetting = v }
    /** Chris 9:22: zero faces found -> ask the user (default Hold). ON = share zero-face photos without asking. Default OFF. */
    var autoShareWhenNoFaces = false
    const val NO_FACES_ASK = "No faces found, share as-is?"
    const val DETECTION_OFF_NOTE = "Held: face detection is off"
    const val FACES_NOT_BLURRED = "Held: faces found but not blurred"
    /** 0.6.20 (Perseus #6): consent persisted. */
    fun load(c: android.content.Context) { val p = c.getSharedPreferences("photos", 0)
        consentShown = p.getBoolean("consentShown", false); shareDefaultOn = p.getBoolean("shareOn", LaneFeed.photosDefaultOn)
        useFaceDetectionSetting = if (p.contains("useFaceDetection")) p.getBoolean("useFaceDetection", true) else null
        autoShareWhenNoFaces = p.getBoolean("autoShareWhenNoFaces", false)
        allowUnblurredShareTopLevel = p.getBoolean("allowUnblurredShareTopLevel", false)
        holdAllPhotosWithPeople = p.getBoolean("holdPeople", true) }
    fun save(c: android.content.Context) { c.getSharedPreferences("photos", 0).edit().putBoolean("consentShown", consentShown).putBoolean("shareOn", shareDefaultOn)
        .putBoolean("autoShareWhenNoFaces", autoShareWhenNoFaces).putBoolean("allowUnblurredShareTopLevel", allowUnblurredShareTopLevel).putBoolean("holdPeople", holdAllPhotosWithPeople).apply { useFaceDetectionSetting?.let { putBoolean("useFaceDetection", it) } }.apply() }
    const val HELD_NOTE = "Held: can't blur faces on this phone"
    fun declineConsent() { consentShown = true; shareDefaultOn = false }
    fun acceptConsent() { consentShown = true }
    /** One photo through the pipeline. perPhotoOff = the "Don't share this one" switch. */
    fun prepare(id: String, jpeg: ByteArray, at: LatLon?, perPhotoOff: Boolean, det: FaceDetector = detector,
                blurrer: FaceBlurrer = FaceBlurrer.Missing): SharedPhoto {
        if (!consentShown || !shareDefaultOn || perPhotoOff) return SharedPhoto(id, PhotoState.OFF)
        val clean = stripExif(jpeg)
        if (!useFaceDetection) return SharedPhoto(id, PhotoState.HELD, note = DETECTION_OFF_NOTE, exifStripped = true)
        if (FaceDetectorHealth.unavailable) return SharedPhoto(id, PhotoState.HELD, note = HELD_NOTE, exifStripped = true)
        val faces = (try { det.faces(clean) } catch (t: Throwable) { null }) ?: return SharedPhoto(id, PhotoState.HELD, note = HELD_NOTE, exifStripped = true)
        // 0.6.20 (Perseus #2): any photo with faces is HELD unless it was actually blurred.
        // 0.6.23/0.6.24 extra safety switch (default ON): any photo with people is held, regardless of blur or level.
        if (faces.isNotEmpty() && holdAllPhotosWithPeople) return SharedPhoto(id, PhotoState.HELD, faces.size, note = PEOPLE_HELD_NOTE, exifStripped = true)
        if (faces.isNotEmpty()) { val b = try { blurrer.blur(clean, faces) } catch (t: Throwable) { null }
            if (b == null || b.contentEquals(clean)) return if (unblurredShareEffective)
                SharedPhoto(id, PhotoState.ASK_UNBLURRED, faces.size, note = UNBLURRED_CONFIRM, exifStripped = true)
                else SharedPhoto(id, PhotoState.HELD, faces.size, note = FACES_NOT_BLURRED, exifStripped = true)
            return SharedPhoto(id, PhotoState.READY, faces.size, at?.let { LaneFeed.blurCell(it) }, note = "faces blurred", exifStripped = true, blurred = true) }
        if (!autoShareWhenNoFaces) return SharedPhoto(id, PhotoState.ASK, 0, note = NO_FACES_ASK, exifStripped = true)
        return SharedPhoto(id, PhotoState.READY, 0, at?.let { LaneFeed.blurCell(it) }, exifStripped = true) }
    /** User answered the zero-face prompt. Only an ASK photo can become READY; anything else is returned unchanged. */
    fun answerNoFaces(p: SharedPhoto, share: Boolean, at: LatLon?): SharedPhoto = if (p.state != PhotoState.ASK) p
        else if (share) p.copy(state = PhotoState.READY, cell = at?.let { LaneFeed.blurCell(it) }, note = null)
        else p.copy(state = PhotoState.HELD, note = "Held by you")
    /** Per-share confirmation for ASK_UNBLURRED. Re-checks the level gate at confirm time; otherwise HELD. */
    fun answerUnblurred(p: SharedPhoto, share: Boolean, at: LatLon?): SharedPhoto = if (p.state != PhotoState.ASK_UNBLURRED) p
        else if (share && unblurredShareEffective && !holdAllPhotosWithPeople) p.copy(state = PhotoState.READY, cell = at?.let { LaneFeed.blurCell(it) }, note = "shared unblurred (you confirmed)")
        else p.copy(state = PhotoState.HELD, note = FACES_NOT_BLURRED)
    fun canSend(p: SharedPhoto) = p.state == PhotoState.READY
    /** 0.6.23: the only entry point for UI code: runs [prepare] (ML Kit is blocking) on Dispatchers.IO, never the main thread. */
    suspend fun prepareAsync(id: String, jpeg: ByteArray, at: LatLon?, perPhotoOff: Boolean): SharedPhoto =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { prepare(id, jpeg, at, perPhotoOff) }
    const val PRIVACY_NOTE = "Photos: faces are found ON THIS PHONE with Google ML Kit's bundled face model (no network download). " +
        "Photos never leave the phone for detection. Location is snapped to a grid and EXIF is removed before sharing. " +
        "'Use face detection' OFF skips ML Kit and holds every photo that may show people. " +
        "'Hold all photos with people' ON holds any photo where faces are found, even after blurring. " +
        "'Auto-share when no faces' OFF asks you each time (default Hold). " +
        "'Allow unblurred share' (verified level 4-5 only) asks for confirmation on each share. Google ML Kit Terms apply."
    /** Remove APP1 (EXIF/XMP) segments from a JPEG; everything else is copied unchanged. */
    fun stripExif(j: ByteArray): ByteArray {
        if (j.size < 4 || j[0] != 0xFF.toByte() || j[1] != 0xD8.toByte()) return j
        val out = java.io.ByteArrayOutputStream(); out.write(j, 0, 2); var i = 2
        while (i + 4 <= j.size && j[i] == 0xFF.toByte()) { val m = j[i + 1].toInt() and 0xFF
            if (m == 0xDA) break
            val len = ((j[i + 2].toInt() and 0xFF) shl 8) or (j[i + 3].toInt() and 0xFF)
            if (m != 0xE1) out.write(j, i, 2 + len); i += 2 + len }
        out.write(j, i, j.size - i); return out.toByteArray() }
}


/** 0.6.24: the photo waiting on a Hold/Share or unblurred confirmation. UI reads this; [answerPending] resolves it. */
object PhotoPrompt {
    @Volatile var pending: SharedPhoto? = null
    @Volatile var at: LatLon? = null
    @Volatile var onDone: ((SharedPhoto) -> Unit)? = null
}
var PhotoShare.pendingPrompt: SharedPhoto?
    get() = PhotoPrompt.pending
    set(v) { PhotoPrompt.pending = v }
fun PhotoShare.answerPending(share: Boolean) {
    val p = PhotoPrompt.pending ?: return; PhotoPrompt.pending = null
    val out = when (p.state) {
        PhotoState.ASK -> answerNoFaces(p, share, PhotoPrompt.at)
        PhotoState.ASK_UNBLURRED -> answerUnblurred(p, share, PhotoPrompt.at)
        else -> p }
    PhotoPrompt.onDone?.invoke(out); PhotoPrompt.onDone = null }

/** 0.6.24 Settings: face-detection controls. Prominent at trust levels 0-3; lower on the screen at 4-5. Unblurred option hidden below 4. */
@androidx.compose.runtime.Composable
fun PhotoShareSettings(top: Boolean) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var tick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    fun ch(f: () -> Unit) { f(); PhotoShare.save(ctx); tick++ }
    tick
    val prominent = FaceDetectionLevels.prominent(PhotoShare.trustLevel)
    if (prominent != top) return   // levels 0-3: top of Settings; 4-5: lower down
    @androidx.compose.runtime.Composable fun Chk(label: String, v: Boolean, set: (Boolean) -> Unit) =
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(v, { ch { set(it) } }); androidx.compose.material3.Text(label, color = Fg, fontSize = 16.sp) }
    @androidx.compose.runtime.Composable fun Block() {
        androidx.compose.material3.Text("Photos", color = Fg, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = if (prominent) 16.sp else 13.sp)
        Chk("Use face detection (on-device ML Kit)", PhotoShare.useFaceDetection) { PhotoShare.useFaceDetection = it }
        Chk("Hold all photos with people", PhotoShare.holdAllPhotosWithPeople) { PhotoShare.holdAllPhotosWithPeople = it }
        Chk("Auto-share when no faces found", PhotoShare.autoShareWhenNoFaces) { PhotoShare.autoShareWhenNoFaces = it }
        if (PhotoShare.unblurredShareAvailable) Chk("Allow unblurred share (level ${PhotoShare.trustLevel}, asks every time)", PhotoShare.allowUnblurredShareTopLevel) { PhotoShare.allowUnblurredShareTopLevel = it }
        else if (PhotoShare.trustLevel >= 4) androidx.compose.material3.Text("Unblurred share locked: your level is not verified", color = Color(0xFFFFB300), fontSize = 16.sp)
        androidx.compose.material3.Text(PhotoShare.PRIVACY_NOTE, color = Color(0xFFFFE082), fontSize = 16.sp) }
    // At levels 0-3 the block is shown where PhotoShareSettings() is called (near the top of Settings). At 4-5 it's the same call site but smaller.
    Block()
}
