package com.scamshield.ai.guard

import com.scamshield.ai.BuildConfig
import com.scamshield.ai.data.SettingsStore
import com.scamshield.ai.data.remote.ApiProvider
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks the chosen server, on launch, whether a newer build is out, and raises a notification if so.
 * This is the no-account path. If a Firebase project is configured (see docs/INTEGRATIONS.md), the server
 * can also push the same notice through FCM, so a user who has not opened the app still hears about it.
 * Nothing about the phone is sent: it only reads the public status endpoint.
 */
@Singleton
class Updates @Inject constructor(private val store: SettingsStore, private val api: ApiProvider, private val alerts: Alerts) {
    suspend fun check() {
        val s = store.settings.first()
        if (!s.accepted) return
        val url = s.serverUrl
        if (url.isBlank()) return
        val status = try { api.plain(url).status() } catch (_: IOException) { return } catch (_: HttpException) { return } catch (_: SerializationException) { return }
        if (status.latestAppVersion > BuildConfig.VERSION_CODE) alerts.update(status.releaseUrl)
    }
}
