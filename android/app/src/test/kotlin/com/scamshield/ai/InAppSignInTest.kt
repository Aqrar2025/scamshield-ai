package com.scamshield.ai

import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.ApiProvider
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.*
import org.junit.Test

/** Signing in on the app's own screens, with a stand-in for Clerk and the website that answers in the shape Clerk uses. */
class InAppSignInTest {
    private val pass = "three random words"; private val key = "k".repeat(43); private val code = "c".repeat(43)
    private fun json(b: String, status: Int = 200) = MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setHeader("Authorization", "client-token").setBody(b)
    private fun done(kind: String) = json("""{"response":{"object":"$kind","id":"x_1","status":"complete","created_session_id":"sess_1"},"client":{"sessions":[{"id":"sess_0","last_active_token":{"jwt":"old"}},{"id":"sess_1","last_active_token":{"jwt":"a.b.c"}}]}}""")
    private fun refused(code: String, field: String = "", status: Int = 422) = json("""{"errors":[{"code":"$code","message":"x","meta":{"param_name":"$field"}}]}""", status)
    private fun MockWebServer.keys() { enqueue(json("""{"code":"$code"}""")); enqueue(json("""{"key":"$key","member":{"name":"Aina","email":"aina@example.com","left":3,"limit":3}}""")); enqueue(json("{}")) }
    private fun RecordedRequest.form() = "http://x/?${body.readUtf8()}".toHttpUrl().let { u -> u.queryParameterNames.associateWith { u.queryParameter(it) } }
    private fun with(f: suspend (InAppSignIn, MockWebServer, FakeAccounts) -> Unit) = runBlocking { MockWebServer().use { w -> val store = FakeAccounts(); val api = ApiProvider(); f(InAppSignIn(api, AccountRepository(store, api)).also { it.site = w.url("/").toString() }, w, store) } }
    private fun InAppSignIn.at() = state.value.step; private fun InAppSignIn.why() = state.value.error

