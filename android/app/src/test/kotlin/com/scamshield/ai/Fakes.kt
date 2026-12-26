package com.scamshield.ai

import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.AnalyzeRequest
import com.scamshield.ai.data.remote.AnalyzeResponse
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Reversible but visibly not plain text, so tests can prove content is sealed before storage. */
class FakeCrypto : CryptoBox { override fun seal(plain: String) = plain.toByteArray().map { (it + 1).toByte() }.toByteArray(); override fun open(sealed: ByteArray) = String(sealed.map { (it - 1).toByte() }.toByteArray()) }
class FakeStore(s: Settings = Settings()) : SettingsStore {
    override val settings = MutableStateFlow(s); override val session = MutableStateFlow<Session?>(null)
    override suspend fun update(f: (Settings) -> Settings) = settings.update(f)
    override suspend fun setSession(s: Session?) { session.value = s }
    override suspend fun clear() { settings.value = Settings(onboarded = true); session.value = null }
}
class FakeScanDao : ScanDao {
    val rows = MutableStateFlow<Map<String, ScanEntity>>(emptyMap())
    override suspend fun put(e: ScanEntity) = rows.update { it + (e.id to e) }
    override suspend fun get(id: String) = rows.value[id]
    override fun saved(limit: Int) = rows.map { r -> r.values.filter { it.saved }.sortedByDescending { it.createdAt }.take(limit) }
    override suspend fun setSaved(id: String, saved: Boolean) = rows.update { r -> r[id]?.let { r + (id to it.copy(saved = saved)) } ?: r }
    override suspend fun delete(id: String) = rows.update { it - id }
    override suspend fun deleteAll() { rows.value = emptyMap() }
    override suspend fun purge(before: Long) = rows.update { r -> r.filterValues { it.saved || it.createdAt >= before } }
    override fun levels(): Flow<List<LevelCount>> = rows.map { r -> r.values.filter { it.saved }.groupBy { it.level }.map { LevelCount(it.key, it.value.size) } }
    override fun categories(): Flow<List<CategoryCount>> = rows.map { emptyList() }
}
class FakeAlertDao(var rows: List<AlertEntity> = emptyList()) : AlertDao {
    override suspend fun putAll(e: List<AlertEntity>) { rows = rows + e }
    override suspend fun clear(source: String) { rows = rows.filter { it.source != source } }
    override suspend fun bySite(keys: List<String>) = rows.filter { it.siteKey in keys }
    override suspend fun search(q: String) = rows.filter { it.name.contains(q, true) }
    override fun count(): Flow<Int> = MutableStateFlow(rows.size)
    override fun lastFetch(): Flow<Long?> = MutableStateFlow(rows.maxOfOrNull { it.fetchedAt })
}
class FakeRemote(val answer: (String, AnalyzeRequest) -> AnalyzeResponse) : RemoteAnalyzer {
    val calls = mutableListOf<Pair<String, AnalyzeRequest>>()
    override suspend fun analyze(url: String, type: ScanType, req: AnalyzeRequest): AnalyzeResponse { calls += url to req; return answer(url, req) }
}
