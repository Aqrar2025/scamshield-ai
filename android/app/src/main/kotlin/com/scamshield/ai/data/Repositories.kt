package com.scamshield.ai.data

import com.scamshield.ai.data.remote.*
import com.scamshield.engine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class ScanType(val api: String) { MESSAGE("message"), URL("url"), QR("qr"), PHONE("phone") }
/** Where the result came from, and whether a chosen server could not be reached. */
enum class Origin { DEVICE, EDGE, CLOUD, DEVICE_FALLBACK, CLOUD_FALLBACK }
data class Scan(val id: String, val type: String, val content: String, val analysis: Analysis, val createdAt: Long, val saved: Boolean, val origin: Origin)

/** Remote analysis, separated so repositories can be tested without a network. */
interface RemoteAnalyzer { suspend fun analyze(url: String, type: ScanType, req: AnalyzeRequest): AnalyzeResponse }
@Singleton class RetrofitAnalyzer @Inject constructor(private val api: ApiProvider) : RemoteAnalyzer {
    override suspend fun analyze(url: String, type: ScanType, req: AnalyzeRequest) = api.authed(url).analyze(type.api, req)
}

@Singleton
class ScanRepository @Inject constructor(private val dao: ScanDao, private val alerts: AlertDao, private val crypto: CryptoBox, private val store: SettingsStore, private val remote: RemoteAnalyzer, private val engine: Analyzer) {
    /** Keys used to match an address against alert lists. Shared platforms are matched by full page, never by domain. */
    fun siteKey(url: String): String {
        val p = engine.urlAnalyzer.parse(url)
        if (!p.ok) return ""
        val shared = p.domain in SHARED || p.domain in engine.d.shorteners || engine.d.brands.any { b -> b.domains.any { p.host == it || p.host.endsWith(".$it") } }
        return if (shared) (p.host.removePrefix("www.") + p.path.trimEnd('/').lowercase()).takeIf { p.path.trim('/').isNotEmpty() }.orEmpty() else p.domain
    }

    private suspend fun localIntel(type: ScanType, content: String): Intel {
        val urls = when (type) { ScanType.PHONE -> emptyList(); ScanType.URL -> listOf(content); else -> TextFeatures.URL.findAll(TextFeatures.clean(content).text).map { it.value }.take(5).toList() }
        val keys = urls.map(::siteKey).filter { it.isNotEmpty() }
        val hits = if (keys.isEmpty()) emptyList() else alerts.bySite(keys)
        return Intel(confirmed = hits.distinctBy { it.name }.take(3).map { ConfirmedMatch(it.source, it.name) })
    }

    private suspend fun onDevice(type: ScanType, content: String): Analysis = withContext(Dispatchers.Default) {
        val intel = localIntel(type, content)
        when (type) { ScanType.MESSAGE -> engine.message(content, intel); ScanType.URL -> engine.url(content, intel); ScanType.QR -> engine.qr(content, intel); ScanType.PHONE -> engine.phone(content, intel) }
    }

    /** Content only leaves the phone when the user picked a server AND gave consent. Any failure falls back to the phone. */
    suspend fun analyze(type: ScanType, content: String, language: String = "auto"): Scan {
        val s = store.settings.first()
        val local = onDevice(type, content)
        var origin = Origin.DEVICE; var result = local
        if (s.mode != ScanMode.DEVICE && s.uploadConsent) {
            val req = AnalyzeRequest(content, shareAnonymous = s.shareAnonymous)
            val tries = buildList {
                if (s.mode == ScanMode.EDGE) { if (s.edgeUrl.isNotBlank()) add(s.edgeUrl to Origin.EDGE); if (s.cloudFallback && s.cloudUrl.isNotBlank()) add(s.cloudUrl to Origin.CLOUD_FALLBACK) }
                else if (s.cloudUrl.isNotBlank()) add(s.cloudUrl to Origin.CLOUD)
            }
            origin = Origin.DEVICE_FALLBACK
            for ((url, o) in tries) {
                val r = try { remote.analyze(url, type, req).result } catch (_: IOException) { null } catch (_: HttpException) { null } catch (_: SerializationException) { null } catch (_: IllegalArgumentException) { null }
                if (r != null) { origin = o; result = if (local.basis == "confirmed" && r.basis != "confirmed") local else r; break }
            }
        }
        if (type == ScanType.MESSAGE && (language == "other" || otherScript(content))) result = result.copy(confidence = "low", details = result.details + ("language" to "unsupported"))
        val scan = Scan(UUID.randomUUID().toString(), type.api, content, result, System.currentTimeMillis(), s.autoSave, origin)
        dao.put(seal(scan))
        return scan
    }

