package com.skiiwa.bugout

/** 0.6.97 F60d (pin notes v1-c/v1-d, gate e6e P-C1..P-C4, P7): tapping MY PIN.
 *  The map view decides before MapLibre (MapLibre only reports a click after the double-tap timeout, and a double tap would zoom).
 *  Same gesture rules as the rose ([RoseTap.Gesture]): act on the first tap-up; a second tap-up inside the double-tap timeout
 *  is the double tap and is consumed (no zoom); pan, pinch and long press that start on the pin are replayed to the map.
 *  Touches outside the 48dp pin box pass untouched (P-C8). */
object PinTap {
    const val TAG = "map:pin"; const val HIT_DP = 48f; const val ICON_DP = 40f
    const val A_NOTE = "Show note"; const val A_FULL = "Open full view"; const val A_EDIT = "Edit pin"
    const val FLY_W_DP = 260f; const val FLY_H_DP = 200f; const val GAP_DP = 8f; const val NOTE_LINES = 3
    enum class Ui { NONE, FLYOUT, FULL, EDIT }
    enum class Side { ABOVE, BELOW, START, END }

    /** Live pin box (window px) and actions; [onOutside] = a touch that starts off the pin (dismisses the flyout). */
    class Target(val onTap: () -> Unit, val onDouble: () -> Unit, val onOutside: () -> Unit) { @Volatile var rect: android.graphics.RectF? = null }
    @Volatile var target: Target? = null
    fun hit(x: Float, y: Float): Target? = target?.takeIf { it.rect?.contains(x, y) == true }

    /** 48dp box centred on the teardrop's body (icon anchored at its bottom tip, 40dp tall). [x],[y] = the tip. */
    fun box(x: Float, y: Float, dn: Float): android.graphics.RectF { val h = HIT_DP * dn / 2; val cy = y - ICON_DP * dn / 2
        return android.graphics.RectF(x - h, cy - h, x + h, cy + h) }

    /** P-C2: tap 1 on an empty pin = entry sheet; with data, tap 1 = flyout, tap 2 = full view. Repeat taps open nothing more. */
    fun onTap(hasData: Boolean, ui: Ui): Ui = when { ui == Ui.EDIT || ui == Ui.FULL -> ui; !hasData -> Ui.EDIT; else -> Ui.FLYOUT }
    fun onDouble(hasData: Boolean, ui: Ui): Ui = when { ui == Ui.EDIT || ui == Ui.FULL -> ui; !hasData -> Ui.EDIT; else -> Ui.FULL }

    /** Rect in px: left, top, right, bottom. */
    data class R(val l: Float, val t: Float, val r: Float, val b: Float) {
        fun hits(o: R) = l < o.r && o.l < r && t < o.b && o.t < b }
    /** P-C3: the flyout sits above, below, left or right of the pin (that order), clear of every keep-out (lethal chip, sheet, rose,
     *  right stack, 16dp edges) and the dot + 22dp halo. No free side → null, and the caller opens the full view instead. */
    fun place(pin: R, w: Float, h: Float, gap: Float, keepOuts: List<R>, screenW: Float, screenH: Float): Pair<Side, R>? {
        val cx = (pin.l + pin.r) / 2; val cy = (pin.t + pin.b) / 2
        val cands = listOf(Side.ABOVE to R(cx - w / 2, pin.t - gap - h, cx + w / 2, pin.t - gap), Side.BELOW to R(cx - w / 2, pin.b + gap, cx + w / 2, pin.b + gap + h),
            Side.START to R(pin.l - gap - w, cy - h / 2, pin.l - gap, cy + h / 2), Side.END to R(pin.r + gap, cy - h / 2, pin.r + gap + w, cy + h / 2))
        return cands.firstOrNull { (_, c) -> c.l >= 0 && c.t >= 0 && c.r <= screenW && c.b <= screenH && keepOuts.none { it.hits(c) } && !c.hits(pin) } }

    /** What the pin shows. Saved = a saved place at the same point (its own name and note); Mine = MY PIN's pin_notes entry. */
    data class Rec(val t: PinNotes.Target, val name: String, val note: String, val photo: Boolean, val savedName: String?) {
        val hasData get() = t is PinNotes.Target.Saved || photo || note.isNotBlank() || name != PinNotes.MY_PIN }

    /** P1 camera badge: 20dp (>= 16dp), dark fill, white ring, at the teardrop's top end. Offsets in dp from the tip (MapLibre image px at device density). */
    const val BADGE_DP = 20f; const val BADGE_DX = 12f; const val BADGE_DY = -34f
    fun badge(dn: Float): android.graphics.Bitmap { val px = (BADGE_DP * dn).toInt(); val b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(b); val c = px / 2f; val ring = 2f * dn
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFFFFFFFF.toInt(); cv.drawCircle(c, c, c, p); p.color = 0xFF14171C.toInt(); cv.drawCircle(c, c, c - ring, p)
        p.color = 0xFFFFFFFF.toInt(); cv.drawRoundRect(android.graphics.RectF(c - 5.5f * dn, c - 3.5f * dn, c + 5.5f * dn, c + 4f * dn), 1.5f * dn, 1.5f * dn, p)
        cv.drawRect(c - 2f * dn, c - 5f * dn, c + 2f * dn, c - 3f * dn, p); p.color = 0xFF14171C.toInt(); cv.drawCircle(c, c + 0.3f * dn, 2.2f * dn, p)
        return b }

    /** P7 a11y labels. Saved pins read their own name. */
    fun a11y(savedName: String?, photo: Boolean, note: Boolean): String = savedName ?: when {
        photo && note -> "My pin, has photo and note"; photo -> "My pin, has photo"; note -> "My pin, has note"; else -> "My pin, empty" }
}
