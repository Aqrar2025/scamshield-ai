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

/**
 * The real app against a real, running FastAPI server and Postgres. The server's scam.ai calls go to a stand-in
 * (.github/fake_scamai.py), because the real service needs a paid key. Skipped unless started with `-e server ...`.
 */
@RunWith(AndroidJUnit4::class)
class LiveServerTest {
    @get:Rule(order = 0) val c = createAndroidComposeRule<MainActivity>()
    @get:Rule(order = 1) val onFail = object : org.junit.rules.TestWatcher() {
        override fun failed(e: Throwable, d: org.junit.runner.Description) { runCatching { shot("fail_live") }; runCatching { c.onRoot().printToLog("UITREE") } }
    }
    private val ins = InstrumentationRegistry.getInstrumentation()
    private fun s(id: Int) = c.activity.getString(id)
    private fun has(tag: String) = c.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    private fun await(m: SemanticsMatcher, ms: Long = 30_000) = c.waitUntil(ms) { c.onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(m: SemanticsMatcher) { await(m); c.onAllNodes(m).onFirst().performScrollTo().performClick() }
    private fun type(tag: String, v: String) { await(hasTestTag(tag)); c.onNodeWithTag(tag).performScrollTo().performTextClearance(); c.onNodeWithTag(tag).performTextInput(v) }
    private fun back() { c.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; c.waitForIdle() }
    private fun toTabs() { repeat(4) { if (!has("tab_home")) { back(); Thread.sleep(600) } }; await(hasTestTag("tab_home")) }
    private fun shot(n: String) { c.waitForIdle(); Thread.sleep(1200); ins.uiAutomation.executeShellCommand("screencap -p /sdcard/Pictures/$n.png").use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() } }

    @Test fun linksAreCheckedByTheServerThenReportedAndForgotten() {
        val server = InstrumentationRegistry.getArguments().getString("server"); assumeTrue(server != null)
        c.waitUntil(30_000) { has("accept") || has("skip") || has("scan_now") }
        if (has("accept")) { c.onNodeWithTag("accept").performClick(); c.waitUntil(30_000) { has("skip") || has("scan_now") } }
        if (has("skip")) c.onNodeWithTag("skip").performClick()
        await(hasTestTag("scan_now")); c.onNodeWithTag("tab_settings").performClick()

        // 1. Choose the server
        tap(hasText(s(R.string.where))); kotlinx.coroutines.runBlocking { c.activity.store.update { it.copy(serverUrl = server!!.trimEnd('/') + "/") } }; tap(hasTestTag("mode_SERVER")); tap(hasTestTag("test_server")); await(hasTestTag("server_ok")); await(hasText(s(R.string.conn_sa_on))); shot("40_server_connected")
        tap(hasTestTag("save_server")); await(hasText(s(R.string.saved))); toTabs()

        // 2. Two links in one go. Only scam.ai knows quiet-shop is bad, so its score proves the server did the work.
        c.onNodeWithTag("tab_home").performClick(); tap(hasTestTag("tool_1")); type("input", "https://quiet-shop.example.org/login, https://www.maybank2u.com.my"); shot("41_server_links"); tap(hasTestTag("check"))
        await(hasTestTag("batch_title"), 60_000); c.onNodeWithTag("batch_title").assertTextEquals("1 of 2 look risky"); await(hasText(s(R.string.batch_server))); shot("42_server_batch")
        c.onAllNodesWithTag("batch_row").onFirst().performClick(); await(hasTestTag("score")); check(c.onNodeWithTag("score").fetchSemanticsNode().config[SemanticsProperties.Text].first().text.toInt() >= 80)
        c.onNodeWithTag("ind_scamai").performScrollTo().assertIsDisplayed(); await(hasText(s(R.string.on_server), substring = true)); shot("43_server_result")

        // 3. Report it, see that it arrived, then have the server forget it
        tap(hasTestTag("report")); tap(hasTestTag("report_send")); await(hasText(s(R.string.report_sent))); toTabs()
        c.onNodeWithTag("tab_settings").performClick(); tap(hasText(s(R.string.my_reports))); await(hasText(s(R.string.rs_sent), substring = true), 60_000); shot("44_report_sent")
        tap(hasTestTag("forget_reports")); tap2(s(R.string.delete_all)); await(hasText(s(R.string.rep_empty))); toTabs()

        // 4. Back to the phone for whatever runs next
        c.onNodeWithTag("tab_settings").performClick(); tap(hasText(s(R.string.where))); tap(hasTestTag("mode_DEVICE")); tap(hasTestTag("save_server")); await(hasText(s(R.string.saved)))
    }
    private fun tap2(text: String) { await(hasText(text)); c.onNodeWithText(text).performClick() }
}
