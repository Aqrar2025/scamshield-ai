"""Checks. Nothing sent here is stored or logged, and the address being checked is never opened by this server."""
import statistics
import time
from collections import deque
from concurrent.futures import ThreadPoolExecutor

import httpx
from fastapi import APIRouter, Depends, HTTPException, Request
from pydantic import BaseModel

from ..config import settings
from ..db import Session, get_db
from ..engine import Intel, get_analyzer
from ..schemas import Analysis, AnalyzeIn, AnalyzeOut, BatchIn, BatchItem, BatchOut
from ..security import limit_analyze
from ..services import intel, llm, scamai

router = APIRouter(prefix="/api/v1/analyze", tags=["analysis"])
latency: deque[float] = deque(maxlen=500)
pool = ThreadPoolExecutor(max_workers=16, thread_name_prefix="check")


def median_latency() -> float | None:
    return round(statistics.median(latency), 2) if latency else None


def check(kind: str, content: str, evidence: Intel, language: str, home: str) -> dict:
    """Engine, domain age and scam.ai for one item. The two network lookups run side by side."""
    second = pool.submit(scamai.CLIENT.check, kind, content, language, home)
    evidence.domain_age_days = intel.age(kind, content)
    t = time.perf_counter()
    th = settings().thresholds() or None
    r = getattr(get_analyzer(), kind)(content, evidence, th, **({"home": home} if kind == "phone" else {}))
    latency.append((time.perf_counter() - t) * 1000)
    return scamai.fuse(r, second.result(), th)


def endpoint(kind: str):
    def analyze(body: AnalyzeIn, request: Request, db: Session = Depends(get_db)) -> AnalyzeOut:
        limit_analyze(request)
        evidence = intel.gather(db, kind, body.content, body.home)
        db.close()   # hand the connection back before the slow part
        return AnalyzeOut(result=Analysis(**check(kind, body.content, evidence, body.language, body.home)))
    analyze.__name__ = f"analyze_{kind}"
    return analyze


SUMMARY = {"message": "Check a message", "url": "Check a web address", "qr": "Check decoded QR content", "phone": "Check a phone number from any country"}
for k in SUMMARY:
    router.post(f"/{k}", summary=SUMMARY[k], response_model=AnalyzeOut)(endpoint(k))


@router.post("/batch", summary="Check up to 20 links or phone numbers", response_model=BatchOut)
def batch(body: BatchIn, request: Request, db: Session = Depends(get_db)):
    items = list(dict.fromkeys(body.items))
    limit_analyze(request, len(items))
    evidence = [intel.gather(db, body.kind, x, body.home) for x in items]
    db.close()
    with ThreadPoolExecutor(max_workers=5) as ex:
        res = list(ex.map(lambda p: check(body.kind, p[0], p[1], body.language, body.home), zip(items, evidence, strict=True)))
    return BatchOut(items=[BatchItem(content=x, result=Analysis(**r)) for x, r in zip(items, res, strict=True)])


class ExplainIn(BaseModel):
    result: Analysis
    language: str = "en"


class ExplainOut(BaseModel):
    text: str
    model: str
    note: str = "Written by a language model from the findings. It does not affect the score."


@router.post("/explain", summary="Rephrase the findings in plain words (optional LLM)", response_model=ExplainOut)
def explain(body: ExplainIn, request: Request) -> ExplainOut:
    limit_analyze(request)
    if not llm.enabled():
        raise HTTPException(404, "No language model is configured")
    try:
        return ExplainOut(text=llm.explain(body.result.model_dump(), body.language), model=settings().llm_model)
    except (httpx.HTTPError, KeyError):
        raise HTTPException(503, "The language model did not answer") from None
