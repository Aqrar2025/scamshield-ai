package com.scamshield.ai.guard

import com.scamshield.ai.BuildConfig
import com.scamshield.ai.data.Settings
import com.scamshield.ai.data.SettingsStore
import com.scamshield.ai.data.remote.ApiProvider
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Kept free of Android calls so it can be tested. */
object UpdateRules {
    fun due(s: Settings, latest: Int, installed: Int) = s.accepted && s.updateNotices && latest > installed
    /** Reads the version from a push message. Any text or address in the message is ignored. */
    fun version(data: Map<String, String>) = data["version_code"]?.trim()?.toIntOrNull() ?: 0
}

/**
 * Tells people about a newer version. It hears about one in two ways: from the server when the app opens, if checks run there, and from a
 * Firebase message, which also reaches a phone where the app is closed. The notice always opens the address built into the app.
 */
@Singleton
class Updates @Inject constructor(private val store: SettingsStore, private val api: ApiProvider, private val alerts: Alerts) {
    suspend fun check() {
        val s = store.settings.first()
        if (!s.accepted || !s.updateNotices || !s.usesServer) return
        val latest = try { api.plain(s.serverUrl).status().latestAppVersion } catch (_: IOException) { return } catch (_: HttpException) { return } catch (_: SerializationException) { return }
        tell(s, latest)
    }
    suspend fun pushed(data: Map<String, String>) = tell(store.settings.first(), UpdateRules.version(data))
    private fun tell(s: Settings, latest: Int) { if (UpdateRules.due(s, latest, BuildConfig.VERSION_CODE)) alerts.update(BuildConfig.RELEASE_URL) }
}
