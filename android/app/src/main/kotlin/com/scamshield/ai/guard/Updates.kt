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
    fun due(s: Settings, latest: Int, installed: Int) = s.accepted && s.updateNotices && latest > installed && latest > s.toldVersion
    /** Reads the version from a push message. Any text or address in the message is ignored. */
    fun version(data: Map<String, String>) = data["version_code"]?.trim()?.toIntOrNull() ?: 0
}

/**
 * Tells people once about each newer version. It hears about one in two ways: by asking the ScamShield server for the newest version
 * number, once a day and when the app opens, and from a Firebase message. The notice always opens the address built into the app.
 */
@Singleton
class Updates @Inject constructor(private val store: SettingsStore, private val api: ApiProvider, private val alerts: Alerts) {
    /** False when the server could not be asked. Nothing about the person or the phone is in the question. */
    suspend fun check(): Boolean {
        val s = store.settings.first()
        if (!s.accepted || !s.updateNotices || s.serverUrl.isBlank()) return true
        val latest = try { api.plain(s.serverUrl).status().latestAppVersion } catch (_: IOException) { return false } catch (_: HttpException) { return false } catch (_: SerializationException) { return false }
        tell(latest); return true
    }
    suspend fun pushed(data: Map<String, String>) = tell(UpdateRules.version(data))
    private suspend fun tell(latest: Int) {
        if (!UpdateRules.due(store.settings.first(), latest, BuildConfig.VERSION_CODE)) return
        // Not marked as told while Android hides the app's notices, so it is said once they are allowed.
        if (alerts.update(BuildConfig.RELEASE_URL)) store.update { it.copy(toldVersion = latest) }
    }
}
