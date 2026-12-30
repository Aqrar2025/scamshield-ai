import type { Metadata } from "next";
import Link from "next/link";
import { T } from "@/components/lang";
import { PlanButton } from "@/components/plan-button";
import { DAYS, NAME, OPINIONS, type Plan, PRICE, PRICE_YEAR } from "@/lib/plans";
import { paymentsOn } from "@/lib/on";

export const metadata: Metadata = { title: "Plans", description: "Checking is free. Plus and Pro add second opinions, priority, history and reports." };
export const revalidate = 300;

const many = (n: number): [string, string] => [`${n} second opinions a month`, `${n} pendapat kedua sebulan`];
const HAS: Record<Plan, [string, string][]> = {
  free: [["Unlimited standard checks, under our fair-use rules", "Semakan biasa tanpa had, tertakluk pada peraturan penggunaan yang adil"], many(OPINIONS.free), ["English and Malay", "Bahasa Melayu dan Inggeris"], ["Basic scam explanations", "Penjelasan asas tentang penipuan"]],
  plus: [["Everything in Free", "Semua yang ada dalam Percuma"], many(OPINIONS.plus), ["Priority processing", "Pemprosesan keutamaan"], ["Detailed scam analysis", "Analisis penipuan terperinci"], ["Personal scam-check history", "Sejarah semakan peribadi"]],
  pro: [["Everything in Plus", "Semua yang ada dalam Plus"], many(OPINIONS.pro), ["Higher processing priority", "Keutamaan pemprosesan lebih tinggi"], ["Advanced scam reports", "Laporan penipuan lanjutan"], ["Exportable reports", "Laporan yang boleh dieksport"]],
};
export default function Plans() {
  const open = paymentsOn();
  return (
    <section className="page"><div className="wrap">
      <h1><T en="Checking is free. It always will be." ms="Semakan adalah percuma, sekarang dan selamanya." /></h1>
      <p className="intro"><T en="You never have to pay to find out whether a message looks like a scam. Plus and Pro pay for more second opinions, which cost us money each time." ms="Anda tidak perlu membayar untuk mengetahui sama ada sesuatu mesej kelihatan seperti penipuan. Bayaran Plus dan Pro menampung lebih banyak pendapat kedua, kerana kami perlu membayar bagi setiap satu." /></p>
      {!open && <p className="notice"><T en="Plus and Pro are not on sale yet. Until they are, everyone with a free account can try the full history, the detailed analysis and the reports. Second opinions stay at 3 a month." ms="Plus dan Pro belum dijual. Sehingga dijual, semua orang yang mempunyai akaun percuma boleh mencuba sejarah penuh, analisis terperinci dan laporan. Pendapat kedua kekal 3 sebulan." /></p>}
      <div className="plans">
        {(["free", "plus", "pro"] as const).map((p) => <div key={p} className={p}>
          <h2>{p === "free" ? <T en="Free" ms="Percuma" /> : NAME[p]}</h2><p className="price"><b>{PRICE[p]}</b> {p !== "free" && <T en="a month" ms="sebulan" />}</p>{p !== "free" && <p className="year"><T en={`or ${PRICE_YEAR[p]} a year, two months free`} ms={`atau ${PRICE_YEAR[p]} setahun, dua bulan percuma`} /></p>}
          <ul>{HAS[p].map(([en, ms]) => <li key={en}><T en={en} ms={ms} /></li>)}</ul>
          <PlanButton plan={p} open={open} /></div>)}
      </div>
      <p className="fine"><T en="Plus and Pro renew every month, or every year if you choose that, until you cancel. They stay on until the time you paid for ends. There is no sign-up fee. Stripe shows the full amount before you pay." ms="Plus dan Pro diperbaharui setiap bulan, atau setiap tahun jika anda memilihnya, sehingga anda membatalkannya. Pelan kekal aktif sehingga tamat tempoh yang telah dibayar. Tiada yuran pendaftaran. Stripe menunjukkan jumlah penuh sebelum anda membayar." /> <Link href="/terms#refunds"><T en="Refunds" ms="Bayaran balik" /></Link></p>
      <p className="fine"><T en="Pay with a card, Google Pay or Apple Pay. With GrabPay you buy one month at a time, for the same price, and it does not renew." ms="Bayar dengan kad, Google Pay atau Apple Pay. Dengan GrabPay, anda membeli sebulan demi sebulan pada harga yang sama, dan ia tidak diperbaharui." /></p>
      <h2><T en="What each part means" ms="Maksud setiap bahagian" /></h2>
      <dl className="means">
        <div><dt><T en="Second opinion" ms="Pendapat kedua" /></dt><dd><T en="scam.ai is a separate company with its own scam detector. When you ask, our server sends it the text and adds its answer to ours. It can raise a score, but never lower one. A check it cannot answer does not count against your month." ms="scam.ai ialah syarikat lain dengan pengesan penipuannya sendiri. Apabila anda meminta, pelayan kami menghantar teks itu kepadanya dan menambah jawapannya kepada jawapan kami. Ia boleh menaikkan skor, tetapi tidak boleh menurunkannya. Semakan yang tidak dapat dijawabnya tidak dikira dalam jumlah bulanan anda." /></dd></div>
        <div><dt><T en="Priority" ms="Keutamaan" /></dt><dd><T en="Everyone shares one daily limit for scam.ai. When it runs low, what is left is kept for Plus and Pro, and the very last part for Pro. They can also ask for more second opinions in the same minute. Standard checks are equally fast for everyone, because they run on your own device." ms="Semua orang berkongsi satu had harian scam.ai. Apabila had itu hampir habis, bakinya disimpan untuk Plus dan Pro, dan bahagian yang terakhir untuk Pro. Mereka juga boleh meminta lebih banyak pendapat kedua dalam minit yang sama. Semakan biasa sama pantas untuk semua orang, kerana ia berjalan pada peranti anda sendiri." /></dd></div>
        <div><dt><T en="Detailed analysis" ms="Analisis terperinci" /></dt><dd><T en="Under a result: how strongly each warning sign counted, the exact words that set it off, and how sure the detector is. The level, the warning signs and what to do are free for everyone." ms="Di bawah keputusan: sejauh mana setiap tanda amaran dikira, perkataan tepat yang mencetuskannya, dan tahap keyakinan pengesan. Tahap risiko, tanda amaran dan langkah seterusnya adalah percuma untuk semua orang." /></dd></div>
        <div><dt><T en="History" ms="Sejarah" /></dt><dd><T en={`If you choose to save your checks, Plus and Pro show up to a year of them. Free shows the last ${DAYS.free} days. We keep the date, type and result, never the text.`} ms={`Jika anda memilih untuk menyimpan semakan, Plus dan Pro memaparkannya sehingga setahun. Pelan Percuma memaparkan ${DAYS.free} hari terakhir. Kami menyimpan tarikh, jenis dan keputusan, bukan teksnya.`} /></dd></div>
        <div><dt><T en="Reports" ms="Laporan" /></dt><dd><T en="A page for each month: how many checks looked risky, how that compares with the month before, which scams you met and what to do about each. Save it as a PDF, or download the list for a spreadsheet." ms="Satu halaman bagi setiap bulan: bilangan semakan yang kelihatan berisiko, perbandingan dengan bulan sebelumnya, jenis penipuan yang ditemui dan apa yang perlu dibuat bagi setiap satu. Simpan sebagai PDF, atau muat turun senarainya untuk hamparan." /></dd></div>
      </dl>
    </div></section>
  );
}
