"""Intelligence adapters.

Only sources with permitted access are queried. Where an authority has no public API, the adapter says so and
points to the official page for a manual check. Nothing here invents an endpoint or scrapes a portal.
"""
import json
import logging
import re
import uuid
from dataclasses import dataclass
from datetime import datetime, timezone
from functools import lru_cache
from typing import Protocol

import httpx
from sqlalchemy import delete, func, or_, select
from sqlalchemy.orm import Session

from ..config import settings
from ..engine import Intel
from ..engine import features, phone, urls
from ..engine.data import detection
from ..models import CommunityReport, ThreatIntelligence
from ..security import keyed_hash

log = logging.getLogger("scamshield.intel")
COPY_URL = "https://data.opensanctions.org/datasets/latest/my_consumer_alert_list/targets.nested.json"
SHARED = {"facebook.com", "instagram.com", "t.me", "telegram.me", "wa.me", "whatsapp.com", "youtube.com", "tiktok.com", "twitter.com", "x.com", "linkedin.com", "google.com", "blogspot.com", "wordpress.com", "wixsite.com", "weebly.com", "medium.com", "github.io", "linktr.ee"}


def site_key(url: str) -> str:
    """Domain for ordinary sites; host + path for shared platforms, so one listed page never condemns the platform."""
    p = urls.parse(url)
    if not p.ok:
        return ""
    D = detection()
    if p.domain in SHARED or p.domain in D["shorteners"] or any(p.host == d or p.host.endswith("." + d) for b in D["brands"] for d in b["domains"]):
        return p.host.removeprefix("www.") + p.path.rstrip("/").lower() if p.path.strip("/") else ""
    return p.domain


@dataclass
class Status:
    id: str
    name: str
    access: str   # open_data | licensed_feed | manual_only | internal
    status: str   # active | empty | disabled | manual
    records: int = 0
    note: str = ""


class Adapter(Protocol):
    def status(self, db: Session | None) -> Status: ...


class BnmConsumerAlert:
    """Bank Negara Malaysia's Financial Consumer Alert list.

    Bank Negara's own Open API address is tried first. It answered 404 when checked in December 2026, so the copy that
    OpenSanctions republishes daily is used instead (CC BY-NC 4.0: attribution, non-commercial use)."""
    id, name = "bnm_fca", "Bank Negara Malaysia"

    def fetch(self) -> list[dict]:
        try:
            r = httpx.get(settings().bnm_url, headers={"Accept": "application/vnd.BNM.API.v1+json"}, timeout=60)
            if r.status_code == 200 and (rows := r.json().get("data")):
                return rows
        except (httpx.HTTPError, ValueError, AttributeError):
            pass
        r = httpx.get(COPY_URL, timeout=60)
        r.raise_for_status()
        return self.parse(r.text)

    @staticmethod
    def parse(text: str) -> list[dict]:
        """One JSON object per line; unreadable lines are skipped."""
        out = []
        for line in text.splitlines():
            try:
                o = json.loads(line)
                p = o.get("properties") or {}
                if name := o.get("caption") or next(iter(p.get("name") or []), None):
                    out.append({"name": name, "websites": p.get("website") or [], "added_date": next(iter(p.get("createdAt") or []), "")})
            except (ValueError, AttributeError, TypeError):
                continue
        return out

    def store(self, db: Session, rows: list[dict]) -> int:
        if not rows:
            raise ValueError("empty list, keeping the previous copy")
        seen, out = set(), []
        for a in rows:
            name = (a.get("name") or "").strip()[:500]
            for w in ([x for x in (a.get("websites") or []) if x and x.strip()] or [""]):
                key = site_key(w)
                kind, value = ("url", key) if key else ("name", re.sub(r"\s+", " ", name.lower()))
                if value and (kind, value[:500]) not in seen:
                    seen.add((kind, value[:500]))
                    out.append(ThreatIntelligence(id=uuid.uuid4(), kind=kind, value=value[:500], name=name, source=self.name, added_on=str(a.get("added_date") or "")[:20]))
        db.execute(delete(ThreatIntelligence).where(ThreatIntelligence.source == self.name))
        db.add_all(out)
        db.commit()
        return len(out)

    def sync(self, db: Session) -> int:
        return self.store(db, self.fetch())

    def status(self, db):
        n = db.scalar(select(func.count()).select_from(ThreatIntelligence).where(ThreatIntelligence.source == self.name)) if db else 0
        return Status(self.id, "Bank Negara Malaysia Financial Consumer Alert", "open_data", "disabled" if not settings().bnm_enabled else "active" if n else "empty", n or 0, "Official list, copy republished daily by OpenSanctions (CC BY-NC 4.0)")


