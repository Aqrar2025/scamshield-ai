package com.scamshield.engine

import java.io.BufferedReader

/**
 * Cuts a message into the word pieces that mmBERT knows, the way its own tokenizer does. The table comes with the model and is written
 * by ml/mmbert_small.py. PiecesTest compares the result with the original for a few hundred messages.
 */
class Pieces(src: BufferedReader) {
    private val ids: HashMap<String, Int>; private val pairs: LongArray; private val order: IntArray; private val joined: IntArray
    private val bos: Int; private val eos: Int; private val unknown: Int

    init {
        val h = src.readLine().split(' ').map { it.toInt() }; bos = h[2]; eos = h[3]; unknown = h[4]
        val names = Array(h[0]) { src.readLine() }; ids = HashMap(h[0] * 2); names.forEachIndexed { i, t -> if (t.isNotEmpty()) ids[t] = i }
        class M(val key: Long, val rank: Int, val to: Int)
        val m = (0 until h[1]).map { r -> val l = src.readLine(); val s = l.indexOf(' '); val a = l.substring(0, s).toInt(); val b = l.substring(s + 1).toInt(); M(key(a, b), r, ids.getValue(names[a] + names[b])) }.sortedBy { it.key }
        pairs = LongArray(m.size) { m[it].key }; order = IntArray(m.size) { m[it].rank }; joined = IntArray(m.size) { m[it].to }
    }
    private fun key(a: Int, b: Int) = a.toLong() shl 32 or b.toLong()

    /** The numbers of the pieces in [text], which must come from [TextFeatures.reading], without the marks for start and end. */
    fun cut(text: String): IntArray {
        val t = text.replace(' ', MARK).let { if (it.startsWith(MARK)) it else MARK + it }; val out = ArrayList<Int>(); var from = 0
        while (from < t.length) { val next = t.indexOf(MARK, from + 1).let { if (it < 0) t.length else it }; word(t.substring(from, next), out); from = next }
        return out.toIntArray()
    }

    /** One part of at most [most] pieces, with the marks for start and end. */
    fun part(cut: IntArray, from: Int = 0, most: Int = PART): LongArray { val n = minOf(cut.size - from, most - 2); return LongArray(n + 2) { when (it) { 0 -> bos.toLong(); n + 1 -> eos.toLong(); else -> cut[from + it - 1].toLong() } } }

    private fun word(w: String, out: MutableList<Int>) {
        val s = ArrayList<Int>(w.length); var i = 0; var lost = false
        while (i < w.length) {
            val c = String(Character.toChars(w.codePointAt(i))); i += c.length; val id = ids[c]
            if (id != null) { s += id; lost = false; continue }
            val b = c.toByteArray().map { ids["<0x%02X>".format(it.toInt() and 0xff)] }
            if (b.all { it != null }) { b.forEach { s += it!! }; lost = false } else if (!lost) { s += unknown; lost = true }
        }
        // Join the best pair again and again. A list of links keeps this quick for scripts that write no spaces.
        val n = s.size; val v = s.toIntArray(); val next = IntArray(n) { it + 1 }; val prev = IntArray(n) { it - 1 }; val dead = BooleanArray(n)
        class Pair(val rank: Int, val at: Int, val a: Int, val b: Int, val to: Int)
        val todo = java.util.PriorityQueue<Pair>(compareBy<Pair> { it.rank }.thenBy { it.at })
        fun offer(at: Int) { if (at < 0 || next[at] >= n) return; val b = v[next[at]]; val k = java.util.Arrays.binarySearch(pairs, key(v[at], b)); if (k >= 0) todo += Pair(order[k], at, v[at], b, joined[k]) }
        for (k in 0 until n - 1) offer(k)
        while (true) {
            val p = todo.poll() ?: break; val r = next[p.at]
            if (dead[p.at] || r >= n || v[p.at] != p.a || v[r] != p.b) continue
            v[p.at] = p.to; dead[r] = true; next[p.at] = next[r]; if (next[r] < n) prev[next[r]] = p.at
            offer(prev[p.at]); offer(p.at)
        }
        var k = 0; while (k < n) { out += v[k]; k = next[k] }
    }

    companion object { const val PART = 128; private const val MARK = '\u2581' }
}
