package com.skiiwa.bugout

import android.content.Context
import android.content.Intent
import java.util.Locale

/**
 * vc126c item 1 (Places cycle v1 26b3bc74, Saxon gate 16e0aa84): per-row ⋮ actions and P-2 scroll-to-top.
 *  - Each history row's ⋮ holds Set as Home / Set as Work / Share location (plus the existing Directions, Address,
 *    Rename, Photo, Remove). P-3: Remove never applies to Home, Work or a My Pin (Cycle126.removable).
 *  - Share goes through the system share sheet only (ACTION_SEND chooser); nothing is sent in the background.
 *  - P-2: after a re-sort the list header is brought back into view, so the scroll sits at the top of the list.
 */
object PlaceMenu126 {
    const val SET_HOME = "Set as Home"; const val SET_WORK = "Set as Work"; const val SHARE = "Share location"; const val SEND = "Send"
    /** Order inside ⋮ for a history row (spec §14). */
    val ORDER = listOf("Directions", "Address", SET_HOME, SET_WORK, "Rename", SHARE, SEND, "Photo", "Remove")
    fun sorted(items: List<Pair<String, () -> Unit>>) = items.sortedBy { ORDER.indexOf(it.first).let { i -> if (i < 0) ORDER.size else i } }
    fun shareText(p: Place, addr: String?): String {
        val ll = String.format(Locale.US, "%.5f,%.5f", p.at.lat, p.at.lng)
        return listOfNotNull(p.name, addr?.takeIf { it.isNotBlank() }, "https://maps.google.com/?q=$ll").joinToString("\n")
    }
    fun share(c: Context, p: Place, addr: String?) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(p, addr)).putExtra(Intent.EXTRA_SUBJECT, p.name)
        c.startActivity(Intent.createChooser(i, SHARE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    /** P-2: true when the sort changed from the last one seen, i.e. the list must scroll back to its header. */
    fun resorted(prev: Places123.Sort?, cur: Places123.Sort) = prev != null && prev != cur
}
