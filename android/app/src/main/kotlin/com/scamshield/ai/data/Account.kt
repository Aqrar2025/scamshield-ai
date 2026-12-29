package com.scamshield.ai.data

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.scamshield.ai.BuildConfig
import com.scamshield.ai.data.remote.*
import com.scamshield.engine.Analysis
import com.scamshield.engine.EngineJson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/** [key] signs this phone in. [verifier] is the secret of a sign-in that is under way in the browser. */
@Serializable data class SavedAccount(val key: String = "", val member: Member = Member(), val verifier: String = "", val startedAt: Long = 0, val updatedAt: Long = 0)

interface AccountStore {
    val account: Flow<SavedAccount>
    suspend fun update(f: (SavedAccount) -> SavedAccount)
}

private val Context.accountStore by preferencesDataStore("account")

/** One encrypted value in its own file. If Android has lost the key, the person is simply signed out. */
@Singleton
class SealedAccountStore @Inject constructor(@ApplicationContext private val ctx: Context, private val crypto: CryptoBox) : AccountStore {
    private val slot = stringPreferencesKey("account")
    private fun open(v: String?): SavedAccount = v?.let { runCatching { EngineJson.decodeFromString(SavedAccount.serializer(), crypto.open(Base64.decode(it, Base64.NO_WRAP))) }.getOrNull() } ?: SavedAccount()
    override val account = ctx.accountStore.data.map { open(it[slot]) }.distinctUntilChanged()
    override suspend fun update(f: (SavedAccount) -> SavedAccount) {
        ctx.accountStore.edit { p ->
            val n = f(open(p[slot]))
            if (n == SavedAccount()) p.remove(slot) else p[slot] = Base64.encodeToString(crypto.seal(EngineJson.encodeToString(SavedAccount.serializer(), n)), Base64.NO_WRAP)
        }
    }
}

/** What the screens show. [member] is null while nobody is signed in. [stale] means that the last try to update it failed, and that it is from [updatedAt]. */
data class AccountState(val member: Member? = null, val busy: Boolean = false, val error: AccountError? = null, val updatedAt: Long = 0, val stale: Boolean = false)
enum class AccountError { EXPIRED, OFFLINE, SIGNED_OUT }
sealed interface OpinionResult {
    data class Done(val analysis: Analysis, val left: Int) : OpinionResult
    enum class Failed : OpinionResult { SIGNED_OUT, USED_UP, WAIT, NO_ANSWER, OFFLINE }
}

/** What came back when the person changed something. [No] carries the website's own words, in both languages. */
sealed interface Reply<out T> {
    data class Ok<T>(val value: T) : Reply<T>
    data class No(val why: Message) : Reply<Nothing>
    data object Offline : Reply<Nothing>
    data object SignedOut : Reply<Nothing>
}

/**
 * The optional account, the same one as on the website. People sign in on the app's own screens (InAppSignIn), and [adopt] then gets this
 * phone a key of its own. The website is the way out for accounts those screens cannot handle: the app opens /connect there with the hash of a
 * fresh secret. After a "yes", the website sends a one-time code to the app's own link, and only the app that still has the secret can swap the
 * code for a key (PKCE, RFC 7636 and 8252). Nothing here runs unless asked for.
 */
@Singleton
class AccountRepository @Inject constructor(internal val store: AccountStore, internal val api: ApiProvider) {
    private val busy = MutableStateFlow(false); private val error = MutableStateFlow<AccountError?>(null); private val stale = MutableStateFlow(false)
    val state: Flow<AccountState> = combine(store.account, busy, error, stale) { a, b, e, o -> AccountState(a.member.takeIf { a.key.isNotEmpty() }, b, e, a.updatedAt, o) }
    private val version = BuildConfig.VERSION_NAME.substringBefore('-')

    /** The page to open in the browser. Starting again replaces an earlier try. */
    suspend fun begin(language: String, site: String = BuildConfig.SITE_URL): String {
        val v = secret(); error.value = null
        store.update { it.copy(verifier = v, startedAt = System.currentTimeMillis()) }
        return "${site}connect?c=${challenge(v)}&l=$language"
    }

    /** The website's answer. Any app or page can open that link, so it does nothing unless this phone is waiting for one. */
    suspend fun finish(code: String?, site: String = BuildConfig.SITE_URL) {
        val a = store.account.first(); if (a.verifier.isEmpty()) return
        store.update { it.copy(verifier = "", startedAt = 0) }
        if (code == null || !SHAPE.matches(code) || System.currentTimeMillis() - a.startedAt !in 0..WAIT) { error.value = AccountError.EXPIRED; return }
        busy.value = true
        try { api.site(site).token(version, TokenRequest(code, a.verifier)).let { t -> store.update { it.copy(key = t.key, member = t.member, updatedAt = System.currentTimeMillis()) }; error.value = null } }
        catch (_: IOException) { error.value = AccountError.OFFLINE } catch (e: HttpException) { error.value = if (e.code() >= 500) AccountError.OFFLINE else AccountError.EXPIRED } catch (_: SerializationException) { error.value = AccountError.OFFLINE }
        finally { busy.value = false }
    }

    /** Swaps a sign-in that Clerk has just accepted for this phone's own key, in the same two steps as through the browser. Failures go to the caller. */
    suspend fun adopt(session: String, site: String = BuildConfig.SITE_URL) {
        val v = secret(); val s = api.site(site)
        val t = s.token(version, TokenRequest(s.connect(version, "Bearer $session", ConnectRequest(challenge(v))).code, v))
        store.update { SavedAccount(t.key, t.member, updatedAt = System.currentTimeMillis()) }; error.value = null
    }

