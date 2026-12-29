// Packs the shared detection engine into public/engine.js, which runs in the visitor's browser, and works out the example on the
// front page with the same engine, so the example is always a real result.
import { build } from "esbuild";
import { mkdir, readFile, writeFile } from "node:fs/promises";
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
await build({ ...common, entryPoints: ["engine/check.ts"], outfile: "generated/check.mjs", platform: "node", target: "node22" });

const { check } = await import(pathToFileURL(resolve(web, "generated/check.mjs")).href);
const EXAMPLE = "Tahniah! Anda memenangi RM8,888 dalam cabutan bertuah Shopee. Bayar RM250 duti proses dalam masa 24 jam di http://shopee-hadiah.top/tuntut";
await writeFile(resolve(web, "generated/example.json"), JSON.stringify(check(EXAMPLE)));
// Facts the pages show, taken from the engine itself so that they can never be out of date.
const shared = async (f) => JSON.parse(await readFile(resolve(web, "../shared", f), "utf8"));
await writeFile(resolve(web, "generated/about.json"), JSON.stringify({ signs: (await shared("detection.json")).rules.length, model: (await shared("model.json")).version }));
const data = await shared("detection.json");
await writeFile(resolve(web, "generated/names.json"), JSON.stringify(data.categories));
await writeFile(resolve(web, "generated/advice.json"), JSON.stringify(Object.fromEntries(Object.entries(data.categoryActions).map(([k, v]) => [k, v.map((a) => data.actions[a]).filter(Boolean)]))));
await writeFile(resolve(web, "generated/practice.json"), JSON.stringify(await shared("practice.json")));
