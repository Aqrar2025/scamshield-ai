"""Turns raw input into an explainable analysis.

Pipeline: rules + language model + link analysis -> calibrated logistic fusion -> score 0-100.
Confirmed intelligence matches are handled separately and labelled as confirmed, never mixed with suspicion.
"""
import math
import re
from dataclasses import dataclass, field
from datetime import datetime, timezone
from functools import lru_cache

from . import features, phone, qr, signals, urls
from .data import detection, model
from .scamtype import scam_type

ENGINE_VERSION = "3.0.0"
# What stops a real address from speaking for a message: a second address that is hidden, or a mobile number to call instead.
MOBILE_RE = re.compile(r"(?<![0-9])(?:\+?60|0)1[0-9][- ]?[0-9]{3,4}[- ]?[0-9]{4}(?![0-9])")
HIDDEN_RE = re.compile(r"[a-z0-9-]+ ?(?:\.|\[\.\]|\(\.\)|\(dot\)|\[dot\]) ?[a-z]{2,}/|[a-z0-9-]+(?:\.|\[\.\]|\(\.\)|\(dot\)|\[dot\])[a-z]{2,}")


@dataclass
class Intel:
    """External evidence supplied by the caller."""
    confirmed: list[dict] = field(default_factory=list)   # {source, name}
    community_reports: int = 0
    domain_age_days: int | None = None


def _fill(t: dict, params: dict) -> dict:
    out = {}
    for lang, s in t.items():
        for k, v in params.items():
            s = s.replace("{" + k + "}", str(v))
        out[lang] = s
    return out


def sigmoid(x: float) -> float:
    return 1 / (1 + math.exp(-x)) if x >= 0 else math.exp(x) / (1 + math.exp(x))


CLEAR_RULE, CLEAR_LINK, WORDS_LEAST = 1.5, .6, -1.0


