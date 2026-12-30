package com.scamshield.engine

import java.lang.Math.rint
import java.time.Instant
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * A larger language model that takes the place of the small one for a single check. [read] gives the log-odds that a text from
 * [TextFeatures.reading] is a scam, and [fusion] says how much that counts next to the rules and links.
 */
class Reader(val name: String, val fusion: Fusion, val read: (String) -> Double)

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

    // What stops a real address from speaking for a message: a second address that is hidden, or a mobile number to call instead.
    private val mobile = Regex("(?<![0-9])(?:\\+?60|0)1[0-9][- ]?[0-9]{3,4}[- ]?[0-9]{4}(?![0-9])")
    private val hidden = Regex("[a-z0-9-]+ ?(?:\\.|\\[\\.\\]|\\(\\.\\)|\\(dot\\)|\\[dot\\]) ?[a-z]{2,}/|[a-z0-9-]+(?:\\.|\\[\\.\\]|\\(\\.\\)|\\(dot\\)|\\[dot\\])[a-z]{2,}")
    private val common = d.commonWords.split(" ").toHashSet()

    /**
     * The one brand every link really belongs to, if nothing else in the message asks for anything a scam needs. Signs that are
     * ordinary in such a notice stop counting. One that is not, such as asking for a code, keeps them all.
     */
    private fun sender(text: String, s: Signals): String? {
        val name = s.urls.firstOrNull()?.official ?: return null
        if (!s.urls.all { it.clear && it.official == name }) return null
        val easy = d.eased[d.brands.first { it.name == name }.trust] ?: return null
        val rest = TextFeatures.URL.replace(TextFeatures.clean(text).text, " ")
        @Suppress("UNCHECKED_CAST") val strange = (s.hits as List<Hit>).any { it.rule.id !in easy }
        return if (strange || mobile.containsMatchIn(rest) || hidden.containsMatchIn(rest)) null else name
    }
    /** A result told in words. The score stays 0 or low, and details.verdict says that it must not be shown. */
    private fun unscored(a: Analysis, verdict: String) = a.copy(details = a.details + ("verdict" to verdict), actions = d.verdicts.getValue(verdict).actions)

    private fun sigmoid(x: Double) = if (x >= 0) 1 / (1 + exp(-x)) else exp(x) / (1 + exp(x))

    fun message(text: String, intel: Intel? = null, thresholds: Thresholds? = null, reader: Reader? = null): Analysis {
        // Without an answer from the larger model, the small one does the work, as it does on most phones.
        val big = reader?.let { r -> runCatching { r.read(TextFeatures.reading(text)) }.getOrNull()?.takeIf { it.isFinite() } }
        val all = signals(text).let { if (big == null) it else Signals(it.hits, it.ruleSum, it.urls, it.url, big, it.words, it.hasUrl, it.tokenCount) }; val from = sender(text, all)
        val s = if (from == null) all else Signals(emptyList(), 0.0, all.urls, all.url, min(all.logit, 0.0), all.words, all.hasUrl, all.tokenCount)
        @Suppress("UNCHECKED_CAST") val hits = s.hits as List<Hit>
        val f = if (big == null) m.fusion else reader.fusion
        // Clear evidence, such as a request for a code or a false address, cannot be talked away by words that sound ordinary.
        // The larger model has read few friendly strangers, so there that sign keeps its place too.
        val clear = s.url >= .6 || hits.any { it.rule.weight >= 1.5 || (big != null && it.rule.id == "stranger_opening") }
        val parts = linkedMapOf("language" to f.language * s.logit.coerceIn(if (clear) -1.0 else -6.0, 6.0), "rules" to f.rules * min(s.ruleSum, 5.0), "link" to f.link * s.url + f.hasLink * s.hasUrl)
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
        val mp = sigmoid(s.logit); val top = s.words.filter { it.first.length > 2 && !it.first.startsWith("xx") }.take(4).filter { it.second > 0 }.joinToString(", ") { it.first }; val whole = d.intelText["model_reading"]
        // The larger model reads whole sentences. When no single word stands out, that is what is said.
        if (big != null && mp >= .6 && top.isEmpty() && whole != null) ind += ind("model_reading", "model", "suspicion", whole, d.intelText.getValue("model_reading_why"), "", rint(mp * 100) / 100)
        else if (mp >= .6 && s.words.isNotEmpty()) {
            ind += ind("model_language", "model", "suspicion", d.intelText.getValue("model_language"), d.intelText.getValue("model_language_why").fill(mapOf("words" to top)), top, rint(mp * 100) / 100)
        }
        val score = rint(100 * p).toInt()
        if (score >= 25) m.category?.let { t -> scamType(text, t).forEach { (c, q) -> cat[c] = (cat[c] ?: 0.0) + 1.5 * q } }
        val category = if (score < 25) "none" else cat.maxByOrNull { it.value }?.key ?: "general"
        val ruleP = 1 - exp(-s.ruleSum); val agree = abs(mp - ruleP) < .4
        val conf = if (s.tokenCount < 5 || (big != null && TextFeatures.unreadable(text, common)) || (!agree && p > .25 && p < .75)) "low" else if (agree && abs(p - .5) > .3) "high" else "medium"
        val spans = hits.flatMap { h -> h.spans.map { Highlight(it.first, it.second, h.rule.id) } }
        val t = d.intelText
        if (from != null) ind += ind("official_sender", "model", "info", t.getValue("official_sender").fill(mapOf("brand" to from)), t.getValue("official_sender_why"), "", 0.0)
        if (TextFeatures.unreadable(text, common)) {
            if (score < d.thresholds.caution && (intel == null || (intel.confirmed.isEmpty() && intel.communityReports == 0)))
                return unscored(result("message", 0, "none", "low", mutableListOf(), emptyList(), parts.mapValues { 0.0 }, null, thresholds), "unread")
            val far = t["language_big"].takeIf { big != null }   // read by the larger model, but tested on only a few such messages
            ind += if (far != null) ind("language_big", "model", "info", far, t.getValue("language_big_why"), "", 0.0) else ind("language_part", "model", "info", t.getValue("language_part"), t.getValue("language_part_why"), "", 0.0)
        }
        return result("message", score, category, conf, ind, spans, parts, intel, thresholds).let { if (big == null) it else it.copy(modelVersion = reader.name) }
    }

    fun url(raw: String, intel: Intel? = null, thresholds: Thresholds? = null): Analysis {
        val u = urlAnalyzer.analyze(raw, intel?.domainAgeDays)
        val ind = u.indicators.map { (i, q) -> val x = d.urlIndicators.getValue(i); ind(i, "url", if (x.weight != 0.0) "suspicion" else "info", x.title, x.why.fill(q), u.parsed.host, x.weight) }.toMutableList()
        val th = thresholds ?: d.thresholds
        val category = when { !u.parsed.ok -> "none"; !u.clear && u.indicators.any { it.first == "apk_download" } -> "malware"; u.score >= th.caution -> "phishing"; else -> "none" }
        val conf = if (u.official != null || u.score >= 80) "high" else if (u.score >= 40) "medium" else "low"
        return result("url", u.score, category, conf, ind, emptyList(), mapOf("link" to 1.0), intel, thresholds)
            .copy(details = mapOf("host" to u.parsed.host, "domain" to u.parsed.domain, "scheme" to u.parsed.scheme.ifEmpty { "none" }, "official" to u.official.orEmpty()))
    }

    fun phone(raw: String, intel: Intel? = null, thresholds: Thresholds? = null, home: String = "MY"): Analysis {
        val r = phoneAnalyzer.analyze(raw, home)
        val known = intel != null && (intel.confirmed.isNotEmpty() || intel.communityReports > 0)
        val ind = r.indicators.filter { !(it.first == "unknown_number" && known) }.map { (i, q) -> val x = d.phoneIndicators.getValue(i); ind(i, "phone", if (x.weight != 0.0) "suspicion" else "info", x.title, x.why.fill(q), r.display, x.weight) }.toMutableList()
        return result("phone", r.score, if (r.score >= 25) "phone" else "none", "low", ind, emptyList(), mapOf("number" to 1.0), intel, thresholds)
            .let { a -> if (a.level == "low") unscored(a, if (r.kind == "short_code") "official" else "no_record") else a }
            // Semak Mule only holds Malaysian numbers.
            .let { a -> if (r.region == "MY" || r.region.isEmpty()) a else a.copy(actions = a.actions.filter { it != "semak_mule" }.ifEmpty { listOf("stay_alert") }) }
            .let { a -> a.copy(details = a.details + mapOf("e164" to r.e164, "display" to r.display, "country" to r.country, "region" to r.region, "kind" to r.kind, "valid" to r.valid.toString())) }
    }

    fun qr(payload: String, intel: Intel? = null, thresholds: Thresholds? = null, reader: Reader? = null): Analysis {
        val c = QrAnalyzer.classify(payload)
        if (c.kind == "url") return url(payload.trim(), intel, thresholds).let { it.copy(type = "qr", details = it.details + ("qr" to "url")) }
        val q = d.qrIndicators
        if (c.kind == "text") return message(payload, intel, thresholds, reader).let { a -> val x = q.getValue("qr_text"); a.copy(type = "qr", details = a.details + ("qr" to "text"), indicators = a.indicators + ind("qr_text", "qr", "info", x.title, x.why, "", 0.0)) }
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

    companion object {
        const val ENGINE_VERSION = "3.0.0"
        /** The kind of rule file this engine can read. The same number as "engine" in shared/detection.json. */
        const val RULES = 3
    }
}
