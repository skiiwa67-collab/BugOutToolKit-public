package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

/** vc126b (f) Razr shot 01M6GKTMSG: "Places · 85" / "1 of 83" one letter per line. Title and count are single-line, chips on their own row. */
class Places126bTest {
    @Test fun headerNeverWrapsPerLetter() { val s = java.io.File("src/main/java/com/skiiwa/bugout/PlacesList123.kt").readText()
        val h = s.substring(s.indexOf("places123:header"), s.indexOf("FilterChip123("))
        assertTrue(h.contains("headerTitle(total), color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false"))
        assertTrue(h.indexOf("SortPull123(") > h.indexOf("chips get their own row")) }
}
