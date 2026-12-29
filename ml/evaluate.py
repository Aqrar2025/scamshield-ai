"""Evaluate on the held-out test split, a hand-written challenge set and unseen Malay text. Writes ml/reports/."""
import json, platform, random, re, sys, time
from pathlib import Path
import numpy as np
from sklearn.metrics import confusion_matrix, f1_score, precision_score, recall_score, roc_auc_score

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ml")); sys.path.insert(0, str(ROOT / "backend"))
from train import PARENT, build_analyzer, fit_fusion_oof, fit_language, fusion_x, load  # noqa: E402

OUT = ROOT / "ml/reports"


def metrics(y, p, thr):
    y, p = np.array(y), np.array(p); h = p >= thr
    tn, fp, fn, tp = confusion_matrix(y, h, labels=[0, 1]).ravel()
    n = len(y)
    d = dict(n=int(n), scam=int(y.sum()), precision=precision_score(y, h, zero_division=0), recall=recall_score(y, h, zero_division=0), f1=f1_score(y, h, zero_division=0),
             fpr=fp / max(1, fp + tn), fnr=fn / max(1, fn + tp), fp=int(fp), fn=int(fn))
    if 0 < y.sum() < n: d["roc_auc"] = roc_auc_score(y, p)
    return {k: round(float(v), 4) if isinstance(v, float) else v for k, v in d.items()}


def perturb(t, kind, rng):
    if kind == "typos":
        c = list(t)
        for i in range(1, len(c) - 1):
            if c[i].isalpha() and rng.random() < .06: c[i], c[i + 1] = c[i + 1], c[i]
        return "".join(c)
    if kind == "leet": return re.sub(r"[aeio]", lambda m: {"a": "4", "e": "3", "i": "1", "o": "0"}[m.group(0)] if rng.random() < .25 else m.group(0), t)
    if kind == "zero_width": return "".join(ch + ("\u200b" if ch.isalpha() and rng.random() < .15 else "") for ch in t)
    if kind == "no_link": return re.sub(r"\S*(?:https?://|www\.|\.(?:xyz|top|icu|online|vip)|bit\.ly|tinyurl|wa\.me)\S*", "", t)
    if kind == "upper": return t.upper()