class PhishingFeeds:
    """Plain-text URL or domain lists, one per line. Off until you configure feeds you are licensed to use."""
    id, name = "phishing_feeds", "Phishing feed"

    def sync(self, db: Session) -> int:
        n = 0
        for u in [x.strip() for x in settings().feed_urls.split(",") if x.strip()]:
            src = f"Feed: {urls.parse(u).host}"[:80]
            r = httpx.get(u, timeout=60, follow_redirects=True)
            r.raise_for_status()
            keys = {k for line in r.text.splitlines()[:200_000] if line.strip() and not line.startswith("#") and (k := site_key(line.strip()))}
            if not keys:
                continue
            db.execute(delete(ThreatIntelligence).where(ThreatIntelligence.source == src))
            db.add_all(ThreatIntelligence(id=uuid.uuid4(), kind="url", value=k[:500], name=k[:500], source=src) for k in keys)
            db.commit()
            n += len(keys)
        return n

    def status(self, db):
        n = db.scalar(select(func.count()).select_from(ThreatIntelligence).where(ThreatIntelligence.source.like("Feed:%"))) if db else 0
        return Status(self.id, "Phishing and malware feeds", "licensed_feed", "active" if n else "disabled", n or 0, "Set FEED_URLS to a feed you may use")


@dataclass
class ManualOnly:
    """An authority without a public API. Users are sent to the official page."""
    id: str
    name: str
    note: str

    def status(self, db):
        return Status(self.id, self.name, "manual_only", "manual", 0, self.note)


class Community:
    def status(self, db):
        n = db.scalar(select(func.count()).select_from(CommunityReport).where(CommunityReport.demo.is_(False))) if db else 0
        return Status("community", "User reports (unverified)", "internal", "active" if n else "empty", n or 0)


BNM, FEEDS = BnmConsumerAlert(), PhishingFeeds()
ADAPTERS: list[Adapter] = [
    BNM, FEEDS, Community(),
    ManualOnly("semak_mule", "PDRM Semak Mule", "No public API. Check at semakmule.rmp.gov.my"),
    ManualOnly("nsrc", "National Scam Response Centre", "Phone service only. Call 997"),
    ManualOnly("cyber999", "Cyber999, CyberSecurity Malaysia", "Reports by form or email at mycert.org.my. No public API"),
]


@lru_cache(maxsize=4096)
def domain_age(domain: str, _day: int) -> int | None:
    """Days since registration, from the public registry service (RDAP). Contacts the registry, never the website."""
    try:
        r = httpx.get(f"https://rdap.org/domain/{domain}", timeout=4, follow_redirects=True)
        if r.status_code != 200:
            return None
        for e in r.json().get("events", []):
            if e.get("eventAction") == "registration":
                return max(0, (datetime.now(timezone.utc) - datetime.fromisoformat(e["eventDate"].replace("Z", "+00:00"))).days)
    except (httpx.HTTPError, ValueError, KeyError, TypeError):
        log.info("rdap lookup failed")
    return None


def match_values(kind: str, content: str) -> tuple[list[str], str | None]:
    """(site keys, E.164 number) found in the content."""
    if kind == "phone":
        return [], phone.analyze(content).e164
    found = [content] if kind == "url" else [m.group(0) for m in features.URL_RE.finditer(features.clean_map(content)[0])][:5]
    if kind == "qr" and not found:
        return [], None
    return [k for k in dict.fromkeys(site_key(u) for u in found) if k], None


def gather(db: Session | None, kind: str, content: str) -> Intel:
    keys, number = match_values(kind, content)
    intel = Intel()
    if db is not None and (keys or number):
        q = select(ThreatIntelligence).where(or_(*( [(ThreatIntelligence.kind == "url") & ThreatIntelligence.value.in_(keys)] if keys else []), *([(ThreatIntelligence.kind == "phone") & (ThreatIntelligence.value == number)] if number else []))).limit(3)
        intel.confirmed = [{"source": t.source, "name": t.name} for t in db.scalars(q)]
        hashes = [keyed_hash("url:" + k) for k in keys] + ([keyed_hash("phone:" + number)] if number else [])
        intel.community_reports = db.scalar(select(func.count()).select_from(CommunityReport).where(CommunityReport.value_hash.in_(hashes), CommunityReport.status != "rejected", CommunityReport.demo.is_(False))) or 0
    if kind in ("url", "qr") and keys and settings().rdap_enabled:
        p = urls.parse(content)
        if p.ok and not urls.is_ip(p.host) and not urls.find_brand(p)[1]:
            intel.domain_age_days = domain_age(p.domain, datetime.now(timezone.utc).toordinal())
    return intel
