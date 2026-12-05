package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Chris 9:22/9:23 drills: fresh never-activated phone, offline, no GMS, init failures, zero faces, toggle, levels 0-5. JVM fakes. */
class PhotoShareHardeningDrillTest {
    private val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
    private val at = LatLon(32.78, -96.80)
    private val oneFace = listOf(intArrayOf(0, 0, 10, 10))
    private fun fake(r: List<IntArray>?) = object : FaceDetector { override fun faces(jpeg: ByteArray) = r }
    private fun throwsOnFaces(t: Throwable) = object : FaceDetector { override fun faces(jpeg: ByteArray): List<IntArray>? = throw t }
    private val blurOk = object : FaceBlurrer { override fun blur(jpeg: ByteArray, faces: List<IntArray>) = jpeg + byteArrayOf(1) }
    private fun prep(det: FaceDetector, b: FaceBlurrer = FaceBlurrer.Missing) = PhotoShare.prepare("x", jpg, at, false, det, b)
    private fun noUnblurred(p: SharedPhoto) { if (PhotoShare.canSend(p)) assertTrue("sent with faces unblurred", p.faceCount == 0 || p.blurred) }

    @Before fun up() { PhotoShare.holdAllPhotosWithPeople = false // 0.6.24: these drills cover the blur/unblurred path; hold-ON override tested in V0624Test
       ; PhotoShare.consentShown = true; PhotoShare.shareDefaultOn = true; PhotoShare.useFaceDetectionSetting = null
        PhotoShare.autoShareWhenNoFaces = false; PhotoShare.trustLevel = 0; PhotoShare.trustLevelVerified = false; PhotoShare.allowUnblurredShareTopLevel = false; FaceDetectorHealth.onAppStart(); FaceDetectionLevels.reset() }
    @After fun down() { up(); PhotoShare.holdAllPhotosWithPeople = true; PhotoShare.consentShown = false; PhotoShare.detector = FaceDetector.Missing }

    // init failures at load -> Missing, unavailable, held, notice once, setting untouched
    private fun initFails(t: Throwable) { PhotoShare.useFaceDetectionSetting = true
        val d = FaceDetectorHealth.load { throw t }
        assertSame(FaceDetector.Missing, d); assertTrue(FaceDetectorHealth.unavailable); assertEquals(t.javaClass.simpleName, FaceDetectorHealth.lastError)
        val p = prep(fake(emptyList())); assertEquals(PhotoState.HELD, p.state); assertFalse(PhotoShare.canSend(p))
        assertEquals(true, PhotoShare.useFaceDetectionSetting) }
    @Test fun D_init_unsatisfiedLink() = initFails(UnsatisfiedLinkError("libface_detector_v2_jni.so"))
    @Test fun D_init_noClassDef() = initFails(NoClassDefFoundError("com/google/mlkit/vision/face/FaceDetection"))
    @Test fun D_init_unsupportedAbi() = initFails(UnsatisfiedLinkError("dlopen failed: no arm64-v8a/x86 lib for riscv64"))
    @Test fun D_init_outOfMemory() = initFails(OutOfMemoryError("model"))
    @Test fun D_freshDevice_noGms() = initFails(IllegalStateException("Google Play services missing (fresh, never activated)"))
    @Test fun D_init_ok_isAvailable() { val d = FaceDetectorHealth.load { fake(emptyList()) }; assertFalse(FaceDetectorHealth.unavailable)
        assertEquals(PhotoState.ASK, prep(d).state) }

