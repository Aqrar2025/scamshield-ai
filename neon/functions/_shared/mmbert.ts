// mmBERT, the larger language model, for the website's checker and the server. The same as Pieces.kt and Strong.kt in the app. This file cuts
// the text into the pieces the model knows; whoever uses it brings the runtime that does the arithmetic.
import config from "../../../shared/mmbert/mmbert.json";
import { type Big, classifyQr, clean, type Kind, URL_RE } from "./engine.ts";

export const BIG: { name: string; bytes: number; sha256: string; file: string; fusion: Record<string, number>; runtime: { file: string; sha256: string } } = JSON.parse(config);
const PART = 128, STEP = 96, PARTS = 6, MARK = "\u2581";

/** The words of something that has words. Links and numbers have none, so mmBERT has nothing to say about them. */
export const wordsOf = (kind: Kind, content: string): string | null => (kind === "message" || (kind === "qr" && classifyQr(content)[0] === "text") ? content : null);
/** The text as mmBERT reads it: cleaned, with every address replaced, because links have their own part of the engine. */
export const reading = (text: string) => URL_RE.replace(clean(text).t, () => " [link] ").replace(/[\s\x1c-\x1f\x85]+/g, " ").trim() || ".";

export class Pieces {
  private ids = new Map<string, number>(); private pairs = new Map<number, number>(); private joined: Int32Array; private n: number;
  private bos: number; private eos: number; private unknown: number;
  /** The table is written by ml/mmbert_small.py: counts, one piece a line, then which two pieces join, best first. */
  constructor(table: string) {
    const lines = table.split("\n"), [n, m, bos, eos, unknown] = lines[0].split(" ").map(Number), name = lines.slice(1, 1 + n);
    this.n = n; this.bos = bos; this.eos = eos; this.unknown = unknown; this.joined = new Int32Array(m);
    name.forEach((t, i) => { if (t) this.ids.set(t, i); });
    for (let r = 0; r < m; r++) { const l = lines[1 + n + r], s = l.indexOf(" "), a = +l.slice(0, s), b = +l.slice(s + 1); this.pairs.set(a * n + b, r); this.joined[r] = this.ids.get(name[a] + name[b])!; }
  }
  private word(w: string, out: number[]) {
    const v: number[] = [];
    let lost = false;
    for (const c of w) {
      const id = this.ids.get(c);
      if (id !== undefined) { v.push(id); lost = false; continue; }
      const b = [...new TextEncoder().encode(c)].map((x) => this.ids.get(`<0x${x.toString(16).toUpperCase().padStart(2, "0")}>`));
      if (b.every((x) => x !== undefined)) { v.push(...b as number[]); lost = false; } else if (!lost) { v.push(this.unknown); lost = true; }
    }
    // Join the best pair again and again. Only the first few thousand characters can matter, because the model reads no more than that.
    for (;;) {
      let best = Infinity, at = -1;
      for (let i = 0; i + 1 < v.length; i++) { const r = this.pairs.get(v[i] * this.n + v[i + 1]); if (r !== undefined && r < best) { best = r; at = i; } }
      if (at < 0) break;
      v.splice(at, 2, this.joined[best]);
    }
    for (const x of v) out.push(x);
  }
  cut(text: string): number[] {
    let t = text.replaceAll(" ", MARK); if (!t.startsWith(MARK)) t = MARK + t;
    const out: number[] = [];
    for (let from = 0; from < t.length && out.length < PARTS * STEP + PART;) {
      let next = t.indexOf(MARK, from + 1); if (next < 0) next = t.length;
      // Scripts without spaces make one endless word. It is cut where the model would have stopped reading anyway.
      this.word(t.slice(from, Math.min(next, from + 1500)), out); from = next;
    }
    return out;
  }
  /** Overlapping parts of a long text, each with the marks for start and end. */
  parts(text: string): BigInt64Array[] {
    const cut = this.cut(text), most = PART - 2, out: BigInt64Array[] = [];
    let at = 0;
    do { out.push(BigInt64Array.from([this.bos, ...cut.slice(at, at + most), this.eos], BigInt)); at += STEP; } while (at + most - STEP < cut.length && at < PARTS * STEP);
    return out;
  }
}
/**
 * What mmBERT says about a text. The strongest part counts, so that nothing at the end of a long message is lost. A slow machine gives a
 * time in [until]: the beginning and the end are always read, and the parts between them while there is time. The rules read everything.
 */
export async function ask(pieces: Pieces, run: (ids: BigInt64Array) => Promise<number>, text: string, until = Infinity): Promise<Big> {
  const all = pieces.parts(reading(text)), order = all.length > 2 ? [all[0], all[all.length - 1], ...all.slice(1, -1)] : all;
  let top = -Infinity;
  for (const [i, p] of order.entries()) { if (i > 1 && Date.now() > until) break; top = Math.max(top, await run(p)); }
  if (!Number.isFinite(top)) throw new Error("mmBERT gave no number");
  return { name: BIG.name, fusion: BIG.fusion, logit: top };
}
