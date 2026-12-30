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

    private fun row(id: String, origin: String = "DEVICE", at: Long = 1_000) = ScanEntity(id, "message", "high", 66, "phishing", at, true, origin, "secret text".toByteArray(), ByteArray(0))
    private fun saving(sync: Boolean?) = FakeAccounts(SavedAccount(key, Member("Aina", "aina@example.com", left = 2, limit = 3, sync = sync)))
    @Test fun checksReachTheAccountOnceAndWithoutTheText() { val store = saving(true); with(store) { a, w, site ->
        val dao = FakeScanDao(); val sync = ActivitySync(dao, a); dao.put(row("a")); dao.put(row("b", at = 2_000)); dao.put(row("g", "GUARD")); assertEquals(2, sync.waiting.first())
        assertFalse("no internet", sync.flush("http://127.0.0.1:9/")); assertEquals("nothing is lost", 2, sync.waiting.first())
        w.enqueue(json("{}", 503)); assertFalse(sync.flush(site)); w.takeRequest(); assertEquals(2, sync.waiting.first())
        w.enqueue(json("""{"sync":true}""")); assertTrue(sync.flush(site)); val r = w.takeRequest(); assertEquals("/api/app/activity", r.path); assertEquals("Bearer $key", r.getHeader("Authorization"))
        assertEquals("""{"sync":null,"clear":false,"gone":[],"add":[{"id":"a","kind":"message","level":"high","score":66,"category":"phishing","at":1000},{"id":"b","kind":"message","level":"high","score":66,"category":"phishing","at":2000}]}""", r.body.readUtf8())
        assertEquals(0, sync.waiting.first()); val n = w.requestCount; assertTrue(sync.flush(site)); assertEquals(n, w.requestCount)
        dao.put(row("a").copy(score = 90)); assertEquals("a second opinion is a new result", 1, sync.waiting.first()); w.enqueue(json("""{"sync":true}""")); assertTrue(sync.flush(site)); assertTrue(w.takeRequest().body.readUtf8().contains("\"score\":90"))
        dao.delete("b"); dao.delete("g"); assertEquals(1, sync.waiting.first()); w.enqueue(json("""{"sync":true}""")); assertTrue(sync.flush(site)); assertTrue(w.takeRequest().body.readUtf8().contains(""""gone":["b"],"add":[]""")); assertEquals(0, sync.waiting.first())
    } }
    @Test fun nothingIsSentWithoutAYes() { for (answer in listOf(null, false)) with(saving(answer)) { a, w, site ->
        val dao = FakeScanDao(); val sync = ActivitySync(dao, a); dao.put(row("a")); dao.put(row("b")); dao.delete("b")
        assertEquals(0, sync.waiting.first()); assertTrue(sync.flush(site)); assertEquals(0, w.requestCount); assertTrue(dao.gone().isEmpty())
        w.enqueue(json("""{"sync":true}""")); w.enqueue(json(member.dropLast(1) + ""","sync":true,"since":"2026-12-28T18:12:36.336Z","total":4}""")); assertTrue(a.change(sync = true, site = site)); assertEquals("""{"sync":true,"clear":false,"gone":[],"add":[]}""", w.takeRequest().body.readUtf8())
        assertEquals(4, a.state.first().member?.total); assertEquals("the scan that was already there is next", 1, sync.waiting.first())
    } }
    @Test fun savingThatWasSwitchedOffElsewhereStopsHere() { val store = saving(true); with(store) { a, w, site ->
        val dao = FakeScanDao(); val sync = ActivitySync(dao, a); dao.put(row("a")); w.enqueue(json("""{"sync":false}""")); assertTrue(sync.flush(site)); assertEquals(false, store.account.value.member.sync); assertEquals(0, sync.waiting.first())
        store.update { it.copy(member = it.member.copy(sync = true)) }; w.enqueue(json("{}", 401)); assertTrue(sync.flush(site)); assertNull(a.state.first().member)
    } }
    @Test fun oldNumbersAreCalledOld() { val store = saving(true); with(store) { a, w, site ->
        a.refresh("http://127.0.0.1:9/"); assertTrue(a.state.first().stale); assertEquals(2, a.state.first().member?.left)
        w.enqueue(json("{}", 503)); a.refresh(site); assertTrue(a.state.first().stale)
        w.enqueue(json(member.replace("\"left\":3", "\"left\":1").dropLast(1) + ""","recent":[{"id":"o1","what":"opinion","source":"web","kind":"url","level":null,"score":null,"category":null,"at":"2026-12-29T14:57:04.659Z"}]}""")); a.refresh(site)
        val s = a.state.first(); assertFalse(s.stale); assertTrue(s.updatedAt > 0); assertEquals(1, s.member?.left); assertNull(s.member?.recent?.single()?.level)
    } }

    private val page = """{"username":"aina_1","email":"aina@example.com","password":true,"google":false,"phones":[{"since":"2026-12-28T18:12:36.336Z","this":true}],"plan":{"open":true,"test":true,"paid":"pro","until":"2027-01-28T18:12:36.336Z","ending":false,"late":false,"receipts":true,"yearly":true,"next":"plus","next_yearly":false,"card":{"brand":"visa","last4":"4242","until":"03/30"},"live":true,"prices":{"free":"RM0","plus":"RM14.90","pro":"RM29.90"},"prices_year":{"plus":"RM149","pro":"RM299"},"opinions":{"free":3,"plus":100,"pro":300},"new_field":1}}"""
    @Test fun theAccountIsManagedInTheApp() { val store = signedIn(); with(store) { a, w, site ->
        w.enqueue(json(page)); val me = (a.mine(site) as Reply.Ok).value; assertEquals("/api/app/account", w.takeRequest().path); assertEquals("aina_1", me.username); assertTrue(me.phones.single().current); assertEquals("plus", me.plan.next); assertEquals("4242", me.plan.card?.last4); assertEquals("RM29.90", me.plan.prices["pro"]); assertEquals("RM299", me.plan.pricesYear["pro"]); assertTrue(me.plan.yearly); assertFalse(me.plan.nextYearly)
        w.enqueue(json("""{"message":"That username is taken. Try another one.","ms":"Nama pengguna itu sudah digunakan."}""", 409)); val no = a.manage(AccountChange("username", username = "aina_2"), site) as Reply.No; assertEquals("Nama pengguna itu sudah digunakan.", no.why.ms)
        val r = w.takeRequest(); assertEquals("POST", r.method); assertEquals("Bearer $key", r.getHeader("Authorization")); assertTrue(r.body.readUtf8().contains(""""do":"username","username":"aina_2""""))
        w.enqueue(MockResponse().setResponseCode(502).setBody("<html>")); assertEquals(Reply.No(Message()), a.manage(AccountChange("phones"), site)); w.takeRequest()
        val secret = AccountChange("password", now = "the old password", next = "three random words"); assertFalse(secret.toString().contains("random")); w.enqueue(json("""{"message":"ok"}""")); assertTrue(a.manage(secret, site) is Reply.Ok); w.takeRequest()
        assertEquals(Reply.Offline, a.plan(PlanRequest("cancel"), "http://127.0.0.1:9/")); assertEquals("a lost answer signs nobody out", key, store.account.value.key)
        w.enqueue(json("""{"ok":true,"secret":"pi_1_secret_x","kind":"payment","key":"pk_test_x","test":true}""")); val p = (a.plan(PlanRequest("buy", "plus", every = "year"), site) as Reply.Ok).value; assertEquals("pi_1_secret_x", p.secret); val q = w.takeRequest(); assertEquals("/api/app/plan", q.path); val sent = q.body.readUtf8(); assertTrue(sent, sent.contains(""""do":"buy","plan":"plus"""") && sent.contains(""""every":"year""""))
        w.enqueue(json("""{"message":"x"}""", 502)); assertTrue(a.manage(AccountChange("delete", confirm = "delete"), site) is Reply.No); assertEquals("not deleted, so still signed in", key, store.account.value.key)
        w.enqueue(json("""{"message":"Your account is deleted.","ms":"x"}""")); assertTrue(a.manage(AccountChange("delete", confirm = "delete"), site) is Reply.Ok); assertEquals(SavedAccount(), store.account.value); val n = w.requestCount; assertEquals(Reply.SignedOut, a.mine(site)); assertEquals(n, w.requestCount)
    } }
    @Test fun anEndedKeyClosesTheAccountPage() { val store = signedIn(); with(store) { a, w, site -> w.enqueue(json("{}", 401)); assertEquals(Reply.SignedOut, a.mine(site)); assertEquals(SavedAccount(), store.account.value); assertEquals(AccountError.SIGNED_OUT, a.state.first().error) } }
    @Test fun plansGiftsAndAdminsAreUnderstood() { val store = signedIn(); with(store) { a, w, site ->
        w.enqueue(json(member.dropLast(1) + ""","plan":"pro","paid":"free","gift":{"plan":"pro","until":null},"admin":true,"blocked":false,"may":{"days":365}}""")); a.refresh(site); val m = store.account.value.member; assertEquals("pro", m.plan); assertTrue(m.admin); assertEquals("pro", m.gift?.plan); assertNull(m.gift?.until)
    } }
    @Test fun theOwnersNoticeIsShownOnceAndOnlyWhileNoticesAreOn() = runBlocking { MockWebServer().use { w -> val site = w.url("/").toString(); val store = FakeStore(); val news = News(store, ApiProvider())
        news.load(site); assertEquals("nothing is asked before the terms", 0, w.requestCount); store.update { it.copy(terms = TERMS_VERSION) }; val body = """{"notice":{"id":"7","en":"New app","ms":"Aplikasi baharu","ends_at":"2027-01-01T00:00:00.000Z"}}"""
        w.enqueue(json(body)); news.load(site); val n = news.now.first()!!; assertEquals("Aplikasi baharu", n.ms); val r = w.takeRequest(); assertEquals("/api/notice", r.path); assertNull(r.getHeader("Authorization"))
        w.enqueue(json("{}", 503)); news.load(site); assertNotNull("kept without an answer", news.now.first()); news.close(n); assertNull(news.now.first()); w.enqueue(json(body)); news.load(site); assertNull("closed stays closed", news.now.first())
        w.enqueue(json(body.replace("7", "8"))); news.load(site); assertEquals("8", news.now.first()?.id); store.update { it.copy(updateNotices = false) }; assertNull(news.now.first()); val c = w.requestCount; news.load(site); assertEquals(c, w.requestCount)
    } }
}
