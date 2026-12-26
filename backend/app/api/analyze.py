import statistics
import time
from collections import deque
from datetime import date, timedelta

import httpx
from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel

from ..config import settings
from ..db import Session, get_db
from ..engine import Intel, get_analyzer
from ..models import ResearchRecord, ScanIndicator, ScanRecord, User, UserPreference
from ..schemas import Analysis, AnalyzeIn, AnalyzeOut
from ..security import limit_analyze, optional_user, seal, utcnow
from ..services import intel, llm

router = APIRouter(prefix="/api/v1/analyze", tags=["analysis"], dependencies=[Depends(limit_analyze)])
latency: deque[float] = deque(maxlen=500)


def median_latency() -> float | None:
    return round(statistics.median(latency), 2) if latency else None


def run(kind: str, body: AnalyzeIn, evidence: Intel) -> dict:
    t = time.perf_counter()
    result = getattr(get_analyzer(), kind)(body.content, evidence, settings().thresholds() or None)
    latency.append((time.perf_counter() - t) * 1000)
    return result


def store(db: Session, user: User | None, kind: str, body: AnalyzeIn, r: dict) -> str | None:
    if body.share_anonymous:
        db.add(ResearchRecord(day=date.today(), type=kind, score=r["score"], level=r["level"], category=r["category"], indicators=sorted({i["id"] for i in r["indicators"]}), model_version=r["model_version"]))
    scan_id = None
    if body.save:
        if user is None:
            raise HTTPException(401, "Log in to save scans")
        pref = db.get(UserPreference, user.id)
        s = ScanRecord(user_id=user.id, type=kind, score=r["score"], level=r["level"], category=r["category"], payload=seal({"content": body.content, "result": r}), model_version=r["model_version"],
                       expires_at=utcnow() + timedelta(days=pref.retention_days if pref else settings().scan_retention_days))
        db.add(s)
        db.flush()
        db.add_all(ScanIndicator(scan_id=s.id, indicator=i["id"], source=i["source"], status=i["status"], weight=i["weight"]) for i in r["indicators"])
        scan_id = str(s.id)
    db.commit()
    return scan_id


def endpoint(kind: str):
    def analyze(body: AnalyzeIn, db: Session = Depends(get_db), user: User | None = Depends(optional_user)) -> AnalyzeOut:
        r = run(kind, body, intel.gather(db, kind, body.content))
        return AnalyzeOut(scan_id=store(db, user, kind, body, r), result=Analysis(**r))
    analyze.__name__ = f"analyze_{kind}"
    return analyze


SUMMARY = {"message": "Check a message", "url": "Check a web address (never opened)", "qr": "Check decoded QR content", "phone": "Check a phone number"}
for k in SUMMARY:
    router.post(f"/{k}", summary=SUMMARY[k], response_model=AnalyzeOut)(endpoint(k))

edge = APIRouter(prefix="/api/v1/analyze", tags=["analysis"], dependencies=[Depends(limit_analyze)])


def edge_endpoint(kind: str):
    def analyze(body: AnalyzeIn) -> AnalyzeOut:
        if body.save:
            raise HTTPException(400, "This device does not store scans")
        return AnalyzeOut(result=Analysis(**run(kind, body, intel.gather(None, kind, body.content))))
    analyze.__name__ = f"edge_{kind}"
    return analyze


for k in SUMMARY:
    edge.post(f"/{k}", summary=SUMMARY[k], response_model=AnalyzeOut)(edge_endpoint(k))


class ExplainIn(BaseModel):
    result: Analysis
    language: str = "en"


class ExplainOut(BaseModel):
    text: str
    model: str
    note: str = "Written by a language model from the findings. It does not affect the score."


def explain(body: ExplainIn) -> ExplainOut:
    if not llm.enabled():
        raise HTTPException(404, "No language model is configured")
    try:
        return ExplainOut(text=llm.explain(body.result.model_dump(), body.language), model=settings().llm_model)
    except (httpx.HTTPError, KeyError):
        raise HTTPException(503, "The language model did not answer") from None


for r in (router, edge):
    r.post("/explain", summary="Rephrase the findings in plain words (optional LLM)", response_model=ExplainOut)(explain)
