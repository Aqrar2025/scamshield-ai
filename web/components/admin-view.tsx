"use client";
import Link from "next/link";
import { useState } from "react";
import type { Overview, Person } from "@/lib/admin";
import { NAME, type Plan } from "@/lib/plans";

// Written by hand in Malaysian time, so the server and every browser give exactly the same text.
const MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"], here = (d: string) => new Date(new Date(d).getTime() + 8 * 3_600_000);
const day = (d: string) => { const x = here(d); return `${x.getUTCDate()} ${MONTHS[x.getUTCMonth()]} ${x.getUTCFullYear()}`; };
const when = (d: string) => { const x = here(d), h = x.getUTCHours(); return `${x.getUTCDate()} ${MONTHS[x.getUTCMonth()]}, ${h % 12 || 12}:${String(x.getUTCMinutes()).padStart(2, "0")} ${h < 12 ? "am" : "pm"}`; };
const SCAMAI: Record<string, string> = { active: "Working", limit: "Daily limit reached", no_credit: "Out of credit", failed: "Not answering", not_set_up: "Not set up" };
const DID: Record<string, string> = { gift: "Gave a plan", gift_end: "Took back a gift", block: "Blocked", unblock: "Unblocked", notice: "Put up a notice", notice_end: "Took the notice down" };
type People = { total: number; list: Person[] };

