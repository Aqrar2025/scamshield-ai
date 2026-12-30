package com.scamshield.engine

import java.lang.Math.rint
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

data class ParsedUrl(val raw: String, val scheme: String = "", val userinfo: String = "", val host: String = "", val port: String = "", val path: String = "", val query: String = "", val ok: Boolean = false, val domain: String = "")
data class UrlResult(val url: String, val parsed: ParsedUrl, val score: Int, val indicators: List<Pair<String, Map<String, String>>>, val official: String?, /** A real address, and nothing in it leads elsewhere. */ val clear: Boolean = false)

/** Static analysis only: the address is never opened. Mirrors backend/app/engine/urls.py. */
class UrlAnalyzer(private val d: DetectionData) {
    private val homo = mapOf('а' to 'a', 'е' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c', 'х' to 'x', 'у' to 'y', 'і' to 'i', 'ӏ' to 'l', 'ո' to 'n', 'ѕ' to 's', 'ԁ' to 'd', 'ɡ' to 'g', 'ь' to 'b', 'к' to 'k', 'м' to 'm', 'т' to 't', 'н' to 'h', 'в' to 'b', 'α' to 'a', 'ο' to 'o', 'ν' to 'v', 'ı' to 'i', 'ḿ' to 'm', 'ḅ' to 'b')
    private val digits = mapOf('0' to 'o', '1' to 'l', '3' to 'e', '4' to 'a', '5' to 's', '6' to 'g', '7' to 't')
    private val brandTails = setOf("my", "bank", "online", "secure", "login", "malaysia", "verify", "support", "clicks")
    private val hostOk = Regex("^[^\\s/?#@:]+\\.[^\\s/?#@:.]{2,}$")
    private val redirect = Regex("(?:https?(?::|%3a)|//|%2f%2f|\\.[a-z]{2,}/)")

    fun registrable(host: String): String {
        val l = host.split(".")
        if (l.size <= 2) return host
        return if (l.takeLast(2).joinToString(".") in d.suffixes) l.takeLast(3).joinToString(".") else l.takeLast(2).joinToString(".")
    }

    fun parse(raw: String): ParsedUrl {
        var s = raw.trim().trimEnd(*TextFeatures.TRAILING)
        var scheme = ""
        Regex("^([a-zA-Z][a-zA-Z0-9+.\\-]*)://").find(s)?.let { scheme = it.groupValues[1].lowercase(); s = s.substring(it.range.last + 1) }
        s = s.substringBefore('#')
        val cut = s.indexOfFirst { it == '/' || it == '?' }
        var auth = if (cut >= 0) s.substring(0, cut) else s
        val rest = if (cut >= 0) s.substring(cut) else ""
        var user = ""
        if ('@' in auth) { user = auth.substringBeforeLast('@'); auth = auth.substringAfterLast('@') }
        var port = ""
        Regex(":(\\d+)$").find(auth)?.let { port = it.groupValues[1]; auth = auth.substring(0, it.range.first) }
        val host = auth.lowercase().trim('.')
        val ok = hostOk.containsMatchIn(host) || isIp(host)
        return ParsedUrl(raw, scheme, user, host, port, rest.substringBefore('?'), rest.substringAfter('?', ""), ok, if (isIp(host)) host else registrable(host))
    }

    private fun isIp(h: String): Boolean {
        if (Regex("^\\d{8,10}$").matches(h) || Regex("^0x[0-9a-f]{8}$").matches(h)) return true
        val q = h.split(".")
        return q.size == 4 && q.all { x -> x.isNotEmpty() && x.length < 4 && x.all { it in '0'..'9' } && x.toInt() < 256 }
    }

    fun decodePuny(host: String) = host.split(".").joinToString(".") { if (it.startsWith("xn--")) Punycode.decode(it.substring(4)) ?: it else it }

    private fun skeleton(s: String): String {
        val mapped = s.map { homo[it] ?: it }.joinToString("")
        val base = Normalizer.normalize(mapped, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        return base.replace("rn", "m").replace("vv", "w").map { digits[it] ?: it }.joinToString("")
    }

    private fun edit1(x: String, y: String): Boolean {
        if (x == y || abs(x.length - y.length) > 1) return false
        if (x.length == y.length) {
            val diff = x.indices.filter { x[it] != y[it] }
            return diff.size == 1 || (diff.size == 2 && diff[1] == diff[0] + 1 && x[diff[0]] == y[diff[1]] && x[diff[1]] == y[diff[0]])
        }
        val a = if (x.length < y.length) x else y; val b = if (x.length < y.length) y else x
        var i = 0
        while (i < a.length && a[i] == b[i]) i++
        return a.substring(i) == b.substring(i + 1)
    }

    private fun findBrand(p: ParsedUrl): Pair<Brand?, Boolean> {
        d.brands.firstOrNull { b -> b.domains.any { p.host == it || p.host.endsWith(".$it") } }?.let { return it to true }
        val skel = skeleton(decodePuny(p.host))
        val parts = skel.split('.', '-').filter { it.isNotEmpty() }
        val joined = skel.filter { it != '.' && it != '-' }
        for (b in d.brands) for (t in b.tokens) {
            val st = skeleton(t)
            if (st in parts || (st.length >= 6 && st in joined)) return b to false
            if (st.length >= 6 && parts.any { edit1(it, st) }) return b to false
            if (st.length >= 4 && parts.any { it.startsWith(st) && it.substring(st.length) in brandTails }) return b to false
        }
        return null to false
    }

    fun analyze(raw: String, domainAgeDays: Int? = null): UrlResult {
        val p = parse(raw)
        val ind = mutableListOf<Pair<String, Map<String, String>>>()
        fun add(id: String, vararg q: Pair<String, String>) { ind += id to mapOf(*q) }
        if (!p.ok) return finish(raw, p, listOf("malformed" to emptyMap()), null)
        val (brand, official) = findBrand(p)
        val decoded = decodePuny(p.host)
        if (brand != null) { if (official) add("official_domain", "brand" to brand.name) else add("brand_lookalike", "brand" to brand.name, "official" to brand.domains[0]) }
        if (decoded.any { it.code > 127 }) add(if (decoded.any { it in homo }) "homograph" else "punycode") else if ("xn--" in p.host) add("punycode")
        val ip = isIp(p.host)
        if (ip) add("ip_host")
        if (p.userinfo.isNotEmpty()) add("userinfo", "host" to p.host)
        if (p.domain in d.shorteners || p.host in d.shorteners) add("shortener")
        val tld = p.host.substringAfterLast('.')
        if (tld in d.riskyTlds) add("risky_tld", "tld" to tld)
        if (!ip) {
            if (p.host.dropLast(p.domain.length).trimEnd('.').split(".").count { it.isNotEmpty() } >= 3) add("many_subdomains", "domain" to p.domain)
            if (p.host.count { it == '-' } >= 2) add("many_hyphens")
        }
        if (p.scheme == "http") add("no_https") else if (p.scheme == "https") add("https_note")
        if (!official) {
            val chunks = (p.host + p.path).lowercase().split(Regex("[^a-z0-9]+"))
            val words = d.sensitiveWords.distinct().filter { w -> w in chunks || (w.length >= 5 && chunks.any { w in it }) }.sorted().take(3)
            if (words.isNotEmpty()) add("sensitive_words", "words" to words.joinToString(", "))
        }
        val params = p.query.split("&").filter { it.isNotEmpty() }.map { it.substringBefore('=').lowercase() to it.substringAfter('=', "") }
        if (params.any { (k, v) -> k in d.redirectParams && redirect.containsMatchIn(v.lowercase()) }) add("redirect_param")
        if (params.any { (k, v) -> k in d.personalParams && v.isNotEmpty() }) add("personal_param")
        if (p.port.isNotEmpty() && p.port != "80" && p.port != "443") add("odd_port", "port" to p.port)
        if (p.path.lowercase().endsWith(".apk")) add("apk_download")
        if (raw.codePointCount(0, raw.length) > 120) add("very_long")
        domainAgeDays?.let { add(if (it < 30) "new_domain" else if (it < 180) "young_domain" else "older_domain", "days" to it.toString()) }
        return finish(raw, p, ind, brand.takeIf { official })
    }

    private fun finish(raw: String, p: ParsedUrl, ind: List<Pair<String, Map<String, String>>>, brand: Brand?): UrlResult {
        val score = rint(100 * (1 - exp(-ind.sumOf { d.urlIndicators.getValue(it.first).weight }))).toInt()
        // A real address can still send people on, or serve an app that someone else put there. Only our own app comes from our own address.
        val clear = brand != null && ind.none { it.first == "redirect_param" || it.first == "userinfo" || (it.first == "apk_download" && brand.trust != "own") }
        return UrlResult(raw, p, if (clear) min(score, 10) else score, ind, brand?.name, clear)
    }
}

/** RFC 3492 decoder; java.net.IDN rejects some of the hostile labels we need to look at. */
internal object Punycode {
    fun decode(input: String): String? = runCatching {
        var n = 128; var i = 0; var bias = 72
        val b = input.lastIndexOf('-')
        val out = ArrayList<Int>(); if (b > 0) input.substring(0, b).forEach { out.add(it.code) }
        var pos = if (b >= 0) b + 1 else 0
        while (pos < input.length) {
            val old = i; var w = 1; var k = 36
            while (true) {
                val c = input[pos++]
                val digit = when (c) { in 'a'..'z' -> c - 'a'; in 'A'..'Z' -> c - 'A'; in '0'..'9' -> c - '0' + 26; else -> error("bad") }
                i = Math.addExact(i, Math.multiplyExact(digit, w))
                val t = if (k <= bias) 1 else if (k >= bias + 26) 26 else k - bias
                if (digit < t) break
                w = Math.multiplyExact(w, 36 - t); k += 36
            }
            val len = out.size + 1
            var delta = if (old == 0) (i - old) / 700 else (i - old) / 2
            delta += delta / len; var q = 0
            while (delta > 455) { delta /= 35; q += 36 }
            bias = q + 36 * delta / (delta + 38)
            n = Math.addExact(n, i / len); i %= len
            out.add(i++, n)
        }
        String(out.toIntArray(), 0, out.size)
    }.getOrNull()
}
