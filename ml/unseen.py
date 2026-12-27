"""How well does the system do on scam THEMES it never saw? Whole themes are held out, not just messages.

The scam themes are divided into five folds. For each fold the language model is refitted without those themes (and
without a fifth of the honest message families), then scored on them. The written rules stay as they are, so this
measures the learned part plus rules that were written knowing the themes exist. Only the themes listed in BASE are
scored, so versions of the corpus can be compared.

python ml/unseen.py [corpus.csv ...]
"""
import csv, hashlib, json, sys
from pathlib import Path
import numpy as np
ROOT = Path(__file__).resolve().parents[1]; sys.path.insert(0, str(ROOT / "ml")); sys.path.insert(0, str(ROOT / "backend"))
from train import build_analyzer, fit_language, load  # noqa: E402

BASE = ["account_takeover", "aid_refund", "authority_impersonation", "bank_impersonation", "delivery", "family", "investment", "job", "loan", "malware", "prize", "purchase", "remote_access", "romance", "toll_bill"]


def fold(key, k=5): return int(hashlib.md5(key.encode()).hexdigest(), 16) % k


def run(authored, C):
    rest = [r for r in load() if r["source"] != "authored" and r["split"] == "train"]; model = json.loads((ROOT / "shared/model.json").read_text()); S, y, lang, lm_only = [], [], [], []
    for f in range(5):
        out = [r for r in authored if (r["label"] and BASE.index(r["category"]) % 5 == f if r["category"] in BASE else not r["label"] and fold(r["group"]) == f)]
        ids = {id(r) for r in out}; held = {r["category"] for r in out if r["label"]}
        tr = [r for r in authored if id(r) not in ids and not (r["label"] and r["category"] in held)] + rest
        an = build_analyzer({**model, "language": fit_language(tr, C)})
        for r in out:
            s = an.message(r["text"])["score"]; S.append(s); y.append(r["label"]); lang.append(r["lang"])
    S, y, lang = map(np.array, (S, y, lang)); o = {"scams": int(y.sum()), "honest": int((y == 0).sum())}
    for name, m in (("all", slice(None)), ("en", lang == "en"), ("ms", lang == "ms")):
        a, b = S[m], y[m]; o[name] = {f"at_{t}": {"recall": round(float((a[b == 1] >= t).mean()), 4), "false_alarms": round(float((a[b == 0] >= t).mean()), 4)} for t in (25, 50)}
    return o


if __name__ == "__main__":
    C = json.loads((ROOT / "shared/model.json").read_text())["meta"]["C"]; rep = {}
    for p in sys.argv[1:] or ["ml/data/authored_corpus.csv"]:
        rows = [{**r, "label": int(r["label"]), "source": "authored"} for r in csv.DictReader(open(ROOT / p, newline=""))]
        rep[p] = run(rows, C); print(p, json.dumps(rep[p]))
