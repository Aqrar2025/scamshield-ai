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
