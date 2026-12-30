package com.scamshield.ai.data.remote

import com.scamshield.ai.BuildConfig
import com.scamshield.engine.EngineJson
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Builds one client per server address. The address is a user setting, so it cannot be baked in. */
@Singleton
class ApiProvider @Inject constructor() {
    private val json = EngineJson.asConverterFactory("application/json".toMediaType())
    private val quick = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    /** For the sign-in requests, which are not written as an interface. */
    val http: OkHttpClient get() = quick
    /** The server may open a page in scam.ai's sandbox, which takes time, and a batch holds up to 20 of them. */
    private val patient = quick.newBuilder().readTimeout(240, TimeUnit.SECONDS).build()
    private val cache = ConcurrentHashMap<String, ScamShieldApi>()

    fun normalise(url: String): String? {
        val t = url.trim().ifEmpty { return null }
        val full = if ("://" in t) t else "https://$t"
        return full.toHttpUrlOrNull()?.toString()?.let { if (it.endsWith("/")) it else "$it/" }
    }

    fun scans(url: String): ScamShieldApi = cache.getOrPut("s:$url") { build(url, patient).create(ScamShieldApi::class.java) }
    fun plain(url: String): ScamShieldApi = cache.getOrPut("p:$url") { build(url, quick).create(ScamShieldApi::class.java) }
    val bnm: BnmApi by lazy { build("https://api.bnm.gov.my/", quick.newBuilder().readTimeout(60, TimeUnit.SECONDS).build()).create(BnmApi::class.java) }
    /** Only the emulator tests set this, to put a stand-in where the website would be. The app that people install ignores it. */
    internal var standIn: String? = null
    private fun at(url: String) = if (BuildConfig.DEBUG) standIn ?: url else url
    /** Where the website is, for files that are not part of its interface. */
    fun siteAddress(url: String): String = at(url)
    fun site(url: String): SiteApi = build(at(url), quick).create(SiteApi::class.java)
    /** A second opinion waits for scam.ai, which may open a page first. The website gives up after a minute. */
    fun slowSite(url: String): SiteApi = build(at(url), quick.newBuilder().readTimeout(75, TimeUnit.SECONDS).build()).create(SiteApi::class.java)
    private fun build(url: String, c: OkHttpClient) = Retrofit.Builder().baseUrl(url).client(c).addConverterFactory(json).build()
}
