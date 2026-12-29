package com.scamshield.ai.data

import com.scamshield.ai.BuildConfig
import com.scamshield.ai.data.remote.ApiProvider
import com.scamshield.engine.EngineJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** START: sign in. CREATE: a new account. DETAILS: what a new Google account still needs. CODE: the code from the email. NEW_PASSWORD: after a reset. */
enum class SignInStep { START, CREATE, DETAILS, CODE, NEW_PASSWORD }
enum class SignInError { EMPTY, NO_ACCOUNT, WRONG_PASSWORD, NO_PASSWORD, WRONG_CODE, OLD_CODE, EMAIL_TAKEN, NAME_TAKEN, BAD_EMAIL, BAD_NAME, SHORT_PASSWORD, LEAKED_PASSWORD, AGREE, WAIT, LOCKED, OFFLINE, WEBSITE }
data class SignInState(val step: SignInStep = SignInStep.START, val busy: Boolean = false, val error: SignInError? = null, /** Where the code went, partly hidden by Clerk. */ val sentTo: String = "", val resent: Boolean = false)

/**
 * Signing in on the app's own screens. Clerk keeps the accounts, and these are the requests its own Android library makes, sent through the
 * website's address (/__clerk) like every sign-in there. The password goes into one request and is never stored or logged. When Clerk is
 * satisfied, its session is swapped for this phone's own key (AccountRepository.adopt) and ended at once.
 */
class InAppSignIn @Inject constructor(private val api: ApiProvider, private val account: AccountRepository) {
    private val _state = MutableStateFlow(SignInState()); val state: StateFlow<SignInState> = _state.asStateFlow()
    internal var site = BuildConfig.SITE_URL
    /** Clerk's name for this attempt. Kept in memory only, so closing the screen forgets it. */
    private var client: String? = null
    private var id = ""; private var send: (suspend () -> Unit)? = null; private var check: (suspend (String) -> Unit)? = null; private var googleId: String? = null

    fun start(step: SignInStep = SignInStep.START) { client = null; id = ""; send = null; check = null; _state.value = SignInState(step) }

    suspend fun password(who: String, password: String) = run {
        if (who.isBlank() || password.isEmpty()) stop(SignInError.EMPTY)
        client = null; signIn(call("client/sign_ins", "strategy" to "password", "identifier" to who.trim(), "password" to password))
    }
    suspend fun create(email: String, name: String, password: String, agreed: Boolean) = run {
        if (!EMAIL.matches(email.trim())) stop(SignInError.BAD_EMAIL)
        if (!NAME.matches(name.trim())) stop(SignInError.BAD_NAME)
        if (password.length < SHORTEST) stop(SignInError.SHORT_PASSWORD)
        if (!agreed) stop(SignInError.AGREE)
        client = null; signUp(call("client/sign_ups", "email_address" to email.trim(), "username" to name.trim(), "password" to password, "legal_accepted" to "true"))
    }
    /** The number of our Google app, which Android's account picker needs. Not a secret: the website shows it to every visitor. */
    suspend fun googleClient(): String? {
        googleId?.let { return it }
        var found: String? = null
        run { found = (call("environment", method = "GET").obj("display_config").text("google_one_tap_client_id")).ifEmpty { null }; googleId = found }
        return found
    }
    /** [token] is Google's signed note saying whose account was picked. */
    suspend fun google(token: String) = run {
        client = null
        val r = try { call("client/sign_ins", "strategy" to "google_one_tap", "token" to token) } catch (e: Refused) { if (e.code != "external_account_not_found") throw e; null }
        if (r != null) signIn(r) else signUp(call("client/sign_ups", "strategy" to "google_one_tap", "token" to token))
    }
    suspend fun details(name: String, agreed: Boolean) = run {
        if (!NAME.matches(name.trim())) stop(SignInError.BAD_NAME)
        if (!agreed) stop(SignInError.AGREE)
        signUp(call("client/sign_ups/$id", "username" to name.trim(), "legal_accepted" to "true", method = "PATCH"))
    }
    suspend fun forgot(who: String) = run {
        if (who.isBlank()) stop(SignInError.EMPTY)
        client = null; signIn(call("client/sign_ins", "identifier" to who.trim()), reset = true)
    }
    suspend fun code(code: String) = run { val c = code.filter { it.isDigit() }; if (c.length != 6) stop(SignInError.WRONG_CODE); check?.invoke(c) ?: stop(SignInError.OLD_CODE) }
    suspend fun resend() = run { send?.invoke() ?: stop(SignInError.OLD_CODE); _state.update { it.copy(resent = true) } }
    suspend fun newPassword(password: String) = run {
        if (password.length < SHORTEST) stop(SignInError.SHORT_PASSWORD)
        signIn(call("client/sign_ins/$id/reset_password", "password" to password, "sign_out_of_other_sessions" to "true"))
    }

