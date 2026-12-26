"""Train the portable language model and the calibrated fusion layer, then export shared/model.json.

Language model: L2-logistic regression over word 1-2-grams and char 3-5-grams, small enough to run on a phone.
Fusion: logistic regression on (language log-odds, rule weight, link score, has unknown link). It is fitted on
out-of-fold language scores for train+val (5 folds, split by template family), so the fusion layer never sees a
language score for a message the language model was trained on.
"""
import json, math, sys, time
from collections import Counter
from pathlib import Path
import numpy as np
from scipy.sparse import csr_matrix
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import f1_score

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "backend"))
from app.engine import features  # noqa: E402

WEIGHT = {"authored": 4.0, "uci_sms": 1.0, "malaya_emotion": .5}
MAX_FEATURES, MIN_DF = 14000, 3


def load(split=None):
    rows = [json.loads(l) for l in (ROOT / "ml/data/dataset.jsonl").read_text().splitlines()]
    return [r for r in rows if split is None or r["split"] == split]


def fit_language(rows, C=3.0):
    grams = [features.ngrams(r["text"]) for r in rows]
    df = Counter(k for g in grams for k in g)
    keep = [k for k, c in df.most_common() if c >= MIN_DF and c < .6 * len(rows)]
    n = len(rows)
    def vec(vocab, idf):
        ri, ci, v = [], [], []
        for i, g in enumerate(grams):
            it = [(vocab[k], (1 + math.log(c)) * idf[vocab[k]]) for k, c in g.items() if k in vocab]
            nn = math.sqrt(sum(x * x for _, x in it)) or 1
            for j, x in it: ri.append(i); ci.append(j); v.append(x / nn)
        return csr_matrix((v, (ri, ci)), shape=(n, len(vocab)))
    y = np.array([r["label"] for r in rows]); w = np.array([WEIGHT[r["source"]] for r in rows])
    w = w * np.where(y == 1, (w * (y == 0)).sum() / (w * (y == 1)).sum(), 1.0)  # class balance
    vocab = {k: i for i, k in enumerate(keep)}
    idf = np.array([math.log((1 + n) / (1 + df[k])) + 1 for k in keep])
    clf = LogisticRegression(C=C, max_iter=2000).fit(vec(vocab, idf), y, sample_weight=w)
    if len(keep) > MAX_FEATURES:  # keep the most useful features, refit so weights stay consistent
        top = np.argsort(-np.abs(clf.coef_[0]))[:MAX_FEATURES]
        keep = [keep[i] for i in sorted(top)]
        vocab = {k: i for i, k in enumerate(keep)}
        idf = np.array([math.log((1 + n) / (1 + df[k])) + 1 for k in keep])
        clf = LogisticRegression(C=C, max_iter=2000).fit(vec(vocab, idf), y, sample_weight=w)
    return {"intercept": round(float(clf.intercept_[0]), 5), "vocab": {k: [round(float(idf[i]), 4), round(float(clf.coef_[0][i]), 4)] for k, i in vocab.items()}}


def fusion_x(an, rows):
    X = []
    for r in rows:
        s = an.signals(r["text"])
        X.append([max(-6, min(6, s["logit"])), min(s["rule_sum"], 5.0), s["url"], s["has_url"]])
    return np.array(X)


def fit_fusion(X, rows):
    """Non-negative logistic regression, so every contribution can be shown to a user as 'this raised the score'."""
    from scipy.optimize import minimize
    y = np.array([r["label"] for r in rows]); w = np.array([WEIGHT[r["source"]] for r in rows]); w = w / w.sum() * len(y)
    def loss(b):
        z = b[0] + X @ b[1:]
        p = 1 / (1 + np.exp(-z)); g = w * (p - y)
        reg = np.array([0, .5, .5, .5, .5]) * b
        return (w * (np.logaddexp(0, z) - y * z)).sum() + .5 * (np.array([0, .5, .5, .5, .5]) * b * b).sum(), np.r_[g.sum(), X.T @ g] + reg
    r = minimize(loss, np.r_[-1, .5, .5, .5, .1], jac=True, bounds=[(None, None)] + [(0, None)] * 4)
    return dict(zip(["intercept", "language", "rules", "link", "has_link"], [round(float(v), 5) for v in r.x]))


def fit_fusion_oof(rows, C, model, k=5):
    import hashlib
    fold = np.array([int(hashlib.md5(r["group"].encode()).hexdigest(), 16) % k for r in rows])
    X = np.zeros((len(rows), 4))
    for f in range(k):
        lm = fit_language([r for r, g in zip(rows, fold) if g != f], C)
        ix = np.where(fold == f)[0]
        X[ix] = fusion_x(build_analyzer({**model, "language": lm}), [rows[i] for i in ix])
    return fit_fusion(X, rows)


def build_analyzer(model):
    from app.engine.analyzer import Analyzer
    a = Analyzer(); a.M = model
    return a


def main():
    t0 = time.time()
    train, val = load("train"), load("val")
    best = None
    for C in (1.0, 3.0, 10.0):
        lm = fit_language(train, C)
        p = np.array([features.score(r["text"], lm)[0] for r in val]); y = np.array([r["label"] for r in val])
        au = np.array([r["source"] == "authored" for r in val])
        f = (f1_score(y, p > 0) + f1_score(y[au], p[au] > 0)) / 2
        print(f"C={C} val F1(all+authored)/2={f:.4f} features={len(lm['vocab'])}")
        if best is None or f > best[0]: best = (f, C, lm)
    model = {"version": "lr-ngram-1.0.0", "language": best[2], "fusion": {"intercept": -2.5, "language": .8, "rules": 1.0, "link": 1.0, "has_link": .2}}
    model["fusion"] = fit_fusion_oof(train + val, best[1], model)
    model["meta"] = {"C": best[1], "train_messages": len(train), "val_messages": len(val), "seed": 2027, "val_f1_mean": round(best[0], 4)}
    s = json.dumps(model, ensure_ascii=False, separators=(",", ":"))
    (ROOT / "shared/model.json").write_text(s)
    ck = ROOT / f"ml/checkpoints/{model['version']}.json"; ck.write_text(s)
    print("fusion", model["fusion"], f"size={len(s)//1024}KB  {time.time()-t0:.0f}s")


if __name__ == "__main__":
    main()
