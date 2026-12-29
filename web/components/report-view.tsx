"use client";
import Link from "next/link";
import { useRouter } from "next/navigation";
import advice from "@/generated/advice.json";
import names from "@/generated/names.json";
import type { Report } from "@/lib/report";
import { KIND, LEVEL } from "./account-view";
import { T, useLang } from "./lang";

type Say = { en: string; ms: string };
/** One month on one page, made to be printed or saved as a PDF. [r] is null for a plan without reports. */
export function ReportView({ r, trial, made }: { r: Report | null; trial: boolean; made: string }) {
  const { lang } = useLang(), i = lang === "ms" ? 1 : 0, place = lang === "ms" ? "ms-MY" : "en-MY", zone = { timeZone: "Asia/Kuala_Lumpur" } as const, router = useRouter();
  const name = (m: string) => new Date(`${m}-15T00:00:00Z`).toLocaleDateString(place, { month: "long", year: "numeric", ...zone }), day = (d: string) => new Date(d).toLocaleDateString(place, { day: "numeric", month: "long", ...zone }), when = (d: string) => new Date(d).toLocaleString(place, { day: "numeric", month: "short", hour: "numeric", minute: "2-digit", ...zone });
  const type = (id: string) => (names as Record<string, Say>)[id]?.[lang] ?? id;
  if (!r) return <section className="page"><div className="wrap narrow"><h1><T en="Reports are part of Pro" ms="Laporan adalah sebahagian daripada Pro" /></h1><p className="intro"><T en="Pro adds a report for each month, which you can save as a PDF or open in a spreadsheet." ms="Pro menambah laporan bagi setiap bulan, yang boleh disimpan sebagai PDF atau dibuka dalam hamparan." /></p><div className="pair"><Link className="button main" href="/plans"><T en="See the plans" ms="Lihat pelan" /></Link><Link className="button" href="/account"><T en="Back to your account" ms="Kembali ke akaun anda" /></Link></div></div></section>;
  const share = (n: number, of: number) => of ? Math.round((n / of) * 100) : 0, now = share(r.risky, r.total), then = share(r.before.risky, r.before.n), top = Math.max(1, ...r.weeks.map((w) => w.n));
  return (
    <section className="page"><div className="wrap dash report">
      <p className="paper"><b>ScamShield AI</b> <T en={`Made on ${day(made)}`} ms={`Dibuat pada ${day(made)}`} /></p>
      <div className="split"><h1><T en={`Scam report, ${name(r.month)}`} ms={`Laporan penipuan, ${name(r.month)}`} /></h1></div>
      <div className="pair tools-row"><label htmlFor="month" className="hidden"><T en="Month" ms="Bulan" /></label>
        <select id="month" value={r.month} onChange={(e) => router.push(`/account/report?month=${e.target.value}`)}>{r.months.map((m) => <option key={m} value={m}>{name(m)}</option>)}</select>
        <button type="button" className="button main" onClick={() => print()} data-track="report pdf"><T en="Print or save as PDF" ms="Cetak atau simpan sebagai PDF" /></button>
        <a className="button" href={`/api/report?month=${r.month}`} download data-track="report csv"><T en="Download for a spreadsheet" ms="Muat turun untuk hamparan" /></a><Link className="button" href="/account"><T en="Your account" ms="Akaun anda" /></Link></div>
      {trial && <p className="fine screen-only"><T en="Reports are part of Pro. You can try them until Pro goes on sale." ms="Laporan adalah sebahagian daripada Pro. Anda boleh mencubanya sehingga Pro mula dijual." /></p>}
      {r.total === 0 ? <div className="tile"><p><T en={<>No saved checks in {name(r.month)}. Turn on “Save my checks” on your <Link href="/account">account page</Link>, then check something.</>} ms={<>Tiada semakan disimpan pada {name(r.month)}. Hidupkan “Simpan semakan saya” di <Link href="/account">halaman akaun</Link>, kemudian semak sesuatu.</>} /></p></div> : <>
        <div className="tile"><h2><T en="In short" ms="Secara ringkas" /></h2>
          <p className="big-number"><b>{r.risky}</b> <T en={`of ${r.total} ${r.total === 1 ? "check" : "checks"} looked risky (${now}%)`} ms={`daripada ${r.total} semakan kelihatan berisiko (${now}%)`} /></p>
          <ul className="points">
            <li>{r.before.n ? <T en={`The month before: ${r.before.risky} of ${r.before.n} (${then}%).`} ms={`Bulan sebelumnya: ${r.before.risky} daripada ${r.before.n} (${then}%).`} /> : <T en="There are no saved checks from the month before to compare with." ms="Tiada semakan disimpan dari bulan sebelumnya untuk dibandingkan." />}</li>
            {r.types[0] && <li><T en={`Met most: ${type(r.types[0].id)}, ${r.types[0].n} ${r.types[0].n === 1 ? "time" : "times"}.`} ms={`Paling kerap: ${type(r.types[0].id)}, ${r.types[0].n} kali.`} /></li>}
            {r.busiest && <li><T en={`Busiest day: ${day(r.busiest.day)}, with ${r.busiest.n} ${r.busiest.n === 1 ? "check" : "checks"}.`} ms={`Hari paling sibuk: ${day(r.busiest.day)}, dengan ${r.busiest.n} semakan.`} /></li>}
            <li><T en={`Highest score: ${r.highest} out of 100. ${r.app} in the app, ${r.web} on the website.`} ms={`Skor tertinggi: ${r.highest} daripada 100. ${r.app} dalam aplikasi, ${r.web} di laman web.`} /></li>
            <li><T en={`Second opinions asked: ${r.opinions.asked}. Answered by scam.ai: ${r.opinions.answered}.`} ms={`Pendapat kedua diminta: ${r.opinions.asked}. Dijawab oleh scam.ai: ${r.opinions.answered}.`} /></li></ul></div>
        <div className="tiles two">
          <div className="tile"><h2><T en="Week by week" ms="Minggu demi minggu" /></h2><table className="grid"><thead><tr><th scope="col"><T en="Days" ms="Hari" /></th><th scope="col"><T en="Checks" ms="Semakan" /></th><th scope="col"><T en="Risky" ms="Berisiko" /></th><td /></tr></thead><tbody>{r.weeks.map((w) => <tr key={w.from}><th scope="row">{w.from === w.to ? w.from : `${w.from}–${w.to}`}</th><td>{w.n}</td><td>{w.risky}</td><td className="track" aria-hidden="true"><i style={{ width: `${(w.n / top) * 100}%` }} /></td></tr>)}</tbody></table></div>
          <div className="tile"><h2><T en="What you checked, by risk" ms="Apa yang disemak, mengikut risiko" /></h2><table className="grid"><thead><tr><td />{(["low", "caution", "high", "critical"] as const).map((l) => <th key={l} scope="col">{{ low: ["Low", "Rendah"], caution: ["Caution", "Hati-hati"], high: ["High", "Tinggi"], critical: ["Critical", "Kritikal"] }[l][i]}</th>)}</tr></thead><tbody>{r.kinds.map((k) => <tr key={k.kind}><th scope="row">{KIND[k.kind]?.[i]}</th>{["low", "caution", "high", "critical"].map((l) => <td key={l}>{k.levels[l]}</td>)}</tr>)}</tbody></table></div>
        </div>
        {r.types.length > 0 && <div className="tile"><h2><T en="The scams you met, and what to do" ms="Penipuan yang ditemui, dan apa yang perlu dibuat" /></h2><ul className="met">{r.types.slice(0, 8).map((t) => <li key={t.id}><div><strong>{type(t.id)}</strong><span><T en={`${t.n} ${t.n === 1 ? "time" : "times"}, highest score ${t.highest}, last on ${day(t.last)}`} ms={`${t.n} kali, skor tertinggi ${t.highest}, kali terakhir ${day(t.last)}`} /></span></div><ul>{((advice as Record<string, Say[]>)[t.id] ?? []).map((a) => <li key={a.en}>{a[lang]}</li>)}</ul></li>)}</ul></div>}
        <div className="tile"><h2><T en="Every check" ms="Setiap semakan" /></h2><table className="grid every"><thead><tr><th scope="col"><T en="When" ms="Bila" /></th><th scope="col"><T en="What" ms="Apa" /></th><th scope="col"><T en="Result" ms="Keputusan" /></th><th scope="col"><T en="Scam type" ms="Jenis penipuan" /></th></tr></thead><tbody>{r.checks.slice(0, 200).map((c) => <tr key={c.id}><td>{when(c.at)}</td><td>{KIND[c.kind]?.[i]}</td><td>{LEVEL[c.level ?? ""]?.[i]}, {c.score}</td><td>{c.category && c.category !== "none" ? type(c.category) : ""}</td></tr>)}</tbody></table>
          {r.checks.length > 200 && <p className="fine"><T en={`The latest 200 of ${r.checks.length}. The spreadsheet has them all.`} ms={`200 terkini daripada ${r.checks.length}. Hamparan mengandungi semuanya.`} /></p>}</div></>}
      <p className="fine"><T en="Scores are estimates from patterns, not proof. A low score does not mean that something is safe. This is not a police report. If you lost money, call your bank and 997." ms="Skor ialah anggaran daripada corak, bukan bukti. Skor rendah tidak bermaksud sesuatu itu selamat. Ini bukan laporan polis. Jika anda kehilangan wang, hubungi bank anda dan 997." /></p>
    </div></section>
  );
}
