// What the website shows for a result: the engine's analysis plus the words for its level, type and advice.
import { analyze, type Big, D, type Kind } from "../../neon/functions/_shared/engine";

export { analyze };
import type { View } from "../lib/view";

/** A number on its own is a phone number, an address on its own is a link, and anything else is a message. */
export function kindOf(content: string): Kind {
  const t = content.trim();
  if (/^\+?[\d\s().-]{3,24}$/.test(t)) return "phone";
  if (/^(?:https?:\/\/)?[^\s/@]+\.[^\s/@]{2,}(?:[/?#]\S*)?$/i.test(t)) return "url";
  return "message";
}
/** Things people may paste that this engine knows nothing about. A low score for them would look like good news, so they get none. */
export function cannotCheck(content: string): "wallet" | "email" | null {
  const t = content.trim();
  if (/^(?:0x[0-9a-f]{40}|T[1-9A-HJ-NP-Za-km-z]{33}|bc1[02-9ac-hj-np-z]{25,87}|[13][1-9A-HJ-NP-Za-km-z]{25,34})$/i.test(t)) return "wallet";
  return /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(t) && !t.includes("/") ? "email" : null;
}
export function dress(kind: Kind, content: string, result: View["result"]): View {
  const id = result.details?.verdict as NonNullable<View["verdict"]>["id"] | undefined, v = id && D.verdicts[id];
  return { ...(v ? { verdict: { id, title: v.title, body: v.body } } : {}), kind, content, result, level: D.levels[result.level], confidence: D.confidence[result.confidence], category: D.categories[result.category] ?? { en: "", ms: "" }, actions: result.actions.filter((a) => a !== "already_paid").map((a) => D.actions[a]).filter(Boolean) };
}
/** With [read], mmBERT answers for the words. When it cannot, the small model does. */
export async function check(raw: string, read?: ((kind: Kind, content: string) => Promise<Big | null>) | null): Promise<View> {
  const content = raw.trim().slice(0, 10_000), kind = kindOf(content);
  return dress(kind, content, analyze(kind, content, undefined, "MY", read ? await read(kind, content).catch(() => null) : null));
}
