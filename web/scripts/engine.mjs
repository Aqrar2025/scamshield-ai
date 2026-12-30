// Packs the shared detection engine into public/engine.js, which runs in the visitor's browser, and works out the example on the
// front page with the same engine, so the example is always a real result.
import { build } from "esbuild";
import { createHash } from "node:crypto";
import { copyFile, mkdir, readFile, writeFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";
import { pathToFileURL } from "node:url";

const web = resolve(import.meta.dirname, "..");
const text = { name: "text", setup(b) {
  b.onResolve({ filter: /^\..*\.json$/ }, (a) => ({ path: resolve(dirname(a.importer), a.path), namespace: "text" }));
  b.onLoad({ filter: /.*/, namespace: "text" }, async (a) => ({ contents: JSON.stringify(JSON.parse(await readFile(a.path, "utf8"))), loader: "text" }));
} };
const common = { absWorkingDir: web, bundle: true, minify: true, charset: "utf8", format: "esm", nodePaths: [resolve(web, "node_modules")], plugins: [text], logLevel: "warning" };
await mkdir(resolve(web, "generated"), { recursive: true });
await build({ ...common, entryPoints: ["engine/worker.ts"], outfile: "public/engine.js", platform: "browser", target: "es2022" });
// mmBERT's part is a file of its own, with its runtime and table beside it. All three come from this site.
await mkdir(resolve(web, "public/mm"), { recursive: true });
await build({ ...common, entryPoints: ["engine/reader.ts"], outfile: "public/mm/reader.js", platform: "browser", target: "es2022" });
await copyFile(resolve(web, "node_modules/onnxruntime-web/dist/ort-wasm-simd-threaded.wasm"), resolve(web, "public/mm/ort.wasm"));
await copyFile(resolve(web, "../shared/mmbert/pieces.txt"), resolve(web, "public/mm/pieces.txt"));
await build({ ...common, entryPoints: ["engine/check.ts"], outfile: "generated/check.mjs", platform: "node", target: "node22" });

const { check } = await import(pathToFileURL(resolve(web, "generated/check.mjs")).href);
const EXAMPLE = "Tahniah! Anda memenangi RM8,888 dalam cabutan bertuah Shopee. Bayar RM250 duti proses dalam masa 24 jam di http://shopee-hadiah.top/tuntut";
await writeFile(resolve(web, "generated/example.json"), JSON.stringify(await check(EXAMPLE)));
// Facts the pages show, taken from the engine itself so that they can never be out of date.
const shared = async (f) => JSON.parse(await readFile(resolve(web, "../shared", f), "utf8"));
await writeFile(resolve(web, "generated/about.json"), JSON.stringify({ signs: (await shared("detection.json")).rules.length, model: (await shared("model.json")).version }));
const data = await shared("detection.json");
await writeFile(resolve(web, "generated/names.json"), JSON.stringify(data.categories));
await writeFile(resolve(web, "generated/advice.json"), JSON.stringify(Object.fromEntries(Object.entries(data.categoryActions).map(([k, v]) => [k, v.map((a) => data.actions[a]).filter(Boolean)]))));
await writeFile(resolve(web, "generated/practice.json"), JSON.stringify(await shared("practice.json")));
await writeFile(resolve(web, "generated/guide.json"), JSON.stringify(await shared("guide.json")));

// The same rules and model for the Android app, which fetches them when it has internet and then works without it (android: data/Rules.kt).
// The examples are what this engine answers now: a phone uses the new rules only if it gets the same answers.
const { analyze } = await import(pathToFileURL(resolve(web, "generated/check.mjs")).href);
const PROBES = [EXAMPLE, "Hi, dinner at 7pm tomorrow at mum's place? I can bring the rice and fruit.", "Pos Laju: Your parcel EN123456789MY is out for delivery today. Track it at https://www.pos.com.my", "我是警察，请把钱转到安全账户。", "Send me the 6 digit code you just received, I typed your number by mistake", "Mak, ini nombor baru saya. Boleh transfer RM500 dulu?"];
const pack = resolve(web, "public/rules", String(data.engine)), files = {};
await mkdir(pack, { recursive: true });
for (const f of ["detection", "model"]) { const body = JSON.stringify(await shared(`${f}.json`)); await writeFile(resolve(pack, `${f}.json`), body); files[f] = { sha256: createHash("sha256").update(body).digest("hex"), size: Buffer.byteLength(body) }; }
await writeFile(resolve(pack, "manifest.json"), JSON.stringify({ engine: data.engine, revision: data.revision, ...files, probes: PROBES.map((text) => { const r = analyze("message", text); return { text, score: r.score, verdict: r.details.verdict ?? "" }; }) }));
