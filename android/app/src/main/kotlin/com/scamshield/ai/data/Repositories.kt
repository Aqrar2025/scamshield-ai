package com.scamshield.ai.data

import com.scamshield.ai.BuildConfig
import com.scamshield.ai.data.remote.*
import com.scamshield.engine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class ScanType(val api: String) { MESSAGE("message"), URL("url"), QR("qr"), PHONE("phone") }
/** Where the result came from. GUARD is live protection, which always runs on the phone. */
enum class Origin { DEVICE, SERVER, GUARD }
data class Scan(val id: String, val type: String, val content: String, val analysis: Analysis, val createdAt: Long, val saved: Boolean, val origin: Origin)

/** The chosen server did not give a result. The app says so instead of quietly checking somewhere else. */
class ServerException(val kind: Kind) : Exception(kind.name) { enum class Kind { OFFLINE, BUSY, FAILED } }

/** Remote analysis, separated so repositories can be tested without a network. */
interface RemoteAnalyzer {
    suspend fun analyze(url: String, type: ScanType, req: AnalyzeRequest): AnalyzeResponse
    suspend fun batch(url: String, req: BatchRequest): BatchResponse
}
@Singleton class RetrofitAnalyzer @Inject constructor(private val api: ApiProvider) : RemoteAnalyzer {
    override suspend fun analyze(url: String, type: ScanType, req: AnalyzeRequest) = api.scans(url).analyze(type.api, req)
    override suspend fun batch(url: String, req: BatchRequest) = api.scans(url).batch(req)
}

@Singleton
class ScanRepository @Inject constructor(private val dao: ScanDao, private val alerts: AlertDao, private val crypto: CryptoBox, private val store: SettingsStore, private val remote: RemoteAnalyzer, private val engine: Analyzer, private val deep: Deep = Deep.None) {
    /** Keys used to match an address against alert lists. Shared platforms are matched by full page, never by domain. */
    fun siteKey(url: String): String {
        val p = engine.urlAnalyzer.parse(url)
        if (!p.ok) return ""
        val shared = p.domain in SHARED || p.domain in engine.d.shorteners || engine.d.brands.any { b -> b.domains.any { p.host == it || p.host.endsWith(".$it") } }
        return if (shared) (p.host.removePrefix("www.") + p.path.trimEnd('/').lowercase()).takeIf { p.path.trim('/').isNotEmpty() }.orEmpty() else p.domain
    }
    fun phoneKey(number: String, home: String = "MY"): String = engine.phoneAnalyzer.analyze(number, home).let { if (it.valid && it.kind != "short_code") "tel:${it.e164}" else "" }

    private suspend fun localIntel(type: ScanType, content: String, home: String): Intel {
        val keys = when (type) {
            ScanType.PHONE -> listOf(phoneKey(content, home))
            ScanType.URL -> listOf(siteKey(content))
            else -> TextFeatures.URL.findAll(TextFeatures.clean(content).text).map { siteKey(it.value) }.take(5).toList()
        }.filter { it.isNotEmpty() }
        val hits = if (keys.isEmpty()) emptyList() else alerts.bySite(keys)
        return Intel(confirmed = hits.distinctBy { it.name }.take(3).map { ConfirmedMatch(it.source, it.name) })
    }

    private suspend fun onDevice(type: ScanType, content: String, home: String, background: Boolean = false): Analysis = withContext(Dispatchers.Default) {
        val intel = localIntel(type, content, home)
        // Live protection keeps to the small model: it runs all day, and the large one would use too much battery.
        val reader = if (background || type == ScanType.URL || type == ScanType.PHONE) null else deep.reader()
        when (type) { ScanType.MESSAGE -> engine.message(content, intel, reader = reader); ScanType.URL -> engine.url(content, intel); ScanType.QR -> engine.qr(content, intel, reader = reader); ScanType.PHONE -> engine.phone(content, intel, home = home) }
    }

    private suspend fun <T> server(f: suspend () -> T): T = try { f() }
        catch (e: HttpException) { throw ServerException(if (e.code() == 429) ServerException.Kind.BUSY else ServerException.Kind.FAILED) }
        catch (_: IOException) { throw ServerException(ServerException.Kind.OFFLINE) }
        catch (_: SerializationException) { throw ServerException(ServerException.Kind.FAILED) }
        catch (_: IllegalArgumentException) { throw ServerException(ServerException.Kind.FAILED) }

