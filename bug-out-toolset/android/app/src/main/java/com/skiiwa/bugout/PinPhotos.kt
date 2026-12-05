package com.skiiwa.bugout

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/**
 * 0.6.97 F60c (pin notes v1-b, gate e6e P-C7): one app-private photo per pin, in filesDir/pin_photos (not the gallery, not a shared-file path).
 * The copy is byte for byte, so it keeps its full EXIF, GPS included (v1 strips nothing; strip-on-share is PARKED). The gallery original is untouched.
 * Nothing sends it: not mesh, family, report or agency payloads. Keyed by pin point, outside Places (P-C6 (2)).
 */
object PinPhotos {
    const val DIR = "pin_photos"
    fun fileName(id: String) = "pin_" + id.replace(Regex("[^0-9.,-]"), "_").replace(',', '_') + ".jpg"
    fun file(c: Context, at: LatLon) = File(File(c.filesDir, DIR), fileName(PinNotes.key(c, at)))   // vc115 A: same snapped key as the name/note
    fun has(c: Context, at: LatLon) = file(c, at).isFile
    /** Gallery pick: stream copy, no re-encode (EXIF kept). */
    fun copy(c: Context, at: LatLon, uri: Uri): Boolean = runCatching { val f = file(c, at); f.parentFile?.mkdirs(); val tmp = File(f.parentFile, f.name + ".part")
        c.contentResolver.openInputStream(uri)!!.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }; tmp.renameTo(f) }.getOrDefault(false)
    /** Camera: TakePicturePreview hands back a bitmap, so the camera never needs a shared URI. */
    fun save(c: Context, at: LatLon, b: Bitmap): Boolean = runCatching { val f = file(c, at); f.parentFile?.mkdirs(); val tmp = File(f.parentFile, f.name + ".part")
        tmp.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }; tmp.renameTo(f) }.getOrDefault(false)
    fun sample(w: Int, h: Int, maxPx: Int): Int { var s = 1; while (w / (s * 2) >= maxPx || h / (s * 2) >= maxPx) s *= 2; return s }
    /** Decoded for display only (thumb in the flyout, full width in the full view). */
    fun load(c: Context, at: LatLon, maxPx: Int): Bitmap? = runCatching { val f = file(c, at); if (!f.isFile) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample(o.outWidth, o.outHeight, maxPx) }) }.getOrNull()
}