    private fun seal(s: Scan) = ScanEntity(s.id, s.type, s.analysis.level, s.analysis.score, s.analysis.category, s.createdAt, s.saved, s.origin.name, crypto.seal(s.content), crypto.seal(EngineJson.encodeToString(Analysis.serializer(), s.analysis)))
    private fun open(e: ScanEntity): Scan? = runCatching { Scan(e.id, e.type, crypto.open(e.content), EngineJson.decodeFromString(Analysis.serializer(), crypto.open(e.analysis)), e.createdAt, e.saved, Origin.valueOf(e.origin)) }.getOrNull()

    suspend fun get(id: String): Scan? = withContext(Dispatchers.IO) { dao.get(id)?.let(::open) }
    fun history(limit: Int = 500): Flow<List<Scan>> = dao.saved(limit).map { l -> withContext(Dispatchers.Default) { l.mapNotNull(::open) } }
    val levels: Flow<Map<String, Int>> = dao.levels().map { l -> l.associate { it.level to it.n } }
    val categories: Flow<List<CategoryCount>> = dao.categories()
    suspend fun setSaved(id: String, saved: Boolean) = dao.setSaved(id, saved)
    suspend fun delete(id: String) = dao.delete(id)
    suspend fun deleteAll() = dao.deleteAll()
    suspend fun purgeUnsaved() = dao.purge(System.currentTimeMillis() - 24 * 3600_000L)

    companion object {
        /** The model knows English and Malay. Mostly Chinese, Tamil or other scripts means the score deserves little trust. */
        fun otherScript(t: String): Boolean { val letters = t.filter { it.isLetter() }; return letters.length >= 6 && letters.count { Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN } > letters.length * .4 }
        fun filter(all: List<Scan>, query: String, type: String?, level: String?) = all.filter {
            (type == null || it.type == type) && (level == null || it.analysis.level == level) && (query.isBlank() || it.content.contains(query.trim(), true))
        }
        val SHARED = setOf("facebook.com", "instagram.com", "t.me", "telegram.me", "wa.me", "whatsapp.com", "youtube.com", "tiktok.com", "twitter.com", "x.com", "linkedin.com", "google.com", "blogspot.com", "wordpress.com", "wixsite.com", "weebly.com", "medium.com", "github.io", "linktr.ee")
    }
}

@Singleton
class IntelRepository @Inject constructor(private val alerts: AlertDao, private val api: ApiProvider, private val scans: ScanRepository, private val store: SettingsStore) {
    val count = alerts.count()
    val lastFetch = alerts.lastFetch()
    suspend fun search(q: String) = alerts.search(q.trim())

    /** Downloads Bank Negara's public list. Nothing about the user or their scans is sent. Returns the number of entries. */
    suspend fun syncBnm(): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val list = api.bnm.alerts("public/consumer-alert").data
        if (list.isEmpty()) throw IOException("empty list")
        val rows = list.filter { it.name.isNotBlank() }.flatMap { a ->
            (a.websites.orEmpty().filter { it.isNotBlank() }.ifEmpty { listOf("") }).map { w -> AlertEntity("$BNM|${a.name}|$w", a.name.trim(), w.trim(), scans.siteKey(w), BNM, a.added, now) }
        }
        alerts.replace(BNM, rows)
        list.size
    }

    private suspend fun server(): String? = store.settings.first().let { s -> (if (s.mode == ScanMode.EDGE && s.edgeUrl.isNotBlank()) s.edgeUrl else s.cloudUrl).ifBlank { null } }
    suspend fun overview(): Overview? = server()?.let { api.plain(it).overview() }
    suspend fun trends(): Trends? = server()?.let { api.plain(it).trends(30) }
    suspend fun status(url: String): SystemStatus = api.plain(url).status()
    fun normalise(url: String) = api.normalise(url)
    companion object { const val BNM = "Bank Negara Malaysia" }
}

