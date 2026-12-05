package com.skiiwa.bugout

import androidx.compose.runtime.saveable.Saver

/** 0.6.77 #4: rotation-safe savers for the Start-from choice. */
object Saves {
    val LATLON: Saver<LatLon?, Any> = Saver({ it?.let { p -> doubleArrayOf(p.lat, p.lng) } }, { (it as? DoubleArray)?.takeIf { a -> a.size == 2 }?.let { a -> LatLon(a[0], a[1]) } })
    val PLACE: Saver<Place?, Any> = Saver({ it?.let { p -> arrayListOf<Any>(p.name, p.at.lat, p.at.lng) } },
        { (it as? List<*>)?.takeIf { l -> l.size == 3 }?.let { l -> Place(l[0] as String, LatLon(l[1] as Double, l[2] as Double)) } })
}
