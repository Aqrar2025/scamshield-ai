"""Official alert lists, service status and emergency guidance."""
import time

from fastapi import APIRouter, Depends, Query
from sqlalchemy import func, select, text
from sqlalchemy.exc import SQLAlchemyError

from ..config import settings
from ..db import Session, factory, get_db
from ..engine import get_analyzer
from ..engine.analyzer import ENGINE_VERSION
from ..engine.data import detection
from ..models import ThreatIntelligence
from ..services import intel, llm, scamai
from .analyze import median_latency

STARTED = time.time()
official = APIRouter(prefix="/api/v1/official", tags=["official lists"])
system = APIRouter(tags=["system"])


@official.get("")
def lists(db: Session = Depends(get_db)):
    """Only lists published by a Malaysian authority. User reports and model results are never mixed in."""
    T = ThreatIntelligence
    n = {s: (c, t) for s, c, t in db.execute(select(T.source, func.count(func.distinct(T.name)), func.max(T.fetched_at)).group_by(T.source))}
    return [{"id": x.id, "source": x.name, "title": x.title, "page": x.page, "names": n.get(x.name, (0, None))[0], "last_sync": n[x.name][1].isoformat() if x.name in n else None, "licence": "CC BY-NC 4.0, copy by OpenSanctions"} for x in intel.LISTS]


@official.get("/search")
def search(q: str = Query(min_length=2, max_length=100), limit: int = Query(30, ge=1, le=100), db: Session = Depends(get_db)):
    T, like = ThreatIntelligence, "%" + q.strip().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
    rows = db.execute(select(T.name, T.source, func.min(T.added_on), func.array_agg(T.value), func.array_agg(T.kind)).where(T.source.in_([x.name for x in intel.LISTS]), T.name.ilike(like) | T.value.ilike(like)).group_by(T.name, T.source).order_by(T.name).limit(limit))
    return [{"name": n, "source": s, "added_on": d, "sites": sorted(v for v, k in zip(vs, ks, strict=True) if k == "url")} for n, s, d, vs, ks in rows]


@system.get("/health")
def health():
    return {"status": "ok"}


@system.get("/api/v1/system/status")
def status():
    adapters, db_state = [], "unavailable"
    try:
        with factory()() as db:
            db.execute(text("select 1"))
            adapters, db_state = [a.status(db).__dict__ for a in intel.ADAPTERS], "ok"
    except SQLAlchemyError:
        pass
    a = get_analyzer()
    return {"status": "ok" if db_state == "ok" else "degraded", "database": db_state, "engine_version": ENGINE_VERSION, "model_version": a.M["version"] if a.M else "rules-only",
            "rules_version": detection()["version"], "uptime_seconds": int(time.time() - STARTED), "median_latency_ms": median_latency(), "scamai": scamai.CLIENT.state(), "llm": "on" if llm.enabled() else "none", "adapters": adapters,
            "latest_app_version": settings().latest_app_version, "release_url": settings().release_url}


@system.get("/api/v1/guidance/emergency")
def emergency():
    return detection()["emergency"]
