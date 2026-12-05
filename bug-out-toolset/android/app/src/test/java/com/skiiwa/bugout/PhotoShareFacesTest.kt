package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/** tinkabot/photoshare-faces: detector behind [FaceDetector]; JVM fakes only (ML Kit itself needs a device). */
class PhotoShareFacesTest {
    private val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
    private val at = LatLon(32.78, -96.80)
    private fun fake(r: List<IntArray>?) = object : FaceDetector { override fun faces(jpeg: ByteArray) = r }
    private val boom = object : FaceDetector { override fun faces(jpeg: ByteArray): List<IntArray>? = error("detector crashed") }
    private val slow = object : FaceDetector { override fun faces(jpeg: ByteArray): List<IntArray>? { Thread.sleep(5_000); return emptyList() } }
    private val blurOk = object : FaceBlurrer { override fun blur(jpeg: ByteArray, faces: List<IntArray>) = jpeg + byteArrayOf(1) }
    @Before fun up() { PhotoShare.holdAllPhotosWithPeople = false /* 0.6.23: blur-path tests */; PhotoShare.consentShown = true; PhotoShare.shareDefaultOn = true; PhotoShare.detector = FaceDetector.Missing; PhotoShare.autoShareWhenNoFaces = true; FaceDetectorHealth.onAppStart() }
    @After fun down() { PhotoShare.holdAllPhotosWithPeople = true; PhotoShare.detector = FaceDetector.Missing; PhotoShare.autoShareWhenNoFaces = false; Tunables.reset() }

    @Test fun noFaces_isShareable() { val p = PhotoShare.prepare("a", jpg, at, false, fake(emptyList()))
        assertEquals(PhotoState.READY, p.state); assertEquals(0, p.faceCount); assertTrue(PhotoShare.canSend(p)) }
    @Test fun faces_noBlurrer_isHeld() { val p = PhotoShare.prepare("b", jpg, at, false, fake(listOf(intArrayOf(0, 0, 10, 10))))
        assertEquals(PhotoState.HELD, p.state); assertEquals(PhotoShare.FACES_NOT_BLURRED, p.note); assertFalse(PhotoShare.canSend(p)) }
    @Test fun faces_withBlurrer_goesBlurPath() { val p = PhotoShare.prepare("c", jpg, at, false, fake(listOf(intArrayOf(0, 0, 10, 10))), blurOk)
        assertEquals(PhotoState.READY, p.state); assertTrue(p.blurred) }
    @Test fun detectorNull_isHeld() = assertEquals(PhotoState.HELD, PhotoShare.prepare("d", jpg, at, false, fake(null)).state)
    @Test fun detectorThrows_isHeld() = assertEquals(PhotoShare.HELD_NOTE, PhotoShare.prepare("e", jpg, at, false, boom).note)
    @Test fun timedWrapper_errorIsNull() = assertNull(TimedFaceDetector(boom, 500).faces(jpg))
    // 0.6.34 (tinkabot cleanup): the slow-detector -> HELD timeout case lives in PhotoShareHardeningDrillTest.D_timeout_held
    // (that drill now also asserts the 3 s wall-clock bound that used to be checked here).
    @Test fun timedWrapper_passesResult() { assertEquals(0, TimedFaceDetector(fake(emptyList()), 1_000).faces(jpg)!!.size)
        assertEquals(1, TimedFaceDetector(fake(listOf(intArrayOf(1, 2, 3, 4))), 1_000).faces(jpg)!!.size) }
    @Test fun timeoutIsSettingWarnsNotClamps() { TimedFaceDetector.DEFAULT_TIMEOUT_MS = 60_000; assertEquals(60_000L, TimedFaceDetector.DEFAULT_TIMEOUT_MS)
        assertNotNull(Tunables.warnings["faceDetectTimeoutMs"]); TimedFaceDetector.DEFAULT_TIMEOUT_MS = 3_000 }
    @Test fun defaultDetectorIsLiveField() { PhotoShare.detector = fake(emptyList()); assertEquals(PhotoState.READY, PhotoShare.prepare("g", jpg, at, false).state)
        PhotoShare.detector = FaceDetector.Missing; assertEquals(PhotoState.HELD, PhotoShare.prepare("h", jpg, at, false).state) }
    @Test fun offStillWins() = assertEquals(PhotoState.OFF, PhotoShare.prepare("i", jpg, at, true, fake(emptyList())).state)
    @Test fun wiring_mainActivityUsesTimedMlKit() = assertTrue(File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText().contains("FaceDetectorHealth.load { TimedFaceDetector(MlKitFaceDetector()) }"))
    @Test fun bundledModelNotPlayServices() { val g = File("build.gradle.kts").readText()
        assertTrue(g.contains("com.google.mlkit:face-detection:")); assertFalse(g.contains("play-services-mlkit-face-detection")) }
}
