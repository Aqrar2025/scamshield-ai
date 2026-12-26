"""Fine-tune a multilingual transformer and test sentence embeddings on the same split. Needs Hugging Face access.

python ml/transformer.py        (runs in GitHub Actions: workflow "ML transformer benchmark")
Writes ml/reports/transformer.json. Nothing here is used by the shipped app; it is the research comparison.
"""
import json, os, sys, time
from pathlib import Path
import numpy as np, torch
ROOT = Path(__file__).resolve().parents[1]; sys.path.insert(0, str(ROOT / "ml")); sys.path.insert(0, str(ROOT / "backend"))
from evaluate import metrics  # noqa: E402
from train import WEIGHT, load  # noqa: E402

BASE = os.environ.get("BASE_MODEL", "distilbert-base-multilingual-cased"); EMB = os.environ.get("EMB_MODEL", "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2")
EPOCHS = int(os.environ.get("EPOCHS", 2)); MAXLEN = 96


def report(prob, sets):
    out = {}
    for name, rows in sets.items():
        y = np.array([r["label"] for r in rows]); p = prob([r["text"] for r in rows]); lang = np.array([r["lang"] for r in rows]); src = np.array([r["source"] for r in rows])
        out[name] = {"all": metrics(y, p, .5)}
        for l in ("en", "ms"):
            m = (lang == l) & (src == "authored")
            if m.any(): out[name][f"authored_{l}"] = metrics(y[m], p[m], .5)
    return out


def main():
    from transformers import AutoModelForSequenceClassification, AutoTokenizer, get_linear_schedule_with_warmup
    from sentence_transformers import SentenceTransformer
    from sklearn.linear_model import LogisticRegression
    torch.manual_seed(2027); np.random.seed(2027)
    train, test = load("train"), load("test"); sets = {"test": test}
    for c in ("challenge_dev", "challenge_frozen"):
        sets[c] = [dict(lang=l, label=int(y), text=t, source="authored") for l, y, t in (x.split("\t") for x in (ROOT / f"ml/data/{c}.tsv").read_text().splitlines())]
    w = np.array([WEIGHT[r["source"]] for r in train]); y = np.array([r["label"] for r in train]); w = w * np.where(y == 1, (w * (y == 0)).sum() / (w * (y == 1)).sum(), 1); w = w / w.mean()
    rep = {}
    t0 = time.time(); enc = SentenceTransformer(EMB, device="cpu"); Z = enc.encode([r["text"] for r in train], batch_size=64, normalize_embeddings=True)
    lr = LogisticRegression(C=10, max_iter=2000).fit(Z, y, sample_weight=w)
    rep["sentence_embeddings_lr"] = {"model": EMB, "seconds": round(time.time() - t0), **report(lambda ts: lr.predict_proba(enc.encode(ts, batch_size=64, normalize_embeddings=True))[:, 1], sets)}
    print(json.dumps(rep, indent=1))
    t0 = time.time(); tok = AutoTokenizer.from_pretrained(BASE); net = AutoModelForSequenceClassification.from_pretrained(BASE, num_labels=2)
    opt = torch.optim.AdamW(net.parameters(), lr=3e-5, weight_decay=.01); bs = 16; steps = EPOCHS * (len(train) // bs + 1); sch = get_linear_schedule_with_warmup(opt, steps // 10, steps)
    ce = torch.nn.CrossEntropyLoss(reduction="none"); net.train()
    for ep in range(EPOCHS):
        ix = np.random.permutation(len(train))
        for i in range(0, len(ix), bs):
            b = ix[i:i + bs]; x = tok([train[j]["text"] for j in b], padding=True, truncation=True, max_length=MAXLEN, return_tensors="pt")
            loss = (ce(net(**x).logits, torch.tensor(y[b])) * torch.tensor(w[b], dtype=torch.float32)).mean(); loss.backward(); torch.nn.utils.clip_grad_norm_(net.parameters(), 1); opt.step(); sch.step(); opt.zero_grad()
            if i % 1600 == 0: print(ep, i, round(loss.item(), 4), round(time.time() - t0), flush=True)
    net.eval()
    @torch.no_grad()
    def prob(ts):
        o = []
        for i in range(0, len(ts), 32): o.append(torch.softmax(net(**tok(ts[i:i + 32], padding=True, truncation=True, max_length=MAXLEN, return_tensors="pt")).logits, -1)[:, 1].numpy())
        return np.concatenate(o)
    r = report(prob, sets); lat = []
    for q in test[:60]:
        t = time.perf_counter(); prob([q["text"]]); lat.append((time.perf_counter() - t) * 1000)
    rep["finetuned_transformer"] = {"model": BASE, "epochs": EPOCHS, "train_seconds": round(time.time() - t0), "latency_ms_median_cpu": round(float(np.median(lat)), 1), "parameters_millions": round(sum(p.numel() for p in net.parameters()) / 1e6, 1), **r}
    out = ROOT / "ml/checkpoints/transformer"; net.save_pretrained(out); tok.save_pretrained(out)
    (ROOT / "ml/reports/transformer.json").write_text(json.dumps(rep, indent=1)); print(json.dumps(rep, indent=1))


if __name__ == "__main__":
    main()
