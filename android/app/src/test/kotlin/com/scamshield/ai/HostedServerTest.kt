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
        val r = api.analyze("message", AnalyzeRequest("Tahniah! Anda memenangi RM8,888. Bayar RM250 duit proses di http://shopee-hadiah.top/tuntut", "ms")).result
        assertEquals("critical", r.level.lowercase()); assertTrue(r.indicators.isNotEmpty() && r.highlights.isNotEmpty())
        val b = api.batch(BatchRequest("url", listOf("http://maybank2u-my.top/pay", "https://www.maybank2u.com.my"))).items; assertTrue(b[0].result.score >= 50 && b[1].result.score < 25)
        val me = UUID.randomUUID().toString()
        assertEquals("Report saved as unverified", api.report(ReportRequest(me, "url", "https://build-check-$me.example.net", "phishing", "")).message)
        assertEquals("Deleted 1", api.forget(ForgetRequest(me)).message)
    }
}
