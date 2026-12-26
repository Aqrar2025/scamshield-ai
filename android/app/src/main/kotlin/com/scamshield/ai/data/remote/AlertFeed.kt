package com.scamshield.ai.data.remote

import com.scamshield.engine.EngineJson
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class AlertEntry(val name: String, val websites: List<String>, val addedOn: String = "")

/**
 * Bank Negara Malaysia's Financial Consumer Alert list.
 *
 * Bank Negara's own API address is tried first. It answered 404 when checked in December 2026, so the app falls back
 * to the copy OpenSanctions republishes daily (CC BY-NC 4.0: attribution, non-commercial use). See docs/INTEGRATIONS.md.
 */
@Singleton
class AlertFeed @Inject constructor(private val api: ApiProvider) {
    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    /** Blocking parts run on the caller's IO dispatcher. */
    suspend fun download(): List<AlertEntry> {
        val official = try { api.bnm.alerts("public/consumer-alert").data.map { AlertEntry(it.name, it.websites.orEmpty(), it.added) } } catch (_: HttpException) { emptyList() } catch (_: IOException) { emptyList() } catch (_: SerializationException) { emptyList() }
        if (official.isNotEmpty()) return official
        return http.newCall(Request.Builder().url(COPY).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.body!!.charStream().buffered().useLines { parse(it) }
        }
    }

    companion object {
        const val COPY = "https://data.opensanctions.org/datasets/latest/my_consumer_alert_list/targets.nested.json"

        /** One JSON object per line. Unknown fields are ignored and unreadable lines are skipped. */
        fun parse(lines: Sequence<String>): List<AlertEntry> = lines.filter { it.isNotBlank() }.mapNotNull { line ->
            try {
                val o = EngineJson.parseToJsonElement(line).jsonObject; val p = o["properties"] as? JsonObject
                val name = (o["caption"] as? JsonPrimitive)?.contentOrNull ?: p.texts("name").firstOrNull()
                if (name.isNullOrBlank()) null else AlertEntry(name.trim(), p.texts("website"), p.texts("createdAt").firstOrNull().orEmpty())
            } catch (_: SerializationException) { null } catch (_: IllegalArgumentException) { null }
        }.toList()

        private fun JsonObject?.texts(k: String) = (this?.get(k) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null } }
    }
}
