"""Swappable language models. "portable" is the small n-gram model the phone also uses. "transformer" loads a
fine-tuned checkpoint from ml/transformer.py. Both feed the same fusion layer; neither decides the score alone."""
import math
from pathlib import Path

from ..config import settings


def install(analyzer) -> str:
    if settings().language_model != "transformer":
        return analyzer.M["version"] if analyzer.M else "rules-only"
    import torch
    from transformers import AutoModelForSequenceClassification, AutoTokenizer
    d = Path(settings().transformer_dir)
    tok, net = AutoTokenizer.from_pretrained(d), AutoModelForSequenceClassification.from_pretrained(d).eval()
    base = analyzer.signals

    def signals(text: str) -> dict:
        s = base(text)
        with torch.no_grad():
            a, b = net(**tok(text, truncation=True, max_length=96, return_tensors="pt")).logits[0].tolist()
        s["logit"] = max(-6.0, min(6.0, b - a if math.isfinite(b - a) else 0.0))
        return s

    analyzer.signals = signals
    analyzer.M = {**analyzer.M, "version": f"transformer:{d.name}"}
    return analyzer.M["version"]