    private suspend fun signIn(all: JsonObject, reset: Boolean = false) {
        val r = all.obj("response"); id = r.text("id")
        when (r.text("status")) {
            "complete" -> finish(all, r)
            // Clerk asks for a code by email when it does not know the phone yet.
            "needs_second_factor", "needs_client_trust" -> sendCode(r.list("supported_second_factors"), "email_code", "second_factor")
            "needs_first_factor" -> if (reset) sendCode(r.list("supported_first_factors"), "reset_password_email_code", "first_factor") else stop(SignInError.WEBSITE)
            "needs_new_password" -> _state.update { it.copy(step = SignInStep.NEW_PASSWORD) }
            else -> stop(SignInError.WEBSITE)
        }
    }
    private suspend fun sendCode(factors: List<JsonObject>, strategy: String, factor: String) {
        val f = factors.firstOrNull { it.text("strategy") == strategy } ?: stop(SignInError.WEBSITE); val path = "client/sign_ins/$id"
        waitForCode(f.text("safe_identifier"), { call("$path/prepare_$factor", "strategy" to strategy, "email_address_id" to f.text("email_address_id")) }) { signIn(call("$path/attempt_$factor", "strategy" to strategy, "code" to it)) }
    }
    private suspend fun signUp(all: JsonObject) {
        val r = all.obj("response"); id = r.text("id")
        val missing = r.texts("missing_fields"); val unverified = r.texts("unverified_fields"); val path = "client/sign_ups/$id"
        when {
            r.text("status") == "complete" -> finish(all, r)
            // The Google account's address already has an account here, so this is a sign-in after all.
            r.obj("verifications").obj("external_account").text("status") == "transferable" -> signIn(call("client/sign_ins", "transfer" to "true"))
            missing.any { it == "username" || it == "legal_accepted" } -> _state.update { it.copy(step = SignInStep.DETAILS) }
            missing.isEmpty() && "email_address" in unverified ->
                waitForCode(r.text("email_address"), { call("$path/prepare_verification", "strategy" to "email_code") }) { signUp(call("$path/attempt_verification", "strategy" to "email_code", "code" to it)) }
            else -> stop(SignInError.WEBSITE)
        }
    }
    private suspend fun waitForCode(to: String, again: suspend () -> Unit, then: suspend (String) -> Unit) { send = again; check = then; again(); _state.update { it.copy(step = SignInStep.CODE, sentTo = to) } }

    private suspend fun finish(all: JsonObject, r: JsonObject?) {
        val session = r.text("created_session_id").ifEmpty { stop(SignInError.WEBSITE) }
        val token = all.obj("client").list("sessions").firstOrNull { it.text("id") == session }.obj("last_active_token").text("jwt").ifEmpty { call("client/sessions/$session/tokens").text("jwt") }
        account.adopt(token, site)
        // This phone has its own key now. If this fails, Clerk ends the session by itself within a week.
        try { call("client/sessions/$session/remove") } catch (_: IOException) { } catch (_: Refused) { }
        start()
    }

