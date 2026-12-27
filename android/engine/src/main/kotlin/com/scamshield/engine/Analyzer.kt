package com.scamshield.engine

import java.lang.Math.rint
import java.time.Instant
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Rules + language model + link analysis -> calibrated logistic fusion -> 0-100 score with reasons.
 * Runs fully on the phone. Mirrors backend/app/engine/analyzer.py; shared/parity.json keeps the two equal.
 */
class Analyzer(val d: DetectionData = DetectionAssets.data, private val m: ModelData = DetectionAssets.model) {
    private class Compiled(val rule: Rule, val patterns: List<Regex>, val suppress: List<Regex>)
    private class Hit(val rule: Rule, val spans: List<Pair<Int, Int>>)
    class Signals internal constructor(internal val hits: List<Any>, val ruleSum: Double, val urls: List<UrlResult>, val url: Double, val logit: Double, val words: List<Pair<String, Double>>, val hasUrl: Double, val tokenCount: Int)

    private val rules = d.rules.map { r -> Compiled(r, r.patterns.map { rx(it) }, r.suppress.map { rx(it) }) }
    val urlAnalyzer = UrlAnalyzer(d)
    val phoneAnalyzer = PhoneAnalyzer(d)
    private val sentenceEnd = rx("[.!?]+\\s+|\\n+")

    private fun sentences(t: String): List<IntRange> {
        val out = mutableListOf<IntRange>(); var start = 0
        for (x in sentenceEnd.findAll(t)) { if (x.range.first > start) out += start until x.range.first; start = x.range.last + 1 }
        if (start < t.length) out += start until t.length
        return out
    }

    private fun ruleHits(c: TextFeatures.Clean): List<Hit> {
        val segs = sentences(c.text).map { it.first to c.text.substring(it.first, it.last + 1) }
        val hits = rules.mapNotNull { r ->
            val spans = LinkedHashSet<Pair<Int, Int>>()
            for ((s0, seg) in segs) {
                if (r.suppress.any { it.containsMatchIn(seg) }) continue
                for (p in r.patterns) for (x in p.findAll(seg)) if (!x.range.isEmpty()) spans += c.start[s0 + x.range.first] to c.end[s0 + x.range.last]
            }
            if (spans.isEmpty()) null else Hit(r.rule, spans.sortedWith(compareBy({ it.first }, { it.second })))
        }
        return if (hits.any { !it.rule.contextOnly }) hits else emptyList()
    }

    fun signals(text: String): Signals {
        val c = TextFeatures.clean(text)
        val hits = ruleHits(c)
        val urls = TextFeatures.URL.findAll(c.text).map { it.value.trimEnd(*TextFeatures.TRAILING) }.distinct().take(5).map { urlAnalyzer.analyze(it) }.toList()
        val toks = TextFeatures.tokens(text)
        val (logit, words) = TextFeatures.score(toks, m.language)
        return Signals(hits, hits.sumOf { it.rule.weight }, urls, (urls.maxOfOrNull { it.score } ?: 0) / 100.0, logit, words, if (urls.isNotEmpty() && !urls.all { it.official != null }) 1.0 else 0.0, toks.size)
    }

    private fun sigmoid(x: Double) = if (x >= 0) 1 / (1 + exp(-x)) else exp(x) / (1 + exp(x))

