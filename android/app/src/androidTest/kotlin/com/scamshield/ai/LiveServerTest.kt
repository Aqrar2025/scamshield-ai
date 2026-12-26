package com.scamshield.ai

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.net.URL

/**
 * The real app against a real, running FastAPI server and Postgres. Skipped unless started with
 * `-e server http://10.0.2.2:8000 -e outbox http://10.0.2.2:8025` (see .github/device-test.sh).
 */
@RunWith(AndroidJUnit4::class)
class LiveServerTest {
    @get:Rule(order = 0) val c = createAndroidComposeRule<MainActivity>()
    @get:Rule(order = 1) val onFail = object : org.junit.rules.TestWatcher() {
        override fun failed(e: Throwable, d: org.junit.runner.Description) { runCatching { shot("fail_live") }; runCatching { c.onRoot().printToLog("UITREE") } }
    }
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()
    private fun s(id: Int) = c.activity.getString(id)
    private fun await(m: SemanticsMatcher, ms: Long = 20_000) = c.waitUntil(ms) { c.onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(m: SemanticsMatcher) { await(m); c.onAllNodes(m).onFirst().performScrollTo().performClick() }
    private fun type(tag: String, v: String) { await(hasTestTag(tag)); c.onNodeWithTag(tag).performScrollTo().performTextInput(v) }
    private fun back() { c.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; c.waitForIdle() }
    private fun shot(n: String) { c.waitForIdle(); Thread.sleep(1200); ins.uiAutomation.executeShellCommand("screencap -p /sdcard/Pictures/$n.png").use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() } }

    /** Reads the code from the development mail folder, which the CI job serves over HTTP. */
    private fun mailedCode(outbox: String): String {
        repeat(20) {
            val file = Regex("href=\"([^\"]+\\.eml)\"").find(URL(outbox).readText())?.groupValues?.get(1)
            if (file != null) return Regex("Your code is (\\d{6})").find(URL("$outbox/$file").readText())!!.groupValues[1]
            Thread.sleep(500)
        }
        error("no mail arrived")
    }

    @Test fun serverScanAccountReportAndDeletion() {
        val server = args.getString("server"); val outbox = args.getString("outbox"); assumeTrue(server != null && outbox != null)
        c.waitUntil(30_000) { c.onAllNodes(hasTestTag("skip") or hasTestTag("scan_now")).fetchSemanticsNodes().isNotEmpty() }
        if (c.onAllNodes(hasTestTag("skip")).fetchSemanticsNodes().isNotEmpty()) c.onNodeWithTag("skip").performClick()
        await(hasTestTag("scan_now")); c.onNodeWithTag("tab_settings").performClick()

        // 1. Connect to the server
        tap(hasText(s(R.string.where))); tap(hasTestTag("mode_CLOUD")); type("cloud_url", server!!); tap(hasText(s(R.string.test_conn)))
        await(hasText("ScamShield", substring = true) or hasText(s(R.string.conn_ok).substringBefore("%").trim(), substring = true)); shot("21_server_connected")
        tap(hasTestTag("consent")); tap(hasTestTag("save_server")); await(hasText(s(R.string.saved))); back()

        // 2. Create an account, confirm the emailed code, log in
        val email = "tester@example.com"; val pw = "x" + java.util.UUID.randomUUID()
        tap(hasText(s(R.string.guest))); tap(hasText(s(R.string.need_account))); type("email", email); type("password", pw); tap(hasTestTag("auth_submit"))
        await(hasTestTag("code")); type("code", mailedCode(outbox!!)); tap(hasTestTag("auth_submit"))
        await(hasText(s(R.string.verified_ok))); tap(hasTestTag("auth_submit")); await(hasText(email, substring = true)); shot("22_signed_in")

        // 3. Scan on the server
        c.onNodeWithTag("tab_home").performClick(); tap(hasTestTag("scan_now")); type("input", "Tahniah! Anda memenangi RM8,888. Bayar RM250 duit proses di http://shopee-hadiah.top/tuntut"); tap(hasTestTag("check"))
        await(hasTestTag("score")); val where = hasText(s(R.string.on_cloud), substring = true); await(where); c.onAllNodes(where).onFirst().performScrollTo(); shot("23_server_result")
        check(c.onNodeWithTag("score").fetchSemanticsNode().config[SemanticsProperties.Text].first().text.toInt() >= 75)

        // 4. Report it, and see that it reached the server
        tap(hasTestTag("report")); tap(hasTestTag("report_send")); c.waitForIdle(); Thread.sleep(1500)
        repeat(3) { if (c.onAllNodes(hasTestTag("tab_settings")).fetchSemanticsNodes().isEmpty()) { back(); Thread.sleep(700) } }; await(hasTestTag("tab_settings"))
        c.onNodeWithTag("tab_settings").performClick(); tap(hasText(s(R.string.my_reports))); await(hasText(s(R.string.rs_sent), substring = true), 60_000); shot("24_report_sent"); back()

        // 5. Delete the account
        tap(hasText(s(R.string.del_account))); await(hasTestTag("del_pw")); c.onNodeWithTag("del_pw").performTextInput(pw); c.onNodeWithText(s(R.string.delete)).performClick(); await(hasText(s(R.string.guest)))
    }
}
