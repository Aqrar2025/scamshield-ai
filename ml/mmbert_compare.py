"""Put mmBERT in the engine in place of the small language model and compare the whole result, not only the model.

python ml/mmbert_compare.py <logits.json>    the file ml/mmbert.py or ml/mmbert_small.py saved: one number per message and set
The weights that join the model with the rules and links are fitted on the validation set for both, so neither gets a head start.
"""
import json, sys
from pathlib import Path
import numpy as np
ROOT = Path(__file__).resolve().parents[1]; sys.path.insert(0, str(ROOT / "ml")); sys.path.insert(0, str(ROOT / "backend"))
from app.engine.analyzer import sigmoid  # noqa: E402
from train import build_analyzer, fit_fusion, fusion_x, load  # noqa: E402


def sets():
    d = {"val": load("val"), "test": load("test"), "calib": load("calib")}
    for c in ("challenge_frozen", "challenge_frozen_v2", "challenge_frozen_v3"):
        d[c] = [dict(lang=l, label=int(y), text=t, source="authored") for l, y, t in (x.split("\t") for x in (ROOT / f"ml/data/{c}.tsv").read_text().splitlines())]
    ext = [json.loads(x) for x in (ROOT / "ml/data/external_ms.jsonl").read_text().splitlines()]
    for s in sorted({r["source"] for r in ext}): d["honest_" + s] = [dict(r, label=0) for r in ext if r["source"] == s]
    return d


def main(path):
    big = json.loads(Path(path).read_text()); an = build_analyzer(json.loads((ROOT / "shared/model.json").read_text())); D = sets(); X = {k: fusion_x(an, v) for k, v in D.items()}
    # A model that learned the training messages by heart is too sure of itself, so its numbers are softened the same way for all.
    B = {}
    for k in D:
        assert len(big[k]) == len(D[k]), (k, len(big[k]), len(D[k])); B[k] = X[k].copy(); B[k][:, 0] = np.clip(big[k], -6, 6)
    ship = an.M["fusion"]; fs = {"small model, as shipped": (ship, X), "small model, refitted": (fit_fusion(X["val"], D["val"]), X), "mmBERT": (fit_fusion(B["val"], D["val"]), B)}
    for name, (f, xs) in fs.items():
        print(name, {k: round(v, 3) for k, v in f.items()}); w = np.array([f[k] for k in ("language", "rules", "link", "has_link")])
        for k in D:
            if k == "val": continue
            p = 1 / (1 + np.exp(-(f["intercept"] + xs[k] @ w))); y = np.array([r["label"] for r in D[k]])
            print(f"   {k:<26}", "  ".join(f"at {t}: {int(((np.round(100 * p) >= t) & (y == 1)).sum())}/{int(y.sum())} caught, {int(((np.round(100 * p) >= t) & (y == 0)).sum())}/{int((y == 0).sum())} false" for t in (50, 25)))


if __name__ == "__main__": main(sys.argv[1])