    /**
     * Runs one check in the place the user chose. With the server chosen, nothing is analysed on the phone and a failure
     * throws [ServerException]. forceDevice is set only when the user asks for a check on the phone after such a failure.
     */
    suspend fun analyze(type: ScanType, content: String, language: String = "auto", ui: String = "en", forceDevice: Boolean = false): Scan {
        val s = store.settings.first()
        // A Wi-Fi code holds a password, so it never leaves the phone.
        val onServer = s.usesServer && !forceDevice && !(type == ScanType.QR && QrAnalyzer.classify(content).kind == "wifi")
        var result = if (onServer) server { remote.analyze(s.serverUrl, type, AnalyzeRequest(content, ui, s.homeRegion)).result } else onDevice(type, content, s.homeRegion)
        // The engine notices other languages by itself. This is for someone who said so, about a text it took for one it knows.
        if (type == ScanType.MESSAGE && language == "other" && result.level == "low" && result.verdict == null) result = result.copy(score = 0, contributions = emptyMap(), details = result.details + ("verdict" to "unread"), actions = engine.d.verdicts.getValue("unread").actions)
        return keep(type, content, result, s.autoSave, if (onServer) Origin.SERVER else Origin.DEVICE)
    }

    /** Several links or numbers at once, in the order they were typed. */
    suspend fun analyzeMany(type: ScanType, items: List<String>, ui: String = "en"): List<Scan> {
        require(type == ScanType.URL || type == ScanType.PHONE)
        val s = store.settings.first(); val list = items.distinct().take(Batch.MAX)
        if (!s.usesServer) return list.map { keep(type, it, onDevice(type, it, s.homeRegion), s.autoSave, Origin.DEVICE) }
        return server { remote.batch(s.serverUrl, BatchRequest(type.api, list, ui, s.homeRegion)).items }.map { keep(type, it.content, it.result, s.autoSave, Origin.SERVER) }
    }

    /** Live protection: always on the phone, and stored only when it is worth a warning. */
    suspend fun guard(text: String): Scan? {
        val a = onDevice(ScanType.MESSAGE, text, store.settings.first().homeRegion, background = true)
        return if (a.level == "high" || a.level == "critical") keep(ScanType.MESSAGE, text, a, false, Origin.GUARD) else null
    }

    private suspend fun keep(type: ScanType, content: String, a: Analysis, saved: Boolean, origin: Origin) =
        Scan(UUID.randomUUID().toString(), type.api, content, a, System.currentTimeMillis(), saved, origin).also { dao.put(seal(it)); if (origin != Origin.GUARD) store.update { s -> s.counted(a.level == "high" || a.level == "critical") } }

    /** An unread message has no result, so there is nothing for the account to hear. */
    private fun seal(s: Scan) = ScanEntity(s.id, s.type, s.analysis.level, s.analysis.score, s.analysis.category, s.createdAt, s.saved, s.origin.name, crypto.seal(s.content), crypto.seal(EngineJson.encodeToString(Analysis.serializer(), s.analysis)), synced = s.analysis.verdict == "unread")
    /** Version 1 had more kinds of origin. They all map to one of today's. */
    private fun origin(v: String) = Origin.entries.firstOrNull { it.name == v } ?: if (v.startsWith("CLOUD") || v == "EDGE") Origin.SERVER else Origin.DEVICE
    private fun open(e: ScanEntity): Scan? = runCatching { Scan(e.id, e.type, crypto.open(e.content), EngineJson.decodeFromString(Analysis.serializer(), crypto.open(e.analysis)), e.createdAt, e.saved, origin(e.origin)) }.getOrNull()

    /** Puts a second opinion in place of the phone's own result. It is the same scan, saved or not as before. */
    suspend fun replace(s: Scan, a: Analysis): Scan = s.copy(analysis = a, origin = Origin.SERVER).also { dao.put(seal(it)) }
    suspend fun get(id: String): Scan? = withContext(Dispatchers.IO) { dao.get(id)?.let(::open) }
    fun history(limit: Int = 500): Flow<List<Scan>> = dao.saved(limit).map { l -> withContext(Dispatchers.Default) { l.mapNotNull(::open) } }
    val levels: Flow<Map<String, Int>> = dao.levels().map { l -> l.associate { it.level to it.n } }
    suspend fun setSaved(id: String, saved: Boolean) = dao.setSaved(id, saved)
    suspend fun delete(id: String) = dao.delete(id)
    suspend fun deleteAll() = dao.deleteAll()
    suspend fun purgeUnsaved() = System.currentTimeMillis().let { dao.purge(it - DAY, it - 7 * DAY) }

