package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 F60e (gate e6e P-C9): the saved-places list ⋮ › ✎ Edit path is unchanged (same sheet, no photo slot, Places.save). */
class V0697PinListEditTest {
    private fun src(n: String) = File(listOf("src/main/java/com/skiiwa/bugout", "app/src/main/java/com/skiiwa/bugout").first { File(it).exists() }, n).readText()
    // vc123 (2/4): the row ⋮ moved to PlacesList123 (Da Vinci v1: Rename opens the same PinEditSheet via editPin)
    @Test fun listMenuStillHasEdit() { assertTrue(src("PlacesList123.kt").contains("\"Rename\" to { edit(p) }")); assertTrue(src("MainActivity.kt").contains("{ p -> confirmSet = Place(HomeWork.CLEAR_WORK, p.at) }, { editPin = it }")) }
    @Test fun listEditSavesPlacesUnchanged() { assertTrue(src("MainActivity.kt").contains("PinEditSheet(ep, subOf(ep.at), { n, note -> saved = PinEdit.apply(saved, ep, n, note); Places.save(ctx, saved); editPin = null }, { editPin = null }) }")) }
    @Test fun photoSlotDefaultsToNone() { assertTrue(src("PinEdit.kt").contains("onClose: () -> Unit, photo: PinEdit.Photo? = null) {")) }
    @Test fun limitsUnchanged() { assertEquals(60, PinEdit.NAME_MAX); assertEquals(1000, PinEdit.NOTE_MAX); assertEquals("Edit pin", PinEdit.TITLE) }
}
