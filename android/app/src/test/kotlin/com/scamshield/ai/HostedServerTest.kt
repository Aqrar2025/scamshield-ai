package com.scamshield.ai

import com.scamshield.ai.data.remote.ApiProvider
import com.scamshield.ai.data.remote.AnalyzeRequest
import com.scamshield.ai.data.remote.BatchRequest
import com.scamshield.ai.data.remote.ForgetRequest
import com.scamshield.ai.data.remote.ReportRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.UUID

/** The app's own network code against the real server at the address built into the app. Runs only with HOSTED_TEST=1. */
class HostedServerTest {
    @Test fun theBuiltInServerAnswersTheApp() = runBlocking {
        assumeTrue(System.getenv("HOSTED_TEST") == "1")
        val url = BuildConfig.DEFAULT_API_URL; assertTrue(url.startsWith("https://")); assertEquals(url, ApiProvider().normalise(url))
        val api = ApiProvider().plain(url); val st = api.status(); assertEquals("ok", st.status); assertTrue(st.adapters.filter { it.access == "open_data" }.all { it.records > 100 })
        val scans = ApiProvider().scans(url)   // the app's own connection for scans, which waits while a server that was asleep fetches mmBERT
        val r = scans.analyze("message", AnalyzeRequest("Tahniah! Anda memenangi RM8,888. Bayar RM250 duit proses di http://shopee-hadiah.top/tuntut", "ms")).result
        assertEquals("critical", r.level.lowercase()); assertTrue(r.indicators.isNotEmpty() && r.highlights.isNotEmpty())
        val b = scans.batch(BatchRequest("url", listOf("http://maybank2u-my.top/pay", "https://www.maybank2u.com.my"))).items; assertTrue(b[0].result.score >= 50 && b[1].result.score < 25)
        val me = UUID.randomUUID().toString()
        assertEquals("Report saved as unverified", api.report(ReportRequest(me, "url", "https://build-check-$me.example.net", "phishing", "")).message)
        assertEquals("Deleted 1", api.forget(ForgetRequest(me)).message)
    }
    /** The website answers the app's sign-in requests, and refuses made-up codes and keys. */
    @Test fun theWebsiteRefusesStrangers() = runBlocking {
        assumeTrue(System.getenv("HOSTED_TEST") == "1")
        val site = ApiProvider().site(BuildConfig.SITE_URL); val v = BuildConfig.VERSION_NAME.substringBefore('-'); val no = com.scamshield.ai.data.AccountRepository.secret()
        for (f in listOf<suspend () -> Any>({ site.token(v, com.scamshield.ai.data.remote.TokenRequest(no, no)) }, { site.me(v, "Bearer $no") }, { site.opinion(v, "Bearer $no", com.scamshield.ai.data.remote.OpinionRequest("message", "x", "en", "MY")) }))
            try { f(); fail("a stranger got in") } catch (e: retrofit2.HttpException) { assertEquals(401, e.code()) }
        assertEquals("Signed out.", site.signOut(v, "Bearer $no").message)
    }
    /** The app's own sign-in requests against the real Clerk, up to where an account would be needed. Nothing is created. */
    @Test fun clerkAnswersTheAppsOwnSignIn() = runBlocking {
        assumeTrue(System.getenv("HOSTED_TEST") == "1")
        val api = ApiProvider(); val s = com.scamshield.ai.data.InAppSignIn(api, com.scamshield.ai.data.AccountRepository(FakeAccounts(), api)); val nobody = "nobody-${UUID.randomUUID()}@example.com"
        assertTrue(s.googleClient()!!.endsWith(".apps.googleusercontent.com")); assertNull(s.state.value.error)
        s.password(nobody, "three random words"); assertEquals(com.scamshield.ai.data.SignInError.NO_ACCOUNT, s.state.value.error)
        s.forgot(nobody); assertEquals(com.scamshield.ai.data.SignInError.NO_ACCOUNT, s.state.value.error)
        s.google("not-a-google-token"); assertNotNull(s.state.value.error); assertNotEquals(com.scamshield.ai.data.SignInError.OFFLINE, s.state.value.error)
        // A session that Clerk never gave out gets no code.
        try { api.site(BuildConfig.SITE_URL).connect("3.3.0", "Bearer a.b.c", com.scamshield.ai.data.remote.ConnectRequest(com.scamshield.ai.data.AccountRepository.challenge("x"))); fail("a stranger got in") } catch (e: retrofit2.HttpException) { assertEquals(401, e.code()) }
    }
}