    fun message(text: String, intel: Intel? = null, thresholds: Thresholds? = null): Analysis {
        val s = signals(text)
        @Suppress("UNCHECKED_CAST") val hits = s.hits as List<Hit>
        val f = m.fusion
        val parts = linkedMapOf("language" to f.language * s.logit.coerceIn(-6.0, 6.0), "rules" to f.rules * min(s.ruleSum, 5.0), "link" to f.link * s.url + f.hasLink * s.hasUrl)
        val p = sigmoid(f.intercept + parts.values.sum())
        val ind = mutableListOf<Indicator>(); val cat = sortedMapOf<String, Double>()
        for (h in hits) {
            val (a, b) = h.spans[0]
            ind += ind(h.rule.id, "rule", "suspicion", h.rule.title, h.rule.why, text.substring(a, b), h.rule.weight)
            h.rule.categories.forEach { (c, w) -> cat[c] = (cat[c] ?: 0.0) + w * h.rule.weight }
        }
        for (u in s.urls) {
            for ((i, q) in u.indicators) if (i != "https_note") { val x = d.urlIndicators.getValue(i); ind += ind(i, "url", if (x.weight != 0.0) "suspicion" else "info", x.title, x.why.fill(q), u.url, x.weight) }
            if (u.score >= 50) cat["phishing"] = (cat["phishing"] ?: 0.0) + u.score / 200.0
        }
        val mp = sigmoid(s.logit)
        if (mp >= .6 && s.words.isNotEmpty()) {
            val top = s.words.filter { it.first.length > 2 && !it.first.startsWith("xx") }.take(4).filter { it.second > 0 }.joinToString(", ") { it.first }
            ind += ind("model_language", "model", "suspicion", d.intelText.getValue("model_language"), d.intelText.getValue("model_language_why").fill(mapOf("words" to top)), top, rint(mp * 100) / 100)
        }
        val score = rint(100 * p).toInt()
        if (score >= 25) m.category?.let { t -> scamType(text, t).forEach { (c, q) -> cat[c] = (cat[c] ?: 0.0) + 1.5 * q } }
        val category = if (score < 25) "none" else cat.maxByOrNull { it.value }?.key ?: "general"
        val ruleP = 1 - exp(-s.ruleSum); val agree = abs(mp - ruleP) < .4
        val conf = if (s.tokenCount < 5 || (!agree && p > .25 && p < .75)) "low" else if (agree && abs(p - .5) > .3) "high" else "medium"
        val spans = hits.flatMap { h -> h.spans.map { Highlight(it.first, it.second, h.rule.id) } }
        return result("message", score, category, conf, ind, spans, parts, intel, thresholds)
    }

    fun url(raw: String, intel: Intel? = null, thresholds: Thresholds? = null): Analysis {
        val u = urlAnalyzer.analyze(raw, intel?.domainAgeDays)
        val ind = u.indicators.map { (i, q) -> val x = d.urlIndicators.getValue(i); ind(i, "url", if (x.weight != 0.0) "suspicion" else "info", x.title, x.why.fill(q), u.parsed.host, x.weight) }.toMutableList()
        val th = thresholds ?: d.thresholds
        val category = when { !u.parsed.ok -> "none"; u.indicators.any { it.first == "apk_download" } -> "malware"; u.score >= th.caution -> "phishing"; else -> "none" }
        val conf = if (u.official != null || u.score >= 80) "high" else if (u.score >= 40) "medium" else "low"
        return result("url", u.score, category, conf, ind, emptyList(), mapOf("link" to 1.0), intel, thresholds)
            .copy(details = mapOf("host" to u.parsed.host, "domain" to u.parsed.domain, "scheme" to u.parsed.scheme.ifEmpty { "none" }, "official" to u.official.orEmpty()))
    }

    fun phone(raw: String, intel: Intel? = null, thresholds: Thresholds? = null, home: String = "MY"): Analysis {
        val r = phoneAnalyzer.analyze(raw, home)
        val known = intel != null && (intel.confirmed.isNotEmpty() || intel.communityReports > 0)
        val ind = r.indicators.filter { !(it.first == "unknown_number" && known) }.map { (i, q) -> val x = d.phoneIndicators.getValue(i); ind(i, "phone", if (x.weight != 0.0) "suspicion" else "info", x.title, x.why.fill(q), r.display, x.weight) }.toMutableList()
        return result("phone", r.score, if (r.score >= 25) "phone" else "none", "low", ind, emptyList(), mapOf("number" to 1.0), intel, thresholds)
            // Semak Mule only holds Malaysian numbers.
            .let { a -> if (r.region == "MY" || r.region.isEmpty()) a else a.copy(actions = a.actions.filter { it != "semak_mule" }.ifEmpty { listOf("stay_alert") }) }
            .copy(details = mapOf("e164" to r.e164, "display" to r.display, "country" to r.country, "region" to r.region, "kind" to r.kind, "valid" to r.valid.toString()))
    }

