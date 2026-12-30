package com.scamshield.ai.data

import android.content.Context
import android.telephony.TelephonyManager
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.scamshield.ai.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode { DARK, LIGHT, SYSTEM }
/** Where checks run. The chosen place is the only place: there is no silent switch from one to the other. */
enum class ScanMode { DEVICE, SERVER }
/** Raise this when the terms or the privacy policy change in a way people must agree to again. */
const val TERMS_VERSION = 10

data class Settings(
    val terms: Int = 0, val onboarded: Boolean = false, val theme: ThemeMode = ThemeMode.DARK,
    val mode: ScanMode = ScanMode.DEVICE, val serverUrl: String = BuildConfig.DEFAULT_API_URL, val uploadConsent: Boolean = false,
    val autoSave: Boolean = false, val alertSync: Boolean = true, val notifications: Boolean = false, val appLock: Boolean = false,
    val guard: Boolean = false, val guardMessages: Boolean = true, val trustedApps: Set<String> = emptySet(),
    /** Notices about new app versions, on unless switched off. */
    val updateNotices: Boolean = true, val askedNotify: Boolean = false,
    /** Newest version this phone was already told about, so nobody is told twice. */
    val toldVersion: Int = 0,
    /** The last notice from the owner that the person closed. */
    val closedNotice: String = "",
    /** How many things were checked in one week, and how many looked risky. Only these numbers are kept, and only on the phone. */
    val week: Long = 0, val weekChecked: Int = 0, val weekRisky: Int = 0,
    /** Country assumed for numbers without a country code. */
    val homeRegion: String = "MY",
) {
    val accepted get() = terms >= TERMS_VERSION
    val usesServer get() = mode == ScanMode.SERVER && uploadConsent && serverUrl.isNotBlank()
    val guarding get() = accepted && guard
    fun counted(risky: Boolean, now: Long = thisWeek()): Settings = (if (week == now) this else copy(week = now, weekChecked = 0, weekRisky = 0)).let { it.copy(weekChecked = it.weekChecked + 1, weekRisky = it.weekRisky + if (risky) 1 else 0) }
    companion object { /** Weeks start on Monday. */ fun thisWeek(day: java.time.LocalDate = java.time.LocalDate.now()) = Math.floorDiv(day.toEpochDay() + 3, 7L) }
}

interface SettingsStore {
    val settings: Flow<Settings>
    suspend fun update(f: (Settings) -> Settings)
    /** Random value that lets the server count one phone once. It is not linked to a person or to the device. */
    suspend fun installId(): String
    suspend fun clear()
}

private val Context.store by preferencesDataStore("settings")

@Singleton
class DataStoreSettings @Inject constructor(@ApplicationContext private val ctx: Context) : SettingsStore {
    private object K {
        val terms = intPreferencesKey("terms"); val onboarded = booleanPreferencesKey("onboarded"); val theme = stringPreferencesKey("theme"); val mode = stringPreferencesKey("mode")
        val server = stringPreferencesKey("cloud_url"); val consent = booleanPreferencesKey("upload_consent_neon")   // consent given for an earlier server does not carry over
        val notice = stringPreferencesKey("closed_notice"); val told = intPreferencesKey("told_version"); val auto = booleanPreferencesKey("auto_save")
        val sync = booleanPreferencesKey("list_sync"); val notif = booleanPreferencesKey("notifications"); val lock = booleanPreferencesKey("app_lock")
        val guard = booleanPreferencesKey("guard"); val messages = booleanPreferencesKey("guard_messages"); val trusted = stringSetPreferencesKey("trusted_apps")
        val updates = booleanPreferencesKey("update_notices"); val asked = booleanPreferencesKey("asked_notify"); val home = stringPreferencesKey("home_region"); val week = longPreferencesKey("week"); val weekChecked = intPreferencesKey("week_checked"); val weekRisky = intPreferencesKey("week_risky"); val install = stringPreferencesKey("install_id")
        /** Left over from version 1, which had accounts. */
        val old = listOf(stringPreferencesKey("session"), stringPreferencesKey("edge_url"))
    }
    private val simRegion by lazy { ctx.getSystemService(TelephonyManager::class.java)?.simCountryIso?.uppercase()?.takeIf { it.length == 2 } ?: "MY" }

    /** People never type an address. Only the debug build, used by the automated tests, can point at another server. */
    private fun server(p: Preferences) = p[K.server]?.takeIf { BuildConfig.DEBUG && it.isNotBlank() } ?: BuildConfig.DEFAULT_API_URL
    private fun read(p: Preferences) = Settings(
        terms = p[K.terms] ?: 0, onboarded = p[K.onboarded] ?: false, theme = enumOr(p[K.theme], ThemeMode.DARK),
        mode = if (p[K.mode] == "CLOUD" || p[K.mode] == "SERVER") ScanMode.SERVER else ScanMode.DEVICE, serverUrl = server(p), uploadConsent = p[K.consent] ?: false,
        autoSave = p[K.auto] ?: false, alertSync = p[K.sync] ?: true, notifications = p[K.notif] ?: false, appLock = p[K.lock] ?: false,
        guard = p[K.guard] ?: false, guardMessages = p[K.messages] ?: true, trustedApps = p[K.trusted] ?: emptySet(), updateNotices = p[K.updates] ?: true, askedNotify = p[K.asked] ?: false, toldVersion = p[K.told] ?: 0, closedNotice = p[K.notice] ?: "", week = p[K.week] ?: 0, weekChecked = p[K.weekChecked] ?: 0, weekRisky = p[K.weekRisky] ?: 0, homeRegion = p[K.home] ?: simRegion,
    )
    private inline fun <reified T : Enum<T>> enumOr(v: String?, d: T): T = enumValues<T>().firstOrNull { it.name == v } ?: d
    override val settings = ctx.store.data.map(::read).distinctUntilChanged()

    override suspend fun update(f: (Settings) -> Settings) {
        ctx.store.edit { p ->
            val n = f(read(p))
            p[K.terms] = n.terms; p[K.onboarded] = n.onboarded; p[K.theme] = n.theme.name; p[K.mode] = n.mode.name; p[K.server] = n.serverUrl; p[K.consent] = n.uploadConsent
            p[K.auto] = n.autoSave; p[K.sync] = n.alertSync; p[K.notif] = n.notifications; p[K.lock] = n.appLock
            p[K.guard] = n.guard; p[K.messages] = n.guardMessages; p[K.trusted] = n.trustedApps; p[K.home] = n.homeRegion; p[K.updates] = n.updateNotices; p[K.asked] = n.askedNotify; p[K.told] = n.toldVersion; p[K.notice] = n.closedNotice; p[K.week] = n.week; p[K.weekChecked] = n.weekChecked; p[K.weekRisky] = n.weekRisky
            K.old.forEach { p.remove(it) }
        }
    }
    override suspend fun installId(): String {
        ctx.store.data.first()[K.install]?.let { return it }
        var id = ""
        ctx.store.edit { p -> id = p[K.install] ?: UUID.randomUUID().toString().also { v -> p[K.install] = v } }
        return id
    }
    /** Everything goes, including the accepted terms, so the next start is a first start. */
    override suspend fun clear() { ctx.store.edit { it.clear() } }
}
