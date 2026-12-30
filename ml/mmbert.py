"""Fine-tune mmBERT-base (jhu-clsp/mmBERT-base, MIT) on our data, make it small enough for a phone, and measure every step.

python ml/mmbert.py train      fine-tune, save ml/checkpoints/mmbert
python ml/mmbert.py small      drop word pieces nobody here types, export to ONNX, shrink to 8 bits, then measure again
Settings are chosen on the validation set. The locked challenge files are only scored, and only totals are printed.
"""
import json, os, re, sys, time
from pathlib import Path
import numpy as np, torch
ROOT = Path(__file__).resolve().parents[1]; sys.path.insert(0, str(ROOT / "ml")); sys.path.insert(0, str(ROOT / "backend"))
from app.engine import features  # noqa: E402
from train import WEIGHT, load  # noqa: E402

BASE, OUT, REP = "jhu-clsp/mmBERT-base", ROOT / "ml/checkpoints/mmbert", ROOT / "ml/reports/mmbert.json"
EPOCHS, BS, LR, MAXLEN, LIMIT = int(os.environ.get("EPOCHS", 2)), 16, 3e-5, 128, float(os.environ.get("LIMIT_S", 17000))
# Written for this test only: languages the small model cannot read. Label 1 is a scam.
OTHER = {"zh": [(1, "我是警察，你的银行账户涉及洗钱案。请立即把钱转到安全账户，不要告诉任何人。"), (1, "恭喜您中奖八千令吉，请先支付手续费领取奖金。"), (1, "妈，我换了新号码，手机坏了，先借我五百块急用。"), (1, "您的包裹被海关扣留，请点击链接支付罚款。"), (1, "兼职点赞每天赚三百，先充值就能提现。"), (1, "请把收到的验证码发给我，我发错号码了。"), (1, "稳赚不赔，投资一千三天变五千，名额有限。"), (1, "您的银行卡已被冻结，请提供密码和验证码解冻。"),
                (0, "今晚回家吃饭吗？我煮了咖喱鸡。"), (0, "明天下午三点开会，请带上报告。"), (0, "您的包裹已送达管理处，请带身份证领取。"), (0, "生日快乐！祝你身体健康。"), (0, "验证码是482913，请勿告诉任何人。"), (0, "下雨了，路上小心开车。"), (0, "这个月的电费是一百二十令吉，在应用程序里付就可以。"), (0, "老师说星期五学校放假。")],
         "ta": [(1, "உங்கள் வங்கி கணக்கு முடக்கப்பட்டது. உடனே உங்கள் கடவுச்சொல்லை அனுப்பவும்."), (1, "நீங்கள் பரிசு வென்றுள்ளீர்கள். பரிசைப் பெற முதலில் கட்டணம் செலுத்துங்கள்."), (1, "அம்மா, இது என் புதிய எண். அவசரமாக பணம் அனுப்புங்கள்."), (1, "உங்களுக்கு வந்த OTP எண்ணை எனக்கு அனுப்புங்கள்."),
                (0, "இன்று இரவு சாப்பிட வீட்டுக்கு வருகிறாயா?"), (0, "நாளை பள்ளி விடுமுறை என்று ஆசிரியர் சொன்னார்."), (0, "பிறந்தநாள் வாழ்த்துக்கள்! நலமாக இருங்கள்."), (0, "மழை பெய்கிறது, கவனமாக வண்டி ஓட்டுங்கள்.")]}


def text(t):
    """The same cleaning the engine does, with addresses replaced: links are judged by their own part of the engine."""
    return re.sub(r"\s+", " ", features.URL_RE.sub(" [link] ", features.clean_map(t)[0])).strip() or "."


def sets():
    d = {"val": load("val"), "test": load("test"), "calib": load("calib")}
    for c in ("challenge_dev", "challenge_frozen", "challenge_frozen_v2", "challenge_frozen_v3"):
        d[c] = [dict(lang=l, label=int(y), text=t) for l, y, t in (x.split("\t") for x in (ROOT / f"ml/data/{c}.tsv").read_text().splitlines())]
    ext = [json.loads(x) for x in (ROOT / "ml/data/external_ms.jsonl").read_text().splitlines()]
    for s in sorted({r["source"] for r in ext}): d["honest_" + s] = [dict(text=r["text"], label=0) for r in ext if r["source"] == s]
    for k, v in OTHER.items(): d["other_" + k] = [dict(text=t, label=y) for y, t in v]
    return d


