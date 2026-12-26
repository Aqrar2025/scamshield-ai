package com.scamshield.engine

import org.junit.Assert.*
import org.junit.Test

/** The ten scenarios from the product brief. */
class ScenarioTest {
    private val an = Analyzer()
    private fun risky(a: Analysis) = assertTrue("expected high risk, got ${a.score}", a.score >= 50)
    private fun calm(a: Analysis) = assertTrue("expected low risk, got ${a.score} ${a.indicators.map { it.id }}", a.score < 25)

    @Test fun normalMessage() = calm(an.message("Mak, dah sampai rumah. Malam ni masak apa?"))
    @Test fun genuineBankTac() = calm(an.message("Maybank: TAC 482913 for transfer RM200. Never share your TAC with anyone."))
    @Test fun prizeScamMalay() { val a = an.message("Tahniah! Anda memenangi RM8,888 cabutan bertuah. Bayar RM250 duit proses untuk tuntut hadiah."); risky(a); assertEquals("prize", a.category) }
    @Test fun bankImpersonationEnglish() { val a = an.message("CIMB: your account has been suspended. Verify within 24 hours at http://cimb-secure.top/login"); risky(a); assertTrue(a.category in setOf("bank_impersonation", "phishing")) }
    @Test fun fakeDelivery() { val a = an.message("Pos Malaysia: bungkusan anda ditahan. Kemas kini alamat dan bayar RM1.50 di http://pos-my.icu/v"); risky(a) }
    @Test fun phishingWebsite() = risky(an.url("http://maybank2u.com.my.secure-login.top/verify"))
    @Test fun suspiciousQr() = risky(an.qr("https://maybank2u-my.top/pay"))
    @Test fun unknownPhoneIsNotCalledAScam() { val a = an.phone("012-345 6789"); calm(a); assertTrue(a.indicators.none { it.status == "confirmed" }); assertTrue(a.indicators.any { it.id == "unknown_number" }) }
    @Test fun numberPatternsNeverExceedCaution() = listOf("abc", "+1 900 555 0199", "0123", "+882 1").forEach { assertTrue(an.phone(it).score < 50) }
    @Test fun ambiguousMessageHasLimitedConfidence() = assertNotEquals("high", an.message("please pay today").confidence)
    @Test fun onlyListsCanConfirm() = listOf("Send OTP now", "You won RM5000 http://a.xyz").forEach { m -> assertTrue(an.message(m).indicators.none { it.status == "confirmed" }) }
    @Test fun lowScoreNeverSaysSafe() { val a = an.message("ok see you"); assertEquals(listOf("stay_alert"), a.actions); assertTrue("not proof" in an.d.actions.getValue("stay_alert").en) }
    @Test fun hugeInputStaysFast() { val t = System.nanoTime(); an.message("Tahniah anda menang ".repeat(500)); assertTrue((System.nanoTime() - t) / 1e6 < 5000) }
}
