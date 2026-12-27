"""scam.ai checks (https://scam.ai/docs). Used by the server only: the key never reaches the app.

scam.ai opens suspicious pages in its own sandbox, so this server never visits an address itself. Its answer is shown
as its own finding with its own sources. It can raise a score. It never lowers one and never counts as an official list.
"""
import logging
import re
import threading
import time
from dataclasses import dataclass, field

import httpx

from ..config import settings
from ..engine import features, get_analyzer, phone, qr
from ..engine.data import detection
from ..security import keyed_hash

log = logging.getLogger("scamshield.scamai")
VERDICTS = {"LIKELY_SCAM", "SUSPICIOUS", "NO_SCAM_SIGNS", "INCONCLUSIVE"}
TITLE = {
    "LIKELY_SCAM": {"en": "scam.ai: likely a scam", "ms": "scam.ai: berkemungkinan penipuan"},
    "SUSPICIOUS": {"en": "scam.ai: suspicious", "ms": "scam.ai: mencurigakan"},
    "NO_SCAM_SIGNS": {"en": "scam.ai found no scam signs", "ms": "scam.ai tidak menemui tanda penipuan"},
    "INCONCLUSIVE": {"en": "scam.ai could not decide", "ms": "scam.ai tidak dapat memutuskan"},
}
NOT_PROOF = {"en": "No signs found is not proof that it is safe.", "ms": "Tiada tanda ditemui bukan bukti ia selamat."}


@dataclass
class Check:
    state: str                      # checked | not_set_up | limit | no_credit | failed | not_applicable
    verdict: str = ""
    score: float = 0.0
    summary: str = ""
    reasons: list[tuple[str, str]] = field(default_factory=list)   # (text, source credit)
    visited: bool = False


def _mask(text: str) -> str:
    """Blanks card, MyKad and account numbers and one-time codes. Length is kept so the wording is not disturbed."""
    def x(m):
        return re.sub(r"\d", "X", m.group(0))
    text = re.sub(r"\b\d{6}[- ]?\d{2}[- ]?\d{4}\b(?!\d)", lambda m: m.group(0) if m.group(0).startswith(("60", "01", "+")) and "-" not in m.group(0) else x(m), text)   # MyKad
    text = re.sub(r"\b(?:\d[ -]?){13,19}\b", x, text)                                    # cards
    text = re.sub(r"(?i)\b(?:otp|tac|pin|code|kod|cvv|password|kata laluan)\b\D{0,25}\d{3,8}\b", x, text)
    text = re.sub(r"(?i)\b\d{4,8}\b(?=\D{0,30}\b(?:otp|tac|pin|code|kod|is your|ialah)\b)", x, text)
    return re.sub(r"(?i)\b(?:acc(?:ount)?|akaun|a/c)\b\D{0,15}(?:\d[ -]?){8,17}", x, text)


def _clean_url(u: str) -> str:
    """Blanks values that identify a person (email, phone, token) and any login before an @."""
    names = "|".join(map(re.escape, detection()["personalParams"]))
    u = re.sub(rf"(?i)([?&](?:{names})=)[^&#]+", r"\1x", u.strip())
    u = re.sub(r"^(https?://)[^/@?#]+@", r"\1", u, flags=re.I)
    return u if re.match(r"(?i)https?://", u) else "http://" + u


def request_body(kind: str, content: str, language: str, home: str) -> dict | None:
    """What is sent, or None when there is nothing scam.ai can check (Wi-Fi and payment codes are never sent)."""
    if kind == "qr":
        k, info = qr.classify(content)
        kind, content = {"url": ("url", content.strip()), "text": ("message", content), "phone": ("phone", str(info.get("name", "")))}.get(k, ("", ""))
    if kind == "url":
        b = {"urls": [_clean_url(content)[:2048]]}
    elif kind == "phone":
        r = phone.analyze(content, home)
        if not r.valid or r.kind == "short_code":
            return None
        b = {"phones": [r.e164]}
    elif kind == "message":
        text = features.URL_RE.sub(lambda m: _clean_url(m.group(0)) if "?" in m.group(0) or "@" in m.group(0) else m.group(0), content)
        b = {"text": _mask(text)[:10_000]}
    else:
        return None
    return {**b, "region": home if re.fullmatch(r"[A-Z]{2}", home) else "MY", "language": "ms" if language == "ms" else "en"}


