package com.skiiwa.bugout

import android.graphics.BitmapFactory
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

/**
 * ML Kit on-device face detection (com.google.mlkit:face-detection, bundled model: no network, no Play services model download).
 * Returns face boxes [left, top, right, bottom] in decoded-bitmap pixels, or null on any failure (caller HOLDS the photo).
 * Blocking: call off the main thread, wrapped in [TimedFaceDetector]. ACCURATE mode + minFaceSize 0.05 to favour recall
 * (a missed face is the unsafe error; a false positive only holds the photo).
 */
class MlKitFaceDetector : FaceDetector {
    private val client: com.google.mlkit.vision.face.FaceDetector by lazy { FaceDetection.getClient(FaceDetectorOptions.Builder()
        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).setMinFaceSize(0.05f).build()) }
    /** Eager init so link/ABI/OOM failures surface in FaceDetectorHealth.load, not on the first photo. */
    init { client }
    override fun faces(jpeg: ByteArray): List<IntArray>? = try {
        val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return null
        val res = Tasks.await(client.process(InputImage.fromBitmap(bmp, 0)))
        res.map { f -> f.boundingBox.let { intArrayOf(it.left, it.top, it.right, it.bottom) } }
    } catch (t: Throwable) { if (t is LinkageError || t is OutOfMemoryError) FaceDetectorHealth.markUnavailable(t); null }
}
