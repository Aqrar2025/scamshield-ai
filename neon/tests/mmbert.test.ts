// The words are cut the same way as mmBERT's own tokenizer does it in Python, and, when the model is here (MMBERT_FILE), its answers are the same too.
import { test } from "node:test";
import text from "../../shared/mmbert/piece_cases.json";
import table from "../../shared/mmbert/pieces.txt";
import { analyze } from "../functions/_shared/engine.ts";
import { ask, BIG, Pieces, reading, wordsOf } from "../functions/_shared/mmbert.ts";
import { load } from "../functions/_shared/big.ts";
const cases: { text: string; ids: number[]; logit: number }[] = JSON.parse(text), pieces = new Pieces(table);
const ok = (c: unknown, m: string) => { if (!c) throw new Error(m); };

test(`${cases.length} texts are cut like the original`, () => {
  for (const c of cases) { const got = [...pieces.parts(reading(c.text))[0]].map(Number).join(); ok(got === c.ids.join(), `${JSON.stringify(c.text).slice(0, 90)}\n ${c.ids.join()}\n ${got}`); }
});
test("only words are read by mmBERT", () => {
  ok(wordsOf("url", "https://example.com") === null && wordsOf("phone", "997") === null && wordsOf("qr", "https://example.com") === null, "a link has no words"); ok(wordsOf("message", "hi") === "hi" && wordsOf("qr", "hello there") === "hello there", "words");
});
test("mmBERT's answer is used, and cannot cancel clear evidence", () => {
  const as = (logit: number) => ({ name: BIG.name, fusion: BIG.fusion, logit });
  const zh = "我是警察，你的银行账户涉及洗钱案。请立即把钱转到安全账户，不要告诉任何人。";
  ok(analyze("message", zh).details.verdict === "unread", "the small model cannot read it"); const r = analyze("message", zh, undefined, "MY", as(4)); ok(r.score > 75 && !r.details.verdict && r.model_version === BIG.name && r.indicators.some((i) => i.id === "model_reading"), "mmBERT can");
  ok(analyze("message", "Check this out http://maybank2u-login.xyz", undefined, "MY", as(-5)).score >= 90, "a false address stays one"); ok(analyze("message", "Send me the 6 digit code you just received", undefined, "MY", as(-5)).score >= 50, "so does a request for a code");
  ok(analyze("message", "Hi, is this Dr Tan? I'm Emily, we met at the conference in Penang last month.", undefined, "MY", as(-5)).level === "caution", "and a friendly stranger"); ok(analyze("message", "See you at 8", undefined, "MY", as(-5)).score < 5, "ordinary words are ordinary");
});
test("a slow machine reads the beginning and the end of a long message", async () => {
  const long = "word ".repeat(600), many = pieces.parts(long.trim()).length; let n = 0;
  const run = (v: number) => async () => { n++; return v; };
  await ask(pieces, run(1), long); ok(many > 4 && n === many, "all of it when there is time"); n = 0; await ask(pieces, run(1), long, 0); ok(n === 2, "two parts when there is none");
});
test("the answers are the ones the model gave when it was made", { skip: !process.env.MMBERT_FILE && !process.env.MMBERT_TEST }, async () => {
  let t = performance.now(); const run = await load(); console.log("loaded in ms", (performance.now() - t) | 0); t = performance.now(); let off = 0, n = 0;
  for (const c of cases.filter((_, i) => i % 3 === 0)) { const d = Math.abs((await ask(pieces, run, c.text)).logit - c.logit); off = Math.max(off, d); ok(d < .8, `${c.text.slice(0, 80)}: off by ${d}`); }
  for (const c of cases.slice(20, 40)) { await ask(pieces, run, c.text); n++; } console.log("ms each", ((performance.now() - t) / (n + cases.length / 3)) | 0, "largest difference", off.toFixed(3));
});
