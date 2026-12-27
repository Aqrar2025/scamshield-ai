"""scam.ai is replaced by a stand-in here. No test spends credits or needs a key."""
import httpx
import pytest

from app.config import Settings
from app.services import scamai

A = "/api/v1/analyze/"
KEY = "test-placeholder"


def answer(verdict="LIKELY_SCAM", score=.93, reasons=None, visited=True):
    return {"id": "chk_1", "status": "done", "verdict": verdict, "score": score, "summary": "Imitates a bank", "visited_page": visited,
            "reasons": reasons if reasons is not None else [{"about": "link", "text": "The page copies a bank login.", "from": "link_check", "code": "x", "decisive": True, "source": {"name": "Example Blocklist", "url": None}}, {"text": "Registered 3 days ago.", "source": None}]}


@pytest.fixture
def scam_ai(monkeypatch):
    """Records every request and returns whatever the test sets."""
    class Fake:
        sent: list = []
        reply = (200, answer())
    fake = Fake()
    fake.sent = []

    def post(url, json, headers, timeout):
        fake.sent.append((url, json, headers))
        if isinstance(fake.reply, Exception):
            raise fake.reply
        code, body = fake.reply
        return httpx.Response(code, json=body)
    s = Settings(scamai_api_key=KEY, scamai_daily_limit=1000, _env_file=None)
    monkeypatch.setattr(scamai, "settings", lambda: s)
    monkeypatch.setattr(scamai.httpx, "post", post)
    monkeypatch.setattr(scamai, "CLIENT", scamai.Client())
    fake.settings = s
    return fake


def post(client, kind, content, **k):
    return client.post(A + kind, json={"content": content, **k}).json()["result"]


def test_without_a_key_nothing_is_sent(client, monkeypatch):
    monkeypatch.setattr(scamai.httpx, "post", lambda *a, **k: pytest.fail("sent"))
    assert post(client, "url", "https://example.org/x")["details"]["scamai"] == "not_set_up"
    assert client.get("/api/v1/system/status").json()["scamai"] == "not_set_up"


def test_a_likely_scam_raises_the_score_and_shows_its_sources(client, scam_ai):
    r = post(client, "url", "https://quiet-shop.example.org/login")
    assert r["score"] == 93 and r["level"] == "critical" and r["category"] == "phishing" and r["basis"] == "model" and "already_paid" in r["actions"]
    i = [x for x in r["indicators"] if x["source"] == "scamai"]
    assert i[0]["title"]["en"] == "scam.ai: likely a scam" and "Example Blocklist" in i[0]["why"]["en"] and len(i) == 2 and all(x["status"] == "suspicion" for x in i)
    assert abs(sum(r["contributions"].values()) - 93) < .2 and r["contributions"]["scamai"] > 0 and r["details"]["scamai_page"] == "true"
    url, body, headers = scam_ai.sent[0]
    assert url == "https://api.scam.ai/v1/checks" and body == {"urls": ["https://quiet-shop.example.org/login"], "region": "MY", "language": "en"}
    assert headers == {"x-api-key": KEY, "X-Check-Keep": "no"} and KEY not in str(r)


def test_it_never_lowers_a_score_or_claims_safety(client, scam_ai):
    scam_ai.reply = (200, answer("NO_SCAM_SIGNS", .1, []))
    t = "Tahniah! Anda menang RM5000. Bayar RM50 duit proses sekarang"
    r = post(client, "message", t)
    assert r["score"] >= 75 and r["details"]["scamai"] == "NO_SCAM_SIGNS"
    i = next(x for x in r["indicators"] if x["id"] == "scamai")
    assert i["status"] == "info" and "not proof" in i["why"]["en"] and i["weight"] == 0


def test_suspicious_means_at_least_high(client, scam_ai):
    scam_ai.reply = (200, answer("SUSPICIOUS", .4))
    r = post(client, "phone", "+44 7911 123456")
    assert r["score"] == 50 and r["level"] == "high" and "semak_mule" not in r["actions"]
    assert scam_ai.sent[0][1]["phones"] == ["+447911123456"]


@pytest.mark.parametrize("reply,state", [((402, {}), "no_credit"), ((429, {}), "limit"), ((500, {}), "failed"), ((200, {"nonsense": 1}), "failed"), ((200, [1]), "failed"), (httpx.ReadTimeout("slow"), "failed")])
def test_a_failed_check_is_reported_and_the_rest_still_works(client, scam_ai, reply, state):
    scam_ai.reply = reply
    r = post(client, "url", "http://maybank2u-my.top/pay")
    assert r["details"]["scamai"] == state and r["score"] >= 50 and not any(i["source"] == "scamai" for i in r["indicators"])


def test_private_numbers_are_blanked_before_sending(client, scam_ai):
    post(client, "message", "My card 4111 1111 1111 1111, IC 900101-14-5678, OTP 482913, 730268 is your code, acc 1140 2233 4455. Call 011-2345 6789 about RM500")
    t = scam_ai.sent[0][1]["text"]
    assert not any(x in t for x in ("4111", "900101", "482913", "730268", "1140")) and "011-2345 6789" in t and "RM500" in t
    post(client, "url", "https://user:secret@shop.example.org/a?email=aina@example.com&id=7")
    assert scam_ai.sent[1][1]["urls"] == ["https://shop.example.org/a?email=x&id=7"]


def test_wifi_and_payment_codes_stay_here(client, scam_ai):
    assert post(client, "qr", "WIFI:T:WPA;S:Cafe;P:hunter22;;")["details"]["scamai"] == "not_applicable"
    assert post(client, "phone", "997")["details"]["scamai"] == "not_applicable" and scam_ai.sent == []


def test_same_item_is_not_paid_for_twice_and_spending_is_capped(client, scam_ai):
    for _ in range(3):
        post(client, "url", "https://once.example.org/")
    assert len(scam_ai.sent) == 1
    scam_ai.settings.scamai_daily_limit = 2
    post(client, "url", "https://two.example.org/")
    assert post(client, "url", "https://three.example.org/")["details"]["scamai"] == "limit" and len(scam_ai.sent) == 2


def test_batch_checks_each_item_in_order(client, scam_ai):
    items = ["https://a.example.org/", "http://maybank2u-my.top/pay", "https://a.example.org/", "https://b.example.net/"]
    r = client.post(A + "batch", json={"kind": "url", "items": items})
    assert r.status_code == 200 and [x["content"] for x in r.json()["items"]] == ["https://a.example.org/", "http://maybank2u-my.top/pay", "https://b.example.net/"] and len(scam_ai.sent) == 3
    p = client.post(A + "batch", json={"kind": "phone", "items": ["+6581234567", "012-345 6789", "81234567"], "home": "SG"}).json()["items"]
    assert [x["result"]["details"]["country"] for x in p][0] == "Singapore" and p[2]["result"]["details"]["e164"] == "+6581234567"
    assert client.post(A + "batch", json={"kind": "url", "items": ["x.com"] * 21}).status_code == 422 and client.post(A + "batch", json={"kind": "message", "items": ["x"]}).status_code == 422
