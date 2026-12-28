import type { Metadata } from "next";
import Link from "next/link";
import { T } from "@/components/lang";
import { PlanButton } from "@/components/plan-button";
import { OPINIONS, PRICE } from "@/lib/plans";
import { isTest, paymentsOn } from "@/lib/stripe";

export const metadata: Metadata = { title: "Plans", description: "Checking is free. Plus adds more second opinions from scam.ai." };
export const revalidate = 300;

export default function Plans() {
  const open = paymentsOn();
  return (
    <section className="page"><div className="wrap">
      <h1><T en="Checking is free. It always will be." ms="Semakan adalah percuma, sekarang dan selamanya." /></h1>
      <p className="intro"><T en="You never have to pay to find out whether a message looks like a scam. Plus pays for more second opinions, which cost us money each time." ms="Anda tidak perlu membayar untuk mengetahui sama ada sesuatu mesej kelihatan seperti penipuan. Bayaran Plus menampung lebih banyak pendapat kedua, kerana kami perlu membayar bagi setiap satu." /></p>
      {open && isTest() && <p className="notice"><T en="Payments are in test mode. No real card is charged." ms="Pembayaran kini dalam mod ujian. Tiada kad sebenar akan dicaj." /></p>}
      <div className="plans">
        <div>
          <h2><T en="Free" ms="Percuma" /></h2><p className="price"><b>RM0</b></p>
          <ul><li><T en="Unlimited checks in your browser" ms="Semakan tanpa had dalam pelayar anda" /></li><li><T en="The reasons, in English and Malay" ms="Sebab-sebabnya, dalam bahasa Melayu dan Inggeris" /></li><li><T en="What to do next, and who to call" ms="Apa yang perlu dibuat dan siapa yang perlu dihubungi" /></li><li><T en={`${OPINIONS.free} second opinions a month with a free account`} ms={`${OPINIONS.free} pendapat kedua sebulan dengan akaun percuma`} /></li></ul>
          <PlanButton plan="free" open={open} />
        </div>
        <div className="plus">
          <h2>Plus</h2><p className="price"><b>{PRICE}</b> <T en="a month" ms="sebulan" /></p>
          <ul><li><T en="Everything in Free" ms="Semua yang ada dalam pelan Percuma" /></li><li><T en={`${OPINIONS.plus} second opinions a month from scam.ai`} ms={`${OPINIONS.plus} pendapat kedua sebulan daripada scam.ai`} /></li><li><T en="Renews every month until you cancel" ms="Diperbaharui setiap bulan sehingga anda membatalkannya" /></li><li><T en="Cancel any time and keep it until the month ends" ms="Batalkan pada bila-bila masa dan terus gunakannya sehingga tamat bulan itu" /></li></ul>
          <PlanButton plan="plus" open={open} />
        </div>
      </div>
      <p className="fine"><T en="There is no yearly plan and no sign-up fee. Stripe shows the full amount before you pay." ms="Tiada pelan tahunan dan tiada yuran pendaftaran. Stripe menunjukkan jumlah penuh sebelum anda membayar." /> <Link href="/terms#refunds"><T en="Refunds" ms="Bayaran balik" /></Link></p>
      <h2><T en="What is a second opinion?" ms="Apakah pendapat kedua?" /></h2>
      <p><T en="scam.ai is a separate company with its own scam detector. When you ask, our server sends it the text and adds its answer to ours. It can raise a score, but never lower one. A check it cannot answer does not count against your month." ms="scam.ai ialah syarikat lain dengan pengesan penipuannya sendiri. Apabila anda meminta, pelayan kami menghantar teks itu kepadanya dan menambah jawapannya kepada jawapan kami. Ia boleh menaikkan skor, tetapi tidak boleh menurunkannya. Semakan yang tidak dapat dijawabnya tidak dikira dalam jumlah bulanan anda." /></p>
      <p><T en="All ScamShield users share a daily limit for scam.ai, so on a busy day you may have to wait until tomorrow." ms="Semua pengguna ScamShield berkongsi had harian scam.ai, jadi pada hari yang sibuk anda mungkin perlu menunggu hingga esok." /></p>
    </div></section>
  );
}
