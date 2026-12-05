package com.skiiwa.bugout.mesh

/** Minimal flat JSON (string / long / boolean values) so the core runs in plain JVM tests and on device without org.json. */
internal object FlatJson {
    fun write(m: Map<String, Any?>, compact: Boolean): String = buildString {
        val sep = if (compact) ":" else ": "; val comma = if (compact) "," else ", "
        append('{'); var first = true
        for (k in m.keys.sorted()) { if (!first) append(comma); first = false; str(k); append(sep)
            when (val v = m[k]) { is String -> str(v); is Boolean, is Int, is Long -> append(v.toString()); null -> append("null")
                else -> throw IllegalArgumentException("type") } }
        append('}') }
    private fun StringBuilder.str(s: String) { append('"'); for (c in s) when { c == '"' -> append("\\\""); c == '\\' -> append("\\\\")
        c < ' ' -> append(String.format("\\u%04x", c.code)); else -> append(c) }; append('"') }

    fun read(s: String): Map<String, Any?> {
        var i = 0; val out = LinkedHashMap<String, Any?>()
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun expect(c: Char) { ws(); require(i < s.length && s[i] == c) { "malformed" }; i++ }
        fun str(): String { expect('"'); val b = StringBuilder()
            while (true) { require(i < s.length) { "malformed" }; val c = s[i++]
                if (c == '"') break
                if (c == '\\') { val e = s[i++]; when (e) { 'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                    'n' -> b.append('\n'); 't' -> b.append('\t'); else -> b.append(e) } } else b.append(c) }
            return b.toString() }
        expect('{'); ws()
        if (s[i] == '}') { i++; return out }
        while (true) { val k = str(); expect(':'); ws()
            val v: Any? = when { s[i] == '"' -> str(); s.startsWith("true", i) -> { i += 4; true }; s.startsWith("false", i) -> { i += 5; false }
                s.startsWith("null", i) -> { i += 4; null }
                else -> { val st = i; while (i < s.length && (s[i] == '-' || s[i].isDigit())) i++; s.substring(st, i).toLong() } }
            out[k] = v; ws(); require(i < s.length) { "malformed" }
            if (s[i] == ',') { i++; continue }; expect('}'); break }
        ws(); require(i == s.length) { "malformed" }
        return out
    }
}

internal fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }
internal fun String.unhex(): ByteArray { require(length % 2 == 0) { "malformed" }; return ByteArray(length / 2) { substring(2 * it, 2 * it + 2).toInt(16).toByte() } }
