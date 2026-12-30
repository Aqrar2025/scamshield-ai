package com.scamshield.engine

import java.text.Normalizer
import java.util.Locale
import kotlin.math.ln
import kotlin.math.sqrt

/** Android's regex engine always treats \w and \b as Unicode; desktop Java needs a flag for the same behaviour. */
internal fun rx(p: String, ignoreCase: Boolean = false): Regex {
    val android = System.getProperty("java.vm.name").orEmpty().contains("Dalvik", true)
    var flags = if (android) 0 else java.util.regex.Pattern.UNICODE_CHARACTER_CLASS
    if (ignoreCase) flags = flags or java.util.regex.Pattern.CASE_INSENSITIVE or java.util.regex.Pattern.UNICODE_CASE
    return java.util.regex.Pattern.compile(p, flags).toRegex()
}

/** Text normalisation and n-gram features. Must stay identical to backend/app/engine/features.py. */
object TextFeatures {
    val URL = rx(
        "(?:https?://|www\\.)[^\\s<>\"']+" +
            "|(?<![\\w@.\\-])[a-z0-9][a-z0-9\\-]*(?:\\.[a-z0-9\\-]+)*\\.(?:com|net|org|my|xyz|top|click|icu|vip|shop|live|cc|info|online|site|club|link|me|ly|gd|co|io|app|store|website|cfd|sbs|buzz|biz|pw|asia|id|sg)(?![\\w.\\-]*@)(?![\\w\\-])(?:/[^\\s<>\"']*)?",
        true,
    )
    private val MONEY = rx("(?:\\brm|\\bmyr|\\$|£|€)\\s?\\d[\\d,.]*(?:k|juta|ribu)?")
    private val NUM = rx("\\d+")
    private val TOKEN = Regex("[a-z0-9]+")
    private val LEET = rx("(?<=[a-z])[0134@\\$](?=[a-z])|\\b0(?=tp\\b)")
    private val LEET_MAP = mapOf('0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a', '@' to 'a', '$' to 's')
    private val INVISIBLE = setOf('\u200b', '\u200c', '\u200d', '\u200e', '\u200f', '\u2060', '\ufeff', '\u00ad').map { it.code }.toSet()
    private val QUOTES = mapOf(0x2019 to "'", 0x2018 to "'", 0x201c to "\"", 0x201d to "\"")
    val TRAILING = ".,;:!?)]}'\"".toCharArray()

    class Clean(val text: String, val start: IntArray, val end: IntArray)

    fun clean(src: String): Clean {
        val out = StringBuilder(src.length); val st = ArrayList<Int>(src.length); val en = ArrayList<Int>(src.length)
        var i = 0
        while (i < src.length) {
            val cp = src.codePointAt(i); val next = i + Character.charCount(cp)
            if (cp !in INVISIBLE) {
                val n = Normalizer.normalize(QUOTES[cp] ?: String(Character.toChars(cp)), Normalizer.Form.NFKC).lowercase(Locale.ROOT)
                for (c in n) { out.append(c); st.add(i); en.add(next) }
            }
            i = next
        }
        val t = out.toString()
        val masked = StringBuilder(t)
        URL.findAll(t).forEach { m -> for (k in m.range) masked.setCharAt(k, '\u0000') }
        LEET.findAll(masked).forEach { m -> out.setCharAt(m.range.first, LEET_MAP.getValue(m.value[0])) }
        return Clean(out.toString(), st.toIntArray(), en.toIntArray())
    }

    private const val FOREIGN_SHARE = .5; private const val FOREIGN_LEAST = 2; private const val WORDS_LEAST = 8; private const val KNOWN_SHARE = .13
    private val WORD = Regex("[a-z\\u00c0-\\u024f\\u1e00-\\u1eff]+")
    private fun isLatin(c: Int) = c < 0x250 || c in 0x1e00..0x1eff

    /** True for a text mostly in a language the model never learned: another alphabet, or hardly one everyday English or Malay word. */
    fun unreadable(text: String, common: Set<String>): Boolean {
        val t = URL.replace(clean(text).text, " "); var letters = 0; var other = 0
        t.codePoints().forEach { if (Character.isLetter(it)) { letters++; if (!isLatin(it)) other++ } }
        if (other >= FOREIGN_LEAST && other >= FOREIGN_SHARE * letters) return true
        val words = WORD.findAll(t).map { it.value }.filter { it.length > 1 }.distinct().toList()
        return words.size >= WORDS_LEAST && words.count { it in common } < KNOWN_SHARE * words.size
    }

    private val SPACE = rx("\\s+")
    /** The text as mmBERT reads it: cleaned, with every address replaced, because links have their own part of the engine. */
    fun reading(text: String): String = SPACE.replace(URL.replace(clean(text).text, " [link] "), " ").trim().ifEmpty { "." }

    fun tokens(text: String): List<String> {
        var t = clean(text).text
        t = URL.replace(t, " ")   // a link is judged by its own part of the engine, not by being there
        t = MONEY.replace(t, " xxmoney ")
        t = NUM.replace(t, "0")
        return TOKEN.findAll(t).map { it.value }.toList()
    }

    private inline fun charGrams(w: String, f: (String) -> Unit) {
        val p = " $w "
        for (n in 3..5) for (j in 0..(p.length - n)) f("c:" + p.substring(j, j + n))
    }

    fun ngrams(toks: List<String>): Map<String, Int> {
        val out = HashMap<String, Int>()
        fun add(k: String) { out[k] = (out[k] ?: 0) + 1 }
        toks.forEachIndexed { i, w ->
            add("w:$w")
            if (i > 0) add("w:${toks[i - 1]} $w")
            charGrams(w) { add(it) }
        }
        return out
    }

    /** Log-odds of "scam" and each word's share of it. */
    fun score(toks: List<String>, m: LanguageModel): Pair<Double, List<Pair<String, Double>>> {
        val vec = HashMap<String, Double>(); var norm = 0.0
        for ((k, c) in ngrams(toks)) m.vocab[k]?.let { e -> val v = (1 + ln(c.toDouble())) * e[0]; vec[k] = v; norm += v * v }
        if (norm == 0.0) return m.intercept to emptyList()
        norm = sqrt(norm)
        val contrib = vec.mapValues { (k, v) -> v / norm * m.vocab.getValue(k)[1] }
        val words = toks.distinct().map { w -> var s = contrib["w:$w"] ?: 0.0; charGrams(w) { s += contrib[it] ?: 0.0 }; w to s }
        return (m.intercept + contrib.values.sum()) to words.sortedWith(compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first })
    }
}
