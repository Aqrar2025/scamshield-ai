package com.scamshield.ai

import com.scamshield.ai.data.ScanMode
import com.scamshield.ai.data.Settings
import com.scamshield.ai.data.TERMS_VERSION
import com.scamshield.ai.guard.MessageFilter
import com.scamshield.ai.guard.PhoneRules
import com.scamshield.ai.guard.Severity
import com.scamshield.ai.guard.UpdateRules
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class GuardTest {
    @Test fun nothingRunsBeforeTheTermsAreAccepted() { assertFalse(Settings(guard = true).guarding); assertFalse(Settings(guard = true, terms = TERMS_VERSION - 1).guarding); assertTrue(Settings(guard = true, terms = TERMS_VERSION).guarding) }
    @Test fun serverNeedsAnAddressAndConsent() { assertFalse(Settings(mode = ScanMode.SERVER, serverUrl = "https://x/").usesServer); assertFalse(Settings(mode = ScanMode.SERVER, serverUrl = "", uploadConsent = true).usesServer) }
    @Test fun appsFromOutsideAShopAreWorseWhenTheyReadMessages() {
        assertTrue(PhoneRules.fromStore("com.android.vending")); assertFalse(PhoneRules.fromStore(null)); assertFalse(PhoneRules.fromStore("com.google.android.packageinstaller")); assertFalse(PhoneRules.fromStore("com.whatsapp"))
        assertEquals(Severity.LOOK, PhoneRules.sideloaded(listOf("android.permission.INTERNET"))); assertEquals(Severity.ACT, PhoneRules.sideloaded(listOf("android.permission.RECEIVE_SMS")))
    }
    @Test fun updateNoticesNeedANewerVersionAndConsent() {
        val ok = Settings(terms = TERMS_VERSION); assertTrue(UpdateRules.due(ok, 5, 4)); assertFalse(UpdateRules.due(ok, 4, 4)); assertFalse(UpdateRules.due(ok.copy(updateNotices = false), 5, 4)); assertFalse(UpdateRules.due(Settings(), 5, 4))
        assertFalse(UpdateRules.due(ok.copy(toldVersion = 5), 5, 4)); assertTrue(UpdateRules.due(ok.copy(toldVersion = 5), 6, 4))
        assertEquals(24, UpdateRules.version(mapOf("version_code" to " 24 ", "url" to "http://evil.example"))); assertEquals(0, UpdateRules.version(mapOf("version_code" to "24; rm"))); assertEquals(0, UpdateRules.version(emptyMap()))
    }
    @Test fun oldUpdatesAreFlaggedAfterAYear() {
        val now = LocalDate.of(2026, 12, 27); assertEquals(Severity.OK to 1, PhoneRules.updates("2026-11-05", now)); assertEquals(Severity.LOOK to 12, PhoneRules.updates("2025-12-05", now)); assertEquals(Severity.OK to 0, PhoneRules.updates("unknown", now))
    }
    @Test fun onlyMessagesAreRead() {
        assertTrue(MessageFilter.isMessage("com.whatsapp", null, null)); assertTrue(MessageFilter.isMessage("my.sms", null, "my.sms")); assertTrue(MessageFilter.isMessage("x.y", "msg", null)); assertFalse(MessageFilter.isMessage("com.spotify.music", "transport", "my.sms"))
        assertFalse(MessageFilter.worthChecking("ok")); assertFalse(MessageFilter.worthChecking("2 new messages")); assertTrue(MessageFilter.worthChecking("Your parcel is held, pay RM5"))
    }
}
