package com.scamshield.ai.data

import com.scamshield.ai.BuildConfig
import com.scamshield.ai.data.remote.ApiProvider
import com.scamshield.ai.data.remote.OwnerNotice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** The owner's notice, the same one as at the top of the website. Asked for when the app opens, with nothing about the person or the phone, and only while notices are on. */
@Singleton
class News @Inject constructor(private val store: SettingsStore, private val api: ApiProvider) {
    private val latest = MutableStateFlow<OwnerNotice?>(null)
    /** Null once it has ended or the person has closed it. */
    val now: Flow<OwnerNotice?> = combine(latest, store.settings) { n, s -> n?.takeIf { it.id != s.closedNotice && s.updateNotices } }

    suspend fun load(site: String = BuildConfig.SITE_URL) {
        val s = store.settings.first(); if (!s.accepted || !s.updateNotices) return
        // Without internet the one that is already shown stays.
        try { latest.value = api.site(site).notice(BuildConfig.VERSION_NAME.substringBefore('-')).notice } catch (_: IOException) { } catch (_: HttpException) { } catch (_: SerializationException) { }
    }
    suspend fun close(n: OwnerNotice) = store.update { it.copy(closedNotice = n.id) }
}
