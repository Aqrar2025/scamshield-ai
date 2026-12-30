"use client";
import type { View } from "@/lib/view";
import { T, useLang } from "./lang";

const FROM: Record<string, [string, string]> = { rule: ["Wording", "Ayat"], url: ["Link", "Pautan"], phone: ["Number", "Nombor"], qr: ["QR code", "Kod QR"], model: ["Language model", "Model bahasa"], intel: ["Official list", "Senarai rasmi"], scamai: ["scam.ai", "scam.ai"] };
const SURE: Record<string, [string, string]> = { low: ["The signs are few or point in different directions, so treat the score as a rough hint.", "Tandanya sedikit atau tidak seiring, jadi anggap skor ini sebagai petunjuk kasar."], medium: ["Several signs agree, but not all of them.", "Beberapa tanda seiring, tetapi bukan semuanya."], high: ["Most of the signs point the same way. It is still an estimate.", "Kebanyakan tanda menunjukkan arah yang sama. Ia tetap satu anggaran."] };
/** Part of Plus: how strongly each sign counted and the words that set it off. The signs themselves are free, in the result above. */
export function Detailed({ view }: { view: View }) {
  const { lang } = useLang(), i = lang === "ms" ? 1 : 0, r = view.result, signs = r.indicators.filter((x) => x.weight > 0).sort((a, b) => b.weight - a.weight), top = Math.max(1.6, ...signs.map((x) => x.weight));
  const how = (w: number) => w >= 1.2 ? ["Counted strongly", "Dikira dengan kuat"][i] : w >= 0.7 ? ["Counted moderately", "Dikira sederhana"][i] : ["Counted a little", "Dikira sedikit"][i];
  return (
    <details className="detailed"><summary data-track="detailed analysis"><T en="Detailed analysis" ms="Analisis terperinci" /></summary>
      {r.level !== "low" && <p><b>{view.confidence[lang]}.</b> {SURE[r.confidence]?.[i]}</p>}
      {signs.length > 0 ? <ul>{signs.map((x) => <li key={x.id}><div><strong>{x.title[lang]}</strong><span>{FROM[x.source]?.[i]}</span></div><i aria-hidden="true"><em style={{ width: `${(x.weight / top) * 100}%` }} /></i><p>{how(x.weight)}{x.evidence.trim() && <>. <T en="Set off by" ms="Dicetuskan oleh" />: <q dir="auto" lang="und">{x.evidence.trim()}</q></>}</p></li>)}</ul>
        : <p><T en="No written warning sign was found. The score comes from the wording as a whole." ms="Tiada tanda amaran bertulis ditemui. Skor ini datang daripada keseluruhan ayat." /></p>}
      <p className="fine"><T en={`Detector ${r.model_version}. One sign alone is rarely enough: honest messages can have some of them too.`} ms={`Pengesan ${r.model_version}. Satu tanda sahaja jarang mencukupi: mesej yang tulen pun boleh mempunyai sebahagiannya.`} /></p></details>
  );
}
