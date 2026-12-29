package com.scamshield.ai

import android.content.ContextWrapper
import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.*
import com.scamshield.ai.ui.components.merge
import com.scamshield.ai.ui.screens.HistoryViewModel
import com.scamshield.ai.ui.screens.ImageText
import com.scamshield.ai.ui.screens.ScanViewModel
import com.scamshield.engine.Analyzer
import com.scamshield.engine.Highlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.*
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.*
import org.junit.Assert.*
import java.io.IOException

/** Answers to "Was this right?" must never touch the list of reports. */
private object NoReports : ReportDao {
    override suspend fun put(e: ReportEntity) = error("not a report"); override fun all() = kotlinx.coroutines.flow.flowOf(emptyList<ReportEntity>()); override suspend fun queued() = emptyList<ReportEntity>()
    override suspend fun setState(id: String, state: String) = error("not a report"); override suspend fun deleteAll() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {
    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun reset() = Dispatchers.resetMain()
    private val engine = Analyzer()
    private fun scanner(s: Settings, dao: FakeScanDao = FakeScanDao(), remote: RemoteAnalyzer = FakeRemote { _, _ -> throw IOException() }) = FakeStore(s).let { ScanViewModel(ScanRepository(dao, FakeAlertDao(), FakeCrypto(), it, remote, engine), ImageText(ContextWrapper(null)), it, engine) }

    @Test fun inputTypeIsDetected() {
        for ((t, k) in mapOf("https://a.com/x" to ScanType.URL, "maybank2u-my.top" to ScanType.URL, "a.com, b.my" to ScanType.URL, "+60 12-345 6789" to ScanType.PHONE, "012-3456789" to ScanType.PHONE, "+65 6123 4567, +44 7911 123456" to ScanType.PHONE,
            "Hi mum" to ScanType.MESSAGE, "Klik https://a.com sekarang" to ScanType.MESSAGE, "482913" to ScanType.MESSAGE, "ok, thanks" to ScanType.MESSAGE)) assertEquals(t, k, ScanViewModel.detect(t))
    }
    @Test fun walletsAndEmailAddressesAreNotScored() {
        for (t in listOf("0x52908400098527886E0F7030069857D2E4169EE7", "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq", "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa")) assertEquals(t, R.string.err_wallet, ScanViewModel.cannotCheck(t))
        assertEquals(R.string.err_email, ScanViewModel.cannotCheck("aina@example.com"))
        for (t in listOf("https://a.com/x", "maybank2u-my.top", "+60 12-345 6789", "Send it to 0x52908400098527886E0F7030069857D2E4169EE7 now", "Write to aina@example.com today", "https://user@evil.example")) assertNull(t, ScanViewModel.cannotCheck(t))
    }
    /** The answer to "Was this right?" carries the score and the answer, and has no place for what was checked. */
    @Test fun answersLeaveOutWhatWasChecked() = runBlocking {
        MockWebServer().use { w ->
            w.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("""{"message":"Thank you.","ms":"Terima kasih."}""")); w.enqueue(MockResponse().setResponseCode(429).setBody("{}")); val site = w.url("/").toString()
            val scan = ScanRepository(FakeScanDao(), FakeAlertDao(), FakeCrypto(), FakeStore(Settings()), FakeRemote { _, _ -> throw IOException() }, engine).analyze(ScanType.MESSAGE, "secretword Tahniah! Anda memenangi RM8,888. Bayar RM250 di http://shopee-hadiah.top")
            val reports = ReportRepository(NoReports, FakeCrypto(), ApiProvider(), FakeStore(Settings()))
            assertTrue(reports.answer(scan, "right", site)); val r = w.takeRequest(); val sent = r.body.readUtf8(); assertEquals("/api/feedback", r.path); assertNotNull(r.getHeader("X-ScamShield-App"))
            assertEquals("""{"kind":"message","level":"${scan.analysis.level}","score":${scan.analysis.score},"category":"${scan.analysis.category}","model":"${scan.analysis.modelVersion}","answer":"right"}""", sent); assertFalse(sent.contains("secretword"))
            assertFalse(reports.answer(scan, "too_high", site))
        }
    }
    @Test fun weeklyCountStartsAgainOnMonday() {
        val sun = Settings.thisWeek(java.time.LocalDate.of(2026, 12, 27)); val mon = Settings.thisWeek(java.time.LocalDate.of(2026, 12, 28)); assertEquals(sun + 1, mon); assertEquals(mon, Settings.thisWeek(java.time.LocalDate.of(2027, 1, 3)))
        val a = Settings().counted(true, sun).counted(false, sun); assertEquals(2 to 1, a.weekChecked to a.weekRisky); val b = a.counted(false, mon); assertEquals(1 to 0, b.weekChecked to b.weekRisky)
    }
    /** Text picked in another app is checked at once on the phone, but never sent to a server without a tap. */
    @Test fun selectedTextIsNotSentWithoutATap() = runBlocking {
        val here = scanner(Settings()); here.text("Mum, I reached home"); here.checkNow(); withTimeout(5000) { here.state.first { it.done != null } }
        val net = FakeRemote { _, _ -> throw IOException() }; val far = scanner(Settings(mode = ScanMode.SERVER, serverUrl = "https://x/", uploadConsent = true), remote = net); far.text("Mum, I reached home"); far.checkNow().join(); assertTrue(net.calls.isEmpty())
    }
    @Test fun practiceRoundsAreMixedAndComplete() {
        val all = com.scamshield.engine.DetectionAssets.practice; assertTrue(all.all { it.text.en.isNotBlank() && it.text.ms.isNotBlank() && it.why.en.isNotBlank() && it.why.ms.isNotBlank() })
        repeat(200) { val r = com.scamshield.ai.ui.screens.PracticeViewModel.deal(all, kotlin.random.Random(it)); assertEquals(8, r.toSet().size); assertTrue(r.count { x -> x.scam } in 4..5) }
    }
    @Test fun overlappingHighlightsMerge() = assertEquals(listOf(0 to 8, 10 to 12), merge(listOf(Highlight(3, 8, "b"), Highlight(0, 5, "a"), Highlight(10, 12, "c"))))

