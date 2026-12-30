// Runs mmBERT on the server. The model is too large to travel with the function, so each new copy of the function fetches it once, in parts,
// from this project's releases page, and uses it only when its fingerprint is right. While it is not there, the small model answers.
import { createHash } from "node:crypto";
import { readFile } from "node:fs/promises";
import { gunzipSync } from "node:zlib";
import * as ort from "onnxruntime-web/wasm";
import table from "../../../shared/mmbert/pieces.txt";
import type { Big, Kind } from "./engine.ts";
import { ask, BIG, Pieces, wordsOf } from "./mmbert.ts";

type Run = (ids: BigInt64Array) => Promise<number>;
const LANES = 6;
let ready: Promise<Run> | undefined, pieces: Pieces | undefined, tried = 0, state: "waiting" | "ready" | "failed" | "off" = "waiting";

async function fetchModel(): Promise<Uint8Array> {
  if (process.env.MMBERT_FILE) return new Uint8Array(await readFile(process.env.MMBERT_FILE));
  // The page leads to a storage address that is good for a while. Its parts are then fetched side by side, which is several times faster.
  const first = await fetch(BIG.file, { headers: { Range: "bytes=0-0" }, signal: AbortSignal.timeout(15_000) }); await first.arrayBuffer();
  if (first.status !== 206) throw new Error(`The model answered ${first.status}`);
  const all = new Uint8Array(BIG.bytes), size = Math.ceil(BIG.bytes / LANES);
  await Promise.all(Array.from({ length: LANES }, async (_, i) => {
    let at = i * size; const end = Math.min(BIG.bytes, at + size);
    const r = await fetch(first.url, { headers: { Range: `bytes=${at}-${end - 1}` }, signal: AbortSignal.timeout(60_000) });
    if (r.status !== 206) throw new Error(`A part of the model answered ${r.status}`);
    for await (const c of r.body!) { if (at + c.length > end) throw new Error("A part of the model is too long"); all.set(c, at); at += c.length; }
    if (at !== end) throw new Error("A part of the model is short");
  }));
  return all;
}
export async function load(): Promise<Run> {
  // The same runtime as in the browser, WebAssembly. An upload to Neon may not be large enough to hold it, so it is fetched like the model.
  const [file, code] = await Promise.all([fetchModel(), fetch(BIG.runtime.file, { signal: AbortSignal.timeout(30_000) }).then(async (r) => { if (!r.ok) throw new Error(`The runtime answered ${r.status}`); return gunzipSync(new Uint8Array(await r.arrayBuffer()), { maxOutputLength: 40_000_000 }); })]);
  for (const [name, bytes, right] of [["model", file, BIG.sha256], ["runtime", code, BIG.runtime.sha256]] as const) if (createHash("sha256").update(bytes).digest("hex") !== right) throw new Error(`The ${name} is damaged`);
  ort.env.wasm.numThreads = 1; ort.env.wasm.wasmBinary = code as unknown as ArrayBuffer;
  const s = await ort.InferenceSession.create(file, { executionProviders: ["wasm"], enableCpuMemArena: false, enableMemPattern: false });
  // One at a time: two at once would only make both slower.
  let last: Promise<unknown> = Promise.resolve();
  return (ids) => {
    const now = last.then(async () => { const shape = [1, ids.length], o = await s.run({ input_ids: new ort.Tensor("int64", ids, shape), attention_mask: new ort.Tensor("int64", new BigInt64Array(ids.length).fill(1n), shape) }); await new Promise(setImmediate); return Number(o.logit.data[0]); });   // the arithmetic holds up everything else, so let other visitors in between
    last = now.catch(() => {});
    return now;
  };
}
const off = () => process.env.MMBERT === "off";
/** Starts fetching the model, so that it is there when somebody asks. After a failure it is tried again a minute later. */
export function warm(): Promise<Run> | undefined {
  if (off()) { state = "off"; return undefined; }
  if (!ready && Date.now() - tried > 60_000) { tried = Date.now(); state = "waiting"; ready = load().then((r) => { state = "ready"; return r; }); ready.catch((e) => { console.error("mmBERT is not available:", (e as Error).message); state = "failed"; ready = undefined; }); }
  return ready;
}
export const bigState = () => (off() ? "off" : state);
const within = <X>(p: Promise<X>, ms: number) => { let t: NodeJS.Timeout; return Promise.race([p, new Promise<never>((_, no) => { t = setTimeout(() => no(new Error("too slow")), ms); })]).finally(() => clearTimeout(t)); };
/** mmBERT's answer, or null when there are no words to read or it cannot answer in time. Then the small model does. */
export async function big(kind: Kind, content: string): Promise<Big | null> {
  const words = wordsOf(kind, content), run = warm();
  if (words === null || !run) return null;
  // Neon's machines need about 1.6 seconds for a short message and 5 for each part of a long one. Nobody waits for more than this.
  let over = false;
  try { return await within(run.then((r) => ask(pieces ??= new Pieces(table), async (ids) => { if (over) throw new Error("no longer needed"); return r(ids); }, words, Date.now() + 9_000)), Number(process.env.MMBERT_WAIT_MS ?? 25_000)); } catch (e) { console.error("The small model answered instead:", (e as Error).message); return null; } finally { over = true; }
}
