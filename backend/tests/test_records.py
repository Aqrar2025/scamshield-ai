import json
import uuid
from datetime import timedelta

from sqlalchemy import func, select, text, update

from app.models import CommunityReport, ResearchRecord, ScanIndicator, ScanRecord
from app.security import utcnow
from app.services import intel

A = "/api/v1/analyze/"
SCAM = "Tahniah! Anda menang RM5000. Bayar RM50 duit proses sekarang"


def test_guest_scans_leave_no_trace(client, db):
    n = [db.scalar(select(func.count()).select_from(m)) for m in (ScanRecord, ResearchRecord)]
    assert client.post(A + "message", json={"content": SCAM}).json()["scan_id"] is None
    assert [db.scalar(select(func.count()).select_from(m)) for m in (ScanRecord, ResearchRecord)] == n
    assert client.post(A + "message", json={"content": SCAM, "save": True}).status_code == 401


def test_saved_scans_are_private_encrypted_and_deletable(client, account, db):
    _, a, _ = account(); _, b, _ = account()
    sid = client.post(A + "message", headers=a, json={"content": SCAM, "save": True}).json()["scan_id"]
    assert client.get(f"/api/v1/scans/{sid}", headers=a).json()["content"] == SCAM
    assert client.get(f"/api/v1/scans/{sid}", headers=b).status_code == 404 and client.delete(f"/api/v1/scans/{sid}", headers=b).status_code == 404
    assert client.get(f"/api/v1/scans/{sid}").status_code == 401 and client.get("/api/v1/scans", headers=b).json()["total"] == 0
    assert b"Tahniah" not in bytes(db.scalar(select(ScanRecord.payload).where(ScanRecord.id == uuid.UUID(sid))))
    assert client.get("/api/v1/scans?level=critical", headers=a).json()["total"] == 1 and client.get("/api/v1/scans?type=url", headers=a).json()["total"] == 0
    assert client.delete(f"/api/v1/scans/{sid}", headers=a).status_code == 200
    assert db.scalar(select(func.count()).select_from(ScanIndicator).where(ScanIndicator.scan_id == uuid.UUID(sid))) == 0


def test_expired_scans_are_hidden_then_purged(client, account, db):
    _, h, _ = account()
    sid = client.post(A + "message", headers=h, json={"content": SCAM, "save": True}).json()["scan_id"]
    db.execute(update(ScanRecord).where(ScanRecord.id == uuid.UUID(sid)).values(expires_at=utcnow() - timedelta(days=1))); db.commit()
    assert client.get(f"/api/v1/scans/{sid}", headers=h).status_code == 404
    from app.cli import purge
    purge()
    assert db.scalar(select(func.count()).select_from(ScanRecord).where(ScanRecord.id == uuid.UUID(sid))) == 0


def test_research_rows_carry_no_content_or_owner(client, account, db):
    _, h, _ = account()
    client.post(A + "message", headers=h, json={"content": SCAM + " zebra-marker", "share_anonymous": True})
    assert set(ResearchRecord.__table__.columns.keys()) == {"id", "day", "type", "score", "level", "category", "indicators", "model_version", "demo"}
    assert "zebra" not in str(db.execute(text("select * from research_records")).all())


def test_reports_need_a_verified_email_and_count_once(client, account):
    body = {"kind": "phone", "value": "+60 11-2222 3344", "category": "family", "region": "Johor"}
    assert client.post("/api/v1/reports", json=body).status_code == 401
    _, un, _ = account(verified=False); assert client.post("/api/v1/reports", headers=un, json=body).status_code == 403
    _, a, _ = account(); _, b, _ = account()
    for h in (a, a, b):
        assert client.post("/api/v1/reports", headers=h, json=body).status_code == 201
    r = client.post(A + "phone", json={"content": "011-2222 3344"}).json()["result"]
    i = next(x for x in r["indicators"] if x["id"] == "community_report")
    assert i["status"] == "unverified" and i["evidence"] == "2" and r["basis"] == "model" and r["level"] == "caution"
    assert client.post("/api/v1/reports", headers=a, json={**body, "region": "Atlantis"}).status_code == 422
    assert len(client.get("/api/v1/reports", headers=a).json()) == 1


