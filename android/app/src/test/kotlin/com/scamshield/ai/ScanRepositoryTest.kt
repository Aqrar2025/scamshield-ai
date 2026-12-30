package com.scamshield.ai

import com.scamshield.ai.data.*
import com.scamshield.ai.data.remote.*
import com.scamshield.engine.Analyzer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class ScanRepositoryTest {
    private val engine = Analyzer(); private val dao = FakeScanDao(); private val scam = "Tahniah! Anda menang RM5000. Bayar RM50 duit proses sekarang"
    private val onServer = Settings(mode = ScanMode.SERVER, serverUrl = "https://x/", uploadConsent = true)
    private fun repo(s: Settings = Settings(), alerts: FakeAlertDao = FakeAlertDao(), remote: FakeRemote = FakeRemote { _, _ -> throw IOException() }) = ScanRepository(dao, alerts, FakeCrypto(), FakeStore(s), remote, engine) to remote

    @Test fun deviceModeNeverCallsAServer() = runTest { val (r, net) = repo(Settings(serverUrl = "https://x/")); val s = r.analyze(ScanType.MESSAGE, scam); assertEquals(Origin.DEVICE, s.origin); assertTrue(net.calls.isEmpty()); assertTrue(s.analysis.score >= 50) }
    @Test fun serverModeWithoutConsentStaysOnDevice() = runTest { val (r, net) = repo(onServer.copy(uploadConsent = false)); r.analyze(ScanType.MESSAGE, scam); assertTrue(net.calls.isEmpty()) }
    @Test fun serverModeShowsOnlyTheServersResult() = runTest {
        val net = FakeRemote { _, _ -> AnalyzeResponse(engine.url("https://example.com").copy(score = 7, modelVersion = "remote")) }
        val s = repo(onServer, FakeAlertDao(listOf(AlertEntity("k", "Listed", "", "secure-login.top", "BNM", "", 1))), net).first.analyze(ScanType.URL, "http://maybank2u.com.my.secure-login.top/verify", ui = "ms")
        // The phone alone would call this critical, or confirmed. Seeing the server's 7 proves the phone added nothing.
        assertEquals(Origin.SERVER, s.origin); assertEquals(7, s.analysis.score); assertEquals("remote", s.analysis.modelVersion); assertEquals(AnalyzeRequest("http://maybank2u.com.my.secure-login.top/verify", "ms", "MY"), net.calls.single().second)
    }
    @Test fun serverFailureIsReportedAndNothingIsStored() = runTest {
        val (r, net) = repo(onServer)
        try { r.analyze(ScanType.URL, "https://example.com"); fail() } catch (e: ServerException) { assertEquals(ServerException.Kind.OFFLINE, e.kind) }
        assertEquals(1, net.calls.size); assertTrue(dao.rows.value.isEmpty())
        assertEquals(Origin.DEVICE, r.analyze(ScanType.MESSAGE, scam, forceDevice = true).origin); assertEquals(1, net.calls.size)
    }
    @Test fun wifiCodesNeverLeaveThePhone() = runTest { val (r, net) = repo(onServer); assertEquals(Origin.DEVICE, r.analyze(ScanType.QR, "WIFI:T:WPA;S:Cafe;P:hunter22;;").origin); assertTrue(net.calls.isEmpty()) }
    @Test fun batchOnThePhoneKeepsOrderAndDropsRepeats() = runTest { val l = repo().first.analyzeMany(ScanType.URL, listOf("example.com", "http://maybank2u-my.top/pay", "example.com")); assertEquals(listOf("example.com", "http://maybank2u-my.top/pay"), l.map { it.content }); assertTrue(l[1].analysis.score > 50); assertEquals(2, dao.rows.value.size) }
    @Test fun batchOnTheServerIsOneRequest() = runTest {
        val net = FakeRemote({ q -> BatchResponse(q.items.map { BatchItem(it, engine.phone(it, home = q.home)) }) }) { _, _ -> error("single") }
        val l = repo(onServer.copy(homeRegion = "SG"), remote = net).first.analyzeMany(ScanType.PHONE, listOf("81234567", "+44 20 7946 0958"))
        assertEquals(1, net.batches.size); assertEquals("SG", net.batches[0].home); assertEquals(listOf("Singapore", "United Kingdom"), l.map { it.analysis.details["country"] }); assertTrue(l.all { it.origin == Origin.SERVER })
    }
    @Test fun liveProtectionStaysOnThePhoneAndKeepsOnlyWarnings() = runTest {
        val (r, net) = repo(onServer); assertNull(r.guard("Mak, dah sampai rumah. Malam ni masak apa?")); assertTrue(dao.rows.value.isEmpty())
        val s = r.guard(scam)!!; assertEquals(Origin.GUARD, s.origin); assertTrue(net.calls.isEmpty()); assertFalse(String(dao.rows.value.getValue(s.id).content).contains("Tahniah")); assertTrue(r.history().first().isEmpty())
    }
    @Test fun warningsOutliveOtherUnsavedScans() = runTest {
        val (r, _) = repo(); val g = r.guard(scam)!!.id; val m = r.analyze(ScanType.MESSAGE, scam).id; val old = System.currentTimeMillis() - 2 * ScanRepository.DAY
        dao.rows.value.values.forEach { dao.put(it.copy(createdAt = old)) }; r.purgeUnsaved(); assertNull(r.get(m)); assertNotNull(r.get(g))
    }
    @Test fun contentIsSealedBeforeStorage() = runTest { val (r, _) = repo(); val id = r.analyze(ScanType.MESSAGE, scam).id; assertFalse(String(dao.rows.value.getValue(id).content).contains("Tahniah")); assertEquals(scam, r.get(id)!!.content) }
    @Test fun scansFromVersionOneStillOpen() = runTest { val (r, _) = repo(); val id = r.analyze(ScanType.MESSAGE, scam).id; dao.put(dao.rows.value.getValue(id).copy(origin = "CLOUD_FALLBACK")); assertEquals(Origin.SERVER, r.get(id)!!.origin); dao.put(dao.rows.value.getValue(id).copy(origin = "DEVICE_FALLBACK")); assertEquals(Origin.DEVICE, r.get(id)!!.origin) }
    @Test fun scansAreKeptOnlyWhenSaved() = runTest { val (r, _) = repo(); val id = r.analyze(ScanType.MESSAGE, scam).id; assertTrue(r.history().first().isEmpty()); r.setSaved(id, true); assertEquals(1, r.history().first().size); r.delete(id); assertNull(r.get(id)) }
    @Test fun autoSaveKeepsScans() = runTest { val (r, _) = repo(Settings(autoSave = true)); r.analyze(ScanType.PHONE, "0123456789"); assertEquals(1, r.history().first().size) }

    @Test fun officialListsMatchSitesAndNumbers() = runTest {
        val alerts = FakeAlertDao(); val api = ApiProvider(); val scans = repo(alerts = alerts).first; val intel = IntelRepository(alerts, api, AlertFeed(api), scans)
        alerts.putAll(intel.rows(OfficialList.BNM, listOf(AlertEntry("Example Fund", listOf("https://fake-fund.example.com/join"))), 1)); alerts.putAll(intel.rows(OfficialList.SC, listOf(AlertEntry("Forex Club", emptyList(), "2026-01-02", listOf("+60 11-5555 6677"))), 1))
        val a = scans.analyze(ScanType.URL, "https://example.com/x").analysis; assertEquals("confirmed", a.basis); assertTrue(a.score >= 90); assertTrue(a.indicators.first().why.en.contains("Bank Negara"))
        val p = scans.analyze(ScanType.PHONE, "011-5555 6677").analysis; assertEquals("confirmed", p.basis); assertTrue(p.indicators.first().why.en.contains("Securities Commission"))
        assertEquals(setOf(OfficialList.BNM, OfficialList.SC), intel.sources.first().keys)
    }
    @Test fun listedFacebookPageDoesNotCondemnFacebook() { val r = repo().first; assertEquals("", r.siteKey("https://www.facebook.com/")); assertNotEquals(r.siteKey("https://facebook.com/some.scheme"), r.siteKey("https://facebook.com/other")) }
    @Test fun shownPointsAlwaysAddUpToTheScore() {
        for ((p, n) in listOf(listOf(22.7, 56.6, 20.7) to 100, listOf(33.3, 33.3, 33.4) to 99, listOf(.2, 45.5) to 46, listOf(.0, .0) to 0)) assertEquals(n, com.scamshield.ai.ui.screens.wholePoints(p, n).sum())
    }
    @Test fun alertFeedIsParsedAndBadLinesAreSkipped() {
        val l = sequenceOf("""{"id":"x","caption":"Example Gold","schema":"LegalEntity","properties":{"name":["Example Gold"],"website":["https://gold.example.net/join","https://t.me/example"],"phone":["+60115555"],"createdAt":["2026-03-04T00:00:00"]},"target":true}""", "", "not json", """{"id":"y","caption":"No Site","properties":{}}""", "[1]")
        val r = AlertFeed.parse(l); assertEquals(listOf("Example Gold", "No Site"), r.map { it.name }); assertEquals(2, r[0].websites.size); assertEquals("2026-03-04", r[0].addedOn); assertEquals(1, r[0].phones.size); assertTrue(r[1].websites.isEmpty())
    }
    /** A score for a language the app cannot read would look like good news, so there is none, and the account does not hear about it. */
    @Test fun otherLanguagesGetNoScore() = runTest {
        val r = repo().first; val s = r.analyze(ScanType.MESSAGE, "我是警察。请立即把钱转到安全账户，不要告诉任何人。"); assertEquals("unread", s.analysis.verdict); assertEquals(0, s.analysis.score); assertTrue(dao.unsent().isEmpty())
        assertEquals("unread", r.analyze(ScanType.MESSAGE, "Rekening kamu aman kok", "other").analysis.verdict)
        // A bad link is still a bad link, whatever surrounds it.
        val l = r.analyze(ScanType.MESSAGE, "你好，请点击 http://maybank-login.top 登录").analysis; assertNull(l.verdict); assertEquals("critical", l.level)
    }
    @Test fun numbersWithoutARecordGetNoScore() = runTest { val r = repo().first; assertEquals("no_record", r.analyze(ScanType.PHONE, "012-345 6789").analysis.verdict); assertEquals("official", r.analyze(ScanType.PHONE, "997").analysis.verdict) }
    @Test fun historyFilters() = runTest { val r = repo(Settings(autoSave = true)).first; r.analyze(ScanType.MESSAGE, scam); r.analyze(ScanType.URL, "https://example.com"); val all = r.history().first(); assertEquals(1, ScanRepository.filter(all, "tahniah", null, null).size); assertEquals(1, ScanRepository.filter(all, "", "url", null).size); assertEquals(1, ScanRepository.filter(all, "", null, "low").size) }
}