@Singleton
class ReportRepository @Inject constructor(private val dao: ReportDao, private val crypto: CryptoBox, private val api: ApiProvider, private val store: SettingsStore) {
    val all = dao.all()
    /** Returns true when the report will be uploaded, false when it stays on this phone because no server is set up. */
    suspend fun submit(kind: String, value: String, category: String, note: String, region: String): Boolean {
        val upload = store.settings.first().cloudUrl.isNotBlank()
        dao.put(ReportEntity(UUID.randomUUID().toString(), kind, crypto.seal(value), category, crypto.seal(note), region, System.currentTimeMillis(), if (upload) "QUEUED" else "LOCAL"))
        return upload
    }
    /** Returns false if some reports should be retried later. */
    suspend fun upload(): Boolean {
        val url = store.settings.first().cloudUrl.ifBlank { return true }
        var ok = true
        for (r in dao.queued()) try {
            api.authed(url).report(ReportRequest(r.kind, crypto.open(r.value), r.category, crypto.open(r.note), r.region)); dao.setState(r.id, "SENT")
        } catch (e: HttpException) { if (e.code() in 400..499 && e.code() != 429) dao.setState(r.id, "REJECTED") else ok = false } catch (_: IOException) { ok = false }
        return ok
    }
    suspend fun deleteAll() = dao.deleteAll()
}

sealed interface AuthResult { data object Ok : AuthResult; data class Error(val kind: Kind) : AuthResult; enum class Kind { NO_SERVER, OFFLINE, BAD_LOGIN, INVALID, BAD_CODE, TOO_MANY, SERVER } }

@Singleton
class AccountRepository @Inject constructor(private val api: ApiProvider, private val store: SettingsStore) {
    val session = store.session
    private suspend fun call(f: suspend (ScamShieldApi, String) -> Unit): AuthResult {
        val url = store.settings.first().cloudUrl.ifBlank { return AuthResult.Error(AuthResult.Kind.NO_SERVER) }
        return try { f(api.plain(url), url); AuthResult.Ok } catch (e: HttpException) {
            AuthResult.Error(when (e.code()) { 401 -> AuthResult.Kind.BAD_LOGIN; 400 -> AuthResult.Kind.BAD_CODE; 409, 422 -> AuthResult.Kind.INVALID; 429 -> AuthResult.Kind.TOO_MANY; else -> AuthResult.Kind.SERVER })
        } catch (_: IOException) { AuthResult.Error(AuthResult.Kind.OFFLINE) } catch (_: SerializationException) { AuthResult.Error(AuthResult.Kind.SERVER) }
    }
    suspend fun register(email: String, pw: String, name: String) = call { a, _ -> a.register(RegisterRequest(email.trim(), pw, name.trim())) }
    suspend fun login(email: String, pw: String) = call { a, _ -> val t = a.login(LoginRequest(email.trim(), pw)); store.setSession(Session(email.trim(), t.name, t.access, t.refresh, t.verified)) }
    suspend fun verify(email: String, code: String) = call { a, _ -> a.verify(VerifyRequest(email.trim(), code.trim())); store.session.first()?.let { store.setSession(it.copy(verified = true)) } }
    suspend fun resend(email: String) = call { a, _ -> a.resend(EmailRequest(email.trim())) }
    suspend fun forgot(email: String) = call { a, _ -> a.forgot(EmailRequest(email.trim())) }
    suspend fun reset(email: String, code: String, pw: String) = call { a, _ -> a.reset(ResetRequest(email.trim(), code.trim(), pw)) }
    suspend fun logout() { store.session.first()?.let { s -> call { a, _ -> a.logout(RefreshRequest(s.refresh)) } }; store.setSession(null) }
    suspend fun deleteAccount(pw: String): AuthResult = call { _, url -> api.authed(url).deleteAccount(PasswordRequest(pw)) }.also { if (it == AuthResult.Ok) store.setSession(null) }
    suspend fun deleteServerScans(): AuthResult = call { _, url -> api.authed(url).deleteScans() }
}
