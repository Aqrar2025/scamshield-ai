"""Put mmBERT in the engine in place of the small language model and compare the whole result, not only the model.

python ml/mmbert_compare.py <logits.json>    the file ml/mmbert.py or ml/mmbert_small.py saved: one number per message and set
The weights that join the model with the rules and links are fitted on the validation and weighing sets. The rules then keep the weight
they have beside the small model, so that a clear sign such as a request for a code is not worth less because the model is larger.
Writes ml/reports/mmbert-app.json. The weights in the app are in Strong.kt.
"""
import json, sys
from pathlib import Path
import numpy as np
ROOT = Path(__file__).resolve().parents[1]; sys.path.insert(0, str(ROOT / "ml")); sys.path.insert(0, str(ROOT / "backend"))
from train import build_analyzer, fit_fusion, fusion_x, load  # noqa: E402


def sets():
    d = {"val": load("val"), "test": load("test"), "calib": load("calib")}
    for c in ("challenge_frozen", "challenge_frozen_v2", "challenge_frozen_v3"):
        d[c] = [dict(lang=l, label=int(y), text=t, source="authored") for l, y, t in (x.split("\t") for x in (ROOT / f"ml/data/{c}.tsv").read_text().splitlines())]
    ext = [json.loads(x) for x in (ROOT / "ml/data/external_ms.jsonl").read_text().splitlines()]
    for s in sorted({r["source"] for r in ext}): d["honest_" + s] = [dict(r, label=0) for r in ext if r["source"] == s]
    return d


def main(path):
    big = json.loads(Path(path).read_text()); an = build_analyzer(json.loads((ROOT / "shared/model.json").read_text())); D = sets(); ship = an.M["fusion"]; own = an.signals
    small = {k: fusion_x(an, v) for k, v in D.items()}; large = {}
    for k, v in D.items():
        assert len(big[k]) == len(v), k
        z = iter(big[k]); an.signals = lambda t: {**own(t), "logit": next(z)}; large[k] = fusion_x(an, v)
    f = {**fit_fusion(np.r_[large["val"], large["calib"]], D["val"] + D["calib"]), "rules": ship["rules"]}; out = {"fusion": f}
    for name, (w, X) in {"small": (ship, small), "mmbert": (f, large)}.items():
        b = np.array([w[k] for k in ("language", "rules", "link", "has_link")]); out[name] = {}
        for k in D:
            if k in ("val", "calib"): continue
            q = np.round(100 / (1 + np.exp(-(w["intercept"] + X[k] @ b)))); y = np.array([r["label"] for r in D[k]])
            out[name][k] = {"scams": int(y.sum()), "honest": int((y == 0).sum()), **{f"at_{t}": {"caught": int(((q >= t) & (y == 1)).sum()), "false_alarms": int(((q >= t) & (y == 0)).sum())} for t in (50, 25)}}
        print(name, json.dumps(out[name]))
    (ROOT / "ml/reports/mmbert-app.json").write_text(json.dumps(out, indent=1))


if __name__ == "__main__": main(sys.argv[1])
