import json
import uuid

from sqlalchemy import func, select, text

from app.models import CommunityReport, ThreatIntelligence
from app.services import intel

A = "/api/v1/analyze/"
SCAM = "Tahniah! Anda menang RM5000. Bayar RM50 duit proses sekarang"


def device() -> str:
    return uuid.uuid4().hex


def report(client, who, **b):
    return client.post("/api/v1/reports", json={"install_id": who, "kind": "phone", "value": "+60 11-2222 3344", "category": "family", **b})


def test_scans_leave_no_trace(client, db):
    tables = db.scalars(text("select table_name from information_schema.tables where table_schema='public'")).all()
    assert set(tables) == {"alembic_version", "threat_intelligence", "community_reports", "model_versions", "model_evaluations", "announcements"}
    before = [db.execute(text(f"select count(*) from {t}")).scalar() for t in sorted(tables)]  # noqa: S608
    assert "scan_id" not in client.post(A + "message", json={"content": SCAM}).json()
    db.rollback()
    assert [db.execute(text(f"select count(*) from {t}")).scalar() for t in sorted(tables)] == before  # noqa: S608
    assert client.post(A + "message", json={"content": SCAM, "save": True}).status_code == 422


def test_reports_are_anonymous_and_need_several_phones(client, db):
    a, b, c = device(), device(), device()
    find = lambda: [i for i in client.post(A + "phone", json={"content": "011-2222 3344"}).json()["result"]["indicators"] if i["id"] == "community_report"]  # noqa: E731
    for who in (a, a, a, b):
        assert report(client, who).status_code == 201
    assert find() == []   # one phone cannot inflate the count, and two are not enough
    report(client, c)
    i = find()[0]
    assert i["status"] == "unverified" and i["evidence"] == "3"
    r = client.post(A + "phone", json={"content": "011-2222 3344"}).json()["result"]
    assert r["basis"] == "model" and r["level"] == "caution"
    row = db.execute(text("select * from community_reports limit 1")).mappings().one()
    assert a not in str(dict(row)) and b"2222" not in bytes(row["payload"])
    assert client.post("/api/v1/reports/forget", json={"install_id": a}).json()["message"] == "Deleted 1" and find() == []
    assert report(client, a, category="nonsense").status_code == 422


def test_a_rejected_item_is_hidden(client, db):
    for _ in range(3):
        report(client, device(), kind="url", value="https://fine.example.org/x", category="phishing")
    url = lambda: client.post(A + "url", json={"content": "https://fine.example.org/x"}).json()["result"]["indicators"][0]["id"]  # noqa: E731
    assert url() == "community_report"
    from app import cli
    cli.reports()
    cli.reject(str(db.scalar(select(CommunityReport.id).where(CommunityReport.kind == "url").limit(1))))
    assert url() != "community_report"


def test_official_lists_give_a_confirmed_match(client, db):
    n = intel.BNM.store(db, [{"name": "Example Gold Scheme", "added_date": "2025-08-25", "websites": ["https://gold-scheme.example.net/join", "https://www.facebook.com/example.scheme"]}, {"name": "No Site Sdn Bhd", "websites": None}])
    assert n == 3 and intel.SC.store(db, [{"name": "Example Forex Club", "websites": ["www.forex-club.net/join"], "phones": ["+6011-5555 6677"], "added_date": "2026-01-02"}]) == 2
    r = client.post(A + "url", json={"content": "http://gold-scheme.example.net/other"}).json()["result"]
    assert r["basis"] == "confirmed" and r["score"] >= 90 and r["indicators"][0]["status"] == "confirmed" and "Bank Negara" in r["indicators"][0]["why"]["en"]
    assert client.post(A + "message", json={"content": "join us at gold-scheme.example.net today"}).json()["result"]["basis"] == "confirmed"
    assert client.post(A + "url", json={"content": "https://www.facebook.com/"}).json()["result"]["basis"] == "model"  # the platform is not condemned
    assert client.post(A + "url", json={"content": "https://facebook.com/example.scheme"}).json()["result"]["basis"] == "confirmed"
    p = client.post(A + "phone", json={"content": "+601155556677"}).json()["result"]
    assert p["basis"] == "confirmed" and "Securities Commission" in p["indicators"][0]["why"]["en"]


def test_official_page_and_search(client):
    o = {x["id"]: x for x in client.get("/api/v1/official").json()}
    assert set(o) == {"bnm_fca", "sc_ial"} and o["bnm_fca"]["names"] == 2 and o["sc_ial"]["last_sync"] and o["sc_ial"]["page"].startswith("https://www.sc.com.my/")
    f = client.get("/api/v1/official/search", params={"q": "forex c"}).json()
    assert f == [{"name": "Example Forex Club", "source": "Securities Commission Malaysia", "added_on": "2026-01-02", "sites": ["forex-club.net"]}]
    assert client.get("/api/v1/official/search", params={"q": "%%"}).json() == [] and client.get("/api/v1/official/search", params={"q": "x"}).status_code == 422
    assert "2222" not in json.dumps(o)


def test_falls_back_to_the_republished_copy(monkeypatch):
    line = '{"id":"x","caption":"Example Gold","properties":{"website":["https://gold.example.net"]}}'
    calls = []

    class R:
        def __init__(self, code, text): self.status_code, self.text = code, text
        def json(self): return json.loads(self.text)
        def raise_for_status(self): assert self.status_code == 200
    monkeypatch.setattr(intel.httpx, "get", lambda u, **k: calls.append(u) or (R(404, "{}") if "bnm.gov.my" in u else R(200, line + "\nnot json\n")))
    assert intel.BNM.fetch() == [{"name": "Example Gold", "websites": ["https://gold.example.net"], "phones": [], "added_date": ""}] and len(calls) == 2
    assert intel.SC.fetch() and calls[2:] == ["https://data.opensanctions.org/datasets/latest/my_investor_alert_list/targets.nested.json"]


def test_a_failed_download_keeps_the_old_list(db, monkeypatch, capsys):
    count = lambda: db.scalar(select(func.count()).select_from(ThreatIntelligence))  # noqa: E731
    before = count()
    monkeypatch.setattr(intel.OfficialList, "fetch", lambda self: [])
    from app import cli
    assert cli.sync() is True and "kept the previous copy" in capsys.readouterr().out
    db.rollback()
    assert count() == before > 0
