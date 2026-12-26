"""Aggregates, service status and emergency guidance. No personal data leaves through here."""
import time
from datetime import date, timedelta

from fastapi import APIRouter, Depends, Query
from sqlalchemy import func, select, text
from sqlalchemy.exc import SQLAlchemyError

from ..config import settings
from ..db import Session, factory, get_db
from ..engine import get_analyzer
from ..engine.analyzer import ENGINE_VERSION
from ..engine.data import detection
from ..models import CommunityReport, ResearchRecord, ThreatIntelligence
from ..security import utcnow
from ..services import intel, llm
from .analyze import median_latency

STARTED = time.time()
intelligence = APIRouter(prefix="/api/v1/intelligence", tags=["intelligence"])
system = APIRouter(tags=["system"])


def counts(db: Session, col, *where) -> list[dict]:
    return [{"key": k, "count": n} for k, n in db.execute(select(col, func.count()).where(*where).group_by(col).order_by(func.count().desc(), col)) if k]


@intelligence.get("/overview")
def overview(db: Session = Depends(get_db)):
    """Three separate blocks: verified lists, unverified user reports, and model predictions. They are never added together."""
    k = settings().region_min_group
    live = CommunityReport.status != "rejected"
    demo = bool(db.scalar(select(func.count()).select_from(ResearchRecord).where(ResearchRecord.demo)) or db.scalar(select(func.count()).select_from(CommunityReport).where(CommunityReport.demo)))
    src = db.execute(select(ThreatIntelligence.source, func.count(), func.max(ThreatIntelligence.fetched_at)).group_by(ThreatIntelligence.source)).all()
    com = db.scalar(select(func.count()).select_from(CommunityReport).where(live))
    risky = ResearchRecord.level != "low"
    return {"generated_at": utcnow().isoformat(), "demo": demo,
            "verified": {"total": sum(n for _, n, _ in src), "by_source": [{"source": s, "count": n, "last_sync": t.isoformat()} for s, n, t in src]},
            "community": {"total": com, "by_category": counts(db, CommunityReport.category, live), "by_region": [c for c in counts(db, CommunityReport.region, live) if c["count"] >= k], "min_group": k},
            "model": {"total": db.scalar(select(func.count()).select_from(ResearchRecord)), "by_category": counts(db, ResearchRecord.category, risky), "by_level": counts(db, ResearchRecord.level)}}


@intelligence.get("/trends")
def trends(days: int = Query(30, ge=7, le=180), db: Session = Depends(get_db)):
    start = date.today() - timedelta(days=days - 1)
    m = dict(db.execute(select(ResearchRecord.day, func.count()).where(ResearchRecord.day >= start, ResearchRecord.level != "low").group_by(ResearchRecord.day)).all())
    d = func.date(CommunityReport.created_at)
    c = {str(k): n for k, n in db.execute(select(d, func.count()).where(CommunityReport.created_at >= start, CommunityReport.status != "rejected").group_by(d))}
    return {"days": days, "series": [{"date": str(x), "community": c.get(str(x), 0), "model": m.get(x, 0)} for x in (start + timedelta(days=i) for i in range(days))]}


@system.get("/health")
def health():
    return {"status": "ok"}


@system.get("/api/v1/system/status")
def status():
    db_state, adapters = "not used", []
    if settings().edge_mode:
        adapters = [a.status(None).__dict__ for a in intel.ADAPTERS if a.status(None).access == "manual_only"]
    else:
        try:
            with factory()() as db:
                db.execute(text("select 1"))
                adapters, db_state = [a.status(db).__dict__ for a in intel.ADAPTERS], "ok"
        except SQLAlchemyError:
            db_state = "unavailable"
    a = get_analyzer()
    return {"status": "ok" if db_state != "unavailable" else "degraded", "edge": settings().edge_mode, "database": db_state, "engine_version": ENGINE_VERSION, "model_version": a.M["version"] if a.M else "rules-only",
            "rules_version": detection()["version"], "uptime_seconds": int(time.time() - STARTED), "median_latency_ms": median_latency(), "llm": settings().llm_provider if llm.enabled() else "none", "adapters": adapters}


@system.get("/api/v1/guidance/emergency")
def emergency():
    return detection()["emergency"]