    @Test fun severalLinksGiveSeveralResults() = runBlocking {
        val vm = scanner(Settings()); vm.text("a.example.com, http://maybank2u-my.top/pay"); vm.run(ScanType.URL)
        withTimeout(20_000) { assertEquals(2, vm.state.first { it.done != null }.done!!.size) }
        vm.opened(); vm.text((1..21).joinToString(",") { "a$it.com" }); vm.run(ScanType.URL); assertEquals(R.string.err_many, withTimeout(5_000) { vm.state.first { it.error != null } }.error)
    }
    @Test fun afterAServerFailureLinksAreNotCheckedOnThePhone() = runBlocking {
        val s = Settings(mode = ScanMode.SERVER, serverUrl = "https://x/", uploadConsent = true); val dao = FakeScanDao(); val vm = scanner(s, dao)
        vm.text("https://a.example.com"); vm.run(ScanType.URL); val f = withTimeout(20_000) { vm.state.first { it.failed } }; assertEquals(R.string.srv_offline, f.error); assertFalse(f.canUsePhone); assertTrue(dao.rows.value.isEmpty())
        vm.text("Hi mum, are you home yet tonight?"); vm.run(ScanType.MESSAGE); assertTrue(withTimeout(20_000) { vm.state.first { it.failed } }.canUsePhone)
        vm.run(ScanType.MESSAGE, onPhone = true); withTimeout(20_000) { assertEquals(1, vm.state.first { it.done != null }.done!!.size) }
    }

    @Test fun historySearchAndDelete() = runBlocking {
        val repo = ScanRepository(FakeScanDao(), FakeAlertDao(), FakeCrypto(), FakeStore(Settings(autoSave = true)), FakeRemote { _, _ -> throw IOException() }, engine); val vm = HistoryViewModel(repo, engine)
        val a = repo.analyze(ScanType.MESSAGE, "Hello mum"); repo.analyze(ScanType.PHONE, "0123456789")
        withTimeout(10_000) { vm.state.first { it.total == 2 }; vm.query("mum"); assertEquals(a.id, vm.state.first { it.query == "mum" && it.items.size == 1 }.items.single().id); vm.query(""); vm.delete(a.id); vm.state.first { it.total == 1 }; vm.deleteAll(); vm.state.first { it.total == 0 } }; Unit
    }

    @Test fun requestsMatchTheServer() = runBlocking {
        MockWebServer().use { s ->
            val json = { b: String -> MockResponse().setHeader("Content-Type", "application/json").setBody(b) }
            s.enqueue(json("""{"message":"ok"}""")); s.enqueue(json("""{"status":"ok","scamai":"active","adapters":[{"id":"bnm_fca","name":"BNM","access":"open_data","status":"active","records":12}],"new_field":1}""")); s.enqueue(MockResponse().setResponseCode(429))
            val api = ApiProvider(); val url = s.url("/").toString()
            api.plain(url).report(ReportRequest("install-id-for-tests-0001", "url", "https://a.com", "phishing", "")); assertEquals("""{"install_id":"install-id-for-tests-0001","kind":"url","value":"https://a.com","category":"phishing","note":""}""", s.takeRequest().body.readUtf8())
            assertEquals("active", api.plain(url).status().scamai); s.takeRequest()
            val st = FakeStore(Settings(mode = ScanMode.SERVER, serverUrl = url, uploadConsent = true)); val repo = ScanRepository(FakeScanDao(), FakeAlertDao(), FakeCrypto(), st, RetrofitAnalyzer(api), engine)
            try { repo.analyze(ScanType.URL, "https://a.com"); fail() } catch (e: ServerException) { assertEquals(ServerException.Kind.BUSY, e.kind) }
            assertEquals("""{"content":"https://a.com","language":"en","home":"MY"}""", s.takeRequest().body.readUtf8())
        }
    }
    @Test fun addressesAreNormalised() { val a = ApiProvider(); assertEquals("https://shield.example.my/", a.normalise("shield.example.my")); assertEquals("http://10.0.2.2:8000/", a.normalise(" http://10.0.2.2:8000 ")); assertNull(a.normalise("")); assertNull(a.normalise("ht!tp://")) }
}
