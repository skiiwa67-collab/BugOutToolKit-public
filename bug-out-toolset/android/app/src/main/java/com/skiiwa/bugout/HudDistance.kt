package com.skiiwa.bugout

/** 0.6.76: compass HUD distance text. mi (ft under 0.1 mi). null = hidden (no destination). */
object HudDistance {
    fun len(km: Double): String = Us.distHud(km)
    /** 0.6.91 B1/B3: same minutes as the sheet, plus the arrival clock on its own line so both read at a glance (22sp). */
    fun text(routeLeftKm: Double?, etaMin: Double?, straightKm: Double?, nowMs: Long = System.currentTimeMillis()): String? = when {
        routeLeftKm != null -> len(routeLeftKm) + (etaMin?.let { " · ${Eta.fmt(it)}\nETA ${NavSpec.clock(nowMs, it)}" } ?: "")
        straightKm != null -> len(straightKm) + " (straight line)"
        else -> null
    }
}
