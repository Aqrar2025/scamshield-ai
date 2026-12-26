"""QR payload identification, including EMVCo / DuitNow payment codes. Mirrored by QrAnalyzer.kt."""
import re


def crc16(s: str) -> str:
    c = 0xFFFF
    for b in s.encode("utf-8"):
        c ^= b << 8
        for _ in range(8):
            c = ((c << 1) ^ 0x1021) & 0xFFFF if c & 0x8000 else (c << 1) & 0xFFFF
    return f"{c:04X}"


def tlv(s: str) -> dict[str, str] | None:
    out, i = {}, 0
    while i + 4 <= len(s):
        tag, ln = s[i:i + 2], s[i + 2:i + 4]
        if not (tag.isdigit() and ln.isdigit()) or i + 4 + int(ln) > len(s):
            return None
        out[tag] = s[i + 4:i + 4 + int(ln)]
        i += 4 + int(ln)
    return out if i == len(s) else None


def classify(payload: str) -> tuple[str, dict]:
    p = payload.strip()
    low = p.lower()
    if p.startswith("000201"):
        f = tlv(p)
        if f is None:
            return "payment", {"crc_ok": False, "name": "", "city": "", "country": "", "amount": "", "currency": ""}
        ok = p[-8:-4] == "6304" and crc16(p[:-4]) == p[-4:].upper()
        return "payment", {"crc_ok": ok, "name": f.get("59", "").strip(), "city": f.get("60", "").strip(), "country": f.get("58", ""), "amount": f.get("54", ""), "currency": f.get("53", "")}
    if low.startswith(("http://", "https://", "www.")):
        return "url", {}
    if re.match(r"^(?:tel|sms|smsto):", low):
        return "phone", {"name": re.split(r"[:?]", p)[1]}
    if low.startswith("wifi:"):
        m = re.search(r"S:([^;]*)", p)
        return "wifi", {"name": m.group(1) if m else ""}
    if re.match(r"^[a-z0-9-]+(\.[a-z0-9-]+)*\.[a-z]{2,}(/\S*)?$", low):
        return "url", {}
    return "text", {}