    companion object {
        const val DAY = 24 * 3600_000L
        fun filter(all: List<Scan>, query: String, type: String?, level: String?) = all.filter {
            (type == null || it.type == type) && (level == null || it.analysis.level == level) && (query.isBlank() || it.content.contains(query.trim(), true))
        }
        val SHARED = setOf("facebook.com", "instagram.com", "t.me", "telegram.me", "wa.me", "whatsapp.com", "youtube.com", "tiktok.com", "twitter.com", "x.com", "linkedin.com", "google.com", "blogspot.com", "wordpress.com", "wixsite.com", "weebly.com", "medium.com", "github.io", "linktr.ee")
    }
}

/** Official alert lists only. User reports and model results never end up here. */
@Singleton
class IntelRepository @Inject constructor(private val alerts: AlertDao, private val api: ApiProvider, private val feed: AlertFeed, private val scans: ScanRepository) {
    val sources: Flow<Map<OfficialList, SourceInfo>> = alerts.sources().map { l -> OfficialList.entries.mapNotNull { o -> l.firstOrNull { it.source == o.source }?.let { o to it } }.toMap() }
    fun newest(limit: Int) = alerts.newest(limit)
    suspend fun search(q: String) = alerts.search(q.trim())

    /** Downloads one list. Nothing about the user or their scans is sent. Returns the number of names. */
    suspend fun sync(list: OfficialList): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val got = feed.download(list).filter { it.name.isNotBlank() }
        if (got.isEmpty()) throw IOException("empty list")   // keep the copy we have
        alerts.replace(list.source, rows(list, got, now))
        got.distinctBy { it.name }.size
    }

    fun rows(list: OfficialList, got: List<AlertEntry>, now: Long): List<AlertEntity> = got.flatMap { a ->
        val name = a.name.trim()
        val sites = a.websites.filter { it.isNotBlank() }.map { it.trim() to scans.siteKey(it) } + a.phones.map { it.trim() to scans.phoneKey(it) }.filter { it.second.isNotEmpty() }
        sites.ifEmpty { listOf("" to "") }.map { (shown, key) -> AlertEntity("${list.source}|$name|$shown", name, shown, key, list.source, a.addedOn, now) }
    }

    suspend fun status(url: String): SystemStatus = api.plain(url).status()
    fun normalise(url: String) = api.normalise(url)
}

@Singleton
class ReportRepository @Inject constructor(private val dao: ReportDao, private val crypto: CryptoBox, private val api: ApiProvider, private val store: SettingsStore) {
    val all = dao.all()
    /** Returns true when the report will be uploaded, false when it stays on this phone because the server is not in use. */
    suspend fun submit(kind: String, value: String, category: String, note: String): Boolean {
        val upload = store.settings.first().usesServer
        dao.put(ReportEntity(UUID.randomUUID().toString(), kind, crypto.seal(value), category, crypto.seal(note), "", System.currentTimeMillis(), if (upload) "QUEUED" else "LOCAL"))
        return upload
    }
    private val sending = Mutex()
    /** Returns false if some reports should be retried later. One run at a time, so nothing is sent twice. */
    suspend fun upload(): Boolean = sending.withLock {
        val s = store.settings.first(); if (!s.usesServer) return true
        var ok = true
        for (r in dao.queued()) try {
            api.plain(s.serverUrl).report(ReportRequest(store.installId(), r.kind, crypto.open(r.value), r.category, crypto.open(r.note))); dao.setState(r.id, "SENT")
        } catch (e: HttpException) { if (e.code() in 400..499 && e.code() != 429) dao.setState(r.id, "REJECTED") else ok = false } catch (_: IOException) { ok = false }
        ok
    }
    /** Asks the server to erase every report this phone sent, then clears the list. False when the server did not answer. */
    suspend fun forget(): Boolean {
        val s = store.settings.first(); val sent = dao.all().first().any { it.state == "SENT" }
        if (sent && s.serverUrl.isNotBlank()) try { api.plain(s.serverUrl).forget(ForgetRequest(store.installId())) } catch (_: HttpException) { return false } catch (_: IOException) { return false }
        dao.deleteAll(); return true
    }
    suspend fun deleteAll() = dao.deleteAll()

    /** "Was this right?". True once the website has it. Nothing is stored on the phone, and the text that was checked is not in the request. */
    suspend fun answer(s: Scan, answer: String, site: String = BuildConfig.SITE_URL): Boolean = try {
        api.site(site).feedback(BuildConfig.VERSION_NAME.substringBefore('-'), reply(s, answer)); true
    } catch (_: IOException) { false } catch (_: HttpException) { false } catch (_: SerializationException) { false }

    companion object { /** All that an answer holds. */ fun reply(s: Scan, answer: String) = FeedbackRequest(s.type, s.analysis.level, s.analysis.score, s.analysis.category, s.analysis.modelVersion, answer) }
}
