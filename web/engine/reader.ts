// Runs mmBERT in the visitor's browser. It is a file of its own (public/mm/reader.js), fetched only when mmBERT is wanted. What people check
// never leaves the device: only the model is downloaded, from this project's GitHub, and kept in the browser for the next time.
import * as ort from "onnxruntime-web/wasm";
import { type Big, type Kind } from "../../neon/functions/_shared/engine";
import { ask, BIG, Pieces, wordsOf } from "../../neon/functions/_shared/mmbert";

const KEPT = "scamshield-model", B = BIG as typeof BIG & { parts: string; part: number };
const urls = Array.from({ length: Math.ceil(B.bytes / B.part) }, (_, i) => `${B.parts}${B.name}.${i}`);
const shelf = () => caches.open(KEPT).catch(() => null);   // some private windows have none
/** Whether the whole model is already in this browser. */
export const kept = async () => { const c = await shelf(); return !!c && (await Promise.all(urls.map((u) => c.match(u)))).every(Boolean); };
export const forget = () => caches.delete(KEPT).catch(() => false);

export async function open(got: (bytes: number) => void, stop: AbortSignal): Promise<(kind: Kind, content: string) => Promise<Big | null>> {
  const box = await shelf(), all = new Uint8Array(B.bytes);
  if (box) for (const r of await box.keys()) if (!urls.includes(r.url)) await box.delete(r);   // an older model
  let sum = 0;
  await Promise.all(urls.map(async (u, i) => {
    const old = await box?.match(u), r = old ?? await fetch(u, { signal: stop, credentials: "omit", referrerPolicy: "no-referrer" }), end = Math.min(B.bytes, (i + 1) * B.part);
    if (!r.ok || !r.body) throw new Error(`part ${i}: ${r.status}`);
    let at = i * B.part;
    for (const s = r.body.getReader(); ;) { const { done, value } = await s.read(); if (done) break; stop.throwIfAborted(); if (at + value.length > end) throw new Error("too long"); all.set(value, at); at += value.length; got(sum += value.length); }
    if (at !== end) throw new Error("short");
  }));
  const sha = [...new Uint8Array(await crypto.subtle.digest("SHA-256", all))].map((b) => b.toString(16).padStart(2, "0")).join("");
  if (sha !== B.sha256) { await forget(); throw new Error("damaged"); }
  if (box && !(await kept())) for (const [i, u] of urls.entries()) await box.put(u, new Response(all.slice(i * B.part, (i + 1) * B.part))).catch(() => {});   // no room is no reason to stop
  ort.env.wasm.numThreads = 1; ort.env.wasm.wasmPaths = { wasm: "/mm/ort.wasm" };
  const [table, s] = await Promise.all([fetch("/mm/pieces.txt").then((r) => { if (!r.ok) throw new Error("pieces"); return r.text(); }), ort.InferenceSession.create(all, { executionProviders: ["wasm"], enableCpuMemArena: false, enableMemPattern: false })]);
  const pieces = new Pieces(table);
  const run = async (ids: BigInt64Array) => { const shape = [1, ids.length], o = await s.run({ input_ids: new ort.Tensor("int64", ids, shape), attention_mask: new ort.Tensor("int64", new BigInt64Array(ids.length).fill(1n), shape) }); return Number(o.logit.data[0]); };
  await run(BigInt64Array.from([2n, 1n]));   // the first run is the slowest, and shows that it works at all
  return async (kind, content) => { const w = wordsOf(kind, content); return w === null ? null : ask(pieces, run, w); };
}
