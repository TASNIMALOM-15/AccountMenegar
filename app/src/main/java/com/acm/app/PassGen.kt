package com.acm.app

import kotlin.math.ln
import kotlin.random.Random

/* Password rules. Pure Kotlin; the screen passes in a cryptographically secure Random. */

class PassOptions(
    val mode: Int = 0, // 0 random, 1 easy to say, 2 PIN
    val length: Int = 16,
    val lower: Boolean = true, val upper: Boolean = true, val digits: Boolean = true, val symbols: Boolean = true,
    val symbolSet: String = "!@#$%&*?-_=+",
    val avoidLookAlike: Boolean = true, val noRepeat: Boolean = false, val startLetter: Boolean = false,
    val exclude: String = "",
    val words: Int = 3, val separator: String = "-", val capitalize: Boolean = true, val addNumber: Boolean = true,
    val prefix: String = "", val suffix: String = ""
)

object PassGen {
    private const val CONSONANTS = "bdfghjklmnprstvz"
    private const val VOWELS = "aeiou"
    private const val LOOK_ALIKE = "Il1O0o|"

    fun sets(o: PassOptions): List<String> {
        fun clean(s: String) = s.filter { it !in o.exclude && (!o.avoidLookAlike || it !in LOOK_ALIKE) }.toList().distinct().joinToString("")
        return listOfNotNull(
            "abcdefghijklmnopqrstuvwxyz".takeIf { o.lower }, "ABCDEFGHIJKLMNOPQRSTUVWXYZ".takeIf { o.upper },
            "0123456789".takeIf { o.digits }, o.symbolSet.takeIf { o.symbols }
        ).map { clean(it) }.filter { it.isNotEmpty() }
    }

    /** Empty when the settings leave nothing to choose from. */
    fun make(o: PassOptions, r: Random): String {
        val core = when (o.mode) {
            1 -> words(o, r)
            2 -> pin(o, r)
            else -> random(o, r)
        }
        return if (core.isEmpty()) "" else o.prefix + core + o.suffix
    }

    private fun random(o: PassOptions, r: Random): String {
        val sets = sets(o)
        if (sets.isEmpty()) return ""
        val all = sets.joinToString("").toList().distinct()
        val length = if (o.noRepeat) minOf(o.length, all.size) else o.length
        if (length <= 0) return ""
        val out = ArrayList<Char>()
        fun add(from: List<Char>) {
            val free = if (o.noRepeat) from.filter { it !in out } else from
            if (free.isNotEmpty()) out.add(free[r.nextInt(free.size)])
        }
        // one of every chosen kind first, then fill up and shuffle
        sets.shuffled(r).take(length).forEach { add(it.toList()) }
        while (out.size < length) add(all)
        out.shuffle(r)
        if (o.startLetter) {
            val i = out.indexOfFirst { it.isLetter() }
            if (i > 0) { val t = out[0]; out[0] = out[i]; out[i] = t }
        }
        return out.joinToString("")
    }

    private fun words(o: PassOptions, r: Random): String {
        fun c() = CONSONANTS[r.nextInt(CONSONANTS.length)]
        fun v() = VOWELS[r.nextInt(VOWELS.length)]
        val list = (1..o.words).map {
            val w = "" + c() + v() + c() + v() + c()
            if (o.capitalize) w.replaceFirstChar { it.uppercaseChar() } else w
        }
        val text = list.joinToString(o.separator)
        return if (o.addNumber) text + o.separator + (10 + r.nextInt(90)) else text
    }

    /** Digits without runs such as 1111 or 1234. */
    private fun pin(o: PassOptions, r: Random): String {
        while (true) {
            val s = String(CharArray(o.length) { '0' + r.nextInt(10) })
            if (o.length < 3 || !s.windowed(3).any { w -> (w[1] - w[0]) == (w[2] - w[1]) && kotlin.math.abs(w[1] - w[0]) <= 1 }) return s
        }
    }

    /** Rough strength in bits of the random part. */
    fun bits(o: PassOptions): Int {
        fun log2(n: Int) = ln(n.toDouble()) / ln(2.0)
        return when (o.mode) {
            1 -> (o.words * (3 * log2(CONSONANTS.length) + 2 * log2(VOWELS.length)) + if (o.addNumber) log2(90) else 0.0).toInt()
            2 -> (o.length * log2(10)).toInt()
            else -> {
                val n = sets(o).joinToString("").toList().distinct().size
                if (n < 2) 0 else ((if (o.noRepeat) minOf(o.length, n) else o.length) * log2(n)).toInt()
            }
        }
    }

    fun strength(bits: Int): String = when {
        bits < 28 -> "Very weak"
        bits < 45 -> "Weak"
        bits < 65 -> "Fair"
        bits < 90 -> "Strong"
        else -> "Very strong"
    }
}
