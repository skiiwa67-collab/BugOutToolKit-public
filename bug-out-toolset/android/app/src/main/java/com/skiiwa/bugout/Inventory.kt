package com.skiiwa.bugout

/** User inventory line. Free text is parsed into items when possible, else saved as typed. */
data class InvItem(val name: String, val qty: Int = 1)

private val NUM = mapOf("a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
    "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "some" to 1, "a few" to 3, "several" to 3)

fun parseInventory(text: String): List<InvItem> {
    val t = text.trim()
    if (t.isEmpty()) return emptyList()
    val parts = t.split(Regex("\\s*(?:,|;|\\band\\b|&|\\n)\\s*", RegexOption.IGNORE_CASE)).map { it.trim() }.filter { it.isNotEmpty() }
    val out = parts.map { p ->
        Regex("^(\\d+)\\s*x?\\s+(.+)$").find(p)?.let { return@map InvItem(it.groupValues[2].trim(), it.groupValues[1].toInt()) }
        val lw = p.lowercase()
        NUM.keys.sortedByDescending { it.length }.firstOrNull { lw.startsWith("$it ") }?.let { k ->
            val rest = p.substring(k.length).trim().removePrefix("of ").trim()
            return@map InvItem(rest, NUM.getValue(k))
        }
        InvItem(p, 1)
    }
    val r = if (out.isEmpty()) listOf(InvItem(t, 1)) else out
    return r.map { it.copy(name = Us.convertText(it.name)) }
}

/** Fuel detection: "gas" means fuel only as gasoline/gas can/natural gas, never "gas mask" (tinkabot). */
private val FUEL = Regex("(?i)\\b(fuel|gasoline|diesel|petrol|propane|kerosene|gas can|jerry can)\\b|\\bgas\\b(?!\\s*(mask|masks|detector|leak))")
fun isFuel(name: String) = FUEL.containsMatchIn(name)
