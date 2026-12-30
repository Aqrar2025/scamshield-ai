// Packs each function, with the rules and the models' tables inside, into one file that Neon can run. With "tests", packs the tests the same way.
import { build } from "esbuild";
import { readFile, writeFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";
import { brotliCompressSync } from "node:zlib";
const text = { name: "text", setup(b) {
  b.onResolve({ filter: /^\..*\.(json|txt)$/ }, (a) => ({ path: resolve(dirname(a.importer), a.path), namespace: "text" }));
  b.onLoad({ filter: /.*/, namespace: "text" }, async (a) => { const t = await readFile(a.path, "utf8"); return { contents: a.path.endsWith(".json") ? JSON.stringify(JSON.parse(t)) : t, loader: "text" }; });
} };
const files = process.argv[2] === "tests" ? { "tests/parity": "tests/parity.test.ts", "tests/mmbert": "tests/mmbert.test.ts", "tests/api": "tests/api.test.ts" } : { "api/index": "functions/api/index.ts", "daily/index": "functions/daily/index.ts" };
await build({ absWorkingDir: import.meta.dirname, entryPoints: files, outdir: "../out/neon", outExtension: { ".js": ".mjs" }, bundle: true, platform: "node", format: "esm", target: "node22", charset: "utf8", plugins: [text], legalComments: "none" });
// mmBERT's runtime, WebAssembly, travels beside the function, packed: 15 MB becomes 2.4 MB, and an upload may hold about 3.5 MB.
const wasm = brotliCompressSync(await readFile(resolve(import.meta.dirname, "node_modules/onnxruntime-web/dist/ort-wasm-simd-threaded.wasm")));
await writeFile(resolve(import.meta.dirname, `../out/neon/${process.argv[2] === "tests" ? "tests" : "api"}/ort.wasm.br`), wasm);