/** English only: one person uses this page. */
export function AdminView({ first, list }: { first: Overview; list: People }) {
  const [o, setO] = useState(first), [p, setP] = useState(list), [find, setFind] = useState(""), [busy, setBusy] = useState(""), [note, setNote] = useState<{ ok: boolean; text: string } | null>(null), [sure, setSure] = useState("");
  const [gift, setGift] = useState<Record<string, string>>({}), [en, setEn] = useState(first.notice?.en ?? ""), [ms, setMs] = useState(first.notice?.ms ?? ""), [days, setDays] = useState(7);
  const name = (id: string | null) => p.list.find((x) => x.id === id)?.email ?? (id ? "a member" : "");
  async function load(q = find) {
    const [a, b] = await Promise.all([fetch("/api/admin", { cache: "no-store" }), fetch(`/api/admin?find=${encodeURIComponent(q)}`, { cache: "no-store" })]);
    if (!a.ok || !b.ok) throw 0;
    const n: Overview = await a.json(), l: People = await b.json();
    // A reply that is not what this page expects is an error to show, never something to draw.
    if (!n?.server || !n.feedback || !Array.isArray(n.log) || !Array.isArray(l?.list)) throw 0;
    setO(n); setP(l);
  }
  async function run(id: string, what: () => Promise<string>) {
    setBusy(id); setNote(null);
    try { const said = await what(); await load(); if (said) setNote({ ok: true, text: said }); } catch (e) { setNote({ ok: false, text: typeof e === "string" ? e : "That did not work. Please try again." }); }
    setBusy("");
  }
  const send = async (b: object) => { const r = await fetch("/api/admin", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(b) }), d = await r.json().catch(() => ({})); if (!r.ok) throw d.message ?? 0; };
  const give = (x: Person) => { const [plan, d] = (gift[x.id] ?? "pro 30").split(" "); return run(x.id, async () => { await send({ do: "gift", user: x.id, plan, days: d === "0" ? null : Number(d) }); return `${NAME[plan as Plan]} given to ${x.email}.`; }); };
  const state = (ok: boolean, yes: string, no: string) => <span className={ok ? "good" : "poor"}>{ok ? yes : no}</span>;

  return (
    <section className="page"><div className="wrap dash admin" lang="en">
      <div className="split"><h1>Super admin</h1><Link href="/account">Your account</Link></div>
      <p className="fresh"><span>Only you can open this page. It never shows what anyone checked.</span> <button type="button" disabled={!!busy} onClick={() => run("load", async () => "")}>Update now</button></p>
      <p className={note ? (note.ok ? "done" : "notice bad") : "hidden"} role="status">{note?.text}</p>
      <div className="tiles">
        <div className="tile"><h2>Members</h2><p className="big-number"><b>{o.members}</b> {o.fresh} new this week</p>
          <dl><div><dt>Paying for Plus</dt><dd>{o.plus}</dd></div><div><dt>Paying for Pro</dt><dd>{o.pro}</dd></div><div><dt>Cancelled, still on</dt><dd>{o.ending}</dd></div><div><dt>Payment overdue</dt><dd>{o.past_due}</dd></div><div><dt>Free gifts</dt><dd>{o.gifts}</dd></div><div><dt>Blocked</dt><dd>{o.blocked}</dd></div></dl></div>
        <div className="tile"><h2>scam.ai today</h2><p className="big-number"><b>{o.paid_today}</b> of {o.daily} checks</p><div className="use" aria-hidden="true"><i style={{ width: `${Math.min(100, (o.paid_today / Math.max(1, o.daily)) * 100)}%` }} /></div>
          <dl><div><dt>Second opinions this month</dt><dd>{o.opinions}</dd></div><div><dt>Got no answer</dt><dd>{o.unanswered}</dd></div><div><dt>Checks saved this month</dt><dd>{o.saved}</dd></div><div><dt>Phones signed in</dt><dd>{o.phones}</dd></div></dl></div>
        <div className="tile"><h2>Is it working?</h2>
          <dl><div><dt>App server</dt><dd>{state(o.server.ok, "Working", "Not answering")}</dd></div><div><dt>scam.ai</dt><dd>{state(o.server.scamai === "active", "Working", SCAMAI[o.server.scamai] ?? "Unknown")}</dd></div><div><dt>Stripe</dt><dd>{state(o.stripe !== "off" && o.plans, o.stripe === "live" ? "Live" : "Test mode", o.stripe === "off" ? "Off" : "Plans not found")}</dd></div><div><dt>Emails</dt><dd>{state(o.email, "Set up", "Not set up")}</dd></div><div><dt>Last word from Stripe</dt><dd>{o.stripe_last ? when(o.stripe_last) : "None"}</dd></div></dl></div>
        <div className="tile"><h2>Was the result right?</h2><dl><div><dt>Right</dt><dd>{o.feedback.right ?? 0}</dd></div><div><dt>Score too high</dt><dd>{o.feedback.too_high ?? 0}</dd></div><div><dt>Score too low</dt><dd>{o.feedback.too_low ?? 0}</dd></div></dl></div>
      </div>

      <div className="tile"><h2>Find a member</h2>
        <form className="seek" onSubmit={(e) => { e.preventDefault(); run("find", async () => ""); }}><label htmlFor="find" className="hidden">Email or name</label><input id="find" type="search" value={find} onChange={(e) => setFind(e.target.value)} placeholder="Email or name" maxLength={100} /><button className="button main" disabled={!!busy}>Search</button></form>
        <p className="fine">{p.total === 0 ? "Nobody matches." : `Showing ${p.list.length} of ${p.total}, newest first.`}</p>
        <ul className="members">{p.list.map((x) => <li key={x.id}>
          <div><strong>{x.email || "No email"}</strong><span>{[x.name, `joined ${day(x.joined)}`, x.seen && `last here ${day(x.seen)}`].filter(Boolean).join(", ")}</span>
            <span>{x.admin ? "Super admin, unlimited" : x.gift ? `${NAME[x.gift]} as a gift ${x.giftUntil ? `until ${day(x.giftUntil)}` : "with no end"}` : `${NAME[x.plan]} plan`}{x.plan !== "free" && (x.gift || x.admin) ? `, and pays for ${NAME[x.plan]}` : ""}{x.ending ? ", cancelled" : ""}{x.single ? `, paid once for ${NAME[x.single.plan]} until ${day(x.single.until)}` : ""}. {x.used} second {x.used === 1 ? "opinion" : "opinions"} this month.</span>{x.blocked && <span className="poor">Blocked</span>}</div>
          {!x.admin && <div className="acts">
            <label className="hidden" htmlFor={`g${x.id}`}>Plan to give {x.email}</label><select id={`g${x.id}`} value={gift[x.id] ?? "pro 30"} onChange={(e) => setGift({ ...gift, [x.id]: e.target.value })}><option value="pro 30">Pro, 30 days</option><option value="pro 365">Pro, 1 year</option><option value="pro 0">Pro, no end</option><option value="plus 30">Plus, 30 days</option><option value="plus 365">Plus, 1 year</option><option value="plus 0">Plus, no end</option></select>
            <button type="button" className="button" disabled={!!busy} onClick={() => give(x)}>Give it free</button>
            {x.gift && <button type="button" className="button" disabled={!!busy} onClick={() => run(x.id, async () => { await send({ do: "gift", user: x.id, plan: null, days: null }); return `The gift to ${x.email} has ended.`; })}>End the gift</button>}
            {x.blocked ? <button type="button" className="button" disabled={!!busy} onClick={() => run(x.id, async () => { await send({ do: "block", user: x.id, on: false }); return `${x.email} is no longer blocked.`; })}>Unblock</button> : sure !== x.id && <button type="button" className="button" disabled={!!busy} onClick={() => setSure(x.id)}>Block</button>}
          </div>}
          {sure === x.id && !x.blocked && <div className="wide"><p>Block {x.email}? They keep the free checker, but lose second opinions, saving and buying, and are signed out of the app.{x.plan !== "free" ? ` Their ${NAME[x.plan]} plan is cancelled at once. Refund the days they paid for in Stripe.` : ""}</p>
            <div className="pair"><button type="button" className="button danger" disabled={!!busy} onClick={() => run(x.id, async () => { await send({ do: "block", user: x.id, on: true }); setSure(""); return `${x.email} is blocked.`; })}>Block them</button><button type="button" className="button" onClick={() => setSure("")}>Do not block</button></div></div>}
        </li>)}</ul></div>

      <div className="tiles two">
        <div className="tile"><h2>Notice to everyone</h2><p>{o.notice ? `Showing now, until ${day(o.notice.ends_at)}.` : "Nothing is showing now."} It appears at the top of every page of the website.</p>
          <form className="stack" onSubmit={(e) => { e.preventDefault(); run("notice", async () => { await send({ do: "notice", en, ms, days }); return "The notice is up. It can take a minute to appear."; }); }}>
            <label htmlFor="en">English</label><textarea id="en" rows={3} minLength={5} maxLength={300} required value={en} onChange={(e) => setEn(e.target.value)} />
            <label htmlFor="ms">Malay (empty shows the English)</label><textarea id="ms" rows={3} maxLength={300} value={ms} onChange={(e) => setMs(e.target.value)} />
            <label htmlFor="days">Days to show it</label><input id="days" type="number" inputMode="numeric" min={1} max={60} required value={days} onChange={(e) => setDays(Number(e.target.value))} />
            <div className="pair"><button className="button main" disabled={!!busy}>Put it up</button>{o.notice && <button type="button" className="button" disabled={!!busy} onClick={() => run("notice", async () => { await send({ do: "notice_end" }); setEn(""); setMs(""); return "The notice is down. It can take a minute to disappear."; })}>Take it down</button>}</div></form></div>
        <div className="tile"><h2>What you did</h2>{o.log.length ? <ul className="feed">{o.log.map((l) => <li key={l.at + l.action}><div><strong>{DID[l.action] ?? l.action}</strong><span>{[name(l.member), l.detail].filter(Boolean).join(": ")}</span></div><p><span>{when(l.at)}</span></p></li>)}</ul> : <p>Nothing yet. Every change you make here is listed.</p>}</div>
      </div>
    </div></section>
  );
}
