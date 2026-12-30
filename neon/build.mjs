// Packs each function, with the rules and the models' tables inside, into one file that Neon can run. With "tests", packs the tests the same way.
import { build } from "esbuild";
import { readFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";
const text = { name: "text", setup(b) {
  b.onResolve({ filter: /^\..*\.(json|txt)$/ }, (a) => ({ path: resolve(dirname(a.importer), a.path), namespace: "text" }));
  b.onLoad({ filter: /.*/, namespace: "text" }, async (a) => { const t = await readFile(a.path, "utf8"); return { contents: a.path.endsWith(".json") ? JSON.stringify(JSON.parse(t)) : t, loader: "text" }; });
} };
const files = process.argv[2] === "tests" ? { "tests/parity": "tests/parity.test.ts", "tests/mmbert": "tests/mmbert.test.ts", "tests/api": "tests/api.test.ts" } : { "api/index": "functions/api/index.ts", "daily/index": "functions/daily/index.ts" };
// The runtime for mmBERT is machine code, so it travels beside the function (pack.sh).
await build({ absWorkingDir: import.meta.dirname, entryPoints: files, outdir: "../out/neon", outExtension: { ".js": ".mjs" }, bundle: true, platform: "node", format: "esm", target: "node22", charset: "utf8", plugins: [text], external: ["onnxruntime-node"], legalComments: "none" });
