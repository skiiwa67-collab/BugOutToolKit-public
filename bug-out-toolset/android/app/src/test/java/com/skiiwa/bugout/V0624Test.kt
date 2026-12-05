package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/** 0.6.24: PhotoShare hardening (tinkabot f14d43c) + our holdAllPhotosWithPeople. */
class V0624Test {
    private val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
    private val at = LatLon(32.78, -96.80)
    private fun fake(r: List<IntArray>?) = object : FaceDetector { override fun faces(jpeg: ByteArray) = r }
    private val blur = object : FaceBlurrer { override fun blur(jpeg: ByteArray, faces: List<IntArray>) = jpeg + byteArrayOf(1) }
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Before fun up() { PhotoShare.consentShown = true; PhotoShare.shareDefaultOn = true; PhotoShare.holdAllPhotosWithPeople = false
        PhotoShare.autoShareWhenNoFaces = false; PhotoShare.allowUnblurredShareTopLevel = false; PhotoShare.useFaceDetectionSetting = true
        PhotoShare.syncTrustLevel(null); PhotoShare.setTrustLevelVerifiedForTests(false); FaceDetectorHealth.onAppStart(); FaceDetectionLevels.reset() }
    @After fun down() { PhotoShare.holdAllPhotosWithPeople = true; PhotoShare.autoShareWhenNoFaces = false; PhotoShare.allowUnblurredShareTopLevel = false
        PhotoShare.useFaceDetectionSetting = null; PhotoShare.setTrustLevelVerifiedForTests(false); FaceDetectorHealth.onAppStart() }

    @Test fun health_loadFailureHoldsAndOneTimeNotice() { FaceDetectorHealth.onAppStart()
        val d = FaceDetectorHealth.load { error("boom") }; assertTrue(FaceDetectorHealth.unavailable); assertSame(FaceDetector.Missing, d)
        assertEquals(FaceDetectorHealth.UNAVAILABLE_NOTICE, FaceDetectorHealth.takeNotice()); assertNull(FaceDetectorHealth.takeNotice())
        PhotoShare.detector = d; assertEquals(PhotoState.HELD, PhotoShare.prepare("a", jpg, at, false).state)
        FaceDetectorHealth.onAppStart(); assertFalse(FaceDetectorHealth.unavailable) }
    @Test fun noFaces_asksByDefault() { val p = PhotoShare.prepare("a", jpg, at, false, fake(emptyList()))
        assertEquals(PhotoState.ASK, p.state); assertEquals(PhotoShare.NO_FACES_ASK, p.note); assertFalse(PhotoShare.canSend(p))
        assertEquals(PhotoState.READY, PhotoShare.answerNoFaces(p, true, at).state); assertEquals(PhotoState.HELD, PhotoShare.answerNoFaces(p, false, at).state) }
    @Test fun noFaces_autoShareOn() { PhotoShare.autoShareWhenNoFaces = true
        assertEquals(PhotoState.READY, PhotoShare.prepare("a", jpg, at, false, fake(emptyList())).state) }
    @Test fun holdAllPhotosWithPeople_overridesBlurAndUnblurred() { PhotoShare.holdAllPhotosWithPeople = true
        assertEquals(PhotoState.HELD, PhotoShare.prepare("a", jpg, at, false, fake(listOf(intArrayOf(0,0,1,1))), blur).state)
        PhotoShare.syncTrustLevel(AuthLevel.FEMA); PhotoShare.setTrustLevelVerifiedForTests(true); PhotoShare.allowUnblurredShareTopLevel = true
        assertEquals(PhotoState.HELD, PhotoShare.prepare("a", jpg, at, false, fake(listOf(intArrayOf(0,0,1,1)))).state)
        assertEquals(PhotoState.HELD, PhotoShare.answerUnblurred(SharedPhoto("x", PhotoState.ASK_UNBLURRED, 1, note = PhotoShare.UNBLURRED_CONFIRM), true, at).state) }
    @Test fun unblurred_lockedWithoutVerifiedLevel() { PhotoShare.syncTrustLevel(AuthLevel.FEMA); assertFalse(PhotoShare.unblurredShareAvailable)
        PhotoShare.allowUnblurredShareTopLevel = true; assertFalse(PhotoShare.unblurredShareEffective)
        PhotoShare.setTrustLevelVerifiedForTests(true); assertTrue(PhotoShare.unblurredShareEffective)
        val ask = PhotoShare.prepare("a", jpg, at, false, fake(listOf(intArrayOf(0,0,1,1)))); assertEquals(PhotoState.ASK_UNBLURRED, ask.state)
        PhotoShare.setTrustLevelVerifiedForTests(false)   // level re-check at confirm
        assertEquals(PhotoState.HELD, PhotoShare.answerUnblurred(ask, true, at).state) }
    @Test fun unblurred_hiddenBelowLevel4() { PhotoShare.syncTrustLevel(AuthLevel.LOCAL); PhotoShare.setTrustLevelVerifiedForTests(true)
        assertFalse(PhotoShare.unblurredShareAvailable); assertTrue(FaceDetectionLevels.prominent(PhotoShare.trustLevel))
        PhotoShare.syncTrustLevel(AuthLevel.FEMA); assertFalse(FaceDetectionLevels.prominent(PhotoShare.trustLevel)) }
    @Test fun faceDetectionDefaultByLevelAllOn() = (0..5).forEach { assertTrue(FaceDetectionLevels.defaultFor(it)) }
    @Test fun faceDetectionOffHolds() { PhotoShare.useFaceDetection = false
        assertEquals(PhotoState.HELD, PhotoShare.prepare("a", jpg, at, false, fake(emptyList())).state) }
    @Test fun trustLevelVerifiedStaysFalseByDefault() { PhotoShare.syncTrustLevel(AuthLevel.NATIONAL_GUARD); assertFalse(PhotoShare.trustLevelVerified)
        assertTrue(src("PhotoShare.kt").contains("no reliable self-verification")) }
    @Test fun settingsAndPrivacyNote() { val m = src("MainActivity.kt"); assertTrue(m.contains("PhotoShareSettings(top = true)")); assertTrue(m.contains("PhotoShareSettings(top = false)")); assertTrue(m.contains("FaceDetectorHealth.takeNotice"))
        assertTrue(m.contains("PhotoState.ASK")); assertTrue(PhotoShare.PRIVACY_NOTE.contains("Auto-share when no faces")); assertTrue(PhotoShare.PRIVACY_NOTE.contains("Allow unblurred share"))
        assertTrue(src("PhotoShare.kt").contains("fun PhotoShareSettings")) }
    @Test fun versionOnScreen() = assertTrue(src("MainActivity.kt").contains("Declutter.version(") || src("MainActivity.kt").contains("VERSION_NAME"))
}
