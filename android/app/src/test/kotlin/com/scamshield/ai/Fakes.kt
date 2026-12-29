package com.scamshield.ai

import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Reversible but visibly not plain text, so tests can prove content is sealed before storage. */
class FakeCrypto : CryptoBox { override fun seal(plain: String) = plain.toByteArray().map { (it + 1).toByte() }.toByteArray(); override fun open(sealed: ByteArray) = String(sealed.map { (it - 1).toByte() }.toByteArray()) }
class FakeStore(s: Settings = Settings()) : SettingsStore {
    override val settings = MutableStateFlow(s)
    override suspend fun update(f: (Settings) -> Settings) = settings.update(f)
    override suspend fun installId() = "install-id-for-tests-0001"
    override suspend fun clear() { settings.value = Settings() }
}
class FakeAccounts(a: SavedAccount = SavedAccount()) : AccountStore {
    override val account = MutableStateFlow(a)
    override suspend fun update(f: (SavedAccount) -> SavedAccount) = account.update(f)
}
class FakeScanDao : ScanDao {
    val rows = MutableStateFlow<Map<String, ScanEntity>>(emptyMap())
    /** Two rows with the same id count as equal, so the old one goes first or the flow would keep it. */
    override suspend fun put(e: ScanEntity) { rows.update { it - e.id }; rows.update { it + (e.id to e) } }
    override suspend fun get(id: String) = rows.value[id]
    override fun saved(limit: Int) = rows.map { r -> r.values.filter { it.saved }.sortedByDescending { it.createdAt }.take(limit) }
    override suspend fun setSaved(id: String, saved: Boolean) = rows.update { r -> r[id]?.let { r + (id to it.copy(saved = saved)) } ?: r }
    val left = MutableStateFlow<List<String>>(emptyList()); private val told get() = rows.value.values.filter { it.origin != "GUARD" }
    override suspend fun drop(id: String) = rows.update { it - id }
    override suspend fun dropAll() { rows.value = emptyMap() }
    override suspend fun markGone(id: String) = left.update { l -> l + told.filter { it.id == id }.map { it.id } }
    override suspend fun markAllGone() = left.update { l -> l + told.map { it.id } }
    override suspend fun unsent() = told.filter { !it.synced }.sortedBy { it.createdAt }.take(50).map { Outcome(it.id, it.type, it.level, it.score, it.category, it.createdAt) }
    override suspend fun markSent(ids: List<String>) = ids.forEach { id -> rows.value[id]?.let { put(it.copy(synced = true)) } }
    override suspend fun gone() = left.value.take(200)
    override suspend fun clearGone(ids: List<String>) = left.update { it - ids.toSet() }
    override fun pending(): Flow<Int> = combine(rows, left) { r, l -> r.values.count { !it.synced && it.origin != "GUARD" } + l.size }
    override suspend fun purge(before: Long, alertsBefore: Long) = rows.update { r -> r.filterValues { it.saved || it.createdAt >= (if (it.origin == "GUARD") alertsBefore else before) } }
    override fun levels(): Flow<List<LevelCount>> = rows.map { r -> r.values.filter { it.saved }.groupBy { it.level }.map { LevelCount(it.key, it.value.size) } }
    override fun categories(): Flow<List<CategoryCount>> = rows.map { emptyList() }
}
class FakeAlertDao(start: List<AlertEntity> = emptyList()) : AlertDao {
    private val flow = MutableStateFlow(start)
    var rows: List<AlertEntity> get() = flow.value; set(v) { flow.value = v }
    override suspend fun putAll(e: List<AlertEntity>) { rows = rows + e }
    override suspend fun clear(source: String) { rows = rows.filter { it.source != source } }
    override suspend fun bySite(keys: List<String>) = rows.filter { it.siteKey in keys }
    override suspend fun search(q: String) = rows.filter { it.name.contains(q, true) }
    override fun sources(): Flow<List<SourceInfo>> = flow.map { r -> r.groupBy { it.source }.map { (s, l) -> SourceInfo(s, l.distinctBy { it.name }.size, l.maxOf { it.fetchedAt }) } }
    override fun newest(limit: Int): Flow<List<AlertEntity>> = flow.map { r -> r.sortedByDescending { it.addedOn }.take(limit) }
}
class FakeRemote(val many: (BatchRequest) -> BatchResponse = { error("no batch expected") }, val answer: (String, AnalyzeRequest) -> AnalyzeResponse) : RemoteAnalyzer {
    val calls = mutableListOf<Pair<String, AnalyzeRequest>>(); val batches = mutableListOf<BatchRequest>()
    override suspend fun analyze(url: String, type: ScanType, req: AnalyzeRequest): AnalyzeResponse { calls += url to req; return answer(url, req) }
    override suspend fun batch(url: String, req: BatchRequest): BatchResponse { batches += req; return many(req) }
}
