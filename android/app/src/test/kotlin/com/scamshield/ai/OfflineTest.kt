package com.scamshield.ai

import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.ApiProvider
import com.scamshield.ai.data.remote.Member
import com.scamshield.engine.Analyzer
import com.scamshield.engine.DetectionAssets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.security.MessageDigest

/** New rules are used only when they are whole and right, and what waits for internet is sent once and holds no text. */
class OfflineTest {
    private fun asset(n: String) = DetectionAssets::class.java.getResourceAsStream("/$n")!!.bufferedReader().use { it.readText() }
    private fun file(s: String) = RuleFile(MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }, s.length)
    private class Waits : WaitingStore { override val waiting = MutableStateFlow(Waiting()); override suspend fun update(f: (Waiting) -> Waiting) = waiting.update(f) }

    @Test fun rulesFromTheWebsiteMustBeWholeAndGiveTheExpectedAnswers() {
        val d = asset("detection.json"); val m = asset("model.json"); val a = Rules.build(Rules.whole(d, file(d)), Rules.whole(m, file(m)))
        val text = "Send me the 6 digit code you just received"; val probe = RuleProbe(text, Analyzer().message(text).score); val now = DetectionAssets.data.revision
        fun made(revision: Int, vararg p: RuleProbe) = RuleManifest(Analyzer.RULES, revision, file(d), file(m), p.toList())
        assertTrue(Rules.trusted(a, made(now, probe))); assertFalse("a wrong answer", Rules.trusted(a, made(now, probe.copy(score = 1)))); assertFalse("no examples", Rules.trusted(a, made(now))); assertFalse("another revision", Rules.trusted(a, made(now + 1, probe)))
        try { Rules.whole(d + " ", file(d)); fail("damaged rules were accepted") } catch (_: IOException) { }
        assertTrue("the date comes first", now / 1_000_000 in 2026..2100)
    }
    @Test fun whatWasAskedForOfflineIsSentOnceAndHoldsNoText() = runBlocking {
        MockWebServer().use { w ->
            val engine = Analyzer(); val dao = FakeScanDao(); val st = FakeStore(Settings()); val scans = ScanRepository(dao, FakeAlertDao(), FakeCrypto(), st, FakeRemote { _, _ -> throw IOException() }, engine)
            val waits = Waits(); val api = ApiProvider(); val later = Later(waits, scans, AccountRepository(FakeAccounts(SavedAccount("k".repeat(43), Member(left = 2, limit = 3))), api), st, api)
            val s = scans.analyze(ScanType.MESSAGE, "secretword Your parcel is held. Pay RM5 fee at http://pos-my.icu/v")
            later.ask(s.id, "en"); later.answer(s, "right"); assertFalse(waits.waiting.value.toString().contains("secretword"))
            // Nobody answers: everything is kept.
            val dead = MockWebServer().let { it.start(); val u = it.url("/").toString(); it.shutdown(); u }; assertFalse(later.flush(dead)); assertEquals(1, waits.waiting.value.opinions.size); assertEquals(1, waits.waiting.value.answers.size)
            val json = "Content-Type" to "application/json"
            w.enqueue(MockResponse().setHeader(json.first, json.second).setBody("""{"message":"Thank you.","ms":"Terima kasih."}"""))
            w.enqueue(MockResponse().setHeader(json.first, json.second).setBody("""{"left":1,"result":${com.scamshield.engine.EngineJson.encodeToString(com.scamshield.engine.Analysis.serializer(), s.analysis.copy(score = 99, modelVersion = "remote"))}}"""))
            var came = 0; assertTrue(later.flush(w.url("/").toString()) { came++ }); assertEquals(1, came); assertEquals(Waiting(), waits.waiting.value)
            assertEquals("/api/feedback", w.takeRequest().path); assertEquals("/api/app/opinion", w.takeRequest().path)
            assertEquals(99, scans.get(s.id)!!.analysis.score); assertEquals(Origin.SERVER, scans.get(s.id)!!.origin)
            assertTrue(later.flush(w.url("/").toString())); assertEquals("nothing is sent twice", 2, w.requestCount)
            later.ask("a-check-that-was-deleted", "en"); assertTrue(later.flush(w.url("/").toString())); assertEquals(2, w.requestCount); assertTrue(later.waiting.first().opinions.isEmpty())
        }
    }
    @Test fun theGuideIsPartOfTheApp() { assertEquals(10, DetectionAssets.guide.size); assertTrue(DetectionAssets.guide.all { it.act.ms.isNotBlank() && it.says.en.isNotBlank() }) }
}
