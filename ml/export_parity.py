"""Write shared/parity.json: Python engine outputs that the Kotlin engine must reproduce in unit tests."""
import json, sys
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]; sys.path.insert(0, str(ROOT / "backend"))
from app.engine import Intel, get_analyzer  # noqa: E402
from app.engine.qr import crc16  # noqa: E402

def emv(name, city="KUALA LUMPUR", cc="MY", amt=None):
    f = lambda t, v: f"{t}{len(v):02d}{v}"
    s = f("00", "01") + f("01", "11") + f("26", f("00", "A0000006150001") + f("01", "501664")) + f("52", "5812") + f("53", "458") + (f("54", amt) if amt else "") + f("58", cc) + (f("59", name) if name else "") + f("60", city) + "6304"
    return s + crc16(s)

def main():
    an = get_analyzer(); lines = []
    for f in ("challenge_dev", "challenge_frozen", "challenge_frozen_v2", "challenge_frozen_v3"):
        lines += [l.split("\t")[2] for l in (ROOT / f"ml/data/{f}.tsv").read_text().splitlines()]
    extra = ["", "ok", "Tahniah! Anda menang RM5000. Klik http://maybank2u-claim.xyz/login dan masukkan TAC dalam masa 24 jam", "Y\u200bour acc\u200bount is susp\u200bended. V3rify at http://c1mb-secure.top/login", "Maybank: TAC 482913 for transfer RM200. Never share your TAC with anyone.",
             "Ｆｒｅｅ gift ﬁle’s “here” café", "Send me the 0TP n0w", "Mak, ini nombor baru saya.\nTelefon rosak. Boleh transfer RM500 dulu?", "Install JPJ.apk to view summons", "😀 Hi! Jom makan 😀 bayar RM20 dahulu", "你好，请点击 http://xn--mybank-3nf.com"]
    extra_in = json.loads((ROOT / "ml/data/parity_inputs.json").read_text()); urls = extra_in["urls"]
    phones = ["997", "012-345 6789", "+234 803 123 4567", "1300885465", "1-300-88-5465", "0123", "+60 11-1111 1111", "03-8000 8000", "+1 900 555 0199", "+44 20 7946 0958", "abc", "+65 6123 4567", "6581234567", "447911123456", "+1 212 555 0123", "+62 812 3456 7890", "+971 50 123 4567", "2348031234567", "+86 138 0013 8000", "+8110", "0044 7911 123456"]
    homes = [("SG", "81234567"), ("GB", "07911 123456"), ("ID", "0812-3456-7890"), ("US", "(212) 555-0123"), ("SG", "+60 12-345 6789"), ("IN", "997"), ("XX", "012-345 6789")]
    qrs = [emv("KEDAI KOPI ALI"), emv("KEDAI KOPI ALI").replace("ALI", "ABU"), emv(""), emv("PT TOKO", "JAKARTA", "ID", "50000")] + extra_in["qr"]
    slim = lambda r: {"score": r["score"], "level": r["level"], "category": r["category"], "confidence": r["confidence"], "indicators": [i["id"] for i in r["indicators"]], "highlights": [[h["start"], h["end"], h["indicator"]] for h in r["highlights"]], "actions": r["actions"], "contributions": r["contributions"], "details": r["details"]}
    out = {"message": [], "url": [], "phone": [], "qr": [], "intel": []}
    for t in lines + extra:
        s = an.signals(t); out["message"].append({"in": t, "logit": round(s["logit"], 6), "rule_sum": round(s["rule_sum"], 6), **slim(an.message(t))})
    for k, xs in (("url", urls), ("phone", phones), ("qr", qrs)):
        for x in xs: out[k].append({"in": x, **slim(getattr(an, k)(x))})
    i1 = Intel(confirmed=[{"source": "BNM", "name": "Example Fake Fund"}]); i2 = Intel(community_reports=3); i3 = Intel(domain_age_days=5)
    out["intel"] = [{"kind": "confirmed", "in": "https://example.com", **slim(an.url("https://example.com", i1))}, {"kind": "community3", "in": "0123456789", **slim(an.phone("0123456789", i2))}, {"kind": "age5", "in": "https://example.com", **slim(an.url("https://example.com", i3))}]
    for home, x in homes: out["phone"].append({"in": x, "home": home, **slim(an.phone(x, home=home))})
    (ROOT / "shared/parity.json").write_text(json.dumps(out, ensure_ascii=False, indent=0))
    print({k: len(v) for k, v in out.items()})
    for k in ("url", "phone", "qr", "intel"):
        for r in out[k]: print(k, r["in"][:60], r["score"], r["level"], r["category"], r["indicators"])
main()