    fun qr(payload: String, intel: Intel? = null, thresholds: Thresholds? = null): Analysis {
        val c = QrAnalyzer.classify(payload)
        if (c.kind == "url") return url(payload.trim(), intel, thresholds).let { it.copy(type = "qr", details = it.details + ("qr" to "url")) }
        val q = d.qrIndicators
        if (c.kind == "text") return message(payload, intel, thresholds).let { a -> val x = q.getValue("qr_text"); a.copy(type = "qr", details = mapOf("qr" to "text"), indicators = a.indicators + ind("qr_text", "qr", "info", x.title, x.why, "", 0.0)) }
        val items = mutableListOf<Pair<String, Map<String, String>>>()
        when (c.kind) {
            "payment" -> {
                val name = c.info.getValue("name"); val cc = c.info.getValue("country")
                if (c.info["crc_ok"] != "true") items += "qr_crc_bad" to emptyMap()
                items += if (name.isNotEmpty()) "qr_payment" to mapOf("name" to name) else "qr_no_name" to emptyMap()
                if (cc.isNotEmpty() && cc != "MY") items += "qr_foreign" to mapOf("country" to phoneAnalyzer.country(cc))
            }
            "phone" -> items += "qr_phone" to c.info
            "wifi" -> items += "qr_wifi" to c.info
        }
        val ind = items.map { (i, p) -> val x = q.getValue(i); ind(i, "qr", if (x.weight != 0.0) "suspicion" else "info", x.title, x.why.fill(p), "", x.weight) }.toMutableList()
        val score = rint(100 * (1 - exp(-items.sumOf { q.getValue(it.first).weight }))).toInt()
        return result("qr", score, if (c.kind == "payment") "payment_qr" else "none", if (score >= 50) "medium" else "low", ind, emptyList(), mapOf("link" to 1.0), intel, thresholds).copy(details = mapOf("qr" to c.kind) + c.info)
    }

    private fun ind(id: String, source: String, status: String, title: LocalText, why: LocalText, evidence: String, weight: Double) = Indicator(id, source, status, title, why, evidence.take(160), weight)

    private fun result(type: String, score0: Int, category0: String, conf0: String, ind: MutableList<Indicator>, spans: List<Highlight>, parts: Map<String, Double>, intel: Intel?, thresholds: Thresholds?): Analysis {
        val t = d.intelText; var score = score0; var category = category0; var conf = conf0; var basis = "model"
        if (intel != null && intel.communityReports > 0) {
            val n = intel.communityReports
            ind.add(0, ind("community_report", "intel", "unverified", t.getValue("community_report"), t.getValue("community_report_why").fill(mapOf("count" to "$n")), "$n", .5))
            if (score < 74) score = min(max(score, 30) + min(5 * n, 20), 74)
            if (category == "none") category = if (type == "phone") "phone" else "general"
        }
        if (intel != null && intel.confirmed.isNotEmpty()) {
            intel.confirmed.reversed().forEach { ind.add(0, ind("confirmed_match", "intel", "confirmed", t.getValue("confirmed_match"), t.getValue("confirmed_match_why").fill(mapOf("source" to it.source, "name" to it.name)), it.name, 3.0)) }
            score = max(score, 90); basis = "confirmed"; conf = "high"
            if (category == "none" || category == "phone") category = "general"
        }
        val th = thresholds ?: d.thresholds
        val level = when { score >= th.critical -> "critical"; score >= th.high -> "high"; score >= th.caution -> "caution"; else -> "low" }
        var acts = if (level == "low") d.categoryActions.getValue("none") else d.categoryActions[category] ?: d.categoryActions.getValue("general")
        if (level == "low" && type == "phone") acts = listOf("semak_mule")
        if (category == "payment_qr") acts = d.categoryActions.getValue("payment_qr")
        if (level == "high" || level == "critical") acts = acts + "already_paid"
        val pos = parts.mapValues { max(it.value, 0.0) }; val total = pos.values.sum()
        val contrib = pos.mapValues { if (total > 0) rint(score * it.value / total * 10) / 10 else 0.0 }
        return Analysis(type, score, level, category, conf, basis, ind, spans, contrib, acts, emptyMap(), ENGINE_VERSION, m.version, Instant.now().toString())
    }

    companion object { const val ENGINE_VERSION = "2.0.0" }
}
