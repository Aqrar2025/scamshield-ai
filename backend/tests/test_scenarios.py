"""The ten scenarios in the product brief, through the HTTP API."""
import pytest

A = "/api/v1/analyze/"
SCAMS = [
    ("message", "Tahniah! Anda memenangi RM8,888 cabutan bertuah. Bayar RM250 duit proses untuk tuntut hadiah.", {"prize"}),
    ("message", "CIMB: your account has been suspended. Verify within 24 hours at http://cimb-secure.top/login", {"bank_impersonation", "phishing"}),
    ("message", "Pos Malaysia: bungkusan anda ditahan. Kemas kini alamat dan bayar RM1.50 di http://pos-my.icu/v", {"delivery", "phishing"}),
    ("message", "Saya Sarjan Lim dari Bukit Aman. IC tuan terlibat pengubahan wang haram. Pindahkan simpanan ke akaun selamat.", {"authority_impersonation"}),
    ("url", "http://maybank2u.com.my.secure-login.top/verify", {"phishing"}),
    ("qr", "https://maybank2u-my.top/pay", {"phishing"}),
]
CALM = [("message", "Mak, dah sampai rumah. Malam ni masak apa?"), ("message", "Mum, I reached home. What are we having for dinner?"), ("message", "Maybank: TAC 482913 for transfer RM200. Never share your TAC with anyone."), ("url", "https://www.maybank2u.com.my/home"), ("phone", "012-345 6789"), ("phone", "+65 6123 4567")]


@pytest.mark.parametrize("kind,content,cats", SCAMS)
def test_scams_score_high(client, kind, content, cats):
    r = client.post(A + kind, json={"content": content}).json()["result"]
    assert r["score"] >= 50 and r["level"] in ("high", "critical") and r["category"] in cats
    assert "already_paid" in r["actions"] and r["basis"] == "model"


@pytest.mark.parametrize("kind,content", CALM)
def test_ordinary_content_scores_low(client, kind, content):
    r = client.post(A + kind, json={"content": content}).json()["result"]
    assert r["score"] < 25, [i["id"] for i in r["indicators"]]
    assert not any(i["status"] == "confirmed" for i in r["indicators"])


def test_unknown_number_is_reported_as_unknown(client):
    r = client.post(A + "phone", json={"content": "012-345 6789"}).json()["result"]
    assert [i["id"] for i in r["indicators"]] == ["unknown_number"] and r["details"]["country"] == "Malaysia"


def test_ambiguous_message_is_not_high_confidence(client):
    assert client.post(A + "message", json={"content": "please pay today"}).json()["result"]["confidence"] != "high"


def test_highlights_use_utf16_offsets(client):
    t = "😀 Bayar RM250 duit proses sekarang"
    r = client.post(A + "message", json={"content": t}).json()["result"]
    raw = t.encode("utf-16-le")
    assert any("duit proses" in raw[2 * h["start"]:2 * h["end"]].decode("utf-16-le") for h in r["highlights"])


def test_payment_qr_shows_payee(client):
    from app.engine.qr import crc16
    f = lambda t, v: f"{t}{len(v):02d}{v}"  # noqa: E731
    s = f("00", "01") + f("01", "11") + f("53", "458") + f("58", "MY") + f("59", "KEDAI ALI") + f("60", "IPOH") + "6304"
    r = client.post(A + "qr", json={"content": s + crc16(s)}).json()["result"]
    assert r["details"]["name"] == "KEDAI ALI" and r["category"] == "payment_qr"
    assert any(i["id"] == "qr_crc_bad" for i in client.post(A + "qr", json={"content": s.replace("ALI", "ABU") + crc16(s)}).json()["result"]["indicators"])
