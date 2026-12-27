"""Names the kind of scam. Mirrored by ScamType.kt."""
import math

from .features import ngrams


def scam_type(text: str, m: dict) -> list[tuple[str, float]]:
    """Which kind of scam the wording is closest to, as probabilities. Only used to name the type, never for the score."""
    keys = sorted(k for k in ngrams(text) if k in m["vocab"])
    if not keys:
        return []
    norm = math.sqrt(len(keys))
    z = [b + sum(m["vocab"][k][i] for k in keys) / norm for i, b in enumerate(m["bias"])]
    top = max(z)
    e = [math.exp(v - top) for v in z]
    return [(n, v / sum(e)) for n, v in zip(m["names"], e, strict=True)]
