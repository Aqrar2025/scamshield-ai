"""The raw evidence for one text: rule hits, links, and the language model's log-odds."""
from . import features, urls


def collect(an, text: str) -> dict:
    hits = an.rule_hits(text)
    found = dict.fromkeys(m.group(0).rstrip(".,;:!?)]}'\"") for m in features.URL_RE.finditer(features.clean_map(text)[0]))
    ures = [urls.analyze(u) for u in list(found)[:5]]
    logit, words = features.score(text, an.M["language"]) if an.M else (0.0, [])
    return {"hits": hits, "rule_sum": sum(h["rule"]["weight"] for h in hits), "urls": ures, "url": max((u.score for u in ures), default=0) / 100, "logit": logit, "words": words,
            "has_url": float(bool(ures) and not all(u.official for u in ures)), "n_tokens": len(features.tokens(text))}
