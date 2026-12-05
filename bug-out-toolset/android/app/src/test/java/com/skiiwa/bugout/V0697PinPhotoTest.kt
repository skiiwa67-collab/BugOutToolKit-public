package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 F60c (gate e6e P-C7, P-C6 (2)): app-private, full-EXIF, never shared, never in Places. */
class V0697PinPhotoTest {
    private fun root(p: String) = File(listOf("src/$p", "app/src/$p").first { File(it).exists() })
    private fun src(n: String) = File(root("main/java/com/skiiwa/bugout"), n).readText()
    private fun mains() = root("main/java").walkTopDown().filter { it.extension == "kt" }.toList()

    @Test fun appPrivateFilesDir() { val s = src("PinPhotos.kt"); assertTrue(s.contains("c.filesDir, DIR")); assertEquals("pin_photos", PinPhotos.DIR)
        assertFalse(s.contains("getExternal")); assertFalse(s.contains("MediaStore")) }
    @Test fun exifNeverStripped() { mains().forEach { assertFalse(it.name, it.readText().contains("ExifInterface")) }
        val s = src("PinPhotos.kt"); assertTrue(s.contains("i.copyTo(o)")) }
    @Test fun notUnderSharePaths() { root("main/res/xml").listFiles()!!.forEach { val x = it.readText(); assertFalse(it.name, x.contains("pin_photos") || x.contains("path=\"pin")) }
        val v = File(root("main/res/xml"), "vault_share_paths.xml").readText(); assertTrue(v.contains("vshare/")); assertTrue(v.contains("vault_tmp/")) }
    @Test fun neverInPayloads() { mains().filter { it.name != "PinPhotos.kt" && it.name != "PinEdit.kt" && it.name != "MapView.kt" && it.name != "MainActivity.kt" && it.name != "PinFlyout.kt" && it.name != "PlacesList123.kt" }   // vc123: list thumbnails (local UI only; never shared)
            .forEach { val t = it.readText(); assertFalse(it.name, t.contains("PinPhotos") || t.contains("pin_photos")) } }
    @Test fun allowBackupFalse() { assertTrue(File(root("main"), "AndroidManifest.xml").readText().contains("android:allowBackup=\"false\"")) }
    @Test fun photoOutsidePlaces() { assertFalse(src("Places.kt").contains("photo")); assertFalse(src("PinPhotos.kt").contains("Places.save")) }
    @Test fun cameraNeedsNoSharedUri() { val s = src("PinEdit.kt"); assertTrue(s.contains("TakePicturePreview()")); assertFalse(s.contains("TakePicture()")) }
    @Test fun fileNameSafe() { val n = PinPhotos.fileName(PinNotes.idOf(LatLon(32.7767, -96.797))); assertEquals("pin_32.776700_-96.797000.jpg", n); assertFalse(n.contains("/")) }
    @Test fun sampleKeepsThumbSmall() { assertEquals(1, PinPhotos.sample(200, 200, 256)); assertEquals(8, PinPhotos.sample(4000, 3000, 256)) }
    @Test fun buttons48dp() { val s = src("PinEdit.kt"); assertTrue(s.contains("heightIn(min = 48.dp).testTag(\"pin:camera\")")); assertTrue(s.contains("heightIn(min = 48.dp).testTag(\"pin:gallery\")")) }
    @Test fun listEditUnchanged() { assertTrue(src("MainActivity.kt").contains("PinEditSheet(ep, subOf(ep.at), { n, note -> saved = PinEdit.apply(saved, ep, n, note); Places.save(ctx, saved); editPin = null }, { editPin = null }) }")) }
}
