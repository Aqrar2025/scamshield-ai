import { T } from "./lang";

/** A long page with a list of its sections at the top. The legal text itself is only in English for now, and says so. */
export function Legal({ title, titleMs, updated, about, sections }: { title: string; titleMs: string; updated: string; about: string; sections: { id: string; name: string; body: React.ReactNode }[] }) {
  return (
    <section className="page" id="top"><div className="wrap narrow words">
      <h1><T en={title} ms={titleMs} /></h1>
      <p className="fine"><strong>Last updated {updated}.</strong> {about}</p>
      <T en={null} ms={<p className="notice">Teks undang-undang ini hanya dalam bahasa Inggeris buat masa ini.</p>} />
      <article lang="en">
        <nav className="contents" aria-label="On this page"><ul>{sections.map((s) => <li key={s.id}><a href={`#${s.id}`}>{s.name}</a></li>)}</ul></nav>
        {sections.map((s) => <section key={s.id} id={s.id}><h2>{s.name}</h2>{s.body}</section>)}
        <p><a href="#top">Back to the top</a></p>
      </article>
    </div></section>
  );
}
