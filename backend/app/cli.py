"""Maintenance commands: python -m app.cli sync | purge | register-model | demo | demo-clear"""
import hashlib
import json
import random
import sys
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

from sqlalchemy import delete

from .db import factory
from .engine import get_analyzer
from .engine.data import shared_dir
from .models import AuditLog, CommunityReport, ModelEvaluation, ModelVersion, OneTimeCode, RefreshToken, ResearchRecord, ScanRecord
from .security import keyed_hash, seal, utcnow
from .services import intel


def sync():
    """Refresh official lists. Schedule daily."""
    with factory()() as db:
        print("Bank Negara Malaysia:", intel.BNM.sync(db), "entries")
        print("Phishing feeds:", intel.FEEDS.sync(db), "entries")


def purge():
    """Apply retention. Schedule daily."""
    n = utcnow()
    with factory()() as db:
        print("scans", db.execute(delete(ScanRecord).where(ScanRecord.expires_at < n)).rowcount)
        print("sessions", db.execute(delete(RefreshToken).where(RefreshToken.expires_at < n)).rowcount)
        print("codes", db.execute(delete(OneTimeCode).where(OneTimeCode.expires_at < n)).rowcount)
        print("audit", db.execute(delete(AuditLog).where(AuditLog.created_at < n - timedelta(days=90))).rowcount)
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
            db.add(ModelEvaluation(version=ver, dataset="held-out test", metrics=r["test"]["fusion_logistic (shipped)"]))
            db.add(ModelEvaluation(version=ver, dataset="frozen challenge", metrics=r["challenge_frozen"]["fusion_logistic (shipped)"]))
        db.commit()
    print("registered", ver)


def demo():
    """Fill the dashboard with rows marked demo=true. The API and app label them as demonstration data."""
    demo_clear()
    rng, an = random.Random(7), get_analyzer()
    lines = [x.split("\t")[2] for n in ("challenge_dev", "challenge_frozen") for x in (Path(shared_dir()).parent / f"ml/data/{n}.tsv").read_text().splitlines()]
    states = ["Selangor"] * 5 + ["Kuala Lumpur"] * 4 + ["Johor"] * 3 + ["Pulau Pinang"] * 2 + ["Perak", "Sabah", "Kedah"]
    with factory()() as db:
        for _ in range(400):
            r = an.message(rng.choice(lines))
            db.add(ResearchRecord(day=date.today() - timedelta(days=int(rng.triangular(0, 29, 6))), type="message", score=r["score"], level=r["level"], category=r["category"], indicators=[i["id"] for i in r["indicators"]], model_version=r["model_version"], demo=True))
        for i in range(90):
            t = rng.choice(lines)
            c = an.message(t)["category"]
            db.add(CommunityReport(user_id=None, kind="message", value_hash=keyed_hash(f"demo:{i}"), payload=seal({"value": t, "note": "demo"}), category=c if c != "none" else "general", region=rng.choice(states), demo=True, created_at=datetime.now(timezone.utc) - timedelta(days=rng.random() * 29)))
        db.commit()
    print("demo rows added")


def demo_clear():
    with factory()() as db:
        for m in (ResearchRecord, CommunityReport):
            db.execute(delete(m).where(m.demo))
        db.commit()


if __name__ == "__main__":
    {"sync": sync, "purge": purge, "register-model": register_model, "demo": demo, "demo-clear": demo_clear}[sys.argv[1]]()
