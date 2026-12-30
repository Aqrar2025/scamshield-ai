// The shape of a result, kept apart from the engine so that the pages never pull the engine's data files in.
export type Text = { en: string; ms: string };
export type Indicator = { id: string; source: string; status: string; title: Text; why: Text; evidence: string; weight: number };
export type View = {
  kind: "message" | "url" | "phone" | "qr"; content: string; level: Text; category: Text; confidence: Text; actions: Text[];
  /** Set when the result is told in words. The score must not be shown then. */
  verdict?: { id: "unread" | "no_record" | "official"; title: Text; body: Text };
  result: { score: number; level: string; category: string; confidence: string; model_version: string; indicators: Indicator[]; highlights: { start: number; end: number; indicator: string }[]; contributions: Record<string, number>; actions: string[]; details: Record<string, string> };
};
