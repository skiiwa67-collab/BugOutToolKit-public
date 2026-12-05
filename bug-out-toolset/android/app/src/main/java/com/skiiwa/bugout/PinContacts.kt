package com.skiiwa.bugout

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import java.util.Locale

/** 0.6.97 F60f contact hook (pin notes v1-d, gate 85edebca / e6f P-D1..P-D5). Hook only: no UI in this build.
 *  - The contact lookup key lives in its own private prefs file [STORE], keyed by pin id. Never in Places.
 *  - Name and photo are read live when the pin renders; never copied anywhere.
 *  - READ_CONTACTS is asked only from [linkAction]; never at app start, onboarding, first map load or pin creation.
 *  - No grant (denied or revoked): the pin keeps its own photo and note, the link is skipped silently, the key stays.
 *  - Nothing here (key included) goes into mesh, family, report or FileProvider shares. */
object PinContacts {
    const val STORE = "pin_contacts"
    const val PERMISSION = "android.permission.READ_CONTACTS"
    /** Extra flyout width for the contact chip (P-D5). */
    const val CHIP_DP = 48f

    /** Pin id = its coordinates (a rename or note edit keeps the link). */
    fun idOf(p: Place) = String.format(Locale.US, "%.6f,%.6f", p.at.lat, p.at.lng)

    data class Contact(val name: String, val photo: String?)

    enum class Action { APP_START, ONBOARDING, MAP_LOAD, PIN_CREATE, PIN_RENDER, PIN_SHARE, LINK }
    /** The only action allowed to ask; a granted app is never re-asked. */
    fun mayAsk(a: Action, granted: Boolean) = a == Action.LINK && !granted

    /** What the pin shows from the contact. Null = show the pin as it is (no dialog, no re-ask). Never removes the key. */
    fun resolve(granted: Boolean, key: String?, lookup: (String) -> Contact?): Contact? =
        if (!granted || key.isNullOrBlank()) null else runCatching { lookup(key) }.getOrNull()

    /** P-D5: flyout side with the contact chip counted. Null = no clean side → fall back to the full pin view. */
    fun flyoutSide(x: Float, y: Float, w: Float, h: Float, dn: Float, keepOuts: List<PinSide95.R>, viewW: Float, viewH: Float, chip: Boolean): PinSide95.Side? {
        val ww = w + if (chip) CHIP_DP * dn else 0f
        val s = PinSide95.side(x, y, ww, h, dn, keepOuts, viewW, viewH)
        val r = PinSide95.rect(s, x, y, ww, h, dn)
        val inView = r.l >= 0f && r.t >= 0f && r.r <= viewW && r.b <= viewH
        return if (inView && keepOuts.none { it.hits(r) }) s else null
    }

    // Android side. Own prefs file; not in Places ("bugout"/"places"), not under any FileProvider path.
    private fun prefs(c: Context) = c.getSharedPreferences(STORE, Context.MODE_PRIVATE)
    fun keyFor(c: Context, pinId: String): String? = prefs(c).getString(pinId, null)
    fun link(c: Context, pinId: String, lookupKey: String) = prefs(c).edit().putString(pinId, lookupKey).apply()
    fun unlink(c: Context, pinId: String) = prefs(c).edit().remove(pinId).apply()
    fun granted(c: Context) = c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
    fun read(c: Context, key: String): Contact? =
        c.contentResolver.query(Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, key),
            arrayOf(ContactsContract.Contacts.DISPLAY_NAME, ContactsContract.Contacts.PHOTO_THUMBNAIL_URI), null, null, null)
            ?.use { if (it.moveToFirst()) Contact(it.getString(0).orEmpty(), it.getString(1)) else null }
    /** Read at render. */
    fun forPin(c: Context, p: Place): Contact? = resolve(granted(c), keyFor(c, idOf(p))) { read(c, it) }
    /** The single READ_CONTACTS entry point: the user tapped "link a contact". */
    fun linkAction(granted: Boolean, request: (String) -> Unit, pick: () -> Unit) { if (mayAsk(Action.LINK, granted)) request(PERMISSION) else pick() }
}