    /** Fetches the dashboard. Without internet the last known values stay, and [AccountState.stale] says so. */
    suspend fun refresh(site: String = BuildConfig.SITE_URL) {
        val key = store.account.first().key.ifEmpty { return }
        stale.value = try { val m = api.site(site).me(version, "Bearer $key"); store.update { if (it.key == key) it.copy(member = m, updatedAt = System.currentTimeMillis()) else it }; false }
        catch (e: HttpException) { if (e.code() == 401) expired(key); e.code() != 401 } catch (_: IOException) { true } catch (_: SerializationException) { true }
    }

    /** Tells the account about checks, deletions or a choice, and learns whether checks may be saved. Failures go to the caller, except that an ended key signs out. */
    suspend fun tell(b: ActivityRequest, site: String = BuildConfig.SITE_URL): Boolean? {
        val key = store.account.first().key.ifEmpty { return null }
        try { val r = api.site(site).activity(version, "Bearer $key", b); store.update { if (it.key == key) it.copy(member = it.member.copy(sync = r.sync)) else it }; return r.sync }
        catch (e: HttpException) { if (e.code() == 401) { expired(key); return null }; throw e }
    }
    /** The answer to "Save my checks?", or an empty list. False when the website did not hear it. */
    suspend fun change(sync: Boolean? = null, clear: Boolean = false, site: String = BuildConfig.SITE_URL): Boolean =
        try { tell(ActivityRequest(sync, clear), site); refresh(site); true } catch (_: HttpException) { false } catch (_: IOException) { false } catch (_: SerializationException) { false }

    /** Signs out here at once. The website is told too, so the key stops working; without internet it runs out by itself. */
    suspend fun signOut(site: String = BuildConfig.SITE_URL) {
        val key = store.account.first().key; store.update { SavedAccount() }; error.value = null
        if (key.isNotEmpty()) try { api.site(site).signOut(version, "Bearer $key") } catch (_: IOException) { } catch (_: HttpException) { } catch (_: SerializationException) { }
    }
    /** The page for managing the account. Nothing of it is stored on the phone. */
    suspend fun mine(site: String = BuildConfig.SITE_URL): Reply<MyAccount> = ask { api.slowSite(site).mine(version, it) }
    suspend fun plan(b: PlanRequest, site: String = BuildConfig.SITE_URL): Reply<PlanAnswer> = ask { api.slowSite(site).plan(version, it, b) }
    /** A new username or password, signing out other phones, or deleting the account. After deleting, this phone is signed out as well. */
    suspend fun manage(b: AccountChange, site: String = BuildConfig.SITE_URL): Reply<Message> {
        val r = ask { api.slowSite(site).change(version, it, b) }
        if (r is Reply.Ok && b.what == "delete") { store.update { SavedAccount() }; error.value = null }
        return r
    }
    private suspend fun <T> ask(f: suspend (String) -> T): Reply<T> {
        val key = store.account.first().key.ifEmpty { return Reply.SignedOut }
        return try { Reply.Ok(f("Bearer $key")) }
            catch (e: HttpException) { if (e.code() == 401) { expired(key); Reply.SignedOut } else Reply.No(words(e)) }
            catch (_: IOException) { Reply.Offline } catch (_: SerializationException) { Reply.Offline }
    }
    private fun words(e: HttpException) = try { EngineJson.decodeFromString(Message.serializer(), e.response()?.errorBody()?.string().orEmpty()) } catch (_: SerializationException) { Message() } catch (_: IOException) { Message() }

    private suspend fun expired(key: String) { store.update { if (it.key == key) SavedAccount() else it }; error.value = AccountError.SIGNED_OUT }

    /** Sends one item to scam.ai through the website. Only ever called from the button that says so. */
    suspend fun opinion(s: Scan, language: String, home: String, site: String = BuildConfig.SITE_URL): OpinionResult {
        val key = store.account.first().key.ifEmpty { return OpinionResult.Failed.SIGNED_OUT }
        return try {
            val r = api.slowSite(site).opinion(version, "Bearer $key", OpinionRequest(s.type, s.content, language, home))
            store.update { if (it.key == key) it.copy(member = it.member.copy(left = r.left)) else it }
            OpinionResult.Done(r.result, r.left)
        } catch (e: HttpException) { when (e.code()) {
            401 -> { expired(key); OpinionResult.Failed.SIGNED_OUT }
            402 -> { store.update { if (it.key == key) it.copy(member = it.member.copy(left = 0)) else it }; OpinionResult.Failed.USED_UP }
            429 -> OpinionResult.Failed.WAIT
            else -> OpinionResult.Failed.NO_ANSWER
        } } catch (_: IOException) { OpinionResult.Failed.OFFLINE } catch (_: SerializationException) { OpinionResult.Failed.NO_ANSWER }
    }

    companion object {
        /** Time to sign in, or to open an account and confirm the email address. */
        const val WAIT = 30 * 60_000L
        val SHAPE = Regex("[A-Za-z0-9_-]{43}")
        private fun url64(b: ByteArray) = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(b)
        fun secret() = url64(ByteArray(32).also { SecureRandom().nextBytes(it) })
        fun challenge(verifier: String) = url64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
    }
}