class Analyzer:
    def __init__(self):
        self.D = detection()
        self.M = model()
        self.common = frozenset(self.D["commonWords"].split())
        self.rules = [(r, [re.compile(p) for p in r["patterns"]], [re.compile(p) for p in r["suppress"]]) for r in self.D["rules"]]

    # ---------- signals ----------
    def rule_hits(self, text: str) -> list[dict]:
        """Matches on cleaned text, reported as offsets into the original so the UI can highlight them."""
        low, idx = features.clean_map(text)
        hits = []
        for r, pats, sup in self.rules:
            spans = []
            for s0, s1 in sentences(low):
                seg = low[s0:s1]
                if any(x.search(seg) for x in sup):
                    continue
                for p in pats:
                    spans += [(idx[s0 + m.start()][0], idx[s0 + m.end() - 1][1]) for m in p.finditer(seg) if m.end() > m.start()]
            if spans:
                hits.append({"rule": r, "spans": sorted(set(spans))})
        return hits if any(not h["rule"]["contextOnly"] for h in hits) else []

    def signals(self, text: str) -> dict:
        return signals.collect(self, text)

    @staticmethod
    def wording(s: dict) -> float:
        """What the words say, as log-odds. Clear evidence, such as a request for a code or a false address, cannot be talked away by words that sound ordinary."""
        clear = s["url"] >= CLEAR_LINK or any(h["rule"]["weight"] >= CLEAR_RULE for h in s["hits"])
        return max(WORDS_LEAST if clear else -6.0, min(6.0, s["logit"]))

    def fuse(self, s: dict) -> tuple[float, dict[str, float]]:
        f = self.M["fusion"] if self.M else {"intercept": -2.5, "language": 0.0, "rules": 1.6, "link": 2.0, "has_link": .3}
        parts = {"language": f["language"] * self.wording(s), "rules": f["rules"] * min(s["rule_sum"], 5.0),
                 "link": f["link"] * s["url"] + f["has_link"] * s["has_url"]}
        return sigmoid(f["intercept"] + sum(parts.values())), parts

    def sender(self, text: str, s: dict) -> str | None:
        """The one brand every link really belongs to, if nothing else in the message asks for anything a scam needs.

        Signs that are ordinary in such a notice stop counting. One that is not, such as asking for a code, keeps them all."""
        if not s["urls"] or not all(u.clear for u in s["urls"]):
            return None
        names = {u.official for u in s["urls"]}
        brand = next((b for b in self.D["brands"] if {b["name"]} == names), None)
        easy = self.D["eased"].get(brand.get("trust", "")) if brand else None
        rest = features.URL_RE.sub(" ", features.clean_map(text)[0])
        if not easy or MOBILE_RE.search(rest) or HIDDEN_RE.search(rest) or any(h["rule"]["id"] not in easy for h in s["hits"]):
            return None
        return brand["name"]

    # ---------- public API ----------
    def message(self, text: str, intel: Intel | None = None, thresholds: dict | None = None) -> dict:
        s = self.signals(text)
        sender = self.sender(text, s)
        if sender:
            s = {**s, "hits": [], "rule_sum": 0.0, "logit": min(s["logit"], 0.0)}
        p, parts = self.fuse(s)
        ind = []
        cat: dict[str, float] = {}
        for h in s["hits"]:
            r = h["rule"]
            ind.append(self._ind(r["id"], "rule", "suspicion", r["title"], r["why"], slice16(text, *h["spans"][0]), r["weight"]))
            for c, w in r["categories"].items():
                cat[c] = cat.get(c, 0) + w * r["weight"]
        for u in s["urls"]:
            for i, params in u.indicators:
                if i in ("https_note",):
                    continue
                d = self.D["urlIndicators"][i]
                ind.append(self._ind(i, "url", "suspicion" if d["weight"] else "info", d["title"], _fill(d["why"], params), u.url, d["weight"]))
            if u.score >= 50:
                cat["phishing"] = cat.get("phishing", 0) + u.score / 200
        mp = sigmoid(s["logit"])
        if self.M and mp >= .6 and s["words"]:
            top = ", ".join(w for w, v in [x for x in s["words"] if len(x[0]) > 2 and not x[0].startswith("xx")][:4] if v > 0)
            t = self.D["intelText"]
            ind.append(self._ind("model_language", "model", "suspicion", t["model_language"], _fill(t["model_language_why"], {"words": top}), top, round(mp, 2)))
        score = round(100 * p)
        if score >= 25 and self.M and self.M.get("category"):
            for c, q in scam_type(text, self.M["category"]):
                cat[c] = cat.get(c, 0) + 1.5 * q
        category = max(sorted(cat), key=lambda c: cat[c]) if cat and score >= 25 else ("general" if score >= 25 else "none")
        rule_p = 1 - math.exp(-s["rule_sum"])
        agree = abs(mp - rule_p) < .4
        conf = "low" if s["n_tokens"] < 5 or (not agree and .25 < p < .75) else "high" if agree and abs(p - .5) > .3 else "medium"
        spans = [{"start": a, "end": b, "indicator": h["rule"]["id"]} for h in s["hits"] for a, b in h["spans"]]
        t = self.D["intelText"]
        if sender:
            ind.append(self._ind("official_sender", "model", "info", _fill(t["official_sender"], {"brand": sender}), t["official_sender_why"], "", 0))
        if features.unreadable(text, self.common):
            if score < self.D["thresholds"]["caution"] and not (intel and (intel.confirmed or intel.community_reports)):
                return self._unscored(self._result("message", text, 0, "none", "low", [], [], {k: 0.0 for k in parts}, None, thresholds), "unread")
            ind.append(self._ind("language_part", "model", "info", t["language_part"], t["language_part_why"], "", 0))
        return self._result("message", text, score, category, conf, ind, spans, parts, intel, thresholds)

    def _unscored(self, r: dict, verdict: str) -> dict:
        """A result told in words. The score stays 0 for older apps, and details.verdict says that it must not be shown."""
        r["details"] = {**r["details"], "verdict": verdict}
        r["actions"] = list(self.D["verdicts"][verdict]["actions"])
        return r

    def url(self, raw: str, intel: Intel | None = None, thresholds: dict | None = None) -> dict:
        u = urls.analyze(raw, intel.domain_age_days if intel else None)
        ind = []
        for i, params in u.indicators:
            d = self.D["urlIndicators"][i]
            ind.append(self._ind(i, "url", "suspicion" if d["weight"] else "info", d["title"], _fill(d["why"], params), u.parsed.host, d["weight"]))
        th = {**self.D["thresholds"], **(thresholds or {})}
        category = "phishing" if u.score >= th["caution"] else "none"
        if any(i == "apk_download" for i, _ in u.indicators) and not u.clear:
            category = "malware"
        if not u.parsed.ok:
            category = "none"
        conf = "high" if u.official or u.score >= 80 else "medium" if u.score >= 40 else "low"
        out = self._result("url", raw, u.score, category, conf, ind, [], {"link": 1.0}, intel, thresholds)
        out["details"] = {"host": u.parsed.host, "domain": u.parsed.domain, "scheme": u.parsed.scheme or "none", "official": u.official or ""}
        return out

    def phone(self, raw: str, intel: Intel | None = None, thresholds: dict | None = None, home: str = "MY") -> dict:
        r = phone.analyze(raw, home)
        items = [x for x in r.indicators if not (x[0] == "unknown_number" and intel and (intel.confirmed or intel.community_reports))]
        ind = [self._ind(i, "phone", "suspicion" if self.D["phoneIndicators"][i]["weight"] else "info", self.D["phoneIndicators"][i]["title"],
                         _fill(self.D["phoneIndicators"][i]["why"], params), r.display, self.D["phoneIndicators"][i]["weight"]) for i, params in items]
        out = self._result("phone", raw, r.score, "phone" if r.score >= 25 else "none", "low", ind, [], {"number": 1.0}, intel, thresholds)
        out["details"] = {"e164": r.e164, "display": r.display, "country": r.country, "region": r.region, "kind": r.kind, "valid": str(r.valid).lower()}
        if out["level"] == "low":
            out = self._unscored(out, "official" if r.kind == "short_code" else "no_record")
        return self._local_actions(out)

    def qr(self, payload: str, intel: Intel | None = None, thresholds: dict | None = None) -> dict:
        kind, info = qr.classify(payload)
        if kind == "url":
            out = self.url(payload.strip(), intel, thresholds)
            out["type"], out["details"]["qr"] = "qr", "url"
            return out
        q, items = self.D["qrIndicators"], []
        if kind == "payment":
            if not info["crc_ok"]:
                items.append(("qr_crc_bad", {}))
            items.append(("qr_payment", {"name": info["name"]}) if info["name"] else ("qr_no_name", {}))
            if info["country"] and info["country"] != "MY":
                items.append(("qr_foreign", {"country": phone.country_name(info["country"])}))
        elif kind == "phone":
            items.append(("qr_phone", info))
        elif kind == "wifi":
            items.append(("qr_wifi", info))
        else:
            out = self.message(payload, intel, thresholds)
            out["type"], out["details"] = "qr", {"qr": "text", **out["details"]}
            out["indicators"].append(self._ind("qr_text", "qr", "info", q["qr_text"]["title"], q["qr_text"]["why"], "", 0))
            return out
        ind = [self._ind(i, "qr", "suspicion" if q[i]["weight"] else "info", q[i]["title"], _fill(q[i]["why"], params), "", q[i]["weight"]) for i, params in items]
        score = round(100 * (1 - math.exp(-sum(q[i]["weight"] for i, _ in items))))
        out = self._result("qr", payload, score, "payment_qr" if kind == "payment" else "none", "medium" if score >= 50 else "low", ind, [], {"link": 1.0}, intel, thresholds)
        out["details"] = {"qr": kind, **{k: str(v).lower() if isinstance(v, bool) else v for k, v in info.items()}}
        return out

    # ---------- helpers ----------
    @staticmethod
    def _ind(id, source, status, title, why, evidence, weight):
        return {"id": id, "source": source, "status": status, "title": title, "why": why, "evidence": evidence[:160], "weight": weight}

    def level_actions(self, type_, score, category, th) -> tuple[str, list[str]]:
        level = "critical" if score >= th["critical"] else "high" if score >= th["high"] else "caution" if score >= th["caution"] else "low"
        acts = list(self.D["categoryActions"]["none"] if level == "low" else self.D["categoryActions"].get(category, self.D["categoryActions"]["general"]))
        if level == "low" and type_ == "phone":
            acts = ["semak_mule"]
        if category == "payment_qr":
            acts = list(self.D["categoryActions"]["payment_qr"])
        if level in ("high", "critical"):
            acts.append("already_paid")
        return level, acts

    @staticmethod
    def _local_actions(r: dict) -> dict:
        """Semak Mule only holds Malaysian numbers."""
        if r["type"] == "phone" and r["details"].get("region") not in ("MY", ""):
            r["actions"] = [a for a in r["actions"] if a != "semak_mule"] or ["stay_alert"]
        return r

    def relevel(self, r: dict, thresholds: dict | None = None) -> dict:
        """Recomputes level and advice after a score was raised by a server-side check."""
        r["level"], r["actions"] = self.level_actions(r["type"], r["score"], r["category"], {**self.D["thresholds"], **(thresholds or {})})
        if r["level"] != "low":
            r["details"].pop("verdict", None)   # an outside check found something, so there is a score to show after all
        return self._local_actions(r)

    def _result(self, type_, content, score, category, conf, ind, spans, parts, intel, thresholds):
        t = self.D["intelText"]
        status = "model"
        if intel and intel.community_reports:
            n = intel.community_reports
            ind.insert(0, self._ind("community_report", "intel", "unverified", t["community_report"], _fill(t["community_report_why"], {"count": n}), str(n), .5))
            score = min(max(score, 30) + min(5 * n, 20), 74) if score < 74 else score
            if category == "none":
                category = "phone" if type_ == "phone" else "general"
        if intel and intel.confirmed:
            for c in reversed(intel.confirmed):
                ind.insert(0, self._ind("confirmed_match", "intel", "confirmed", t["confirmed_match"], _fill(t["confirmed_match_why"], c), c["name"], 3))
            score, status, conf = max(score, 90), "confirmed", "high"
            category = category if category not in ("none", "phone") else "general"
        th = {**self.D["thresholds"], **(thresholds or {})}
        level, acts = self.level_actions(type_, score, category, th)
        pos = {k: max(v, 0.0) for k, v in parts.items()}
        total = sum(pos.values())
        contrib = {k: round(score * v / total, 1) if total else 0.0 for k, v in pos.items()}
        return {"type": type_, "score": score, "level": level, "category": category, "confidence": conf, "basis": status, "indicators": ind,
                "highlights": spans, "contributions": contrib, "actions": acts, "details": {}, "engine_version": ENGINE_VERSION,
                "model_version": self.M["version"] if self.M else "rules-only", "analyzed_at": datetime.now(timezone.utc).isoformat()}


def slice16(t: str, a: int, b: int) -> str:
    return t.encode("utf-16-le")[2 * a:2 * b].decode("utf-16-le", "ignore")


def sentences(t: str):
    """Split on newline or ./!/? followed by whitespace, keeping offsets."""
    start = 0
    for m in re.finditer(r"[.!?]+\s+|\n+", t):
        if m.start() > start:
            yield start, m.start()
        start = m.end()
    if start < len(t):
        yield start, len(t)


@lru_cache
def get_analyzer() -> Analyzer:
    return Analyzer()