    private class Refused(val code: String, val field: String, val status: Int) : Exception(code)
    private class Stop(val why: SignInError) : Exception()
    private fun stop(why: SignInError): Nothing = throw Stop(why)

    private suspend fun run(f: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null, resent = false) }
        val e = try { f(); null } catch (e: Stop) { e.why } catch (e: Refused) { explain(e.code, e.field, e.status) } catch (e: HttpException) { if (e.code() == 429) SignInError.WAIT else if (e.code() >= 500) SignInError.OFFLINE else SignInError.WEBSITE }
            catch (_: IOException) { SignInError.OFFLINE } catch (_: SerializationException) { SignInError.OFFLINE }
        _state.update { it.copy(busy = false, error = e) }
    }

    private suspend fun call(path: String, vararg fields: Pair<String, String>, method: String = "POST"): JsonObject = withContext(Dispatchers.IO) {
        val url = "${site}__clerk/v1/$path".toHttpUrl().newBuilder().addQueryParameter("_is_native", "true").build()
        val b = Request.Builder().url(url).header("clerk-api-version", "2026-11-18").header("x-mobile", "1"); client?.let { b.header("Authorization", it) }
        b.method(method, if (method == "GET") null else FormBody.Builder().apply { fields.forEach { (k, v) -> add(k, v) } }.build())
        api.http.newCall(b.build()).execute().use { r ->
            r.header("Authorization")?.takeIf { it.isNotBlank() }?.let { client = it }
            val o = try { EngineJson.parseToJsonElement(r.body?.string().orEmpty()) as? JsonObject } catch (_: SerializationException) { null }
            if (!r.isSuccessful) { val e = o.list("errors").firstOrNull(); if (r.code >= 500) throw IOException("HTTP ${r.code}"); throw Refused(e.text("code"), e.obj("meta").text("param_name"), r.code) }
            o ?: throw IOException("not JSON")
        }
    }

    companion object {
        /** The rules set in Clerk for this site. Clerk checks them again. */
        const val SHORTEST = 15
        val NAME = Regex("[A-Za-z0-9_-]{4,64}")
        val EMAIL = Regex("[^\\s@<>\"',;]+@[^\\s@<>\"',;]+\\.[^\\s@<>\"',;]{2,}")

        fun explain(code: String, field: String, status: Int): SignInError = when {
            status == 429 || code == "too_many_requests" -> SignInError.WAIT
            code == "user_locked" -> SignInError.LOCKED
            code == "form_identifier_not_found" || code == "invitation_account_not_exists" -> SignInError.NO_ACCOUNT
            code == "form_password_incorrect" || code == "form_password_or_identifier_incorrect" -> SignInError.WRONG_PASSWORD
            code == "strategy_for_user_invalid" -> SignInError.NO_PASSWORD
            code == "form_code_incorrect" -> SignInError.WRONG_CODE
            code == "verification_expired" || code == "verification_failed" -> SignInError.OLD_CODE
            code == "form_password_pwned" || code == "form_password_compromised" -> SignInError.LEAKED_PASSWORD
            code.startsWith("form_password") -> SignInError.SHORT_PASSWORD
            code == "form_identifier_exists" -> if (field == "username") SignInError.NAME_TAKEN else SignInError.EMAIL_TAKEN
            field == "username" -> SignInError.BAD_NAME
            field == "email_address" || field == "identifier" -> SignInError.BAD_EMAIL
            else -> SignInError.WEBSITE
        }
        private fun JsonObject?.obj(k: String) = this?.get(k) as? JsonObject
        private fun JsonObject?.text(k: String) = (this?.get(k) as? JsonPrimitive)?.contentOrNull.orEmpty()
        private fun JsonObject?.list(k: String) = (this?.get(k) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
        private fun JsonObject?.texts(k: String) = (this?.get(k) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    }
}
