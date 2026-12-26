import logging

import pytest
from fastapi import HTTPException

from app import security
from app.config import Settings
from app.engine import get_analyzer
from app.services import intel, llm

A = "/api/v1/analyze/"


def test_validation_errors_never_echo_input(client):
    r = client.post("/api/v1/auth/login", json={"email": "not-an-email", "password": "my-secret-pass"})
    assert r.status_code == 422 and "my-secret-pass" not in r.text and "not-an-email" not in r.text
    r = client.post(A + "message", json={"content": "OTP 123456 private", "extra": "field"})
    assert r.status_code == 422 and "123456" not in r.text


def test_message_content_is_not_logged(client, caplog):
    caplog.set_level(logging.DEBUG)
    client.post(A + "message", json={"content": "giraffe-marker OTP 482913"})
    assert "giraffe-marker" not in caplog.text


@pytest.mark.parametrize("body", [{"content": ""}, {"content": "   "}, {"content": "x" * 10_001}, {}, {"content": 5}])
def test_bad_input_is_refused(client, body):
    assert client.post(A + "message", json=body).status_code == 422


def test_oversized_and_injected_requests(client):
    assert client.post(A + "message", content=b"x" * 70_000, headers={"Content-Type": "application/json"}).status_code == 413
    assert client.post(A + "message", content=iter([b"x" * 40_000] * 3), headers={"Content-Type": "application/json"}).status_code in (400, 413, 422)
    for t in ("'; DROP TABLE users; --", "<script>alert(1)</script>", "\x00\x00abc", "🙂" * 500, "a" * 9_999, "(" * 5000):
        for k in ("message", "url", "phone", "qr"):
            assert client.post(A + k, json={"content": t}).status_code == 200


def test_rate_limit():
    r = security.RateLimiter()
    for _ in range(3):
        r.check("k", 3)
    with pytest.raises(HTTPException) as e:
        r.check("k", 3)
    assert e.value.status_code == 429 and int(e.value.headers["Retry-After"]) > 0
    r.check("other", 3)


def test_security_headers(client):
    h = client.get("/health").headers
    assert h["x-content-type-options"] == "nosniff" and h["cache-control"] == "no-store"


def test_production_refuses_to_start_without_secrets():
    with pytest.raises(ValueError):
        Settings(environment="production", jwt_secret="short", data_key="")


def test_untrusted_urls_are_never_requested(client, monkeypatch):
    """The analyser may contact a registry or an official list, never the address being checked."""
    seen = []
    monkeypatch.setattr(intel.httpx, "get", lambda u, **k: seen.append(u) or (_ for _ in ()).throw(intel.httpx.ConnectError("blocked")))
    monkeypatch.setattr(intel, "settings", lambda: Settings(rdap_enabled=True))
    intel.domain_age.cache_clear()
    client.post(A + "url", json={"content": "http://evil-site.example.org/login"})
    client.post(A + "message", json={"content": "go to http://evil-site.example.org/login"})
    assert seen == ["https://rdap.org/domain/example.org"]


def test_llm_cannot_change_the_score_and_never_sees_the_message(client, monkeypatch):
    r = client.post(A + "message", json={"content": "Tahniah! Anda menang RM5000 walrus-marker, bayar RM50 duit proses"}).json()["result"]
    assert client.post(A + "explain", json={"result": r}).status_code == 404
    sent = {}

    class Reply:
        def raise_for_status(self): ...
        def json(self): return {"response": "It asks for money first."}
    monkeypatch.setattr(llm, "settings", lambda: Settings(llm_provider="ollama"))
    monkeypatch.setattr(llm.httpx, "post", lambda u, **k: sent.update(k["json"]) or Reply())
    e = client.post(A + "explain", json={"result": r, "language": "ms"}).json()
    assert e["text"] == "It asks for money first." and "does not affect the score" in e["note"] and "walrus" not in sent["prompt"]


def test_status_is_honest_about_official_services(client):
    a = {x["id"]: x for x in client.get("/api/v1/system/status").json()["adapters"]}
    assert all(a[k]["access"] == "manual_only" for k in ("semak_mule", "nsrc", "cyber999")) and a["bnm_fca"]["access"] == "open_data"
    e = client.get("/api/v1/guidance/emergency").json(); assert e["hotline"]["number"] == "997" and e["verified_on"]


def test_edge_mode_needs_no_database(monkeypatch):
    from fastapi.testclient import TestClient

    import app.main as m
    s = Settings(edge_mode=True, environment="production", rdap_enabled=False, database_url="postgresql+psycopg://nobody@127.0.0.1:1/none")
    from app.api import public
    for mod in (m, public):
        monkeypatch.setattr(mod, "settings", lambda: s)
    with TestClient(m.create_app()) as c:
        r = c.post(A + "message", json={"content": "Tahniah! Anda menang RM5000, bayar RM50 duit proses"})
        assert r.status_code == 200 and r.json()["result"]["score"] >= 50 and c.post(A + "message", json={"content": "hi there", "save": True}).status_code == 400
        st = c.get("/api/v1/system/status").json(); assert st["edge"] is True and st["database"] == "not used" and st["status"] == "ok"
        assert c.post("/api/v1/auth/login", json={"email": "a@b.co", "password": "x"}).status_code == 404


def test_thresholds_are_configurable():
    a = get_analyzer(); t = "Hi can you transfer RM50 to me for lunch?"; s = a.message(t)["score"]
    assert a.message(t, thresholds={"caution": 1, "high": 2, "critical": 3})["level"] == "critical" and a.message(t, thresholds={"caution": s + 1, "high": 98, "critical": 99})["level"] == "low"
