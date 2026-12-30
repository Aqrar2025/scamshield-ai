package com.scamshield.ai.data

import android.content.Context
import com.scamshield.ai.BuildConfig
import com.scamshield.ai.data.remote.ApiProvider
import com.scamshield.engine.Analyzer
import com.scamshield.engine.DetectionAssets
import com.scamshield.engine.DetectionData
import com.scamshield.engine.EngineJson
import com.scamshield.engine.ModelData
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Serializable data class RuleFile(val sha256: String, val size: Int)
/** An example and the answer that the new rules have to give for it on this phone. */
@Serializable data class RuleProbe(val text: String, val score: Int, val verdict: String = "")
@Serializable data class RuleManifest(val engine: Int, val revision: Int, val detection: RuleFile, val model: RuleFile, val probes: List<RuleProbe>)
/** [inUse]: the rules that check things now. [ready]: newer ones that take over the next time the app starts, or 0. */
data class RulesState(val inUse: Int = 0, val ready: Int = 0)

/**
 * The warning signs and the language model, kept fresh without a new app. They are fetched from the ScamShield website while there is
 * internet and are used without it. Nothing about the person or the phone is sent. New rules are used only if they arrive whole, were
 * made for this version of the engine, and give the expected answers on this phone. Otherwise the app keeps what it has.
 */
@Singleton
class Rules @Inject constructor(@ApplicationContext ctx: Context, private val api: ApiProvider) {
    private val dir = File(ctx.filesDir, "rules")
    private val _s = MutableStateFlow(RulesState()); val state = _s.asStateFlow()

    /** The checker for this run of the app: the newest rules on the phone, or the ones the app came with. */
    fun engine(): Analyzer {
        val a = runCatching { saved()?.let { m -> if (m.engine != Analyzer.RULES || m.revision <= DetectionAssets.data.revision) null else build(File(dir, DETECTION).readText(), File(dir, MODEL).readText()) } }.getOrNull()
        if (a == null) dir.deleteRecursively()   // older than the app, or not readable
        return (a ?: Analyzer()).also { _s.value = RulesState(it.d.revision) }
    }
    private fun saved(): RuleManifest? = File(dir, MANIFEST).takeIf { it.exists() }?.let { EngineJson.decodeFromString(RuleManifest.serializer(), it.readText()) }

    /** Fetches newer rules, if there are any. False when that did not work and should be tried again. */
    suspend fun update(site: String = BuildConfig.SITE_URL): Boolean = withContext(Dispatchers.IO) {
        try {
            val base = "${api.siteAddress(site)}rules/${Analyzer.RULES}/"
            val text = get(base + MANIFEST, MAX); val m = EngineJson.decodeFromString(RuleManifest.serializer(), text)
            if (m.engine != Analyzer.RULES || m.revision <= maxOf(_s.value.inUse, _s.value.ready, DetectionAssets.data.revision)) return@withContext true
            val d = whole(get(base + DETECTION, m.detection.size), m.detection); val l = whole(get(base + MODEL, m.model.size), m.model)
            if (!trusted(build(d, l), m)) return@withContext false
            val fresh = File(dir.path + ".new").apply { deleteRecursively(); mkdirs() }
            File(fresh, DETECTION).writeText(d); File(fresh, MODEL).writeText(l); File(fresh, MANIFEST).writeText(text)
            dir.deleteRecursively(); if (!fresh.renameTo(dir)) throw IOException("rename")
            _s.value = _s.value.copy(ready = m.revision); true
        } catch (_: IOException) { false } catch (_: SerializationException) { false } catch (_: IllegalArgumentException) { false }   // the last one includes a pattern this phone cannot read
    }
    private fun get(url: String, most: Int): String = api.http.newCall(Request.Builder().url(url).build()).execute().use { r ->
        if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
        val s = r.body!!.source(); if (s.request(minOf(most, MAX) + 1L)) throw IOException("too large"); s.readUtf8()
    }

    companion object {
        private const val MANIFEST = "manifest.json"; private const val DETECTION = "detection.json"; private const val MODEL = "model.json"; private const val MAX = 4_000_000
        fun whole(body: String, f: RuleFile): String = body.also { if (MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) } != f.sha256) throw IOException("damaged") }
        fun build(detection: String, model: String) = Analyzer(EngineJson.decodeFromString(DetectionData.serializer(), detection), EngineJson.decodeFromString(ModelData.serializer(), model))
        fun trusted(a: Analyzer, m: RuleManifest) = a.d.revision == m.revision && m.probes.isNotEmpty() && m.probes.all { p -> a.message(p.text).let { it.score == p.score && it.verdict.orEmpty() == p.verdict } }
    }
}
