"""Build the dataset: load, clean, validate labels, remove duplicates, split without leakage.

python ml/prepare_data.py --raw ml/data/raw
Sources (see docs/DATASETS.md): UCI SMS Spam Collection (CC BY 4.0), authored Malaysian corpus (this repo),
Malaya-Dataset (Apache-2.0). Third-party text is downloaded, never committed.
"""
import argparse, csv, hashlib, json, random, re, subprocess, sys
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "backend"))
sys.path.insert(0, str(ROOT / "ml"))
from app.engine import features  # noqa: E402
import corpus_fifth as Y  # noqa: E402
import corpus_mix as X  # noqa: E402
import corpus_sixth as Z  # noqa: E402
import corpus_templates as C  # noqa: E402

SEED = 2027
def tokens(t): return features.tokens(t, " xxurl ")   # as it was when the test set was drawn, so that set stays the same
SMS_URL = "https://raw.githubusercontent.com/justmarkham/pycon-2016-tutorial/master/data/sms.tsv"


def fill(t, lang, rng):
    def sub(m):
        k = m.group(1)
        if k == "time": return rng.choice(C.SLOTS["time"][lang])
        v = rng.choice(C.SLOTS[k])
        if k == "day" and lang == "ms": v = C.DAY_MS[v]
        if k == "link":
            v = v.replace("{b}", rng.choice(["maybank", "cimb", "poslaju", "lhdn", "shopee", "tnb", "rewards", "gov", "secure", "bantuan"]))
            v = v.replace("{r}", "".join(rng.choices("abcdefghjkmnpqrstuvwxyz23456789", k=5)))
        return v
    return re.sub(r"\{(\w+)\}", sub, t)


SHORT = {"en": {"you": "u", "your": "ur", "please": "pls", "because": "cuz", "are": "r"}, "ms": {"yang": "yg", "dengan": "dgn", "untuk": "utk", "tidak": "tak", "anda": "awak", "sahaja": "je", "sekarang": "skrg", "boleh": "blh"}}
def noise(t, lang, rng):
    r = rng.random()
    if r < .2: t = re.sub(r"\b\w+\b", lambda m: SHORT[lang].get(m.group(0), m.group(0)), t)
    elif r < .3: t = t.upper()
    elif r < .45: t = t.lower()
    if rng.random() < .15: t = rng.choice(["Hi, ", "Salam, ", "RM0 ", "[SMS] "]) + t
    return t


def authored(rng, per_family=8):
    rows, fam = [], 0
    for lang in ("en", "ms"):
        items = [(1, c, t) for c, ts in C.SCAM[lang].items() for t in ts] + [(0, "none", t) for t in C.HAM[lang]]
        for y, cat, t in items:
            # EN and MS lists are parallel translations: same family id, so a translation never leaks either
            key = f"{cat}:{(C.SCAM[lang][cat] if y else C.HAM[lang]).index(t)}"
            for _ in range(per_family):
                rows.append(dict(text=noise(fill(t, lang, rng), lang, rng), label=y, lang=lang, category=cat, source="authored", group="A:" + key))
    return rows


def get_raw(raw: Path):
    raw.mkdir(parents=True, exist_ok=True)
    if not (raw / "sms.tsv").exists():
        subprocess.run(["curl", "-sSfL", "--retry", "8", "--retry-all-errors", "--retry-delay", "3", "-o", str(raw / "sms.tsv"), SMS_URL], check=True)
    if not (raw / "Malaya-Dataset").exists():
        subprocess.run(["git", "clone", "-q", "--depth", "1", "--filter=blob:none", "--sparse", "https://github.com/Jeansding/Malaya-Dataset", str(raw / "Malaya-Dataset")], check=True)
        subprocess.run(["git", "-C", str(raw / "Malaya-Dataset"), "sparse-checkout", "set", "emotion", "twitter-sentiment", "articles"], check=True)


def read_lines(p):
    for f in sorted(p.rglob("*")) if p.is_dir() else [p]:
        if f.is_file():
            try: t = f.read_text("utf-8")
            except UnicodeDecodeError: continue
            if t.lstrip().startswith("["):
                try: yield from (x for x in json.loads(t) if isinstance(x, str)); continue
                except ValueError: pass
            yield from t.splitlines()


