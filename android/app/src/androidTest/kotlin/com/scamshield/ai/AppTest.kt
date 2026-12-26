package com.scamshield.ai

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
    private fun home() {
        c.waitUntil(30_000) { c.onAllNodes(hasTestTag("skip") or hasTestTag("scan_now")).fetchSemanticsNodes().isNotEmpty() }
        if (c.onAllNodes(hasTestTag("skip")).fetchSemanticsNodes().isNotEmpty()) c.onNodeWithTag("skip").performClick()
        await(hasTestTag("scan_now"))
    }
    private fun scan(tool: String, text: String) { c.onNodeWithTag(tool).performScrollTo().performClick(); await(hasTestTag("input")); c.onNodeWithTag("input").performTextInput(text); c.onNodeWithTag("check").performScrollTo().performClick(); await(hasTestTag("score")) }

    @Test fun a_onboardingThenHome() {
        await(hasTestTag("skip"), 30_000); shot("01_onboarding1"); c.onNodeWithTag("next").performClick(); shot("02_onboarding2"); c.onNodeWithTag("next").performClick(); shot("03_onboarding3"); c.onNodeWithTag("next").performClick()
        await(hasTestTag("scan_now")); shot("04_home_empty")
    }
    @Test fun b_malayPrizeScamIsFlaggedSavedAndListed() {
        home(); scan("scan_now", "Tahniah! Anda memenangi RM8,888 dalam cabutan bertuah Shopee. Bayar RM250 duit proses dalam masa 24 jam di http://shopee-hadiah.top/tuntut"); shot("05_result_message")
        c.onNodeWithTag("ind_prize").performScrollTo().assertIsDisplayed(); shot("06_result_signs"); c.onNodeWithTag("save").performScrollTo().performClick(); c.waitUntil(5000) { c.onAllNodesWithText(s(R.string.saved)).fetchSemanticsNodes().isNotEmpty() }; shot("07_result_actions")
        c.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; home(); shot("08_home_with_scan"); c.onNodeWithTag("tab_history").performClick(); await(hasTestTag("scan_row")); shot("09_history")
        c.onNodeWithTag("history_search").performTextInput("zzzz"); await(hasText(s(R.string.no_match)))
    }
    @Test fun c_ordinaryMessageIsLowButNotCalledSafe() { home(); scan("scan_now", "Mum, I reached home. What are we having for dinner?"); c.onNodeWithTag("level").assertTextEquals("Low apparent risk"); c.onNodeWithText(s(R.string.basis_low)).assertIsDisplayed(); shot("10_result_low") }
    @Test fun d_phishingLink() { home(); scan("tool_1", "http://maybank2u.com.my.secure-login.top/verify"); c.onNodeWithTag("level").assertTextEquals("Critical risk"); shot("11_result_link"); c.onNodeWithTag("ind_brand_lookalike").performScrollTo().assertIsDisplayed() }
    @Test fun e_unknownNumberIsNotAScam() { home(); scan("tool_3", "012-345 6789"); c.onNodeWithTag("level").assertTextEquals("Low apparent risk"); c.onNodeWithTag("ind_unknown_number").performScrollTo().assertIsDisplayed(); shot("12_result_phone") }
    @Test fun f_cameraIsOnlyAskedForInTheQrScanner() {
        assertEquals(PackageManager.PERMISSION_DENIED, c.activity.checkSelfPermission(Manifest.permission.CAMERA)); home(); c.onNodeWithTag("tool_2").performScrollTo().performClick(); await(hasTestTag("cam_allow")); shot("13_qr_permission")
        val asked = c.activity.packageManager.getPackageInfo(c.activity.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions!!.toSet()
        for (p in listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.READ_EXTERNAL_STORAGE)) assertFalse(p, p in asked)
    }
    @Test fun g_everyTabAndHelpOpens() {
        home(); c.onNodeWithTag("help").performScrollTo().performClick(); await(hasTestTag("call_997")); shot("14_help"); c.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; await(hasTestTag("scan_now"))
        c.onNodeWithTag("tab_threats").performClick(); await(hasTestTag("bnm_sync")); shot("15_threats"); c.onNodeWithTag("tab_settings").performClick(); await(hasText("Bahasa Melayu")); shot("16_settings")
    }
    @Test fun h_reportWithoutServerStaysLocal() { home(); scan("scan_now", "Your parcel is held. Pay RM5 fee at http://pos-my.icu/v"); c.onNodeWithTag("report").performScrollTo().performClick(); await(hasTestTag("report_send")); shot("17_report"); c.onNodeWithTag("report_send").performScrollTo().performClick(); await(hasText(s(R.string.report_local))) }
    @Test fun i_malayAndLightTheme() {
        home(); c.onNodeWithTag("tab_settings").performClick(); await(hasText("Bahasa Melayu")); c.onNodeWithText(s(R.string.light)).performClick(); c.waitForIdle(); c.onNodeWithText("Bahasa Melayu").performClick(); c.waitUntil(15_000) { c.onAllNodesWithText("Tetapan").fetchSemanticsNodes().isNotEmpty() }; shot("18_settings_malay_light")
        c.onNodeWithTag("tab_home").performClick(); await(hasTestTag("scan_now")); shot("19_home_malay_light"); scan("scan_now", "Saya Sarjan Lim dari Bukit Aman. IC tuan terlibat kes pengubahan wang haram. Jangan beritahu sesiapa. Pindahkan simpanan ke akaun selamat."); shot("20_result_malay_light")
        c.activityRule.scenario.onActivity { androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(androidx.core.os.LocaleListCompat.forLanguageTags("en")) }
    }
}
