package com.skiiwa.bugout

/** 0.6.97 HOME v1-c-c MF-H3: tapping HOME, modelled on [PinTap]. A 48dp box on the drawn square, decided before MapLibre with the
 *  [RoseTap.Gesture] rules. Touch-down order: rose, then hazard plates / clusters (HOME and MY PIN step aside), then HOME or MY PIN
 *  (nearer centre wins), then MapLibre. The leader and the true dot have no tap target and are left out of the map-click query. */
object HomeTap {
    const val TAG = "map:home"; const val HIT_DP = 48f
    val NO_HIT = setOf("home-leader", "home-true")
    class Target(val onTap: () -> Unit, val onDouble: () -> Unit, val onOutside: () -> Unit) { @Volatile var rect: android.graphics.RectF? = null }
    @Volatile var target: Target? = null
    /** True when a rendered hazard plate or cluster is within the 48dp hazard tap box at this window point. */
    @Volatile var hazardAt: ((Float, Float) -> Boolean)? = null
    fun box(cx: Float, cy: Float, dn: Float): PinTap.R { val h = HIT_DP * dn / 2; return PinTap.R(cx - h, cy - h, cx + h, cy + h) }
    fun has(r: PinTap.R, x: Float, y: Float) = x >= r.l && x <= r.r && y >= r.t && y <= r.b
    enum class Who { NONE, HOME, PIN }
    fun pick(x: Float, y: Float, home: PinTap.R?, pin: PinTap.R?, hazard: () -> Boolean): Who {
        val inH = home != null && has(home, x, y); val inP = pin != null && has(pin, x, y)
        if (!inH && !inP) return Who.NONE
        if (hazard()) return Who.NONE
        if (inH && inP) { fun d(r: PinTap.R) = Math.hypot(((r.l + r.r) / 2 - x).toDouble(), ((r.t + r.b) / 2 - y).toDouble())
            return if (d(home!!) <= d(pin!!)) Who.HOME else Who.PIN }
        return if (inH) Who.HOME else Who.PIN }
    fun rOf(r: android.graphics.RectF?) = r?.let { PinTap.R(it.left, it.top, it.right, it.bottom) }
    /** P2: empty HOME (default name, no note, no photo, not a saved place) opens the entry sheet. */
    fun hasData(rec: PinTap.Rec) = rec.t is PinNotes.Target.Saved || rec.photo || rec.note.isNotBlank() || rec.name != PinNotes.HOME
    /** P7: "Home, empty" on a fresh HOME; a saved place reads its own name. */
    fun a11y(savedName: String?, photo: Boolean, note: Boolean): String = savedName ?: ("Home, " + when {
        photo && note -> "has photo and note"; photo -> "has photo"; note -> "has note"; else -> "empty" })
}
