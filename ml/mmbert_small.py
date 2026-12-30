"""Make the fine-tuned mmBERT small enough for a phone, and measure what every step costs.

python ml/mmbert_small.py              after ml/mmbert.py
DRY=1 python ml/mmbert_small.py        with the untrained model: only sizes, speed and how closely the small versions follow the big one

1. Drop the word pieces that Malay, English, Chinese and Tamil messages do not use. Most of the model is that table of 256,000 pieces.
2. Export to ONNX, the format a phone runs. 3. Store the numbers in 8 bits, or 4.
"""
import collections, json, os, sys, time
from pathlib import Path
import numpy as np, torch
sys.path.insert(0, str(Path(__file__).resolve().parent))
import mmbert as mm  # noqa: E402
from train import load  # noqa: E402
import onnxruntime as ort  # noqa: E402
from transformers import AutoModelForSequenceClassification, AutoTokenizer, PreTrainedTokenizerFast  # noqa: E402

DRY, KEEP = bool(os.environ.get("DRY")), int(os.environ.get("KEEP", 40000)); SRC = mm.BASE if DRY else mm.OUT; DST = mm.ROOT / "ml/checkpoints/mmbert-small"; DST.mkdir(parents=True, exist_ok=True)
REP = mm.ROOT / "ml/reports/mmbert-small.json"; rep = {"dry_run": DRY}
def note(k, v): rep[k] = v; REP.write_text(json.dumps(rep, indent=1, ensure_ascii=False)); print(k, json.dumps(v, ensure_ascii=False), flush=True)


def wiki(lang, n):
    from datasets import load_dataset
    out = []
    for r in load_dataset("wikimedia/wikipedia", "20231101." + lang, split="train", streaming=True):
        out.append(mm.text(r["text"][:600]))
        if len(out) >= n: break
    return out


def prune(net, tok):
    j = json.loads(tok.backend_tokenizer.to_str()); vocab = j["model"]["vocab"]; name = {i: t for t, i in vocab.items()}; size = net.config.vocab_size
    ours = collections.Counter(i for r in load("train") + load("val") for i in tok(mm.text(r["text"]))["input_ids"]); common = collections.Counter()
    for lang, n in (("ms", 15000), ("simple", 15000), ("zh", 10000), ("ta", 6000)):
        c = collections.Counter(i for ids in tok(wiki(lang, n), truncation=True, max_length=400)["input_ids"] for i in ids); s = sum(c.values()); print(lang, len(c), "pieces")
        for i, v in c.items(): common[i] += v / s
    keep = set(ours) | {a["id"] for a in j["added_tokens"] if a["special"]} | {i for i, t in name.items() if len(t) == 1 and (ord(t) < 0x250 or 0xB80 <= ord(t) < 0xC00) or (len(t) == 6 and t.startswith("<0x"))}
    merges = [m if isinstance(m, list) else m.split(" ", 1) for m in j["model"]["merges"]]; parts = {}
    for a, b in merges: parts.setdefault(vocab[a + b], set()).update((vocab[a], vocab[b]))   # a piece can be put together in several ways; all of them must stay
    def add(i):
        todo = [i]
        while todo:
            k = todo.pop()
            for p in parts.get(k, ()):
                if p not in keep: keep.add(p); todo.append(p)
            keep.add(k)
    for i in list(keep): add(i)
    for i, _ in common.most_common():
        if len(keep) >= KEEP: break
        if i not in keep: add(i)
    order = sorted(keep); new = {o: n for n, o in enumerate(order)}; names = {name[i] for i in order if i in name}
    j["model"]["vocab"] = {t: new[i] for t, i in vocab.items() if i in new}
    j["model"]["merges"] = [m for m in merges if m[0] in names and m[1] in names and m[0] + m[1] in names]
    j["added_tokens"] = [{**a, "id": new[a["id"]]} for a in j["added_tokens"] if a["special"]]   # not "<table>" and the like: here they are only text
    def ids(x):
        if isinstance(x, dict):
            if set(x) >= {"id", "ids", "tokens"}: x["ids"] = [new[i] for i in x["ids"]]
            for v in x.values(): ids(v)
        elif isinstance(x, list):
            for v in x: ids(v)
    ids(j["post_processor"])
    from tokenizers import Tokenizer
    small = PreTrainedTokenizerFast(tokenizer_object=Tokenizer.from_str(json.dumps(j, ensure_ascii=False)), **{k: v for k, v in tok.special_tokens_map.items() if isinstance(v, str)})
    small.model_input_names = ["input_ids", "attention_mask"]
    old = net.get_input_embeddings().weight.data; e = torch.nn.Embedding(len(order), old.shape[1]); e.weight.data = old[torch.tensor(order)].clone(); net.set_input_embeddings(e); net.config.vocab_size = len(order)
    for k in ("pad_token_id", "bos_token_id", "eos_token_id", "cls_token_id", "sep_token_id"):
        v = getattr(net.config, k, None)
        if v is not None: setattr(net.config, k, new.get(v, 0))
    export(DST / "pieces.txt", {t: i for t, i in j["model"]["vocab"].items()}, j["model"]["merges"], [new[tok.convert_tokens_to_ids(x)] for x in ("<bos>", "<eos>", "<unk>")])
    note("pieces", {"before": size, "after": len(order), "in_our_data": len(ours), "merges": len(j["model"]["merges"])}); return small


