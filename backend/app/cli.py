"""Maintenance commands: python -m app.cli sync | purge | announce | register-model | reports | reject ID"""
import hashlib
import json
import sys
import uuid
from datetime import timedelta

from sqlalchemy import String, cast, delete, func, select

from .config import settings
from .db import factory
from .engine import get_analyzer
from .engine.data import shared_dir
from .models import CommunityReport, ModelEvaluation, ModelVersion
from .security import utcnow
from .services import intel, push


def sync():
    """Refresh official lists. Schedule daily. One failing source never stops the others."""
    failed = False
    with factory()() as db:
        for s in (*(intel.LISTS if settings().lists_enabled else ()), intel.FEEDS):
            try:
                print(f"{s.name}: {s.sync(db)} entries")
            except Exception as e:  # noqa: BLE001
                db.rollback()
                failed = True
                print(f"{s.name}: kept the previous copy ({type(e).__name__})")
    return failed


def purge():
    """Apply retention. Schedule daily."""
    with factory()() as db:
        print("reports", db.execute(delete(CommunityReport).where(CommunityReport.created_at < utcnow() - timedelta(days=settings().report_retention_days))).rowcount)
        db.commit()


def register_model():
    """Record the shipped model and its measured results."""
    f = shared_dir() / "model.json"
    ver = get_analyzer().M["version"]
    rep = shared_dir().parent / "ml/reports/evaluation.json"
    with factory()() as db:
        db.merge(ModelVersion(version=ver, description="n-gram logistic regression with calibrated fusion", checksum=hashlib.sha256(f.read_bytes()).hexdigest()))
        db.execute(delete(ModelEvaluation).where(ModelEvaluation.version == ver))
        if rep.exists():
            r = json.loads(rep.read_text())
            for name, part in (("held-out test", "test"), ("frozen challenge", "challenge_frozen"), ("frozen challenge 2", "challenge_frozen_v2")):
                db.add(ModelEvaluation(version=ver, dataset=name, metrics=r[part]["fusion_logistic (shipped)"]))
        db.commit()
    print("registered", ver)


def announce():
    """Push the update notice for LATEST_APP_VERSION, once. Safe to run any time."""
    try:
        print("update notice:", push.announce())
    except Exception as e:  # noqa: BLE001 - never print the message, it could hold part of the key
        print(f"update notice: not sent ({type(e).__name__}), it is tried again tomorrow or at the next start")
        return True


def reports():
    """Items reported by enough phones to be shown, with an id for `reject`. Contents stay encrypted."""
    with factory()() as db:
        n = func.count()
        for h, kind, c, first in db.execute(select(CommunityReport.value_hash, CommunityReport.kind, n, func.min(cast(CommunityReport.id, String))).where(CommunityReport.status != "rejected").group_by(CommunityReport.value_hash, CommunityReport.kind).having(n >= settings().report_min_devices).order_by(n.desc()).limit(100)):
            print(c, kind, first, h[:12])


def reject(report_id: str):
    """Hide every report about the same item."""
    with factory()() as db:
        r = db.get(CommunityReport, uuid.UUID(report_id))
        n = db.query(CommunityReport).filter_by(kind=r.kind, value_hash=r.value_hash).update({"status": "rejected"}) if r else 0
        db.commit()
    print("rejected", n)


if __name__ == "__main__":
    sys.exit({"sync": sync, "purge": purge, "announce": announce, "register-model": register_model, "reports": reports, "reject": reject}[sys.argv[1]](*sys.argv[2:]) or 0)