def main():
    ap = argparse.ArgumentParser(); ap.add_argument("--raw", default=str(ROOT / "ml/data/raw")); a = ap.parse_args()
    raw = Path(a.raw); get_raw(raw); rng = random.Random(SEED)
    rows = authored(rng)
    for line in (raw / "sms.tsv").read_text("utf-8").splitlines():
        lab, _, txt = line.partition("\t")
        if lab not in ("ham", "spam") or not txt.strip(): continue  # label validation
        rows.append(dict(text=txt.strip(), label=int(lab == "spam"), lang="en", category="uk_sms_spam" if lab == "spam" else "none", source="uci_sms", group=None))
    # Malay everyday text as extra negatives (machine-translated, train only)
    emo = [l.strip() for l in read_lines(raw / "Malaya-Dataset/emotion") if 20 < len(l.strip()) < 220]
    for t in rng.sample(emo, 1200):
        rows.append(dict(text=t, label=0, lang="ms", category="none", source="malaya_emotion", group=None))
    stats = {"loaded": len(rows)}
    # exact + near-duplicate removal on normalised tokens
    seen, clean = {}, []
    for r in rows:
        k = " ".join(tokens(r["text"]))
        if len(k) < 3: continue
        if k in seen:
            if seen[k] != r["label"]: stats["label_conflicts"] = stats.get("label_conflicts", 0) + 1
            continue
        seen[k] = r["label"]
        r["group"] = r["group"] or "U:" + hashlib.md5(" ".join(tokens(r["text"])[:6]).encode()).hexdigest()[:10]
        clean.append(r)
    stats["after_dedup"] = len(clean)
    # group split, stratified by (source, label, category)
    strata = defaultdict(dict)
    for r in clean: strata[(r["source"], r["label"], r["category"])].setdefault(r["group"], []).append(r)
    split = {}
    for key, groups in sorted(strata.items()):
        ids = sorted(groups); rng.shuffle(ids); n = len(ids)
        if key[0] == "malaya_emotion":
            for g in ids: split.setdefault(g, "train")
            continue
        nt, nv = max(1, round(n * .2)), max(1, round(n * .15))
        for i, g in enumerate(ids): split.setdefault(g, "test" if i < nt else "val" if i < nt + nv else "train")
    for r in clean: r["split"] = split[r["group"]]
    # Batch four is for training only, with its own random numbers, so the test and validation sets stay exactly as they were.
    held = {" ".join(tokens(r["text"])) for r in clean if r["split"] != "train"}; known = {" ".join(tokens(r["text"])) for r in clean}
    for r in X.build(random.Random(SEED + 4), fill, noise):
        k = " ".join(tokens(r["text"]))
        if k not in known: known.add(k); clean.append(r)
    for t in random.Random(SEED + 5).sample(emo, len(emo)):   # more everyday Malay, so that ordinary words are not taken for warning signs
        if sum(r["group"] == "M:everyday" for r in clean[-1:]) and len(clean) >= stats["after_dedup"] + 5600: break
        k = " ".join(tokens(t))
        if k not in known and len(k) > 2: known.add(k); clean.append(dict(text=t, label=0, lang="ms", category="none", source="malaya_emotion", group="M:everyday", split="train"))
    # Batch five comes last, again with its own random numbers, so everything above stays exactly as it was.
    for r in X.build(random.Random(SEED + 6), fill, noise, 30, 40, Y):
        k = " ".join(tokens(r["text"]))
        if k not in known: known.add(k); clean.append(r)
    C.SLOTS.update(Z.SLOTS)
    for r in X.build(random.Random(SEED + 7), fill, noise, 90, 110, Z):
        k = r["text"].lower() if "." in r["text"] else " ".join(tokens(r["text"]))   # the same words with another address are another example here
        if k not in known and " ".join(tokens(r["text"])) not in held: known.add(k); clean.append(r)
    clean += [dict(text=t, label=y, lang="en", category="phishing" if y else "none", source="authored", group="C:weights", split="calib") for y, t in Z.CALIB]
    stats["after_mix"] = len(clean); assert not any(" ".join(tokens(r["text"])) in held for r in clean if r["group"].startswith("M:"))
    gs = defaultdict(set)
    for r in clean: gs[r["split"]].add(r["group"])
    assert not (gs["train"] & gs["test"] or gs["train"] & gs["val"] or gs["val"] & gs["test"]), "leakage"
    tr = {" ".join(tokens(r["text"])) for r in clean if r["split"] == "train"}
    assert not any(" ".join(tokens(r["text"])) in tr for r in clean if r["split"] in ("val", "test")), "leakage"   # not "calib": it is there to hold plain words
    out = ROOT / "ml/data/dataset.jsonl"
    out.write_text("\n".join(json.dumps(r, ensure_ascii=False) for r in clean))
    # Never trained on: measures false alarms. Tweets are machine-translated; articles are crawled native Malay prose.
    tw = list(dict.fromkeys(l.strip() for l in read_lines(raw / "Malaya-Dataset/twitter-sentiment") if 25 < len(l.strip()) < 260))
    art = list(dict.fromkeys(x.strip() for l in read_lines(raw / "Malaya-Dataset/articles") for x in re.split(r"(?<=[.!?])\s+", l) if 40 < len(x.strip()) < 260))
    ext = [{"text": t, "source": "tweets_translated"} for t in rng.sample(tw, min(1000, len(tw)))] + [{"text": t, "source": "articles_native"} for t in rng.sample(art, min(1000, len(art)))]
    (ROOT / "ml/data/external_ms.jsonl").write_text("\n".join(json.dumps(t, ensure_ascii=False) for t in ext))
    with (ROOT / "ml/data/authored_corpus.csv").open("w", newline="") as f:
        w = csv.DictWriter(f, ["text", "label", "lang", "category", "group", "split"], extrasaction="ignore"); w.writeheader()
        w.writerows(r for r in clean if r["source"] == "authored")
    stats["splits"] = {s: dict(Counter(f"{r['lang']}/{'scam' if r['label'] else 'ham'}/{r['source']}" for r in clean if r["split"] == s)) for s in ("train", "val", "test")}
    stats["external_malay_benign"] = len(ext)
    (ROOT / "ml/reports/dataset_stats.json").write_text(json.dumps(stats, indent=1))
    print(json.dumps(stats, indent=1))


if __name__ == "__main__":
    main()
