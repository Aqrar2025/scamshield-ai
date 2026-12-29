package com.scamshield.ai.data

import com.scamshield.ai.BuildConfig
import com.scamshield.ai.data.remote.ActivityRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the account's list of checks the same as on this phone, for people who said yes to that. The date, type and result go to the
 * website, never what was checked and nothing from live protection. What could not be sent waits in the database, so nothing is missed.
 */
@Singleton
class ActivitySync @Inject constructor(private val dao: ScanDao, private val account: AccountRepository) {
    private val one = Mutex()
    private fun on(a: SavedAccount) = a.key.isNotEmpty() && a.member.sync == true
    /** How many things the account still has to hear about. 0 while nobody is signed in or saving is off. */
    val waiting: Flow<Int> = combine(dao.pending(), account.store.account) { n, a -> if (on(a)) n else 0 }.distinctUntilChanged()

    /** False when it should be tried again later. */
    suspend fun flush(site: String = BuildConfig.SITE_URL): Boolean = one.withLock {
        // Deletions made while signed out, or with saving off, concern nobody's list.
        if (!on(account.store.account.first())) { var old = dao.gone(); while (old.isNotEmpty()) { dao.clearGone(old); old = dao.gone() }; return true }
        try {
            while (true) {
                val add = dao.unsent(); val gone = dao.gone(); if (add.isEmpty() && gone.isEmpty()) return true
                if (account.tell(ActivityRequest(gone = gone, add = add), site) != true) return true   // switched off elsewhere, or signed out
                dao.markSent(add.map { it.id }); dao.clearGone(gone)
            }
        } catch (_: IOException) { } catch (_: HttpException) { } catch (_: SerializationException) { }
        false
    }
}
