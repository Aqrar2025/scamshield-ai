package com.scamshield.ai.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.scamshield.ai.BuildConfig
import com.scamshield.ai.data.remote.ApiProvider
import com.scamshield.ai.data.remote.FeedbackRequest
import com.scamshield.engine.EngineJson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Whether the phone has a connection right now. It says nothing about whether a certain website answers. */
@Singleton
class Online @Inject constructor(@ApplicationContext ctx: Context) {
    private val cm = ctx.getSystemService(ConnectivityManager::class.java)
    fun check(): Boolean = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    val now: Flow<Boolean> = callbackFlow {
        val c = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(true) }
            // Asking Android here can still name the lost network. Another one would have been announced with onAvailable instead.
            override fun onLost(network: Network) { trySend(false) }
        }
        trySend(check()); cm.registerDefaultNetworkCallback(c); awaitClose { cm.unregisterNetworkCallback(c) }
    }.distinctUntilChanged()
}

/** What waits for internet. [opinions]: the id of a check and the language to answer in, never what was checked. [answers]: replies to "Was this right?". */
@Serializable data class Waiting(val opinions: Map<String, String> = emptyMap(), val answers: List<FeedbackRequest> = emptyList())

interface WaitingStore { val waiting: Flow<Waiting>; suspend fun update(f: (Waiting) -> Waiting) }
private val Context.laterStore by preferencesDataStore("later")
@Singleton
class DataStoreWaiting @Inject constructor(@ApplicationContext private val ctx: Context) : WaitingStore {
    private val slot = stringPreferencesKey("waiting")
    private fun open(v: String?) = v?.let { runCatching { EngineJson.decodeFromString(Waiting.serializer(), it) }.getOrNull() } ?: Waiting()
    override val waiting = ctx.laterStore.data.map { open(it[slot]) }.distinctUntilChanged()
    override suspend fun update(f: (Waiting) -> Waiting) { ctx.laterStore.edit { p -> val n = f(open(p[slot])); if (n == Waiting()) p.remove(slot) else p[slot] = EngineJson.encodeToString(Waiting.serializer(), n) } }
}

/** Does what the person asked for while there was no internet, once there is. Nothing gets in here by itself: each entry is a button that was pressed. */
@Singleton
class Later @Inject constructor(private val store: WaitingStore, private val scans: ScanRepository, private val account: AccountRepository, private val settings: SettingsStore, private val api: ApiProvider) {
    private val one = Mutex()
    val waiting = store.waiting
    suspend fun ask(id: String, language: String) = store.update { it.copy(opinions = it.opinions + (id to language)) }
    suspend fun cancel(id: String) = store.update { it.copy(opinions = it.opinions - id) }
    suspend fun answer(s: Scan, answer: String) = store.update { it.copy(answers = (it.answers + ReportRepository.reply(s, answer)).takeLast(50)) }
    suspend fun clear() = store.update { Waiting() }

    /** False when something is left to try again. [arrived] is told about every second opinion that came. */
    suspend fun flush(site: String = BuildConfig.SITE_URL, arrived: suspend (Scan) -> Unit = {}): Boolean = one.withLock {
        var ok = true
        for (a in store.waiting.first().answers) {
            try { api.site(site).feedback(BuildConfig.VERSION_NAME.substringBefore('-'), a) }
                catch (_: IOException) { ok = false; break } catch (e: HttpException) { if (e.code() == 429 || e.code() >= 500) { ok = false; break } } catch (_: SerializationException) { }
            store.update { it.copy(answers = it.answers - a) }
        }
        for ((id, language) in store.waiting.first().opinions) {
            val s = scans.get(id); if (s == null || s.origin != Origin.DEVICE) { cancel(id); continue }   // deleted meanwhile, or already answered
            when (val r = account.opinion(s, language, settings.settings.first().homeRegion, site)) {
                is OpinionResult.Done -> { val now = scans.get(id); if (now != null) arrived(scans.replace(now, r.analysis)); cancel(id) }
                OpinionResult.Failed.OFFLINE, OpinionResult.Failed.WAIT, OpinionResult.Failed.NO_ANSWER -> ok = false
                else -> cancel(id)   // signed out, or none left this month: the result screen says so when it is opened
            }
        }
        ok
    }
}
