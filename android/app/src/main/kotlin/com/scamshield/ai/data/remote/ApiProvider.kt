package com.scamshield.ai.data.remote

import com.scamshield.ai.data.Session
import com.scamshield.ai.data.SettingsStore
import com.scamshield.engine.EngineJson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Builds one client per server address. The address is a user setting, so it cannot be baked in. */
@Singleton
class ApiProvider @Inject constructor(private val store: SettingsStore) {
    private val json = EngineJson.asConverterFactory("application/json".toMediaType())
    private val base = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    private val cache = ConcurrentHashMap<String, ScamShieldApi>()

    fun normalise(url: String): String? {
        val t = url.trim().ifEmpty { return null }
        val full = if ("://" in t) t else "https://$t"
        return full.toHttpUrlOrNull()?.toString()?.let { if (it.endsWith("/")) it else "$it/" }
    }

    fun plain(url: String): ScamShieldApi = cache.getOrPut("p:$url") { build(url, base) }

    /** Adds the session token, and refreshes it once when it has expired. */
    fun authed(url: String): ScamShieldApi = cache.getOrPut("a:$url") {
        build(url, base.newBuilder().addInterceptor { chain ->
            val s = runBlocking { store.session.first() }
            chain.proceed(if (s == null) chain.request() else chain.request().newBuilder().header("Authorization", "Bearer ${s.access}").build())
        }.authenticator { _, r -> refresh(url, r) }.build())
    }

    @Synchronized private fun refresh(url: String, r: Response): okhttp3.Request? {
        if (r.priorResponse != null) return null
        return runBlocking {
            val s = store.session.first() ?: return@runBlocking null
            val used = r.request.header("Authorization")
            val token = if (used != "Bearer ${s.access}") s.access else try {
                val t = plain(url).refresh(RefreshRequest(s.refresh)); store.setSession(Session(s.email, t.name.ifEmpty { s.name }, t.access, t.refresh, t.verified)); t.access
            } catch (e: HttpException) { if (e.code() == 401) store.setSession(null); null } catch (_: IOException) { null }
            token?.let { r.request.newBuilder().header("Authorization", "Bearer $it").build() }
        }
    }

    val bnm: BnmApi by lazy { Retrofit.Builder().baseUrl("https://api.bnm.gov.my/").client(base.newBuilder().readTimeout(60, TimeUnit.SECONDS).build()).addConverterFactory(json).build().create(BnmApi::class.java) }
    private fun build(url: String, c: OkHttpClient) = Retrofit.Builder().baseUrl(url).client(c).addConverterFactory(json).build().create(ScamShieldApi::class.java)
}