def main():
    model = json.loads((ROOT / "shared/model.json").read_text()); an = build_analyzer(model)
    train, val, test = load("train"), load("val"), load("test")
    Xv, Xt = fusion_x(an, val), fusion_x(an, test); yv, yt = [np.array([r["label"] for r in x]) for x in (val, test)]
    sg = lambda z: 1 / (1 + np.exp(-z))
    fz = model["fusion"]; b = np.array([fz[k] for k in ("language", "rules", "link", "has_link")])
    fuse = lambda X: sg(fz["intercept"] + X @ b)
    # rules-only threshold is tuned on validation, like everything else
    ths = np.arange(.2, 4, .1); rt = float(ths[np.argmax([f1_score(yv, Xv[:, 1] + 1.6 * Xv[:, 2] >= t) for t in ths])])
    import lightgbm as lgb
    sw = np.array([4.0 if r["source"] == "authored" else 1.0 for r in val])
    gb = lgb.LGBMClassifier(n_estimators=60, num_leaves=7, min_child_samples=15, learning_rate=.08, verbose=-1, random_state=1).fit(Xv, yv, sample_weight=sw)
    gb.booster_.save_model(str(ROOT / "ml/checkpoints/fusion-lightgbm.txt"))
    systems = {"rules_only": (lambda X: X[:, 1] + 1.6 * X[:, 2], rt), "language_model_only": (lambda X: sg(X[:, 0]), .5),
               "fusion_logistic (shipped)": (fuse, .5), "fusion_lightgbm": (lambda X: gb.predict_proba(X)[:, 1], .5)}
    lang = np.array([r["lang"] for r in test]); src = np.array([r["source"] for r in test])
    subsets = {"all": np.ones(len(test), bool), "authored_malaysian_en": (src == "authored") & (lang == "en"), "authored_malaysian_ms": (src == "authored") & (lang == "ms"), "uci_sms_en": src == "uci_sms"}
    rep = {"model_version": model["version"], "fusion": fz, "rules_threshold": round(rt, 2), "test": {}}
    for name, (fn, thr) in systems.items():
        p = fn(Xt); rep["test"][name] = {k: metrics(yt[m], p[m], thr) for k, m in subsets.items()}
    # risk-band calibration for the shipped model, authored + UCI test
    p = fuse(Xt); s = np.round(100 * p)
    rep["bands"] = {n: {"messages": int(m.sum()), "observed_scam_rate": round(float(yt[m].mean()), 4) if m.any() else None} for n, m in
                    {"0-24": s < 25, "25-49": (s >= 25) & (s < 50), "50-74": (s >= 50) & (s < 75), "75-100": s >= 75}.items()}
    rep["brier"] = round(float(((p - yt) ** 2).mean()), 4)
    for cname in ("challenge_dev", "challenge_frozen", "challenge_frozen_v2", "challenge_frozen_v3"):
        ch = [l.split("\t") for l in (ROOT / f"ml/data/{cname}.tsv").read_text().splitlines()]
        rows = [dict(text=t, label=int(y), lang=l, source="authored") for l, y, t in ch]; Xc = fusion_x(an, rows); yc = np.array([r["label"] for r in rows]); lc = np.array([r["lang"] for r in rows])
        parts = {"all": lc != "", "en": lc == "en", "ms": lc == "ms"}
        rep[cname] = {name: {k: metrics(yc[m], fn(Xc)[m], thr) for k, m in parts.items()} for name, (fn, thr) in systems.items()}
        pc = fuse(Xc); rep[cname]["shipped_at_caution_25"] = {k: metrics(yc[m], pc[m], .25) for k, m in parts.items()}
        rep[cname + "_errors"] = [{"text": r["text"], "label": r["label"], "score": round(100 * float(q))} for r, q in zip(rows, pc) if (q >= .5) != bool(r["label"])]
    ext = [json.loads(l) for l in (ROOT / "ml/data/external_ms.jsonl").read_text().splitlines()]
    pe = fuse(fusion_x(an, ext)); se = np.array([r["source"] for r in ext])
    rep["external_malay_benign"] = {k: {"n": int((se == k).sum()), "flagged_at_50": round(float((pe[se == k] >= .5).mean()), 4), "flagged_at_25": round(float((pe[se == k] >= .25).mean()), 4)} for k in sorted(set(se))}
    # unseen scam types: retrain without a category, then test on it
    rep["leave_one_category_out"] = {}
    cats = sorted({r["category"] for r in train if r["source"] == "authored" and r["label"]})
    allr = train + val + test
    for c in cats:
        lm = fit_language([r for r in train if r["category"] != c], model["meta"]["C"]); m2 = {**model, "language": lm}; a2 = build_analyzer(m2)
        f2 = fit_fusion_oof([r for r in train + val if r["category"] != c], model["meta"]["C"], m2); X2 = fusion_x(a2, [r for r in allr if r["category"] == c])
        q = sg(f2["intercept"] + X2 @ np.array([f2[k] for k in ("language", "rules", "link", "has_link")]))
        rep["leave_one_category_out"][c] = {"n": len(X2), "recall_full": round(float((q >= .5).mean()), 4), "recall_language_model_only": round(float((X2[:, 0] >= 0).mean()), 4), "recall_rules_only": round(float((X2[:, 1] + 1.6 * X2[:, 2] >= rt).mean()), 4)}
    rng = random.Random(7); sc = [r for r in test if r["source"] == "authored"]
    rep["robustness"] = {"clean": metrics([r["label"] for r in sc], fuse(fusion_x(an, sc)), .5)}
    for k in ("typos", "leet", "zero_width", "no_link", "upper"):
        pr = [{**r, "text": perturb(r["text"], k, rng)} for r in sc]; rep["robustness"][k] = metrics([r["label"] for r in pr], fuse(fusion_x(an, pr)), .5)
    ts = []
    for r in test[:600]:
        t = time.perf_counter(); an.message(r["text"]); ts.append((time.perf_counter() - t) * 1000)
    rep["latency_ms"] = {"where": f"Python {platform.python_version()} on {platform.machine()}, one thread, cloud CPU", "median": round(float(np.median(ts)), 2), "p95": round(float(np.percentile(ts, 95)), 2)}
    hits = [(PARENT.get(r["category"], r["category"]), an.message(r["text"])["category"]) for r in sc if r["label"]]
    rep["category_accuracy_authored_test"] = {"n": len(hits), "accuracy": round(sum(a == b or (a == "toll_bill" and b == "phishing") for a, b in hits) / len(hits), 4)}
    (OUT / "evaluation.json").write_text(json.dumps(rep, indent=1, ensure_ascii=False))
    def row(n, m): print(f"{n:<46} n={m['n']:<5} P={m['precision']:.3f} R={m['recall']:.3f} F1={m['f1']:.3f} FPR={m['fpr']:.3f} FNR={m['fnr']:.3f} AUC={m.get('roc_auc', float('nan')):.3f}")
    for part in ("test", "challenge_dev", "challenge_frozen", "challenge_frozen_v2"):
        for n, d in rep[part].items():
            for k, m in d.items(): row(f"{part[-9:]} {n[:18]} {k}", m)
    for k, m in rep["robustness"].items(): row("robust " + k, m)
    for k in ("bands", "brier", "external_malay_benign", "leave_one_category_out", "latency_ms", "category_accuracy_authored_test", "fusion"): print(k, json.dumps(rep[k]))


if __name__ == "__main__":
    main()
