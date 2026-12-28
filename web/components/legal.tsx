import type { ReactNode } from "react";
import { T } from "./lang";

export type Both = { en: ReactNode; ms: ReactNode };
export type Section = { id: string; name: { en: string; ms: string }; body: Both };

/** A long page in both languages, with numbered sections and a list of them at the top. */
export function Legal({ title, updated, about, sections }: { title: Both; updated: { en: string; ms: string }; about: Both; sections: Section[] }) {
  return (
    <section className="page" id="top"><div className="wrap narrow words">
      <h1><T {...title} /></h1>
      <p className="fine"><strong><T en={`Last updated ${updated.en}.`} ms={`Kemas kini terakhir ${updated.ms}.`} /></strong> <T {...about} /></p>
      <nav className="contents" aria-label="Contents, kandungan"><ol>{sections.map((s, i) => <li key={s.id}><a href={`#${s.id}`}>{i + 1}. <T {...s.name} /></a></li>)}</ol></nav>
      {sections.map((s, i) => <section key={s.id} id={s.id}><h2>{i + 1}. <T {...s.name} /></h2><T {...s.body} /></section>)}
      <p><a href="#top"><T en="Back to the top" ms="Kembali ke atas" /></a></p>
    </div></section>
  );
}
/** A small table whose first column names the row. */
export function Rows({ head, rows }: { head: string[]; rows: ReactNode[][] }) {
  return <table className="rows"><thead><tr>{head.map((h) => <th key={h} scope="col">{h}</th>)}</tr></thead><tbody>{rows.map((r, i) => <tr key={i}>{r.map((c, n) => n ? <td key={n} data-label={head[n]}>{c}</td> : <th key={n} scope="row">{c}</th>)}</tr>)}</tbody></table>;
}
