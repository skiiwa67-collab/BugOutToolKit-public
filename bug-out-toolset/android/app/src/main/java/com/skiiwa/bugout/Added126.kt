package com.skiiwa.bugout

/**
 * vc126c: "Newest added" for Takeout imports.
 * Root cause: every imported place was stamped with the import time (System.currentTimeMillis() at "Add N places"),
 * so all imports tied and the tie-break fell to A-Z. Imports now carry Takeout's original saved date (0 if missing);
 * in-app places keep their real creation time. Order: added desc, then original date desc, then name.
 */
object Added126 {
    @Volatile private var dates: Map<String, Long> = emptyMap()
    /** Called just before the import is saved, so tagNew can stamp each new imported key with its Takeout date. */
    fun remember(r: TakeoutImport.Result) { dates = r.places.associate { Places123.key(it.at) to it.savedMs } }
    fun imported(key: String): Long = dates[key] ?: 0L
    /** Pre-vc126c rows (3 fields) stamped IMPORTED with the import time: original date unknown -> 0. */
    fun legacy(m: Places123.Meta): Places123.Meta = if (m.savedMs >= 0L) m else if (m.src == Places123.Src.IMPORTED) m.copy(addedMs = 0L, savedMs = 0L) else m.copy(savedMs = 0L)
    fun parse(s: String?): Long { val t = s?.trim().orEmpty(); if (t.isEmpty()) return 0L
        return runCatching { java.time.OffsetDateTime.parse(t).toInstant().toEpochMilli() }
            .recoverCatching { java.time.Instant.parse(t).toEpochMilli() }
            .recoverCatching { java.time.LocalDate.parse(t.take(10)).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }
            .getOrDefault(0L).coerceAtLeast(0L) }
    fun csvDate(header: List<String>, row: List<String>): Long {
        val i = header.indexOfFirst { it == "date" || it == "saved" || it == "created" || it == "added" }; return if (i < 0) 0L else parse(row.getOrNull(i)) }
}