    @Test fun aPasswordBecomesThisPhonesOwnKey() = with { s, w, store ->
        w.enqueue(done("sign_in")); w.keys(); s.password(" aina ", pass)
        val r = w.takeRequest(); assertEquals("/__clerk/v1/client/sign_ins?_is_native=true", r.path); assertEquals(mapOf("strategy" to "password", "identifier" to "aina", "password" to pass), r.form()); assertNull(r.getHeader("Authorization"))
        val c = w.takeRequest(); assertEquals("/api/connect", c.path); assertEquals("Bearer a.b.c", c.getHeader("Authorization")); assertNotNull(c.getHeader("X-ScamShield-App")); val challenge = c.body.readUtf8()
        val t = w.takeRequest(); assertEquals("/api/app/token", t.path); val verifier = Regex("\"verifier\":\"([^\"]+)\"").find(t.body.readUtf8())!!.groupValues[1]; assertEquals("""{"challenge":"${AccountRepository.challenge(verifier)}"}""", challenge)
        val end = w.takeRequest(); assertEquals("/__clerk/v1/client/sessions/sess_1/remove?_is_native=true", end.path); assertEquals("client-token", end.getHeader("Authorization"))
        val saved = store.account.value; assertEquals(key, saved.key); assertEquals("Aina", saved.member.name); assertFalse(saved.toString().contains(pass)); assertFalse(saved.toString().contains("a.b.c")); assertNull(s.why()); assertFalse(s.state.value.busy)
    }
    @Test fun anUnknownPhoneNeedsACodeByEmail() = with { s, w, store ->
        w.enqueue(json("""{"response":{"id":"sia_1","status":"needs_client_trust","supported_second_factors":[{"strategy":"email_code","email_address_id":"idn_1","safe_identifier":"a***@example.com"}]},"client":{}}""")); w.enqueue(json("""{"response":{}}"""))
        s.password("aina", pass); assertEquals(SignInStep.CODE, s.at()); assertEquals("a***@example.com", s.state.value.sentTo); w.takeRequest()
        val p = w.takeRequest(); assertEquals("/__clerk/v1/client/sign_ins/sia_1/prepare_second_factor?_is_native=true", p.path); assertEquals(mapOf("strategy" to "email_code", "email_address_id" to "idn_1"), p.form()); assertEquals("client-token", p.getHeader("Authorization"))
        s.code("12"); assertEquals(SignInError.WRONG_CODE, s.why()); assertEquals(2, w.requestCount)
        w.enqueue(refused("form_code_incorrect", "code")); s.code("111111"); assertEquals(SignInError.WRONG_CODE, s.why()); assertEquals(SignInStep.CODE, s.at()); w.takeRequest()
        w.enqueue(json("""{"response":{}}""")); s.resend(); assertTrue(s.state.value.resent); assertTrue(w.takeRequest().path!!.contains("prepare_second_factor"))
        w.enqueue(done("sign_in")); w.keys(); s.code("424 242"); val a = w.takeRequest(); assertTrue(a.path!!.contains("sia_1/attempt_second_factor")); assertEquals("424242", a.form()["code"]); assertEquals(key, store.account.value.key)
    }
    @Test fun aNewAccountIsCheckedHereFirstThenByEmail() = with { s, w, store ->
        s.start(SignInStep.CREATE)
        s.create("aina", "aina_1", pass, true); assertEquals(SignInError.BAD_EMAIL, s.why()); s.create("aina@example.com", "a b", pass, true); assertEquals(SignInError.BAD_NAME, s.why())
        s.create("aina@example.com", "aina_1", "short", true); assertEquals(SignInError.SHORT_PASSWORD, s.why()); s.create("aina@example.com", "aina_1", pass, false); assertEquals(SignInError.AGREE, s.why()); assertEquals("nothing is sent before that", 0, w.requestCount); assertEquals(SignInStep.CREATE, s.at())
        w.enqueue(refused("form_identifier_exists", "username")); s.create("aina@example.com", "aina_1", pass, true); assertEquals(SignInError.NAME_TAKEN, s.why()); w.takeRequest()
        w.enqueue(json("""{"response":{"id":"sua_1","status":"missing_requirements","missing_fields":[],"unverified_fields":["email_address"],"email_address":"aina@example.com"},"client":{}}""")); w.enqueue(json("""{"response":{}}"""))
        s.create("aina@example.com", "aina_1", pass, true); assertEquals(mapOf("email_address" to "aina@example.com", "username" to "aina_1", "password" to pass, "legal_accepted" to "true"), w.takeRequest().form()); assertTrue(w.takeRequest().path!!.contains("sign_ups/sua_1/prepare_verification")); assertEquals(SignInStep.CODE, s.at())
        w.enqueue(done("sign_up")); w.keys(); s.code("424242"); assertTrue(w.takeRequest().path!!.contains("sign_ups/sua_1/attempt_verification")); assertEquals(key, store.account.value.key); assertEquals(SignInStep.START, s.at())
    }
    @Test fun aNewGoogleAccountOnlyNeedsAUsername() = with { s, w, store ->
        w.enqueue(refused("external_account_not_found")); w.enqueue(json("""{"response":{"id":"sua_2","status":"missing_requirements","missing_fields":["username","legal_accepted"],"unverified_fields":[]},"client":{}}"""))
        s.google("google-token"); assertEquals(SignInStep.DETAILS, s.at()); assertNull(s.why()); assertEquals(mapOf("strategy" to "google_one_tap", "token" to "google-token"), w.takeRequest().form()); assertTrue(w.takeRequest().path!!.contains("client/sign_ups?"))
        w.enqueue(done("sign_up")); w.keys(); s.details("aina_1", true); val d = w.takeRequest(); assertEquals("PATCH", d.method); assertEquals("/__clerk/v1/client/sign_ups/sua_2?_is_native=true", d.path); assertEquals(key, store.account.value.key)
    }
    @Test fun aGoogleAddressThatAlreadyHasAnAccountSignsIn() = with { s, w, store ->
        w.enqueue(refused("external_account_not_found")); w.enqueue(json("""{"response":{"id":"sua_3","status":"missing_requirements","missing_fields":["username"],"verifications":{"external_account":{"status":"transferable"}}},"client":{}}""")); w.enqueue(done("sign_in")); w.keys()
        s.google("google-token"); w.takeRequest(); w.takeRequest(); assertEquals(mapOf("transfer" to "true"), w.takeRequest().form()); assertEquals(key, store.account.value.key)
    }
    @Test fun aForgottenPasswordIsReplaced() = with { s, w, store ->
        w.enqueue(json("""{"response":{"id":"sia_2","status":"needs_first_factor","supported_first_factors":[{"strategy":"password"},{"strategy":"reset_password_email_code","email_address_id":"idn_2","safe_identifier":"a***@example.com"}]},"client":{}}""")); w.enqueue(json("""{"response":{}}"""))
        s.forgot("aina@example.com"); assertEquals(SignInStep.CODE, s.at()); assertEquals(mapOf("identifier" to "aina@example.com"), w.takeRequest().form()); assertEquals("reset_password_email_code", w.takeRequest().form()["strategy"])
        w.enqueue(json("""{"response":{"id":"sia_2","status":"needs_new_password"},"client":{}}""")); s.code("424242"); assertEquals(SignInStep.NEW_PASSWORD, s.at()); w.takeRequest(); s.newPassword("short"); assertEquals(SignInError.SHORT_PASSWORD, s.why())
        w.enqueue(done("sign_in")); w.keys(); s.newPassword(pass); assertTrue(w.takeRequest().path!!.contains("sia_2/reset_password")); assertEquals(key, store.account.value.key)
    }
    @Test fun failuresAreExplainedAndSignNobodyIn() = with { s, w, store ->
        for ((c, e) in listOf("form_identifier_not_found" to SignInError.NO_ACCOUNT, "form_password_incorrect" to SignInError.WRONG_PASSWORD, "strategy_for_user_invalid" to SignInError.NO_PASSWORD, "form_password_pwned" to SignInError.LEAKED_PASSWORD, "user_locked" to SignInError.LOCKED, "something_new" to SignInError.WEBSITE)) { w.enqueue(refused(c)); s.password("aina", pass); assertEquals(c, e, s.why()) }
        w.enqueue(refused("too_many_requests", status = 429)); s.password("aina", pass); assertEquals(SignInError.WAIT, s.why()); w.enqueue(MockResponse().setResponseCode(502).setBody("<html>")); s.password("aina", pass); assertEquals(SignInError.OFFLINE, s.why())
        w.enqueue(json("""{"response":{"id":"x","status":"needs_second_factor","supported_second_factors":[{"strategy":"totp"}]},"client":{}}""")); s.password("aina", pass); assertEquals("a second step these screens do not have", SignInError.WEBSITE, s.why())
        // Clerk says yes but the website does not: still nobody is signed in.
        w.enqueue(done("sign_in")); w.enqueue(json("{}", 401)); s.password("aina", pass); assertEquals(SignInError.WEBSITE, s.why()); assertEquals(SavedAccount(), store.account.value)
        s.site = "http://127.0.0.1:9/"; s.password("aina", pass); assertEquals(SignInError.OFFLINE, s.why()); s.password("", ""); assertEquals(SignInError.EMPTY, s.why())
    }
}
