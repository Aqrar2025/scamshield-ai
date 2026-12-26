package com.scamshield.ai.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import android.util.Base64
import com.scamshield.ai.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode { DARK, LIGHT, SYSTEM }
/** Where analysis happens. DEVICE needs no network at all. */
enum class ScanMode { DEVICE, EDGE, CLOUD }

data class Settings(
    val onboarded: Boolean = false, val theme: ThemeMode = ThemeMode.DARK, val mode: ScanMode = ScanMode.DEVICE, val edgeUrl: String = "", val cloudUrl: String = BuildConfig.DEFAULT_API_URL,
    val uploadConsent: Boolean = false, val cloudFallback: Boolean = false, val shareAnonymous: Boolean = false, val autoSave: Boolean = false, val alertSync: Boolean = false,
    val notifications: Boolean = false, val appLock: Boolean = false,
)
data class Session(val email: String, val name: String, val access: String, val refresh: String, val verified: Boolean)

interface SettingsStore {
    val settings: Flow<Settings>
    val session: Flow<Session?>
    suspend fun update(f: (Settings) -> Settings)
    suspend fun setSession(s: Session?)
    suspend fun clear()
}

private val Context.store by preferencesDataStore("settings")

@Singleton
class DataStoreSettings @Inject constructor(@ApplicationContext private val ctx: Context, private val crypto: CryptoBox) : SettingsStore {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded"); val theme = stringPreferencesKey("theme"); val mode = stringPreferencesKey("mode")
        val edge = stringPreferencesKey("edge_url"); val cloud = stringPreferencesKey("cloud_url"); val consent = booleanPreferencesKey("upload_consent")
        val fallback = booleanPreferencesKey("cloud_fallback"); val anon = booleanPreferencesKey("share_anonymous"); val auto = booleanPreferencesKey("auto_save")
        val sync = booleanPreferencesKey("alert_sync"); val notif = booleanPreferencesKey("notifications"); val lock = booleanPreferencesKey("app_lock"); val session = stringPreferencesKey("session")
    }
    private fun read(p: Preferences) = Settings(
        p[K.onboarded] ?: false, p[K.theme]?.let(ThemeMode::valueOf) ?: ThemeMode.DARK, p[K.mode]?.let(ScanMode::valueOf) ?: ScanMode.DEVICE, p[K.edge].orEmpty(), p[K.cloud] ?: BuildConfig.DEFAULT_API_URL,
        p[K.consent] ?: false, p[K.fallback] ?: false, p[K.anon] ?: false, p[K.auto] ?: false, p[K.sync] ?: false, p[K.notif] ?: false, p[K.lock] ?: false,
    )
    override val settings = ctx.store.data.map(::read).distinctUntilChanged()
    override val session = ctx.store.data.map { p ->
        p[K.session]?.let { s -> runCatching { crypto.open(Base64.decode(s, Base64.NO_WRAP)).split('\n').let { Session(it[0], it[1], it[2], it[3], it[4].toBoolean()) } }.getOrNull() }
    }.distinctUntilChanged()

    override suspend fun update(f: (Settings) -> Settings) {
        ctx.store.edit { p ->
            val n = f(read(p))
            p[K.onboarded] = n.onboarded; p[K.theme] = n.theme.name; p[K.mode] = n.mode.name; p[K.edge] = n.edgeUrl; p[K.cloud] = n.cloudUrl; p[K.consent] = n.uploadConsent
            p[K.fallback] = n.cloudFallback; p[K.anon] = n.shareAnonymous; p[K.auto] = n.autoSave; p[K.sync] = n.alertSync; p[K.notif] = n.notifications; p[K.lock] = n.appLock
        }
    }
    override suspend fun setSession(s: Session?) {
        ctx.store.edit { p ->
            if (s == null) p.remove(K.session)
            else p[K.session] = Base64.encodeToString(crypto.seal(listOf(s.email, s.name.replace('\n', ' '), s.access, s.refresh, s.verified.toString()).joinToString("\n")), Base64.NO_WRAP)
        }
    }
    override suspend fun clear() { ctx.store.edit { it.clear(); it[K.onboarded] = true } }
}