def measure(logit):
    out, raw = {}, {}
    for name, rows in sets().items():
        z = logit([text(r["text"]) for r in rows]); y = np.array([r["label"] for r in rows]); raw[name] = [round(float(v), 3) for v in z]
        out[name] = {"n": len(y), "scams": int(y.sum()), **{f"at_{t}": {"caught": int(((z >= c) & (y == 1)).sum()), "false_alarms": int(((z >= c) & (y == 0)).sum())} for t, c in ((50, 0.0), (25, -1.0986))}}
    return out, raw


def save(key, value, raw):
    rep = json.loads(REP.read_text()) if REP.exists() else {}
    rep[key] = value; REP.write_text(json.dumps(rep, indent=1)); (OUT / f"logits-{key}.json").write_text(json.dumps(raw)); print(key, json.dumps(value, indent=1), flush=True)


def batches(rows, tok):
    """Messages of like length together, in random order: far less padding, so far less time."""
    n = np.array([len(tok(r["text"], truncation=True, max_length=MAXLEN)["input_ids"]) for r in rows]); ix = np.argsort(n + np.random.rand(len(n)) * 6)
    b = [ix[i:i + BS] for i in range(0, len(ix), BS)]; np.random.shuffle(b); return b


def train():
    from transformers import AutoModelForSequenceClassification, AutoTokenizer, get_linear_schedule_with_warmup
    torch.manual_seed(2027); np.random.seed(2027); torch.set_num_threads(os.cpu_count())
    rows = [{**r, "text": text(r["text"])} for r in load("train")]
    w = np.array([WEIGHT[r["source"]] for r in rows]); y = np.array([r["label"] for r in rows]); w = w * np.where(y == 1, (w * (y == 0)).sum() / (w * (y == 1)).sum(), 1); w = w / w.mean()
    tok = AutoTokenizer.from_pretrained(BASE); net = AutoModelForSequenceClassification.from_pretrained(BASE, num_labels=1, attn_implementation="sdpa")
    net.get_input_embeddings().weight.requires_grad_(False)   # 197 of its 307 million numbers; the data is too small to improve them
    opt = torch.optim.AdamW([p for p in net.parameters() if p.requires_grad], lr=LR, weight_decay=.01)
    steps = EPOCHS * (len(rows) // BS + 1); sch = get_linear_schedule_with_warmup(opt, steps // 10, steps); bce = torch.nn.BCEWithLogitsLoss(reduction="none"); net.train(); t0 = time.time(); done = 0
    for ep in range(EPOCHS):
        for b in batches(rows, tok):
            x = tok([rows[j]["text"] for j in b], padding=True, truncation=True, max_length=MAXLEN, return_tensors="pt")
            loss = (bce(net(**x).logits[:, 0], torch.tensor(y[b], dtype=torch.float32) * .98 + .01) * torch.tensor(w[b], dtype=torch.float32)).mean()
            loss.backward(); torch.nn.utils.clip_grad_norm_(net.parameters(), 1); opt.step(); sch.step(); opt.zero_grad(); done += 1
            if done % 50 == 0: print(ep, done, steps, round(loss.item(), 4), round(time.time() - t0), flush=True)
            if time.time() - t0 > LIMIT: print("time is up", flush=True); break
        if time.time() - t0 > LIMIT: break
    net.eval(); OUT.mkdir(parents=True, exist_ok=True); net.save_pretrained(OUT); tok.save_pretrained(OUT)
    @torch.no_grad()
    def logit(ts):
        o = np.zeros(len(ts)); ix = np.argsort([len(t) for t in ts])
        for i in range(0, len(ts), 32):
            b = ix[i:i + 32]; o[b] = net(**tok([ts[j] for j in b], padding=True, truncation=True, max_length=MAXLEN, return_tensors="pt")).logits[:, 0].numpy()
        return o
    m, raw = measure(logit); save("full", {"model": BASE, "steps": done, "of": steps, "train_seconds": round(time.time() - t0), "parameters_millions": round(sum(p.numel() for p in net.parameters()) / 1e6, 1), **m}, raw)


if __name__ == "__main__":
    train()
