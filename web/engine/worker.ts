// Runs in the visitor's browser, away from the page itself. It makes no network requests.
import { cannotCheck, check, dress } from "./check";

self.onmessage = (e: MessageEvent) => {
  const { id, content, kind, result } = e.data;
  try {
    const unknown = result ? null : cannotCheck(content);
    if (unknown) self.postMessage({ id, unknown });
    else self.postMessage({ id, view: result ? dress(kind, content, result) : check(content) });
  } catch {
    self.postMessage({ id, failed: true });
  }
};
