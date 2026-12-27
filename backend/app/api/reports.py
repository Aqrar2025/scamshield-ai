"""Anonymous reports. No account, no name, no address: only a keyed hash of a random value the app made."""
from fastapi import APIRouter, Depends, HTTPException
from sqlalchemy import delete
from sqlalchemy.exc import IntegrityError

from ..db import Session, get_db
from ..engine.data import detection
from ..models import CommunityReport
from ..schemas import ForgetIn, Msg, ReportIn
from ..security import keyed_hash, limit_report, seal
from ..services.intel import match_values

router = APIRouter(prefix="/api/v1/reports", tags=["reports"], dependencies=[Depends(limit_report)])


@router.post("", status_code=201, response_model=Msg)
def create(b: ReportIn, db: Session = Depends(get_db)):
    """One report per phone per item. Others see it only after several different phones reported the same item."""
    if b.category not in detection()["categories"]:
        raise HTTPException(422, "Unknown category")
    keys, number = match_values(b.kind, b.value)
    subject = f"phone:{number}" if number else f"url:{keys[0]}" if keys else f"message:{b.value.strip().lower()}"
    db.add(CommunityReport(reporter_hash=keyed_hash("install:" + b.install_id), kind=b.kind, value_hash=keyed_hash(subject), payload=seal({"value": b.value, "note": b.note}), category=b.category))
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        return Msg(message="You already reported this")
    return Msg(message="Report saved as unverified")


@router.post("/forget", response_model=Msg)
def forget(b: ForgetIn, db: Session = Depends(get_db)):
    """Deletes everything this phone ever reported."""
    n = db.execute(delete(CommunityReport).where(CommunityReport.reporter_hash == keyed_hash("install:" + b.install_id))).rowcount
    db.commit()
    return Msg(message=f"Deleted {n}")
