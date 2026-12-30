// Runs in the visitor's browser, away from the page itself. What is checked is never sent anywhere. The only thing it may fetch is mmBERT, the
// larger language model, and only when the page asks for it. Until that is here, or when it fails, the small model inside this file answers.
import type { Big, Kind } from "../../neon/functions/_shared/engine";
import { cannotCheck, check, dress } from "./check";

type Read = (kind: Kind, content: string) => Promise<Big | null>;
let read: Read | null = null, stop: AbortController | null = null;
// Kept apart from this file, so that the checker itself stays small.
const reader = () => import(/* @vite-ignore */ new URL("/mm/reader.js", self.location.origin).href) as Promise<{ kept(): Promise<boolean>; open(got: (n: number) => void, stop: AbortSignal): Promise<Read> }>;

async function fetchBig() {
  if (read) { self.postMessage({ big: "ready" }); return; }
  if (stop) return;
  const s = stop = new AbortController(); let told = 0;
  try {
    const m = await reader();
    read = await m.open((n) => { if (Date.now() - told > 250) { told = Date.now(); self.postMessage({ big: "loading", got: n }); } }, s.signal);
    self.postMessage({ big: "ready" });
  } catch (e) { self.postMessage({ big: s.signal.aborted ? "stopped" : "failed", why: String((e as Error)?.message ?? e).slice(0, 120) }); } finally { stop = null; }
}
self.onmessage = async (e: MessageEvent) => {
  const { id, content, kind, result, big } = e.data;
  if (big === "load") return void fetchBig();
  if (big === "stop") return stop?.abort();
  if (big === "kept") { self.postMessage({ big: "kept", yes: await reader().then((m) => m.kept()).catch(() => false) }); return; }
  try {
    const unknown = result ? null : cannotCheck(content);
    if (unknown) self.postMessage({ id, unknown });
    else self.postMessage({ id, view: result ? dress(kind, content, result) : await check(content, read) });
  } catch {
    self.postMessage({ id, failed: true });
  }
};
