// Packs each function, with the rules and the model inside, into one file that Supabase can run.
import { build } from "esbuild";
import { readFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";
const text = { name: "text", setup(b) {
  b.onResolve({ filter: /\.json$/ }, (a) => ({ path: resolve(dirname(a.importer), a.path), namespace: "text" }));
  b.onLoad({ filter: /.*/, namespace: "text" }, async (a) => ({ contents: JSON.stringify(JSON.parse(await readFile(a.path, "utf8"))), loader: "text" }));
} };
for (const name of ["api", "daily"]) {
  await build({ entryPoints: [`supabase/functions/${name}/index.ts`], outfile: `out/supabase/${name}.js`, bundle: true, format: "esm", target: "es2022", charset: "utf8", external: ["npm:*"], plugins: [text], legalComments: "none" });
}