def export(path, vocab, merges, special):
    """The same table for the app (Pieces.kt): counts, then one piece a line, then which two pieces join, best first. No message
    still has a line break when it gets here, so pieces with one are left empty."""
    names = [""] * (max(vocab.values()) + 1)
    for t, i in vocab.items(): names[i] = "" if "\n" in t or "\r" in t else t
    m = [(vocab[a], vocab[b]) for a, b in merges if names[vocab[a]] and names[vocab[b]]]
    path.write_text(" ".join(map(str, [len(names), len(m), *special])) + "\n" + "\n".join(names) + "\n" + "\n".join(f"{a} {b}" for a, b in m) + "\n", newline="\n")


def windows(one, small, ts, step=96):
    """A long message in overlapping parts, so that nothing after the first hundred words is lost. The strongest part counts."""
    out = []
    for t in ts:
        ids = small(t)["input_ids"][1:-1]; parts = [ids[i:i + mm.MAXLEN - 2] for i in range(0, max(1, min(len(ids), 6 * step) - (mm.MAXLEN - 2 - step)), step)] or [ids]
        out.append(max(one(None, p) for p in parts))
    return np.array(out)


def main():
    torch.manual_seed(1); tok = AutoTokenizer.from_pretrained(SRC); net = AutoModelForSequenceClassification.from_pretrained(SRC, num_labels=1, attn_implementation="eager").eval()
    texts = [mm.text(r["text"]) for r in load("val")][:400] + [t for v in mm.OTHER.values() for _, t in v]
    texts = [t if isinstance(t, str) else t[1] for t in texts]
    @torch.no_grad()
    def big(ts, k): return np.array([net(**k(t, truncation=True, max_length=mm.MAXLEN, return_tensors="pt")).logits[0, 0].item() for t in ts])
    a = big(texts, tok); small = prune(net, tok); b = big(texts, small); note("pruned", {"largest_change": round(float(abs(a - b).max()), 4), "same_pieces": float(np.mean([tok.tokenize(t) == small.tokenize(t) for t in texts]))})
    small.save_pretrained(DST); x = small("Tahniah! Anda menang RM5,000", return_tensors="pt"); f32 = DST / "f32.onnx"
    class Net(torch.nn.Module):
        def __init__(s): super().__init__(); s.net = net
        def forward(s, input_ids, attention_mask): return s.net(input_ids=input_ids, attention_mask=attention_mask).logits[:, 0]
    axes = {"input_ids": {0: "b", 1: "n"}, "attention_mask": {0: "b", 1: "n"}, "logit": {0: "b"}}; arg = (x["input_ids"], x["attention_mask"]); kw = dict(input_names=["input_ids", "attention_mask"], output_names=["logit"])
    try: torch.onnx.export(Net(), arg, str(f32), dynamic_axes=axes, opset_version=17, dynamo=False, **kw)
    except Exception as e:
        print("older exporter failed:", repr(e)[:300]); n = torch.export.Dim("n", min=2, max=512)
        torch.onnx.export(Net(), arg, str(f32), dynamo=True, dynamic_shapes={"input_ids": {1: n}, "attention_mask": {1: n}}, external_data=False, **kw)
    import onnx
    from onnxruntime.quantization import QuantType, quantize_dynamic
    from onnxruntime.quantization.matmul_nbits_quantizer import DefaultWeightOnlyQuantConfig, MatMulNBitsQuantizer
    files = {"f32": f32}
    def nbits(bits, table):
        p = DST / f"q{bits}.onnx"; q = MatMulNBitsQuantizer(onnx.load(str(f32)), algo_config=DefaultWeightOnlyQuantConfig(block_size=32, is_symmetric=True, accuracy_level=4, op_types_to_quantize=("MatMul",), bits=bits)); q.process(); t = DST / "t.onnx"; q.model.save_model_to_file(str(t))
        quantize_dynamic(str(t), str(p), op_types_to_quantize=["Gather"], weight_type=QuantType.QInt8); t.unlink(); files[f"q{bits}"] = p
    def int8(): p = DST / "int8.onnx"; quantize_dynamic(str(f32), str(p), op_types_to_quantize=["MatMul", "Gather"], weight_type=QuantType.QInt8, per_channel=True); files["int8"] = p
    for f in (int8, lambda: nbits(8, 8), lambda: nbits(4, 8)):
        try: f()
        except Exception as e: print("failed:", repr(e)[:400], flush=True)
    enc = lambda t: small(t, truncation=True, max_length=mm.MAXLEN, return_tensors="np")
    odd = ["", "a", "RM5,000 menang!!!", "€100 🎁 تهانينا", "ﬁnal ½ price ①", "<b>bold</b> <mask> [link]", "x" * 700, "我是警察，" * 90, "Zażółć gęślą jaźń", "\u200bT\u200bA\u200bC 482913", "a_b__c ▁ d"]
    cases = [{"text": t, "ids": enc(mm.text(t))["input_ids"][0].tolist()} for t in odd + [r["text"] for r in load("test")][::9] + [t for v in mm.OTHER.values() for _, t in v]]
    for k, p in files.items():
        o = ort.SessionOptions(); o.intra_op_num_threads = 2; s = ort.InferenceSession(str(p), o, providers=["CPUExecutionProvider"])
        def one(t, ids=None):
            z = np.array([[small.bos_token_id, *ids, small.eos_token_id]] if ids is not None else enc(t)["input_ids"], np.int64); return float(s.run(None, {"input_ids": z, "attention_mask": np.ones_like(z)})[0].reshape(-1)[0])
        t0 = time.time(); z = np.array([one(t) for t in texts]); ms = (time.time() - t0) / len(texts) * 1000
        note(k, {"mb": round(p.stat().st_size / 1e6, 1), "ms_per_message": round(ms, 1), "mean_change": round(float(abs(z - b).mean()), 3), "largest_change": round(float(abs(z - b).max()), 3)})
        if k == "q8": [c.update(logit=round(one(mm.text(c["text"])), 3)) for c in cases]; (DST / "cases.json").write_text(json.dumps(cases, ensure_ascii=False))
        if k == "q8" and not DRY: m, raw = mm.measure(lambda ts: windows(one, small, ts)); note("q8_windows_scores", m); (DST / "logits-q8-windows.json").write_text(json.dumps(raw))
        if not DRY and k != "f32":
            m, raw = mm.measure(lambda ts: np.array([one(t) for t in ts])); note(k + "_scores", m); (DST / f"logits-{k}.json").write_text(json.dumps(raw))


if __name__ == "__main__": main()