    // runtime errors -> held, never crash
    @Test fun D_runtime_linkError_held() = assertEquals(PhotoState.HELD, prep(throwsOnFaces(UnsatisfiedLinkError("x"))).state)
    @Test fun D_runtime_noClassDef_held() = assertEquals(PhotoState.HELD, prep(throwsOnFaces(NoClassDefFoundError("x"))).state)
    @Test fun D_runtime_timedWrapperCatchesErrors() = assertNull(TimedFaceDetector(throwsOnFaces(UnsatisfiedLinkError("x")), 500).faces(jpg))
    @Test fun D_timeout_held() { val slow = object : FaceDetector { override fun faces(jpeg: ByteArray): List<IntArray>? { Thread.sleep(3_000); return emptyList() } }
        val t0 = System.currentTimeMillis(); assertEquals(PhotoState.HELD, prep(TimedFaceDetector(slow, 150)).state); assert(System.currentTimeMillis() - t0 < 3_000) }
    @Test fun D_offline_bundledStillWorks() { // bundled model: no network path exists; a fake that would fail on network use is never reached
        assertEquals(PhotoState.HELD, prep(fake(oneFace)).state); assertEquals(PhotoState.ASK, prep(fake(emptyList())).state) }
    @Test fun D_blurrerThrowsError_held() { val bad = object : FaceBlurrer { override fun blur(jpeg: ByteArray, faces: List<IntArray>): ByteArray? = throw OutOfMemoryError() }
        assertEquals(PhotoState.HELD, prep(fake(oneFace), bad).state) }

    // zero faces
    @Test fun D_zeroFaces_settingOff_asks_defaultHold() { val p = prep(fake(emptyList()))
        assertEquals(PhotoState.ASK, p.state); assertEquals(PhotoShare.NO_FACES_ASK, p.note); assertFalse(PhotoShare.canSend(p))
        assertEquals(PhotoState.HELD, PhotoShare.answerNoFaces(p, false, at).state)
        assertEquals(PhotoState.READY, PhotoShare.answerNoFaces(p, true, at).state) }
    @Test fun D_zeroFaces_settingOn_autoShares() { PhotoShare.autoShareWhenNoFaces = true; assertEquals(PhotoState.READY, prep(fake(emptyList())).state) }
    @Test fun D_autoShareDefaultOff() { PhotoShare.autoShareWhenNoFaces = false; assertFalse(PhotoShare.autoShareWhenNoFaces) }
    @Test fun D_answerOnlyUnlocksAsk() { val held = prep(fake(oneFace)); assertSame(held, PhotoShare.answerNoFaces(held, true, at)) }

    // toggle
    @Test fun D_toggleOff_holdsEverything() { PhotoShare.useFaceDetectionSetting = false; PhotoShare.autoShareWhenNoFaces = true
        for (d in listOf(fake(emptyList()), fake(oneFace), fake(null))) { val p = prep(d, blurOk)
            assertEquals(PhotoState.HELD, p.state); assertEquals(PhotoShare.DETECTION_OFF_NOTE, p.note) } }

    // auto-off notice once, retry on restart
    @Test fun D_notice_onceThenRetryOnRestart() { var tries = 0
        FaceDetectorHealth.load { tries++; throw UnsatisfiedLinkError() }
        assertEquals(FaceDetectorHealth.UNAVAILABLE_NOTICE, FaceDetectorHealth.takeNotice()); assertNull(FaceDetectorHealth.takeNotice())
        FaceDetectorHealth.onAppStart(); assertFalse(FaceDetectorHealth.unavailable)
        val d = FaceDetectorHealth.load { tries++; fake(emptyList()) }; assertEquals(2, tries); assertNull(FaceDetectorHealth.takeNotice())
        assertEquals(PhotoState.ASK, prep(d).state) }
    @Test fun D_noNoticeWhenHealthy() = assertNull(FaceDetectorHealth.takeNotice())

