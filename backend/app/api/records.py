"""Saved scans and community reports. Every query is filtered by owner."""
import uuid

from fastapi import APIRouter, Depends, HTTPException, Query
from sqlalchemy import delete, func, select
from sqlalchemy.exc import IntegrityError

from ..db import Session, get_db
from ..engine.data import detection
from ..models import CommunityReport, ScanRecord, User
from ..schemas import Analysis, Msg, ReportIn, ReportOut, ScanList, ScanOut
from ..security import audit, current_user, keyed_hash, limit_auth, seal, unseal, utcnow
from ..services.intel import match_values

scans = APIRouter(prefix="/api/v1/scans", tags=["history"])
reports = APIRouter(prefix="/api/v1/reports", tags=["reports"])


def out(s: ScanRecord) -> ScanOut:
    p = unseal(s.payload)
    return ScanOut(id=str(s.id), type=s.type, score=s.score, level=s.level, category=s.category, created_at=s.created_at.isoformat(), content=p["content"], result=Analysis(**p["result"]))


def mine(db: Session, u: User, scan_id: uuid.UUID) -> ScanRecord:
    s = db.scalar(select(ScanRecord).where(ScanRecord.id == scan_id, ScanRecord.user_id == u.id, ScanRecord.expires_at > utcnow()))
    if s is None:
        raise HTTPException(404, "Scan not found")  # same answer for someone else's scan
    return s


@scans.get("", response_model=ScanList)
def list_scans(type: str | None = Query(None, max_length=10), level: str | None = Query(None, max_length=10), limit: int = Query(20, ge=1, le=100), offset: int = Query(0, ge=0), u: User = Depends(current_user), db: Session = Depends(get_db)):
    w = [ScanRecord.user_id == u.id, ScanRecord.expires_at > utcnow()] + ([ScanRecord.type == type] if type else []) + ([ScanRecord.level == level] if level else [])
    return ScanList(total=db.scalar(select(func.count()).select_from(ScanRecord).where(*w)), items=[out(s) for s in db.scalars(select(ScanRecord).where(*w).order_by(ScanRecord.created_at.desc()).limit(limit).offset(offset))])


@scans.get("/{scan_id}", response_model=ScanOut)
def get_scan(scan_id: uuid.UUID, u: User = Depends(current_user), db: Session = Depends(get_db)):
    return out(mine(db, u, scan_id))


@scans.delete("/{scan_id}", response_model=Msg)
def delete_scan(scan_id: uuid.UUID, u: User = Depends(current_user), db: Session = Depends(get_db)):
    db.delete(mine(db, u, scan_id))
    db.commit()
    return Msg(message="Deleted")


@scans.delete("", response_model=Msg)
def delete_all(u: User = Depends(current_user), db: Session = Depends(get_db)):
    n = db.execute(delete(ScanRecord).where(ScanRecord.user_id == u.id)).rowcount
    db.commit()
    return Msg(message=f"Deleted {n}")


@reports.post("", status_code=201, response_model=Msg, dependencies=[Depends(limit_auth)])
def create_report(b: ReportIn, u: User = Depends(current_user), db: Session = Depends(get_db)):
    """Needs a verified email. One report per person per item, so one account cannot inflate a count."""
    if u.email_verified_at is None:
        raise HTTPException(403, "Verify your email first")
    if b.category not in detection()["categories"]:
        raise HTTPException(422, "Unknown category")
    keys, number = match_values(b.kind, b.value)
    subject = f"phone:{number}" if number else f"url:{keys[0]}" if keys else f"message:{b.value.strip().lower()}"
    db.add(CommunityReport(user_id=u.id, kind=b.kind, value_hash=keyed_hash(subject), payload=seal({"value": b.value, "note": b.note}), category=b.category, region=b.region))
    audit(db, str(u.id), "report")
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        return Msg(message="You already reported this")
    return Msg(message="Report saved as unverified")


@reports.get("", response_model=list[ReportOut])
def my_reports(u: User = Depends(current_user), db: Session = Depends(get_db)):
    return [ReportOut(id=str(r.id), kind=r.kind, category=r.category, region=r.region, status=r.status, created_at=r.created_at.isoformat(), value=unseal(r.payload)["value"]) for r in db.scalars(select(CommunityReport).where(CommunityReport.user_id == u.id).order_by(CommunityReport.created_at.desc()).limit(200))]


@reports.post("/{report_id}/status", response_model=Msg)
def moderate(report_id: uuid.UUID, status: str = Query(pattern="^(reviewed|rejected|unverified)$"), u: User = Depends(current_user), db: Session = Depends(get_db)):
    """Moderators can mark a report reviewed or rejected. Reviewed is still not an official confirmation."""
    r = db.get(CommunityReport, report_id) if u.is_moderator else None
    if r is None:
        raise HTTPException(404, "Report not found")
    r.status = status
    audit(db, str(u.id), f"report_{status}")
    db.commit()
    return Msg(message="Updated")