class Client:
    def __init__(self):
        self.lock = threading.Lock()
        self.cache: dict[str, tuple[float, Check]] = {}
        self.day, self.used, self.paused_until, self.pause = 0, 0, 0.0, ""

    def state(self) -> str:
        if not settings().scamai_api_key:
            return "not_set_up"
        with self.lock:
            if time.monotonic() < self.paused_until:
                return self.pause
            if self.day == int(time.time() // 86400) and self.used >= settings().scamai_daily_limit:
                return "limit"
        return "active"

    def _reserve(self) -> bool:
        with self.lock:
            today = int(time.time() // 86400)
            if self.day != today:
                self.day, self.used = today, 0
            if self.used >= settings().scamai_daily_limit:
                return False
            self.used += 1
            return True

    def _hold(self, why: str, seconds: float):
        with self.lock:
            self.pause, self.paused_until = why, time.monotonic() + seconds

    def check(self, kind: str, content: str, language: str = "en", home: str = "MY") -> Check:
        """Never raises. A failed check is reported as failed, not as a clean result."""
        s = self.state()
        if s != "active":
            return Check(s)
        body = request_body(kind, content, language, home)
        if body is None:
            return Check("not_applicable")
        key = keyed_hash(repr(sorted(body.items())))
        with self.lock:
            hit = self.cache.get(key)
        if hit and hit[0] > time.monotonic():
            return hit[1]
        if not self._reserve():
            return Check("limit")
        c = self._call(body)
        if c.state == "checked":
            with self.lock:
                if len(self.cache) > 2000:
                    self.cache.clear()
                self.cache[key] = (time.monotonic() + 600, c)
        return c

    def _call(self, body: dict) -> Check:
        try:
            r = httpx.post(settings().scamai_url, json=body, headers={"x-api-key": settings().scamai_api_key, "X-Check-Keep": "no"}, timeout=settings().scamai_timeout)
            if r.status_code == 402:
                self._hold("no_credit", 600)
                return Check("no_credit")
            if r.status_code == 429:
                self._hold("limit", 60)
                return Check("limit")
            if r.status_code in (401, 403):
                self._hold("failed", 60)
            if r.status_code != 200:
                log.warning("scam.ai answered %s", r.status_code)   # never the body: it may repeat the input
                return Check("failed")
            return parse(r.json())
        except (httpx.HTTPError, ValueError, KeyError, TypeError, AttributeError) as e:
            log.warning("scam.ai check failed: %s", type(e).__name__)
            return Check("failed")


def parse(d: dict) -> Check:
    v = d["verdict"]
    if d.get("status") != "done" or v not in VERDICTS:
        return Check("failed")
    reasons = []
    for x in (d.get("reasons") or [])[:3]:
        if t := str(x.get("text") or "").strip():
            reasons.append((t[:400], str((x.get("source") or {}).get("name") or "")[:80]))
    return Check("checked", v, max(0.0, min(1.0, float(d.get("score") or 0))), str(d.get("summary") or d.get("title") or "")[:400], reasons, bool(d.get("visited_page")))


def fuse(r: dict, c: Check, thresholds: dict | None = None) -> dict:
    """Adds the check to a result. Raises the score to at least 80 for a likely scam and 50 for a suspicious item."""
    r["details"]["scamai"] = c.verdict if c.state == "checked" else c.state
    if c.state != "checked":
        return r
    r["details"]["scamai_page"] = str(c.visited).lower()
    bad = c.verdict in ("LIKELY_SCAM", "SUSPICIOUS")
    floor = {"LIKELY_SCAM": max(80, round(100 * c.score)), "SUSPICIOUS": 50 + round(24 * max(0.0, min(1.0, (c.score - .4) / .4)))}.get(c.verdict, 0)
    same = lambda t: {"en": t, "ms": t}  # noqa: E731  scam.ai answers in the language we asked for
    credit = lambda t, s: f"{t} ({s})" if s else t  # noqa: E731
    first = c.reasons[0] if c.reasons else (c.summary, "")
    found = [{"id": "scamai", "source": "scamai", "status": "suspicion" if bad else "info", "title": TITLE[c.verdict], "why": same(credit(*first)) if bad and first[0] else NOT_PROOF, "evidence": "", "weight": round(c.score * 2, 2) if bad else 0}]
    if bad:
        found += [{"id": f"scamai_{i}", "source": "scamai", "status": "suspicion", "title": {"en": "scam.ai also noted", "ms": "scam.ai turut mencatat"}, "why": same(credit(*x)), "evidence": "", "weight": .5} for i, x in enumerate(c.reasons[1:], 2)]
    at = sum(1 for i in r["indicators"] if i["status"] in ("confirmed", "unverified"))
    r["indicators"][at:at] = found
    if floor > r["score"]:
        r["contributions"] = {**r["contributions"], "scamai": round(floor - sum(r["contributions"].values()), 1)}
        r["score"] = floor
        if r["category"] == "none":
            r["category"] = {"url": "phishing", "phone": "phone"}.get(r["type"], "general")
        r["confidence"] = "high" if c.score >= .9 else "medium"
        get_analyzer().relevel(r, thresholds)
    return r


CLIENT = Client()