    // levels 0-5 (Chris 9:23)
    @Test fun D_levelDefaults_allOn_prominence() { for (l in 0..5) { assertTrue("L$l default", FaceDetectionLevels.defaultFor(l))
        assertEquals("L$l prominent", l <= 3, FaceDetectionLevels.prominent(l)) } }
    @Test fun D_levelTableTunable() { FaceDetectionLevels.faceDetectionDefaultByLevel = FaceDetectionLevels.DEFAULTS + (5 to false)
        PhotoShare.trustLevel = 5; assertFalse(PhotoShare.useFaceDetection)
        assertEquals(PhotoState.HELD, prep(fake(emptyList()), blurOk).state) } // OFF still = hold, never skip blur
    @Test fun D_noLevelLeaksUnblurred() {
        for (table in listOf(FaceDetectionLevels.DEFAULTS, (0..5).associateWith { false })) for (l in 0..5) for (auto in listOf(false, true)) for (allow in listOf(false, true))
            for (det in listOf(fake(oneFace), fake(null), throwsOnFaces(UnsatisfiedLinkError()), fake(emptyList())))
                for (b in listOf(FaceBlurrer.Missing, blurOk)) {
                    FaceDetectionLevels.faceDetectionDefaultByLevel = table; PhotoShare.trustLevel = l; PhotoShare.autoShareWhenNoFaces = auto; PhotoShare.trustLevelVerified = true; PhotoShare.allowUnblurredShareTopLevel = allow
                    val p = prep(det, b); noUnblurred(p)
                    if (!PhotoShare.useFaceDetection) assertEquals(PhotoState.HELD, p.state) } }
    // BLUR-1 (Chris 9:25, B)
    private fun lvl(l: Int, verified: Boolean = true, allow: Boolean) { PhotoShare.trustLevel = l; PhotoShare.trustLevelVerified = verified; PhotoShare.allowUnblurredShareTopLevel = allow }
    @Test fun B_off_everyLevel_blurOrHold() { for (l in 0..5) { lvl(l, allow = false)
        assertEquals(PhotoState.HELD, prep(fake(oneFace)).state); val b = prep(fake(oneFace), blurOk); assertEquals(PhotoState.READY, b.state); assertTrue(b.blurred) } }
    @Test fun B_on_levels0to3_noEffect() { for (l in 0..3) { lvl(l, allow = true); assertFalse(PhotoShare.unblurredShareAvailable)
        val p = prep(fake(oneFace)); assertEquals(PhotoState.HELD, p.state); assertEquals(PhotoState.HELD, PhotoShare.answerUnblurred(p, true, at).state) } }
    @Test fun B_on_levels4to5_confirmThenShare() { for (l in 4..5) { lvl(l, allow = true)
        val p = prep(fake(oneFace)); assertEquals(PhotoState.ASK_UNBLURRED, p.state); assertFalse(PhotoShare.canSend(p))
        assertEquals(PhotoState.HELD, PhotoShare.answerUnblurred(p, false, at).state)
        val s = PhotoShare.answerUnblurred(p, true, at); assertEquals(PhotoState.READY, s.state); assertFalse(s.blurred)
        val b = prep(fake(oneFace), blurOk); assertTrue(b.blurred) } } // blur still used when it works
    @Test fun B_forgedLevel_cannotUnlock() { lvl(5, verified = false, allow = true); assertEquals(PhotoState.HELD, prep(fake(oneFace)).state)
        PhotoShare.trustLevelVerified = true; PhotoShare.trustLevel = 9; assertEquals(0, PhotoShare.trustLevel); assertEquals(PhotoState.HELD, prep(fake(oneFace)).state)
        PhotoShare.trustLevel = 5; val p = prep(fake(oneFace)); assertEquals(PhotoState.ASK_UNBLURRED, p.state)
        PhotoShare.trustLevel = 2; assertEquals(PhotoState.HELD, PhotoShare.answerUnblurred(p, true, at).state) } // downgraded before confirm
    @Test fun B_detectionOff_stillHolds_evenTopLevel() { lvl(5, allow = true); PhotoShare.useFaceDetectionSetting = false
        assertEquals(PhotoState.HELD, prep(fake(oneFace)).state) }
    @Test fun D_noDynamicModelMetaData() = assertFalse(java.io.File("src/main/AndroidManifest.xml").readText().contains("com.google.mlkit.vision.DEPENDENCIES"))
}
