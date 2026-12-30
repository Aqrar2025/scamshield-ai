"""Static URL analysis. Never opens the URL. Mirrored by UrlAnalyzer.kt."""
import math
import re
import unicodedata
from dataclasses import dataclass, field

from .data import detection

HOMO = str.maketrans({"а": "a", "е": "e", "о": "o", "р": "p", "с": "c", "х": "x", "у": "y", "і": "i", "ӏ": "l", "ո": "n", "ѕ": "s", "ԁ": "d", "ɡ": "g", "ь": "b", "к": "k", "м": "m", "т": "t", "н": "h", "в": "b", "α": "a", "ο": "o", "ν": "v", "ı": "i", "ḿ": "m", "ḅ": "b"})


@dataclass
class Parsed:
    raw: str
    scheme: str = ""
    userinfo: str = ""
    host: str = ""
    port: str = ""
    path: str = ""
    query: str = ""
    ok: bool = False
    domain: str = ""


@dataclass
class UrlResult:
    url: str
    parsed: Parsed
    score: int
    indicators: list = field(default_factory=list)  # (id, params)
    official: str | None = None
    clear: bool = False  # official, and nothing in the address leads elsewhere


def registrable(host: str) -> str:
    labels = host.split(".")
    if len(labels) <= 2:
        return host
    return ".".join(labels[-3:]) if ".".join(labels[-2:]) in detection()["suffixes"] else ".".join(labels[-2:])


def parse(raw: str) -> Parsed:
    p = Parsed(raw=raw)
    s = raw.strip().rstrip(".,;:!?)]}'\"")
    m = re.match(r"^([a-zA-Z][a-zA-Z0-9+.-]*)://", s)
    if m:
        p.scheme, s = m.group(1).lower(), s[m.end():]
    s = s.split("#", 1)[0]
    cut = re.search(r"[/?]", s)
    auth, rest = (s[:cut.start()], s[cut.start():]) if cut else (s, "")
    if "@" in auth:
        p.userinfo, auth = auth.rsplit("@", 1)
    if m2 := re.search(r":(\d+)$", auth):
        p.port, auth = m2.group(1), auth[:m2.start()]
    p.host = auth.lower().strip(".")
    p.path, _, p.query = rest.partition("?")
    p.ok = bool(re.match(r"^[^\s/?#@:]+\.[^\s/?#@:.]{2,}$", p.host)) or is_ip(p.host)
    p.domain = p.host if is_ip(p.host) else registrable(p.host)
    return p


def is_ip(h: str) -> bool:
    if re.match(r"^\d{8,10}$", h) or re.match(r"^0x[0-9a-f]{8}$", h):
        return True
    q = h.split(".")
    return len(q) == 4 and all(x.isdigit() and int(x) < 256 for x in q)


def decode_puny(host: str) -> str:
    out = []
    for lab in host.split("."):
        if lab.startswith("xn--"):
            try:
                lab = lab[4:].encode("ascii").decode("punycode")
            except (UnicodeError, ValueError):
                pass
        out.append(lab)
    return ".".join(out)


def skeleton(s: str) -> str:
    s = "".join(c for c in unicodedata.normalize("NFD", s.translate(HOMO)) if unicodedata.category(c) != "Mn")
    s = s.replace("rn", "m").replace("vv", "w")
    return s.translate(str.maketrans("0134567", "oleasgt"))


def edit1(a: str, b: str) -> bool:
    if a == b or abs(len(a) - len(b)) > 1:
        return False
    if len(a) == len(b):
        d = [i for i in range(len(a)) if a[i] != b[i]]
        return len(d) == 1 or (len(d) == 2 and d[1] == d[0] + 1 and a[d[0]] == b[d[1]] and a[d[1]] == b[d[0]])
    if len(a) > len(b):
        a, b = b, a
    i = 0
    while i < len(a) and a[i] == b[i]:
        i += 1
    return a[i:] == b[i + 1:]


