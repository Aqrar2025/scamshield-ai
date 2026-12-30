package com.scamshield.ai

import android.Manifest
import android.app.ActivityManager
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** Runs the real app on an emulator: real Room, Keystore, DataStore and detection model. Also takes the screenshots. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AppTest {
    @get:Rule(order = 0) val c = createAndroidComposeRule<MainActivity>()
    /** On failure, keeps a picture and the element tree so the cause can be seen. */
    @get:Rule(order = 1) val onFail = object : org.junit.rules.TestWatcher() {
        override fun failed(e: Throwable, d: org.junit.runner.Description) { runCatching { shot("fail_${d.methodName}") }; runCatching { c.onRoot().printToLog("UITREE") } }
    }
    private val ins = InstrumentationRegistry.getInstrumentation()
    private fun s(id: Int) = c.activity.getString(id)
    private fun await(m: SemanticsMatcher, ms: Long = 20_000) = c.waitUntil(ms) { c.onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }
    private fun shot(n: String) { c.waitForIdle(); Thread.sleep(1200); ins.uiAutomation.executeShellCommand("screencap -p /sdcard/Pictures/$n.png").use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() } }
    private fun back() { c.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; c.waitForIdle() }
    private fun has(tag: String) = c.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    private fun home() {
        c.waitUntil(30_000) { has("accept") || has("skip") || has("scan_now") }
        if (has("accept")) { c.onNodeWithTag("accept").performClick(); c.waitUntil(30_000) { has("skip") || has("scan_now") } }
        if (has("skip")) c.onNodeWithTag("skip").performClick()
        await(hasTestTag("scan_now"))
    }
    /** The app starts in the dark theme, so its text has to be light. */
    private fun assertReadable(text: String) {
        val out = mutableListOf<TextLayoutResult>(); c.onAllNodesWithText(text).onFirst().fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(out)
        assertTrue("\"$text\" is too dark to read", out.first().layoutInput.style.color.luminance() > 0.5f)
    }
    /** From the box on the home screen. */
    private fun quick(text: String, wait: String = "score") { c.onNodeWithTag("quick_input").performScrollTo().performTextInput(text); c.onNodeWithTag("scan_now").performScrollTo().performClick(); await(hasTestTag(wait)) }
    private fun scan(tool: String, text: String, wait: String = "score") { c.onNodeWithTag(tool).performScrollTo().performClick(); await(hasTestTag("input")); c.onNodeWithTag("input").performTextInput(text); c.onNodeWithTag("check").performScrollTo().performClick(); await(hasTestTag(wait)) }

    @Test fun a1_decliningTheTermsClosesTheApp() {
        await(hasTestTag("accept"), 30_000); assertFalse(has("scan_now")); shot("01_terms")
        assertReadable(s(R.string.gate_title)); assertReadable(s(R.string.gate_1)); assertReadable(s(R.string.terms))
        c.onNodeWithTag("read_policy").performScrollTo().performClick(); await(hasText(s(R.string.back_to_terms))); shot("02_privacy")
        c.onNodeWithTag("decline").performClick()
        val end = System.currentTimeMillis() + 10_000; while (c.activityRule.scenario.state != Lifecycle.State.DESTROYED && System.currentTimeMillis() < end) Thread.sleep(200)
        assertEquals(Lifecycle.State.DESTROYED, c.activityRule.scenario.state)
    }
    @Test fun a2_termsComeBackUntilAcceptedThenOnboarding() {
        await(hasTestTag("accept"), 30_000); c.onNodeWithTag("accept").performClick(); await(hasTestTag("skip"), 30_000)
        shot("03_onboarding1"); c.onNodeWithTag("next").performClick(); shot("04_onboarding2"); c.onNodeWithTag("next").performClick(); shot("05_onboarding3"); c.onNodeWithTag("next").performClick()
        await(hasTestTag("scan_now")); shot("06_home_empty")
        // With nothing saved yet, the home screen offers examples. The first one is a fake bank message.
        c.onNodeWithTag("sample_0").performScrollTo().performClick(); await(hasTestTag("score")); c.onNodeWithTag("level").assertTextEquals("Critical risk"); shot("06b_example_result")
        c.onNodeWithTag("copy").performScrollTo().performClick(); await(hasTestTag("copied"))
        // This emulator has no internet, so the answer cannot be sent, and the app says so rather than thanking for nothing.
        c.onNodeWithTag("right_yes").performScrollTo().performClick(); c.waitUntil(40_000) { has("right_failed") || has("right_later") }; assertFalse(has("right_thanks")); shot("06c_was_right")
    }
    @Test fun b_malayPrizeScamIsFlaggedSavedAndListed() {
        home(); quick("Tahniah! Anda memenangi RM8,888 dalam cabutan bertuah Shopee. Bayar RM250 duit proses dalam masa 24 jam di http://shopee-hadiah.top/tuntut"); shot("07_result_message")
        c.onNodeWithTag("ind_prize").performScrollTo().assertIsDisplayed(); shot("08_result_signs"); c.onNodeWithTag("save").performScrollTo().performClick(); c.waitUntil(5000) { c.onAllNodesWithText(s(R.string.saved)).fetchSemanticsNodes().isNotEmpty() }; shot("09_result_actions")
        back(); home(); shot("10_home_with_scan"); c.onNodeWithTag("tab_history").performClick(); await(hasTestTag("scan_row")); shot("11_history")
        c.onNodeWithTag("history_search").performTextInput("zzzz"); await(hasText(s(R.string.no_match)))
    }
    @Test fun c_ordinaryMessageIsLowButNotCalledSafe() { home(); quick("Mum, I reached home. What are we having for dinner?"); c.onNodeWithTag("level").assertTextEquals("Low apparent risk"); c.onNodeWithText(s(R.string.basis_low)).assertIsDisplayed(); shot("12_result_low") }
    @Test fun c2_walletsAndEmailAddressesGetANoteAndNoScore() {
        home(); quick("0x52908400098527886E0F7030069857D2E4169EE7", "quick_error"); c.onNodeWithText(s(R.string.err_wallet)).assertExists(); assertFalse(has("score")); shot("12b_wallet")
        c.onNodeWithTag("quick_input").performTextClearance(); quick("aina@example.com", "quick_error"); c.onNodeWithText(s(R.string.err_email)).assertExists(); assertFalse(has("score"))
    }
    @Test fun d1_phishingLink() { home(); scan("tool_1", "http://maybank2u.com.my.secure-login.top/verify"); c.onNodeWithTag("level").assertTextEquals("Critical risk"); shot("13_result_link"); c.onNodeWithTag("ind_brand_lookalike").performScrollTo().assertIsDisplayed() }
    @Test fun d2_severalLinksAtOnce() {
        home(); c.onNodeWithTag("tool_1").performScrollTo().performClick(); await(hasTestTag("input")); c.onNodeWithTag("input").performTextInput("https://www.maybank2u.com.my, example.com"); c.onNodeWithTag("add_another").performScrollTo().performClick()
        c.onNodeWithTag("input").performScrollTo().performTextInput("http://maybank2u-my.top/pay"); shot("14_links_input"); c.onNodeWithTag("check").performScrollTo().performClick(); await(hasTestTag("batch_title"))
        c.onNodeWithTag("batch_title").assertTextEquals("1 of 3 look risky"); assertEquals(3, c.onAllNodesWithTag("batch_row").fetchSemanticsNodes().size); shot("15_batch_links")
        c.onAllNodesWithTag("batch_row").onFirst().performClick(); await(hasTestTag("score")); c.onNodeWithTag("level").assertTextEquals("Critical risk")
    }
    @Test fun e1_unknownNumberIsNotAScam() { home(); scan("tool_3", "+60 12-345 6789", "told"); c.onNodeWithTag("level").assertTextEquals("No record found"); assertFalse(has("score")); c.onNodeWithTag("mule_open").assertIsDisplayed(); shot("16_result_phone") }
    @Test fun e2_numbersFromOtherCountries() {
        home(); scan("tool_3", "+65 6123 4567, +44 20 7946 0958, +1 212 555 0123", "batch_title"); await(hasText("Singapore", substring = true)); await(hasText("United Kingdom", substring = true)); await(hasText("United States", substring = true)); shot("17_batch_phones")
        c.onNodeWithTag("batch_title").assertTextEquals("None of the 3 stood out")
    }
    @Test fun e3_homeCountryCanBeChanged() {
        home(); c.onNodeWithTag("tool_3").performScrollTo().performClick(); await(hasTestTag("input")); c.onNodeWithText(s(R.string.home_country_b), useUnmergedTree = true).performScrollTo().performClick(); await(hasTestTag("country_search")); c.onNodeWithTag("country_search").performTextInput("Singap"); await(hasTestTag("country_SG")); shot("18_country"); c.onNodeWithTag("country_SG").performClick()
        await(hasText("+65", substring = true)); c.onNodeWithTag("input").performScrollTo().performTextInput("81234567"); c.onNodeWithTag("check").performScrollTo().performClick(); await(hasTestTag("told")); assertFalse(has("mule_open")); await(hasText("Singapore", substring = true))
    }
    /** The four things a reviewer tried by hand: another language, a real courier notice, a stranger, and this app's own address. */
    @Test fun e4_whatTheReviewerTried() {
        home(); quick("我是警察，你的银行账户涉及洗钱案。请立即把钱转到安全账户，不要告诉任何人。", "told"); c.onNodeWithTag("level").assertTextEquals("We cannot check this language"); assertFalse(has("score")); shot("60_other_language"); back()
        await(hasTestTag("scan_now")); quick("Pos Laju: Your parcel EN123456789MY could not be delivered. Please reschedule your delivery at https://www.pos.com.my/track"); c.onNodeWithTag("level").assertTextEquals("Low apparent risk"); c.onNodeWithTag("ind_official_sender").performScrollTo().assertIsDisplayed(); shot("61_real_courier"); back()
        await(hasTestTag("scan_now")); quick("Hi, is this Dr Tan? I'm Emily, we met at the conference in Penang last month."); c.onNodeWithTag("level").assertTextEquals("Caution"); c.onNodeWithTag("ind_stranger_opening").performScrollTo().assertIsDisplayed(); shot("62_stranger"); back()
        await(hasTestTag("scan_now")); quick("Hi! Install the ScamShield AI app to check scam messages: https://scamshield-ai-seven-sable.vercel.app/download"); c.onNodeWithTag("level").assertTextEquals("Low apparent risk")
    }
    private fun shell(x: String) = ins.uiAutomation.executeShellCommand(x).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() }
    /** With Wi-Fi and mobile data off, checking works and the app says what does not. New rules come from a stand-in website and wait for the next start. */
    @Test fun e5_withoutInternet() {
        val w = okhttp3.mockwebserver.MockWebServer(); home()
        try {
            shell("svc wifi disable"); shell("svc data disable"); await(hasTestTag("no_internet"), 60_000); shot("63_no_internet")
            quick("Tahniah! Anda memenangi RM8,888. Bayar RM250 duti proses di http://shopee-hadiah.top/tuntut"); c.onNodeWithTag("level").assertTextEquals("Critical risk")
            c.onNodeWithTag("right_yes").performScrollTo().performClick(); await(hasTestTag("right_later"), 40_000); back()
            await(hasTestTag("no_internet")); c.onNodeWithTag("no_internet").performScrollTo().performClick(); await(hasTestTag("off_waiting")); shot("64_offline_page"); c.onNodeWithTag("off_waiting").performScrollTo(); shot("65_offline_waiting")
            c.onNodeWithText(s(R.string.guide_title)).performScrollTo().performClick(); await(hasTestTag("guide_officer")); shot("66_guide"); back()
            val a = com.scamshield.engine.DetectionAssets::class.java; val d = a.getResourceAsStream("/detection.json")!!.bufferedReader().use { it.readText() }; val now = com.scamshield.engine.DetectionAssets.data.revision
            val newer = d.replace(Regex("\"revision\": *$now"), "\"revision\": ${now + 1}"); assertNotEquals(d, newer); val m = a.getResourceAsStream("/model.json")!!.bufferedReader().use { it.readText() }
            fun sum(x: String) = java.security.MessageDigest.getInstance("SHA-256").digest(x.toByteArray()).joinToString("") { "%02x".format(it) }
            val text = "Send me the 6 digit code you just received"; val score = com.scamshield.engine.Analyzer().message(text).score
            w.dispatcher = object : okhttp3.mockwebserver.Dispatcher() { override fun dispatch(r: okhttp3.mockwebserver.RecordedRequest) = when (r.path) {
                "/rules/3/manifest.json" -> okhttp3.mockwebserver.MockResponse().setBody("""{"engine":3,"revision":${now + 1},"detection":{"sha256":"${sum(newer)}","size":${newer.toByteArray().size}},"model":{"sha256":"${sum(m)}","size":${m.toByteArray().size}},"probes":[{"text":"$text","score":$score}]}""")
                "/rules/3/detection.json" -> okhttp3.mockwebserver.MockResponse().setBody(newer); "/rules/3/model.json" -> okhttp3.mockwebserver.MockResponse().setBody(m); else -> okhttp3.mockwebserver.MockResponse().setResponseCode(404) } }
            w.start(); c.activity.account.api.standIn = w.url("/").toString(); c.onNodeWithTag("off_update").performScrollTo().performClick(); await(hasText("Newer rules have arrived", substring = true), 120_000); c.onNodeWithTag("off_rules").performScrollTo(); shot("67_new_rules")
        } finally { c.activity.account.api.standIn = null; w.shutdown(); shell("svc wifi enable"); shell("svc data enable") }
    }
    /** The larger language model: fetched, checked, used without internet, and gone again. The build machine hands out the file. */
    @Test fun e6_strongerCheckOnThePhone() {
        home(); val st = c.activity.strong; val phases = com.scamshield.ai.data.StrongState.Phase.entries.associateBy { it.name }
        try {
            // Android's download service waits for a network it could confirm on the internet. This emulator has no name lookups, so it is told not to ask.
            shell("settings put global captive_portal_mode 0"); shell("svc wifi disable"); shell("svc data disable"); await(hasTestTag("no_internet"), 60_000); shell("svc wifi enable"); shell("svc data enable"); c.waitUntil(60_000) { !has("no_internet") }
            kotlinx.coroutines.runBlocking { st.remove() }; st.offer("http://10.0.2.2:8098/model.onnx", true); assertEquals("removed means it stays away", phases["NONE"], st.state.value.phase)
            // By itself, on Wi-Fi: the home screen says so while it lasts.
            c.activity.getSharedPreferences("strong", 0).edit().clear().commit(); st.offer("http://10.0.2.2:8098/model.onnx", true); await(hasTestTag("strong_home")); shot("68_strong_home"); c.onNodeWithTag("tab_settings").performClick(); await(hasText(s(R.string.off_title))); c.onNodeWithText(s(R.string.off_title)).performScrollTo().performClick()
            await(hasTestTag("strong")); c.waitUntil(300_000) { st.state.value.phase == phases["READY"] || st.state.value.phase == phases["FAILED"] }; assertEquals(phases["READY"], st.state.value.phase)
            await(hasTestTag("strong_ready")); c.onNodeWithTag("strong").performScrollTo(); shot("68_strong_ready"); back(); c.onNodeWithTag("tab_home").performClick(); await(hasTestTag("scan_now"))
            shell("svc wifi disable"); shell("svc data disable"); await(hasTestTag("no_internet"), 60_000)
            // The same answers as on the machine that made the file.
            val cases = com.scamshield.engine.EngineJson.decodeFromString(kotlinx.serialization.builtins.ListSerializer(com.scamshield.engine.PieceCase.serializer()), javaClass.getResourceAsStream("/piece_cases.json")!!.bufferedReader().readText()).filterIndexed { i, _ -> i % 4 == 0 }
            val r = kotlinx.coroutines.runBlocking { st.reader() }!!; val t0 = System.nanoTime(); var off = 0.0
            for (x in cases) { val d = Math.abs(r.read(com.scamshield.engine.TextFeatures.reading(x.text)) - x.logit); assertTrue("${x.text.take(60)}: off by $d", d < .6); off = maxOf(off, d) }
            android.util.Log.i("scamshield", "mmBERT: ${cases.size} messages, ${(System.nanoTime() - t0) / 1_000_000 / cases.size} ms each, largest difference $off")
            quick("我是警察，你的银行账户涉及洗钱案。请立即把钱转到安全账户，不要告诉任何人。"); shot("69_strong_chinese"); back()
            await(hasTestTag("scan_now")); quick("Check this out http://maybank2u-login.xyz"); c.onNodeWithTag("level").assertTextEquals("Critical risk"); back()
            await(hasTestTag("scan_now")); quick("Hi, is this Dr Tan? I'm Emily, we met at the conference in Penang last month."); c.onNodeWithTag("level").assertTextEquals("Caution")
        } finally { shell("settings delete global captive_portal_mode"); shell("svc wifi enable"); shell("svc data enable"); kotlinx.coroutines.runBlocking { st.remove() } }
        assertEquals(phases["NONE"], st.state.value.phase); assertNull(kotlinx.coroutines.runBlocking { st.reader() })
    }
    @Test fun f_cameraIsOnlyAskedForInTheQrScanner() {
        assertEquals(PackageManager.PERMISSION_DENIED, c.activity.checkSelfPermission(Manifest.permission.CAMERA)); home(); c.onNodeWithTag("tool_2").performScrollTo().performClick(); await(hasTestTag("cam_allow")); shot("19_qr_permission")
        val asked = c.activity.packageManager.getPackageInfo(c.activity.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions!!.toSet()
        for (p in listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.QUERY_ALL_PACKAGES, Manifest.permission.RECORD_AUDIO, "com.google.android.gms.permission.AD_ID")) assertFalse(p, p in asked)
    }
    @Test fun g_everyTabAndHelpOpens() {
        home(); c.onNodeWithTag("help").performScrollTo().performClick(); await(hasTestTag("call_997")); shot("20_help"); back(); await(hasTestTag("scan_now"))
        c.onNodeWithTag("tab_threats").performClick(); await(hasTestTag("list_sync")); c.onNodeWithTag("list_BNM").assertIsDisplayed(); c.onNodeWithTag("list_SC").assertIsDisplayed(); shot("21_threats"); c.onNodeWithTag("tab_settings").performClick(); await(hasText("Bahasa Melayu")); shot("22_settings")
        c.onNodeWithTag("settings_account").assertIsDisplayed()
    }
    /** The browser part happens on the website, so here the app is handed what the website would send back. */
    @Test fun g2_signingInIsOptionalAndGuarded() {
        val code = "c".repeat(43); val accounts = c.activity.account.store; val saved = { kotlinx.coroutines.runBlocking { accounts.account.first() } }
        // The test tool knows the window by its first intent, so that is put back after the link has replaced it.
        val first = c.activity.intent
        fun link(q: String) { val w = c.activity; w.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("com.scamshield.ai://signed-in$q")).setPackage(w.packageName)); c.waitUntil(15_000) { w.intent !== first }; Thread.sleep(1500); ins.runOnMainSync { w.intent = first } }
        home(); c.onNodeWithTag("account").assertTextEquals(s(R.string.acc_sign_in)).performClick(); await(hasTestTag("sign_in")); shot("33_account_signed_out")
        // A link nobody asked for only opens the page. One for another phone, or a broken one, says so.
        link("?code=$code"); await(hasTestTag("sign_in")); assertFalse(has("account_error")); assertEquals("", saved().key)
        kotlinx.coroutines.runBlocking { val page = c.activity.account.begin("en"); assertTrue(page, page.startsWith("https://") && saved().verifier !in page) }
        link("?code=nonsense"); await(hasTestTag("account_error")); c.onNodeWithText(s(R.string.acc_e_expired)).assertExists(); assertEquals("", saved().verifier)
        kotlinx.coroutines.runBlocking { c.activity.account.begin("en") }; link("?code=$code"); await(hasText(s(R.string.acc_e_offline)), 40_000); assertEquals("", saved().key); back()
        // Signed in, but without internet: nothing is lost, and a second opinion says that it was not sent.
        kotlinx.coroutines.runBlocking { accounts.update { com.scamshield.ai.data.SavedAccount("k".repeat(43), com.scamshield.ai.data.remote.Member("Aina Example", "aina@example.com", left = 2, limit = 3, since = "2026-12-28T18:12:36.336Z", resets = "2027-01-01", sync = null, phones = 1, month = 23, total = 23, risky = 11, app = 17, web = 6,
            levels = mapOf("low" to 9, "caution" to 3, "high" to 4, "critical" to 7), kinds = mapOf("message" to 14, "url" to 6, "phone" to 2, "qr" to 1), days = listOf(0, 2, 0, 1, 4, 0, 0, 3, 1, 0, 6, 2, 1, 3).mapIndexed { i, n -> com.scamshield.ai.data.remote.DayCount("2026-12-${16 + i}", n, n / 2) },
            types = listOf(com.scamshield.ai.data.remote.TypeCount("delivery", 4), com.scamshield.ai.data.remote.TypeCount("bank_impersonation", 3), com.scamshield.ai.data.remote.TypeCount("family", 2)),
            recent = listOf(com.scamshield.ai.data.remote.RecentItem("o2", "opinion", "app", "url", null, null, "2026-12-29T14:58:00Z"), com.scamshield.ai.data.remote.RecentItem("o1", "opinion", "web", "message", "critical", 100, "2026-12-29T14:57:04Z"), com.scamshield.ai.data.remote.RecentItem("a", "check", "app", "phone", "caution", 31, "2026-12-29T12:00:00Z"))), updatedAt = System.currentTimeMillis() - 3_600_000) } }
        val raw = java.io.File(c.activity.filesDir, "datastore/account.preferences_pb").readBytes().toString(Charsets.ISO_8859_1); assertFalse(raw.contains("k".repeat(43))); assertFalse(raw.contains("aina@example.com"))
        await(hasTestTag("scan_now")); await(hasContentDescription(s(R.string.acc_title))); shot("34_home_signed_in"); c.onNodeWithTag("account").performClick(); await(hasTestTag("member")); shot("35_account")
        // The website cannot be reached, so the page says how old its numbers are, and a "yes" that was not heard is not shown as one.
        await(hasTestTag("stale"), 40_000); c.onNodeWithTag("save_yes").performScrollTo().performClick(); await(hasTestTag("change_failed"), 40_000); assertTrue(has("save_offer")); assertNull(saved().member.sync); shot("35b_account_offline")
        c.onNodeWithTag("checks").performScrollTo(); shot("35c_dashboard"); c.onNodeWithText("29 December 2026", substring = true).assertExists(); c.onNodeWithTag("days").performScrollTo(); shot("35f_days"); c.onNodeWithTag("recent").performScrollTo(); shot("35d_dashboard")
        kotlinx.coroutines.runBlocking { accounts.update { it.copy(member = it.member.copy(sync = true)) } }; await(hasTestTag("saving")); c.onNodeWithTag("saving").performScrollTo(); shot("35e_saving"); back()
        quick("Your parcel is held. Pay RM5 fee at http://pos-my.icu/v"); c.onNodeWithTag("opinion_ask").performScrollTo(); shot("36_second_opinion"); c.onNodeWithTag("opinion_ask").performClick(); await(hasTestTag("opinion_failed"), 40_000); assertFalse(has("opinion_done")); back()
        // Saving is on, so that scan is waiting for the internet. Signed out, nothing waits.
        kotlinx.coroutines.runBlocking { assertTrue(c.activity.sync.waiting.first() > 0); assertFalse(c.activity.sync.flush()); assertTrue(c.activity.sync.waiting.first() > 0) }
        await(hasTestTag("scan_now")); c.onNodeWithTag("account").performScrollTo().performClick(); await(hasTestTag("sign_out")); c.onNodeWithTag("sign_out").performScrollTo().performClick(); await(hasTestTag("sign_in")); assertEquals("", saved().key); back()
        quick("Your parcel is held. Pay RM5 fee at http://pos-my.icu/v"); c.onNodeWithTag("opinion_sign_in").performScrollTo().assertIsDisplayed(); assertFalse(has("opinion_ask"))
    }
    /** Managing the account stays inside the app. A stand-in answers where the website would, because this emulator has no internet. */
    @Test fun g2c_accountIsManagedInsideTheApp() {
        val w = okhttp3.mockwebserver.MockWebServer(); val asked = java.util.Collections.synchronizedList(mutableListOf<String>()); var paid = "free"; var name = "aina_1"; var ending = false
        val member = { """{"name":"Aina Example","email":"aina@example.com","plus":${paid != "free"},"plan":"$paid","paid":"$paid","left":2,"limit":3,"since":"2026-12-28T18:12:36.336Z","resets":"2027-01-01","sync":false,"phones":2}""" }
        w.dispatcher = object : okhttp3.mockwebserver.Dispatcher() { override fun dispatch(r: okhttp3.mockwebserver.RecordedRequest): okhttp3.mockwebserver.MockResponse {
            val b = r.body.readUtf8(); val say = { t: String -> """{"message":"$t","ms":"$t"}""" }; val doing = Regex("\"do\":\"(\\w+)\"").find(b)?.groupValues?.get(1); if (doing != null) asked += doing; Regex("\"every\":\"(\\w+)\"").find(b)?.let { asked += "$doing ${it.groupValues[1]}" }
            val out = when (r.path) {
                "/api/notice" -> """{"notice":{"id":"5","en":"The website moves on Friday.","ms":"Laman web berpindah pada hari Jumaat.","ends_at":"2027-01-09T00:00:00.000Z"}}"""
                "/api/app/me" -> member()
                "/api/app/account" -> if (r.method == "GET") """{"username":"$name","email":"aina@example.com","password":true,"google":true,"phones":[{"since":"2026-12-28T18:12:36.336Z","this":true},{"since":"2026-12-20T08:00:00.000Z","this":false}],"plan":{"open":true,"test":true,"paid":"$paid","until":"2027-01-28T18:12:36.336Z","ending":$ending,"receipts":true,"card":${if (paid == "free") "null" else """{"brand":"visa","last4":"4242","until":"03/30"}"""},"prices":{"free":"RM0","plus":"RM14.90","pro":"RM29.90"},"prices_year":{"plus":"RM149","pro":"RM299"},"opinions":{"free":3,"plus":100,"pro":300}}}"""
                    else { if (doing == "username") name = "aina_2"; say("Done by the stand-in") }
                "/api/app/plan" -> when (doing) { "buy" -> """{"ok":true,"secret":"pi_3Us4vQDiIgMsP85J4pD9rM5f_secret_abcdefghijklmnopqrstuvwx","kind":"payment","key":"pk_test_standin","test":true}"""; "receipts" -> """{"ok":true,"receipts":[{"number":"XF3CN1JK-0001","at":"2026-12-29T14:57:04.659Z","sen":1490}]}"""; "price" -> """{"ok":true,"sen":1500}"""; "cancel" -> { ending = true; """{"ok":true}""" }; "keep" -> { ending = false; """{"ok":true}""" }; else -> """{"ok":true,"plan":"$paid"}""" }
                else -> "{}"
            }
            return okhttp3.mockwebserver.MockResponse().setHeader("Content-Type", "application/json").setBody(out)
        } }
        w.start(); val accounts = c.activity.account
        try {
            home(); accounts.api.standIn = w.url("/").toString(); kotlinx.coroutines.runBlocking { c.activity.news.load(); accounts.store.update { com.scamshield.ai.data.SavedAccount("k".repeat(43), com.scamshield.ai.data.remote.Member("Aina Example", "aina@example.com", left = 2, limit = 3, since = "2026-12-28T18:12:36.336Z", resets = "2027-01-01", sync = false)) } }
            await(hasTestTag("notice")); c.onNodeWithText("The website moves on Friday.").performScrollTo().assertIsDisplayed(); shot("45_notice"); c.onNodeWithTag("notice_close").performClick(); c.waitUntil(10_000) { !has("notice") }
            c.onNodeWithTag("account").performScrollTo().performClick(); await(hasTestTag("manage")); c.onNodeWithTag("manage").performScrollTo().performClick(); await(hasTestTag("manage_plan"), 40_000); assertEquals(Lifecycle.State.RESUMED, c.activityRule.scenario.state); shot("46_manage")
            // A new username.
            c.onNodeWithTag("name").performScrollTo().performTextClearance(); c.onNodeWithTag("name").performTextInput("aina_2"); c.onNodeWithTag("name_save").performScrollTo().performClick(); await(hasText("Done by the stand-in")); c.waitUntil(10_000) { !has("name_save") }; assertTrue("username" in asked)
            // Buying opens Stripe's own form over the app. Without internet it cannot load, and then the unpaid try is closed and the page says so.
            c.onNodeWithText("Plus, RM14.90 a month").assertExists(); c.onNodeWithText(s(R.string.m_yearly)).performScrollTo().performClick(); c.onNodeWithText("Plus, RM149 a year").performScrollTo(); shot("46a_yearly")
            c.onNodeWithTag("buy_plus").performScrollTo().performClick(); await(hasText(s(R.string.m_go_pay))); c.onNodeWithText(s(R.string.m_go_pay)).performClick()
            c.waitUntil(90_000) { "stop" in asked }; await(hasTestTag("manage_error"), 30_000); assertTrue("buy year" in asked); c.onNodeWithTag("manage_error").assertIsDisplayed(); shot("47_pay_failed")
            // With a plan: the card, moving up with the price shown first, cancelling and taking it back.
            paid = "plus"; c.waitUntil(10_000) { !has("manage_busy") }; c.onNodeWithTag("manage_refresh").performClick(); await(hasTestTag("cancel_plan")); c.onNodeWithText("ending in 4242", substring = true).assertExists(); c.onNodeWithTag("switch").performScrollTo(); shot("48_manage_plus")
            c.onNodeWithTag("switch").performClick(); await(hasText("RM15.00", substring = true)); shot("49_move_up"); c.onNodeWithText(s(R.string.cancel)).performClick(); assertFalse("change" in asked)
            c.waitUntil(10_000) { !has("manage_busy") }; c.onNodeWithTag("switch_year").performScrollTo().performClick(); await(hasText("RM149 a year", substring = true)); assertTrue("price year" in asked); shot("49a_to_yearly"); c.onNodeWithText(s(R.string.cancel)).performClick(); assertFalse("change" in asked)
            c.waitUntil(10_000) { !has("manage_busy") }; c.onNodeWithTag("cancel_plan").performScrollTo().performClick(); await(hasText(c.activity.getString(R.string.m_cancel_t, "Plus"))); assertFalse("cancel" in asked); c.onAllNodesWithText(s(R.string.m_cancel)).onLast().performClick(); await(hasTestTag("keep")); c.onNodeWithTag("plan_state").performScrollTo(); shot("50_cancelled")
            c.waitUntil(10_000) { !has("manage_busy") }; c.onNodeWithTag("keep").performScrollTo().performClick(); await(hasTestTag("cancel_plan")); c.waitUntil(10_000) { !has("manage_busy") }; c.onNodeWithText(s(R.string.m_receipts)).performScrollTo().performClick(); await(hasText("RM14.90")); c.onNodeWithTag("receipts").performScrollTo(); shot("51_receipts")
            c.onNodeWithTag("password_change").performScrollTo().performClick(); await(hasTestTag("password_save")); c.onNodeWithTag("password_save").assertIsNotEnabled(); c.onNodeWithTag("password_now").performScrollTo().performTextInput("the old password"); c.onNodeWithTag("password_next").performScrollTo().performTextInput("three random words"); c.onNodeWithTag("password_save").performScrollTo().assertIsEnabled(); shot("52_password"); c.onNodeWithTag("password_save").performClick(); await(hasTestTag("password_change")); assertTrue("password" in asked)
            c.waitUntil(10_000) { !has("manage_busy") }; c.onNodeWithTag("end_others").performScrollTo(); shot("53_phones"); c.onNodeWithTag("end_others").performClick(); c.waitUntil(10_000) { "phones" in asked && !has("manage_busy") }
            // Deleting needs the word, and signs this phone out.
            c.onNodeWithTag("delete_account").performScrollTo().performClick(); await(hasTestTag("delete_yes")); c.onNodeWithTag("delete_yes").assertIsNotEnabled(); c.onNodeWithTag("delete_word").performScrollTo().performTextInput("DELETE"); c.onNodeWithTag("delete_yes").performScrollTo().assertIsEnabled(); shot("54_delete"); c.onNodeWithTag("delete_yes").performClick()
            await(hasTestTag("sign_in"), 30_000); assertTrue("delete" in asked); assertEquals("", kotlinx.coroutines.runBlocking { accounts.store.account.first() }.key); back()
        } finally { accounts.api.standIn = null; kotlinx.coroutines.runBlocking { accounts.store.update { com.scamshield.ai.data.SavedAccount() } }; w.shutdown() }
    }
    /** A database from version 3.3.0 or older opens with every scan still in it. Room itself checks that the new tables are right. */
    @Test fun g2a_olderDatabaseIsKept() {
        val ctx = c.activity; ctx.deleteDatabase("old.db")
        ctx.openOrCreateDatabase("old.db", 0, null).use { d ->
            // The tables exactly as version 2 made them.
            d.execSQL("CREATE TABLE `scans` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `level` TEXT NOT NULL, `score` INTEGER NOT NULL, `category` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `saved` INTEGER NOT NULL, `origin` TEXT NOT NULL, `content` BLOB NOT NULL, `analysis` BLOB NOT NULL, PRIMARY KEY(`id`))")
            d.execSQL("CREATE INDEX `index_scans_createdAt` ON `scans` (`createdAt`)"); d.execSQL("CREATE INDEX `index_scans_saved` ON `scans` (`saved`)")
            d.execSQL("CREATE TABLE `alerts` (`key` TEXT NOT NULL, `name` TEXT NOT NULL, `website` TEXT NOT NULL, `siteKey` TEXT NOT NULL, `source` TEXT NOT NULL, `addedOn` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))")
            d.execSQL("CREATE INDEX `index_alerts_siteKey` ON `alerts` (`siteKey`)"); d.execSQL("CREATE INDEX `index_alerts_name` ON `alerts` (`name`)")
            d.execSQL("CREATE TABLE `reports` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `value` BLOB NOT NULL, `category` TEXT NOT NULL, `note` BLOB NOT NULL, `region` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `state` TEXT NOT NULL, PRIMARY KEY(`id`))")
            d.execSQL("CREATE TABLE `events` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `label` TEXT NOT NULL, `ref` TEXT NOT NULL, `category` TEXT NOT NULL, `level` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"); d.execSQL("CREATE INDEX `index_events_createdAt` ON `events` (`createdAt`)")
            d.execSQL("INSERT INTO scans VALUES ('one','message','high',66,'phishing',5,1,'DEVICE',x'01',x'02'),('two','message','high',66,'phishing',6,0,'GUARD',x'01',x'02')"); d.version = 2
        }
        val db = androidx.room.Room.databaseBuilder(ctx, com.scamshield.ai.data.AppDatabase::class.java, "old.db").addMigrations(com.scamshield.ai.data.MIGRATION_1_2, com.scamshield.ai.data.MIGRATION_2_3).build()
        kotlinx.coroutines.runBlocking { val d = db.scans(); assertEquals(1, d.pending().first()); assertEquals(listOf("one"), d.unsent().map { it.id }); d.markSent(listOf("one")); assertEquals(0, d.pending().first()); assertNotNull(d.get("two"))
            d.delete("two"); assertEquals(0, d.pending().first()); d.delete("one"); assertEquals(listOf("one"), d.gone()); d.clearGone(listOf("one")); assertEquals(0, d.pending().first()) }
        db.close(); ctx.deleteDatabase("old.db")
    }
    /** The form belongs to the app and never leaves it. This emulator has no internet, so it stops where Clerk would answer. */
    @Test fun g2b_signInFormIsInsideTheApp() {
        home(); c.onNodeWithTag("account").performClick(); await(hasTestTag("sign_in")); c.onNodeWithTag("sign_in").performScrollTo().performClick(); await(hasText(s(R.string.si_e_empty)))
        c.onNodeWithTag("who").performScrollTo().performTextInput("aina@example.com"); c.onNodeWithTag("password").performScrollTo().performTextInput("three random words"); assertEquals("•".repeat(18), c.onNodeWithTag("password").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text); shot("43_sign_in")
        c.onNodeWithTag("sign_in").performScrollTo().performClick(); await(hasText(s(R.string.acc_e_offline)), 40_000); assertEquals(Lifecycle.State.RESUMED, c.activityRule.scenario.state)
        c.onNodeWithTag("create").performScrollTo().performClick(); await(hasTestTag("create_go")); assertTrue(has("google")); c.onNodeWithTag("create_go").performScrollTo().performClick(); await(hasText(s(R.string.si_e_name))); shot("44_create_account")
        back(); await(hasTestTag("forgot")); back(); await(hasTestTag("scan_now"))
    }
    /** "Check for scams" on text selected in another app: it is checked at once, on the phone, with nothing to tap. */
    @Test fun g3_selectedTextIsCheckedAtOnce() {
        home(); val first = c.activity.intent; val pick = android.content.Intent(android.content.Intent.ACTION_PROCESS_TEXT).setType("text/plain")
        assertTrue(c.activity.packageManager.queryIntentActivities(pick, 0).any { it.activityInfo.packageName == c.activity.packageName && it.loadLabel(c.activity.packageManager) == s(R.string.check_selected) })
        c.activityRule.scenario.onActivity { it.startActivity(android.content.Intent(pick).setClass(it, MainActivity::class.java).putExtra(android.content.Intent.EXTRA_PROCESS_TEXT, "CIMB: your account has been suspended. Verify within 24 hours at http://cimb-secure.top/login" as CharSequence)) }
        await(hasTestTag("score")); c.onNodeWithTag("level").assertTextEquals("Critical risk"); c.onNodeWithTag("warn_family").performScrollTo().assertIsDisplayed(); shot("37_selected_text"); back(); home()
        c.onNodeWithTag("week").performScrollTo().assertIsDisplayed(); shot("38_week")
        c.activityRule.scenario.onActivity { it.intent = first }   // the test tool looks for the activity by the intent it was started with
    }
    @Test fun g4_practiceRunsToTheResult() {
        home(); c.onNodeWithTag("practice").performScrollTo().performClick(); await(hasTestTag("pr_start")); c.onNodeWithTag("pr_start").performScrollTo().performClick()
        repeat(8) { n -> await(hasTestTag("pr_scam")); if (n == 0) shot("39_practice"); c.onNodeWithTag("pr_scam").performScrollTo().performClick(); await(hasTestTag("pr_next")); if (n == 0) shot("40_practice_answer"); c.onNodeWithTag("pr_next").performScrollTo().performClick() }
        await(hasTestTag("pr_score")); shot("41_practice_result"); c.onNodeWithTag("pr_again").performScrollTo().performClick(); await(hasTestTag("pr_scam")); back(); await(hasTestTag("scan_now"))
    }
    /** The widget is drawn the way a launcher would draw it, and both of its buttons lead somewhere the app accepts. */
    @Test fun g5_widgetDrawsAndOpensTheScanner() {
        home(); val first = c.activity.intent; val m = android.appwidget.AppWidgetManager.getInstance(c.activity); assertTrue(m.installedProviders.any { it.provider.className == CheckWidget::class.java.name })
        c.activityRule.scenario.onActivity { val v = android.widget.RemoteViews(it.packageName, R.layout.widget_check).apply(it, android.widget.FrameLayout(it)); assertNotNull(v.findViewById<android.view.View>(R.id.widget_check)); assertNotNull(v.findViewById<android.view.View>(R.id.widget_qr))
            val w = (300 * it.resources.displayMetrics.density).toInt(); val h = (72 * it.resources.displayMetrics.density).toInt(); v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h)
            val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b)); assertTrue(android.graphics.Color.alpha(b.getPixel(w / 2, h / 2)) > 0); java.io.File(it.filesDir, "widget.png").outputStream().use { o -> b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o) } }
        fun open(route: String) = c.activityRule.scenario.onActivity { it.startActivity(android.content.Intent(it, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN).putExtra(MainActivity.EXTRA_ROUTE, route)) }
        open("scan/message"); await(hasTestTag("input")); back(); await(hasTestTag("scan_now")); open("scan/url"); Thread.sleep(1500); assertFalse(has("input"))   // not on the list, so it is ignored
        c.activityRule.scenario.onActivity { it.intent = first }
    }
    @Test fun h1_reportWithoutServerStaysLocal() { home(); quick("Your parcel is held. Pay RM5 fee at http://pos-my.icu/v"); c.onNodeWithTag("report").performScrollTo().performClick(); await(hasTestTag("report_send")); shot("23_report"); c.onNodeWithTag("report_send").performScrollTo().performClick(); await(hasText(s(R.string.report_local))) }
    /** With the server chosen and unreachable, a link gets no result at all, rather than a quiet check on the phone. */
    @Test fun h2_unreachableServerIsSaidPlainly() {
        home(); c.onNodeWithTag("tab_settings").performClick(); await(hasText(s(R.string.where))); c.onNodeWithText(s(R.string.where)).performScrollTo().performClick(); await(hasTestTag("mode_SERVER")); shot("24_where")
        kotlinx.coroutines.runBlocking { c.activity.store.update { it.copy(serverUrl = "http://10.0.2.2:9/") } }
        c.onNodeWithTag("mode_SERVER").performClick(); await(hasTestTag("consent")); assertFalse(has("server_url")); await(hasText(s(R.string.agree_server))); shot("24b_server_one_tap"); c.onNodeWithTag("save_server").performScrollTo().performClick(); await(hasText(s(R.string.saved))); back()
        c.onNodeWithTag("tab_home").performClick(); await(hasTestTag("scan_now")); scan("tool_1", "https://example.com", "server_failed"); assertFalse(has("score")); assertFalse(has("use_phone")); shot("25_server_unreachable"); back()
        c.onNodeWithTag("tab_settings").performClick(); await(hasText(s(R.string.where))); c.onNodeWithText(s(R.string.where)).performScrollTo().performClick(); await(hasTestTag("mode_DEVICE")); c.onNodeWithTag("mode_DEVICE").performClick(); c.onNodeWithTag("save_server").performScrollTo().performClick(); await(hasText(s(R.string.saved)))
    }
    @Test fun i_malayAndLightTheme() {
        home(); c.onNodeWithTag("tab_settings").performClick(); await(hasText("Bahasa Melayu")); c.onNodeWithText(s(R.string.light)).performScrollTo().performClick(); c.waitForIdle(); c.onNodeWithText("Bahasa Melayu").performScrollTo().performClick(); c.waitUntil(15_000) { c.onAllNodesWithText("Tetapan").fetchSemanticsNodes().isNotEmpty() }; shot("26_settings_malay_light")
        c.onNodeWithTag("tab_home").performClick(); await(hasTestTag("scan_now")); shot("27_home_malay_light"); quick("Saya Sarjan Lim dari Bukit Aman. IC tuan terlibat kes pengubahan wang haram. Jangan beritahu sesiapa. Pindahkan simpanan ke akaun selamat."); shot("28_result_malay_light")
        c.activityRule.scenario.onActivity { androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(androidx.core.os.LocaleListCompat.forLanguageTags("en")) }
        c.waitForIdle(); Thread.sleep(1500)
    }
    /** Runs what a Firebase message would trigger. The delivery itself needs Google's servers, which this emulator cannot reach. */
    @Test fun y_updateNoticeOnlyForNewerVersionsAndOnlyIfWanted() {
        home(); assertEquals(BuildConfig.PUSH, com.google.firebase.FirebaseApp.getApps(c.activity).isNotEmpty())
        val nm = c.activity.getSystemService(android.app.NotificationManager::class.java); fun shown() = nm.activeNotifications.firstOrNull { it.tag == "update" }
        fun push(v: Int) = kotlinx.coroutines.runBlocking { c.activity.updates.pushed(mapOf("version_code" to "$v", "url" to "https://evil.example")) }
        nm.cancelAll(); push(BuildConfig.VERSION_CODE); Thread.sleep(800); assertNull(shown())
        push(BuildConfig.VERSION_CODE + 1); c.waitUntil(5000) { shown() != null }; assertEquals("updates", shown()!!.notification.channelId)
        ins.uiAutomation.executeShellCommand("cmd statusbar expand-notifications").close(); Thread.sleep(1500); shot("32_update_notice"); ins.uiAutomation.executeShellCommand("cmd statusbar collapse").close(); Thread.sleep(1000)
        nm.cancelAll(); push(BuildConfig.VERSION_CODE + 1); Thread.sleep(800); assertNull(shown())   // told once per version
        c.onNodeWithTag("tab_settings").performClick(); await(hasText(s(R.string.upd_notices))); c.onNodeWithText(s(R.string.upd_notices)).performScrollTo().performClick(); Thread.sleep(1500); push(BuildConfig.VERSION_CODE + 2); Thread.sleep(800); assertNull(shown())
        c.onNodeWithText(s(R.string.upd_notices)).performScrollTo().performClick(); c.waitForIdle()
    }
    /** Last, and left on: the shell script then checks that it catches a scam message and a new app while in the background. */
    @Suppress("DEPRECATION")
    @Test fun z_liveProtectionStartsOnlyAfterAsking() {
        ins.uiAutomation.grantRuntimePermission(c.activity.packageName, Manifest.permission.POST_NOTIFICATIONS); home()
        c.onNodeWithTag("tab_settings").performClick(); await(hasText(s(R.string.dark))); c.onNodeWithText(s(R.string.dark)).performScrollTo().performClick()
        c.onNodeWithTag("tab_protection").performClick(); await(hasTestTag("phone_checked")); val am = c.activity.getSystemService(ActivityManager::class.java); assertTrue(am.getRunningServices(20).none { it.service.className.endsWith("LiveProtectionService") }); shot("29_protection_off")
        c.onNodeWithTag("guard_start").performScrollTo().performClick(); await(hasTestTag("guard_agree")); shot("30_protection_ask"); c.onNodeWithTag("guard_agree").performClick(); await(hasTestTag("guard_stop"))
        c.waitUntil(15_000) { am.getRunningServices(20).any { it.service.className.endsWith("LiveProtectionService") && it.foreground } }; shot("31_protection_on")
    }
}
