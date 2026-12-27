// The same 244 cases the Python and Kotlin engines must pass.
import { analyze, type Kind, signals } from "../functions/_shared/engine.ts";
const cases = JSON.parse(Deno.readTextFileSync(new URL("../../shared/parity.json", import.meta.url)));
const INTEL: Record<string, [Kind, unknown]> = {
  confirmed: ["url", { confirmed: [{ source: "BNM", name: "Example Fake Fund" }], reports: 0, ageDays: null }],
  community3: ["phone", { confirmed: [], reports: 3, ageDays: null }], age5: ["url", { confirmed: [], reports: 0, ageDays: 5 }],
};
// deno-lint-ignore no-explicit-any
function same(name: string, want: any, got: any) {
  const slim = { score: got.score, level: got.level, category: got.category, confidence: got.confidence, indicators: got.indicators.map((i: { id: string }) => i.id), highlights: got.highlights.map((h: { start: number; end: number; indicator: string }) => [h.start, h.end, h.indicator]), actions: got.actions, contributions: got.contributions, details: got.details };
  for (const [k, v] of Object.entries(slim)) {
    const sort = (o: unknown) => JSON.stringify(o, (_, x) => x && typeof x === "object" && !Array.isArray(x) ? Object.fromEntries(Object.entries(x).sort()) : x);
    if (sort(v) !== sort(want[k])) throw new Error(`${name}: ${JSON.stringify(want.in).slice(0, 90)}\n  ${k} should be ${sort(want[k])}\n  but is ${sort(v)}`);
  }
}
for (const kind of ["message", "url", "phone", "qr"] as Kind[]) {
  Deno.test(`${kind}: ${cases[kind].length} cases match the Python engine`, () => {
    for (const c of cases[kind]) {
      same(kind, c, analyze(kind, c.in, undefined, c.home ?? "MY"));
      if (kind === "message") {
        const s = signals(c.in);
        if (Math.abs(s.logit - c.logit) > 2e-6 || Math.abs(s.ruleSum - c.rule_sum) > 2e-6) throw new Error(`logit ${s.logit} should be ${c.logit}: ${c.in}`);
      }
    }
  });
}
Deno.test("official lists, reports and domain age change the result the same way", () => {
  // deno-lint-ignore no-explicit-any
  for (const c of cases.intel) same(c.kind, c, analyze(INTEL[c.kind][0], c.in, INTEL[c.kind][1] as any));
});