def find_brand(p: Parsed) -> tuple[dict | None, bool]:
    """(brand, is_official)"""
    D = detection()
    for b in D["brands"]:
        if any(p.host == d or p.host.endswith("." + d) for d in b["domains"]):
            return b, True
    host = decode_puny(p.host)
    skel = skeleton(host)
    parts = [x for x in re.split(r"[.\-]", skel) if x]
    joined = re.sub(r"[.\-]", "", skel)
    for b in D["brands"]:
        for t in b["tokens"]:
            st = skeleton(t)
            if st in parts or (len(st) >= 6 and st in joined):
                return b, False
            if len(st) >= 6 and any(edit1(x, st) for x in parts):
                return b, False
            if len(st) >= 4 and any(x.startswith(st) and x[len(st):] in ("my", "bank", "online", "secure", "login", "malaysia", "verify", "support", "clicks") for x in parts):
                return b, False
    return None, False


def analyze(raw: str, domain_age_days: int | None = None) -> UrlResult:
    D = detection()
    p = parse(raw)
    ind: list[tuple[str, dict]] = []
    if not p.ok:
        return finish(raw, p, [("malformed", {})], None)
    brand, official = find_brand(p)
    decoded = decode_puny(p.host)
    if official:
        ind.append(("official_domain", {"brand": brand["name"]}))
    elif brand:
        ind.append(("brand_lookalike", {"brand": brand["name"], "official": brand["domains"][0]}))
    if any(ord(c) > 127 for c in decoded):
        scripts = any(c in "".join(map(chr, HOMO)) for c in decoded)
        ind.append(("homograph" if scripts else "punycode", {}))
    elif "xn--" in p.host:
        ind.append(("punycode", {}))
    if is_ip(p.host):
        ind.append(("ip_host", {}))
    if p.userinfo:
        ind.append(("userinfo", {"host": p.host}))
    if p.domain in D["shorteners"] or p.host in D["shorteners"]:
        ind.append(("shortener", {}))
    tld = p.host.rsplit(".", 1)[-1]
    if tld in D["riskyTlds"]:
        ind.append(("risky_tld", {"tld": tld}))
    if not is_ip(p.host):
        extra = p.host[: -len(p.domain)].rstrip(".")
        if len([x for x in extra.split(".") if x]) >= 3:
            ind.append(("many_subdomains", {"domain": p.domain}))
        if p.host.count("-") >= 2:
            ind.append(("many_hyphens", {}))
    if p.scheme == "http":
        ind.append(("no_https", {}))
    elif p.scheme == "https":
        ind.append(("https_note", {}))
    if not official:
        chunks = re.split(r"[^a-z0-9]+", (p.host + p.path).lower())
        words = sorted({w for w in D["sensitiveWords"] if w in chunks or (len(w) >= 5 and any(w in c for c in chunks))})[:3]
        if words:
            ind.append(("sensitive_words", {"words": ", ".join(words)}))
    params = [q.partition("=") for q in p.query.split("&") if q]
    if any(k.lower() in D["redirectParams"] and re.search(r"(?:https?(?::|%3a)|//|%2f%2f|\.[a-z]{2,}/)", v.lower()) for k, _, v in params):
        ind.append(("redirect_param", {}))
    if any(k.lower() in D["personalParams"] and v for k, _, v in params):
        ind.append(("personal_param", {}))
    if p.port and p.port not in ("80", "443"):
        ind.append(("odd_port", {"port": p.port}))
    if p.path.lower().endswith(".apk"):
        ind.append(("apk_download", {}))
    if len(raw) > 120:
        ind.append(("very_long", {}))
    if domain_age_days is not None:
        k = "new_domain" if domain_age_days < 30 else "young_domain" if domain_age_days < 180 else "older_domain"
        ind.append((k, {"days": str(domain_age_days)}))
    return finish(raw, p, ind, brand if official else None)


def finish(raw, p, ind, brand) -> UrlResult:
    w = detection()["urlIndicators"]
    s = sum(w[i]["weight"] for i, _ in ind)
    score = round(100 * (1 - math.exp(-s)))
    # A real address can still send people on, or serve an app that someone else put there. Only our own app comes from our own address.
    doubt = {"redirect_param", "userinfo"} | (set() if brand and brand.get("trust") == "own" else {"apk_download"})
    clear = bool(brand) and not any(i in doubt for i, _ in ind)
    return UrlResult(raw, p, min(score, 10) if clear else score, ind, brand["name"] if brand else None, clear)
