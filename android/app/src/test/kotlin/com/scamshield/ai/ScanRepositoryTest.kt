package com.scamshield.ai

import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.AnalyzeResponse
import com.scamshield.engine.Analyzer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class ScanRepositoryTest {
    private val engine = Analyzer(); private val dao = FakeScanDao(); private val scam = "Tahniah! Anda menang RM5000. Bayar RM50 duit proses sekarang"
    private fun repo(s: Settings = Settings(), alerts: FakeAlertDao = FakeAlertDao(), remote: FakeRemote = FakeRemote { _, _ -> throw IOException() }) = ScanRepository(dao, alerts, FakeCrypto(), FakeStore(s), remote, engine) to remote

    @Test fun deviceModeNeverCallsAServer() = runTest { val (r, net) = repo(Settings(cloudUrl = "https://x/")); val s = r.analyze(ScanType.MESSAGE, scam); assertEquals(Origin.DEVICE, s.origin); assertTrue(net.calls.isEmpty()); assertTrue(s.analysis.score >= 50) }
    @Test fun serverModeWithoutConsentStaysOnDevice() = runTest { val (r, net) = repo(Settings(mode = ScanMode.CLOUD, cloudUrl = "https://x/", uploadConsent = false)); r.analyze(ScanType.MESSAGE, scam); assertTrue(net.calls.isEmpty()) }
    @Test fun serverResultIsUsedWithConsent() = runTest { val net = FakeRemote { _, q -> AnalyzeResponse(result = engine.message(q.content).copy(modelVersion = "remote")) }; val (r, _) = repo(Settings(mode = ScanMode.CLOUD, cloudUrl = "https://x/", uploadConsent = true), remote = net); val s = r.analyze(ScanType.MESSAGE, scam); assertEquals(Origin.CLOUD, s.origin); assertEquals("remote", s.analysis.modelVersion) }
    @Test fun offlineServerFallsBackToPhoneAndSaysSo() = runTest { val (r, net) = repo(Settings(mode = ScanMode.CLOUD, cloudUrl = "https://x/", uploadConsent = true)); val s = r.analyze(ScanType.MESSAGE, scam); assertEquals(1, net.calls.size); assertEquals(Origin.DEVICE_FALLBACK, s.origin); assertTrue(s.analysis.score >= 50) }
    @Test fun edgeUsesCloudOnlyWhenFallbackIsAllowed() = runTest {
        val base = Settings(mode = ScanMode.EDGE, edgeUrl = "https://pi/", cloudUrl = "https://x/", uploadConsent = true)
        val a = FakeRemote { u, q -> if (u == "https://pi/") throw IOException() else AnalyzeResponse(result = engine.message(q.content)) }
        assertEquals(Origin.DEVICE_FALLBACK, repo(base, remote = a).first.analyze(ScanType.MESSAGE, scam).origin); assertEquals(listOf("https://pi/"), a.calls.map { it.first })
        assertEquals(Origin.CLOUD_FALLBACK, repo(base.copy(cloudFallback = true), remote = a).first.analyze(ScanType.MESSAGE, scam).origin)
    }
    @Test fun contentIsSealedBeforeStorage() = runTest { val (r, _) = repo(); val id = r.analyze(ScanType.MESSAGE, scam).id; assertFalse(String(dao.rows.value.getValue(id).content).contains("Tahniah")); assertEquals(scam, r.get(id)!!.content) }
    @Test fun scansAreKeptOnlyWhenSaved() = runTest { val (r, _) = repo(); val id = r.analyze(ScanType.MESSAGE, scam).id; assertTrue(r.history().first().isEmpty()); r.setSaved(id, true); assertEquals(1, r.history().first().size); r.delete(id); assertNull(r.get(id)) }
    @Test fun autoSaveKeepsScans() = runTest { val (r, _) = repo(Settings(autoSave = true)); r.analyze(ScanType.PHONE, "0123456789"); assertEquals(1, r.history().first().size) }
    @Test fun officialListMatchIsConfirmed() = runTest {
        val (key, _) = repo().first.let { it.siteKey("https://fake-fund-demo.example.com/join") to it }
        val alerts = FakeAlertDao(listOf(AlertEntity("k", "Example Fund", "https://fake-fund-demo.example.com", key, "Bank Negara Malaysia", "2025-01-01", 1)))
        val a = repo(alerts = alerts).first.analyze(ScanType.URL, "https://example.com/x").analysis; assertEquals("confirmed", a.basis); assertTrue(a.score >= 90); assertEquals("confirmed", a.indicators.first().status)
    }
    @Test fun listedFacebookPageDoesNotCondemnFacebook() { val r = repo().first; assertEquals("", r.siteKey("https://www.facebook.com/")); assertNotEquals(r.siteKey("https://facebook.com/some.scheme"), r.siteKey("https://facebook.com/other")) }
    @Test fun shownPointsAlwaysAddUpToTheScore() {
        for ((p, n) in listOf(listOf(22.7, 56.6, 20.7) to 100, listOf(33.3, 33.3, 33.4) to 99, listOf(.2, 45.5) to 46, listOf(.0, .0) to 0)) assertEquals(n, com.scamshield.ai.ui.screens.wholePoints(p, n).sum())
    }
    @Test fun alertFeedIsParsedAndBadLinesAreSkipped() {
        val l = sequenceOf("""{"id":"x","caption":"Example Gold","schema":"LegalEntity","properties":{"name":["Example Gold"],"website":["https://gold.example.net/join","https://t.me/example"],"topics":["reg.warn"]},"target":true}""", "", "not json", """{"id":"y","caption":"No Site","properties":{}}""", "[1]")
        val r = com.scamshield.ai.data.remote.AlertFeed.parse(l); assertEquals(listOf("Example Gold", "No Site"), r.map { it.name }); assertEquals(2, r[0].websites.size); assertTrue(r[1].websites.isEmpty())
    }
    @Test fun otherLanguagesGetLowConfidence() = runTest { val s = repo().first.analyze(ScanType.MESSAGE, "恭喜您中奖了，请立即付款"); assertEquals("low", s.analysis.confidence); assertEquals("unsupported", s.analysis.details["language"]) }
    @Test fun historyFilters() = runTest { val r = repo(Settings(autoSave = true)).first; r.analyze(ScanType.MESSAGE, scam); r.analyze(ScanType.URL, "https://example.com"); val all = r.history().first(); assertEquals(1, ScanRepository.filter(all, "tahniah", null, null).size); assertEquals(1, ScanRepository.filter(all, "", "url", null).size); assertEquals(1, ScanRepository.filter(all, "", null, "low").size) }
}
