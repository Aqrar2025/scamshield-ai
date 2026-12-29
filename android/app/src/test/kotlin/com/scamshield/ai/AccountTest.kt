package com.scamshield.ai

import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.*
import com.scamshield.engine.Analyzer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

/** Signing in through the website, with a stand-in for the website. */
class AccountTest {
    private val code = "c".repeat(43); private val key = "k".repeat(43)
    private val member = """{"name":"Aina","email":"aina@example.com","plus":false,"left":3,"limit":3}"""
    private fun json(b: String, status: Int = 200) = MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(b)
    private fun signedIn(left: Int = 3) = FakeAccounts(SavedAccount(key, Member("Aina", "aina@example.com", left = left, limit = 3)))
    private fun with(store: FakeAccounts = FakeAccounts(), f: suspend (AccountRepository, MockWebServer, String) -> Unit) = runBlocking { MockWebServer().use { w -> f(AccountRepository(store, ApiProvider()), w, w.url("/").toString()) } }

    /** The example in RFC 7636, appendix B. The website works out the same value from the secret. */
    @Test fun challengeFollowsTheStandard() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", AccountRepository.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
        assertTrue(AccountRepository.SHAPE.matches(AccountRepository.secret())); assertNotEquals(AccountRepository.secret(), AccountRepository.secret())
    }
    @Test fun signingInSendsTheSecretOnlyWithTheCode() { val store = FakeAccounts(); with(store) { a, w, site ->
        val page = a.begin("ms", site).toHttpUrl(); val secret = store.account.value.verifier
        assertEquals("/connect", page.encodedPath); assertEquals("ms", page.queryParameter("l")); assertEquals(AccountRepository.challenge(secret), page.queryParameter("c")); assertFalse(page.toString().contains(secret))
        w.enqueue(json("""{"key":"$key","member":$member}""")); a.finish(code, site)
        val r = w.takeRequest(); assertEquals("/api/app/token", r.path); assertNotNull(r.getHeader("X-ScamShield-App")); assertEquals("""{"code":"$code","verifier":"$secret"}""", r.body.readUtf8())
        assertEquals("Aina", a.state.first().member?.name); assertNull(a.state.first().error); assertEquals("", store.account.value.verifier)
        a.finish(code, site); assertEquals(1, w.requestCount)   // the link opened a second time does nothing
    } }
    @Test fun aLinkNobodyAskedForDoesNothing() { val store = FakeAccounts(); with(store) { a, w, site ->
        a.finish(code, site); assertEquals(0, w.requestCount); assertNull(a.state.first().member); assertNull(a.state.first().error)
        store.update { SavedAccount(key, Member("Aina")) }; a.finish(code, site); assertEquals("Aina", a.state.first().member?.name); assertEquals(0, w.requestCount)
    } }
    @Test fun badAndLateCodesAreRefused() { val store = FakeAccounts(); with(store) { a, w, site ->
        for (c in listOf(null, "", "short", "$code&x=1", "<".repeat(43))) { a.begin("en", site); a.finish(c, site); assertEquals(AccountError.EXPIRED, a.state.first().error) }
        a.begin("en", site); store.update { it.copy(startedAt = it.startedAt - AccountRepository.WAIT - 1000) }; a.finish(code, site); assertEquals(AccountError.EXPIRED, a.state.first().error); assertEquals(0, w.requestCount)
        a.begin("en", site); assertNull(a.state.first().error); w.enqueue(json("""{"message":"x"}""", 401)); a.finish(code, site); assertEquals(AccountError.EXPIRED, a.state.first().error); assertNull(a.state.first().member)
        a.begin("en", site); w.enqueue(json("""{"message":"x"}""", 503)); a.finish(code, site); assertEquals(AccountError.OFFLINE, a.state.first().error)
    } }
    @Test fun anEndedKeySignsOutButNoInternetDoesNot() { val store = signedIn(); with(store) { a, w, site ->
        a.refresh("http://127.0.0.1:9/"); assertNotNull(a.state.first().member)
        w.enqueue(json(member.replace("\"left\":3", "\"left\":1"))); a.refresh(site); assertEquals(1, a.state.first().member?.left); assertEquals("Bearer $key", w.takeRequest().getHeader("Authorization"))
        w.enqueue(json("{}", 503)); a.refresh(site); assertNotNull(a.state.first().member)
        w.enqueue(json("{}", 401)); a.refresh(site); assertNull(a.state.first().member); assertEquals(AccountError.SIGNED_OUT, a.state.first().error); assertEquals(SavedAccount(), store.account.value)
    } }
    @Test fun signingOutTellsTheWebsiteAndWorksWithoutInternet() {
        with(signedIn()) { a, w, site -> w.enqueue(json("""{"message":"Signed out."}""")); a.signOut(site); val r = w.takeRequest(); assertEquals("/api/app/sign-out", r.path); assertEquals("Bearer $key", r.getHeader("Authorization")); assertNull(a.state.first().member) }
        with(signedIn()) { a, _, _ -> a.signOut("http://127.0.0.1:9/"); assertNull(a.state.first().member) }
    }
    @Test fun aSecondOpinionReplacesTheResultAndIsCounted() { val store = signedIn(); with(store) { a, w, site ->
        val dao = FakeScanDao(); val repo = ScanRepository(dao, FakeAlertDao(), FakeCrypto(), FakeStore(Settings()), FakeRemote { _, _ -> throw IOException() }, Analyzer())
        val scan = repo.analyze(ScanType.MESSAGE, "Hi mum, are you home yet tonight?"); assertEquals(Origin.DEVICE, scan.origin); assertNull(scan.analysis.details["scamai"])
        val better = com.scamshield.engine.EngineJson.encodeToString(com.scamshield.engine.Analysis.serializer(), scan.analysis.copy(score = 80, level = "high", details = mapOf("scamai" to "LIKELY_SCAM")))
        w.enqueue(json("""{"result":$better,"left":2}""")); val r = a.opinion(scan, "en", "MY", site) as OpinionResult.Done; assertEquals(2, r.left); assertEquals(2, a.state.first().member?.left)
        val sent = w.takeRequest(); assertEquals("/api/app/opinion", sent.path); assertEquals("""{"kind":"message","content":"Hi mum, are you home yet tonight?","language":"en","home":"MY"}""", sent.body.readUtf8())
        repo.replace(scan, r.analysis); val now = repo.get(scan.id)!!; assertEquals(80, now.analysis.score); assertEquals(Origin.SERVER, now.origin); assertEquals(1, dao.rows.value.size)
        for ((status, f) in listOf(429 to OpinionResult.Failed.WAIT, 503 to OpinionResult.Failed.NO_ANSWER, 402 to OpinionResult.Failed.USED_UP, 401 to OpinionResult.Failed.SIGNED_OUT)) { w.enqueue(json("{}", status)); assertEquals(f, a.opinion(scan, "en", "MY", site)) }
        val n = w.requestCount; assertEquals(OpinionResult.Failed.SIGNED_OUT, a.opinion(scan, "en", "MY", site)); assertEquals("signed out, so nothing is sent", n, w.requestCount)
    } }
}