def test_only_moderators_can_change_a_report(client, account, db):
    _, h, _ = account(); client.post("/api/v1/reports", headers=h, json={"kind": "url", "value": "https://bad.example.org/x", "category": "phishing"})
    rid = db.scalar(select(CommunityReport.id).order_by(CommunityReport.created_at.desc()))
    assert client.post(f"/api/v1/reports/{rid}/status?status=rejected", headers=h).status_code == 404


def test_official_list_gives_a_confirmed_match(client, db):
    n = intel.BNM.store(db, [{"name": "Example Gold Scheme", "regisration_number": "", "added_date": "2025-08-25", "websites": ["https://gold-scheme.example.net/join", "https://www.facebook.com/example.scheme"]}, {"name": "No Site Sdn Bhd", "websites": None}])
    assert n == 3
    r = client.post(A + "url", json={"content": "http://gold-scheme.example.net/other"}).json()["result"]
    assert r["basis"] == "confirmed" and r["score"] >= 90 and r["indicators"][0]["status"] == "confirmed" and "Bank Negara" in r["indicators"][0]["why"]["en"]
    assert client.post(A + "message", json={"content": "join us at gold-scheme.example.net today"}).json()["result"]["basis"] == "confirmed"
    assert client.post(A + "url", json={"content": "https://www.facebook.com/"}).json()["result"]["basis"] == "model"  # the platform is not condemned
    assert client.post(A + "url", json={"content": "https://facebook.com/example.scheme"}).json()["result"]["basis"] == "confirmed"


def test_falls_back_to_the_republished_copy(monkeypatch):
    line = '{"id":"x","caption":"Example Gold","properties":{"website":["https://gold.example.net"]}}'
    calls = []

    class R:
        def __init__(self, code, text): self.status_code, self.text = code, text
        def json(self): return json.loads(self.text)
        def raise_for_status(self): assert self.status_code == 200
    monkeypatch.setattr(intel.httpx, "get", lambda u, **k: calls.append(u) or (R(404, "{}") if "bnm.gov.my" in u else R(200, line + "\nnot json\n")))
    assert intel.BNM.fetch() == [{"name": "Example Gold", "websites": ["https://gold.example.net"], "added_date": ""}] and len(calls) == 2


def test_empty_download_keeps_the_old_list(db):
    before = db.scalar(select(func.count()).select_from(intel.ThreatIntelligence))
    try:
        intel.BNM.store(db, []); raise AssertionError
    except ValueError:
        assert db.scalar(select(func.count()).select_from(intel.ThreatIntelligence)) == before


def test_overview_separates_evidence_and_hides_small_groups(client, account):
    for i in range(6):
        _, h, _ = account(); client.post("/api/v1/reports", headers=h, json={"kind": "message", "value": f"scam text {i}", "category": "job", "region": "Selangor" if i < 5 else "Perlis"})
    o = client.get("/api/v1/intelligence/overview").json()
    regions = {r["key"]: r["count"] for r in o["community"]["by_region"]}
    assert regions.get("Selangor", 0) >= 5 and "Perlis" not in regions and o["demo"] is False
    assert {"verified", "community", "model"} <= set(o) and o["verified"]["by_source"][0]["source"] == "Bank Negara Malaysia"
    t = client.get("/api/v1/intelligence/trends?days=30").json(); assert len(t["series"]) == 30 and t["series"][-1]["community"] >= 6
    assert "scam text" not in json.dumps(o)


def test_demo_rows_are_labelled(client):
    from app.cli import demo, demo_clear
    demo(); assert client.get("/api/v1/intelligence/overview").json()["demo"] is True
    demo_clear(); assert client.get("/api/v1/intelligence/overview").json()["demo"] is False
