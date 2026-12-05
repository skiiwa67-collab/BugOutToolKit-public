package com.skiiwa.bugout

import android.content.Context
import java.util.Locale

/**
 * 0.6.97 F60a (pin notes v1/v1-a, gate e6e P-C6): MY PIN gets a name and a note, edited in the same PinEdit sheet as saved places.
 * MY PIN data never lives in Places ("bugout"/"places"): its own private prefs file, keyed by the pin's 6-decimal point, so
 * Places lines stay 3 or 4 fields (0.6.96 readers and rollbacks keep every place) and no MY PIN name can upsert over a saved place.
 */
object PinNotes {
    const val STORE = "pin_notes"
    const val MY_PIN = "MY PIN"
    /** 0.6.97 HOME v1-c-c H3-2: HOME's own entry uses the same store, keyed by idOf(home), with this default name. */
    const val HOME = "Home"
    fun idOf(at: LatLon): String = String.format(Locale.US, "%.6f,%.6f", at.lat, at.lng)
    data class MyPin(val name: String = MY_PIN, val note: String = "")
    /** "name\tnote" with the Places note escapes; NAME_MAX / NOTE_MAX unchanged. */
    fun enc(m: MyPin): String = Places.escNote(m.name.take(PinEdit.NAME_MAX)) + "\t" + Places.escNote(m.note.take(PinEdit.NOTE_MAX))
    fun dec(s: String?, def: String = MY_PIN): MyPin? = s?.let { v -> val i = v.indexOf('\t').takeIf { it >= 0 } ?: return null   // escNote leaves no raw tab, so the first one is the separator
        MyPin(Places.unescNote(v.substring(0, i)).ifBlank { def }, Places.unescNote(v.substring(i + 1))) }

    /** Which record a map pin at [at] shows: a saved place at the same point, else MY PIN's own data. */
    sealed class Target { abstract val at: LatLon
        data class Saved(val place: Place) : Target() { override val at get() = place.at }
        data class Mine(override val at: LatLon) : Target() }
    fun target(places: List<Place>, at: LatLon, kept: List<LatLon> = emptyList()): Target = (places.firstOrNull { idOf(it.at) == idOf(at) }
        ?: places.takeIf { MyPins.nearest(at, kept, MyPins.SNAP_M) == null }?.firstOrNull { MyPins.meters(it.at, at) <= MyPins.SNAP_M })   // vc116 N4: a kept pin never snaps onto a saved place
        ?.let { Target.Saved(it) } ?: Target.Mine(at)   // vc115 A: a replayed (1e5-rounded) point still finds its saved place
    /** vc115 A (R1): the record key for [at] snaps to a known pin/record point within MyPins.SNAP_M, so a rename/photo never "reverts". */
    fun keyOf(at: LatLon, known: List<LatLon>): String = idOf(MyPins.snap(at, known))
    fun parseId(k: String): LatLon? = k.split(',').takeIf { it.size == 2 }?.let { runCatching { LatLon(it[0].toDouble(), it[1].toDouble()) }.getOrNull() }

    /** Pure MY PIN save: only the pin_notes map changes; [places] is returned untouched (P-C6 (3)). */
    fun putMine(store: Map<String, String>, places: List<Place>, at: LatLon, name: String, note: String): Pair<Map<String, String>, List<Place>> =
        (store + (idOf(at) to enc(MyPin(name.trim().ifBlank { MY_PIN }, note)))) to places

    private fun prefs(c: Context) = c.getSharedPreferences(STORE, Context.MODE_PRIVATE)
    fun known(c: Context): List<LatLon> = Search116.snapPool(MyPins.points(c) + prefs(c).all.keys.mapNotNull { parseId(it) }, Search116.guards(c))   // vc116 N4: never onto Home / saved places
    fun key(c: Context, at: LatLon) = keyOf(at, known(c))
    fun mine(c: Context, at: LatLon, def: String = MY_PIN): MyPin = dec(prefs(c).getString(key(c, at), null), def) ?: MyPin(def)
    fun saveMine(c: Context, at: LatLon, name: String, note: String, def: String = MY_PIN) =
        prefs(c).edit().putString(key(c, at), enc(MyPin(name.trim().ifBlank { def }, note))).apply()
}
