from datetime import timedelta

import jwt
from conftest import PW, last_code
from sqlalchemy import select

from app import security
from app.models import AuditLog, OneTimeCode, User

U = "/api/v1/auth/"


def test_register_verify_login_and_profile(client, account):
    email, h, t = account(verified=False)
    assert t["email_verified"] is False
    assert client.post(U + "verify", json={"email": email, "code": "000000" if last_code(email) != "000000" else "111111"}).status_code == 400
    assert client.post(U + "verify", json={"email": email, "code": last_code(email)}).status_code == 200
    me = client.get("/api/v1/me", headers=h).json()
    assert me["email"] == email and me["email_verified"] is True
    assert client.patch("/api/v1/me", headers=h, json={"language": "ms", "retention_days": 30}).json()["retention_days"] == 30


def test_register_does_not_reveal_existing_accounts(client, account):
    email, *_ = account()
    a = client.post(U + "register", json={"email": email, "password": PW}); b = client.post(U + "register", json={"email": "new-" + email, "password": PW})
    assert (a.status_code, a.json()) == (b.status_code, b.json())
    assert client.post(U + "forgot", json={"email": "nobody@example.com"}).json() == client.post(U + "forgot", json={"email": email}).json()


def test_wrong_password_and_weak_password(client, account):
    email, *_ = account()
    assert client.post(U + "login", json={"email": email, "password": "wrong password"}).status_code == 401
    assert client.post(U + "login", json={"email": "ghost@example.com", "password": PW}).status_code == 401
    assert client.post(U + "register", json={"email": "x@example.com", "password": "short"}).status_code == 422


def test_refresh_rotates_and_reuse_revokes_the_family(client, account):
    _, _, t = account()
    n = client.post(U + "refresh", json={"refresh_token": t["refresh_token"]}).json()
    assert n["refresh_token"] != t["refresh_token"]
    assert client.post(U + "refresh", json={"refresh_token": t["refresh_token"]}).status_code == 401  # copied token
    assert client.post(U + "refresh", json={"refresh_token": n["refresh_token"]}).status_code == 401  # whole family ends


def test_logout_ends_the_session(client, account):
    _, _, t = account()
    client.post(U + "logout", json={"refresh_token": t["refresh_token"]})
    assert client.post(U + "refresh", json={"refresh_token": t["refresh_token"]}).status_code == 401


def test_password_reset_ends_other_sessions(client, account):
    email, _, t = account()
    client.post(U + "forgot", json={"email": email})
    assert client.post(U + "reset", json={"email": email, "code": last_code(email), "new_password": "a brand new password"}).status_code == 200
    assert client.post(U + "refresh", json={"refresh_token": t["refresh_token"]}).status_code == 401
    assert client.post(U + "login", json={"email": email, "password": PW}).status_code == 401
    assert client.post(U + "login", json={"email": email, "password": "a brand new password"}).status_code == 200


def test_codes_lock_after_five_wrong_tries(client, account):
    email, *_ = account(verified=False)
    good = last_code(email); bad = "123456" if good != "123456" else "654321"
    for _ in range(5):
        assert client.post(U + "verify", json={"email": email, "code": bad}).status_code == 400
    assert client.post(U + "verify", json={"email": email, "code": good}).status_code == 400


def test_expired_forged_and_wrong_type_tokens_are_refused(client, account, db):
    email, *_ = account()
    u = db.scalar(select(User).where(User.email == email)); now = security.utcnow()
    mk = lambda key, **o: jwt.encode({"sub": str(u.id), "exp": now + timedelta(minutes=5), "typ": "access", **o}, key, "HS256")  # noqa: E731
    for tok in (mk(security._secret(), exp=now - timedelta(seconds=5)), mk(b"x" * 32), mk(security._secret(), typ="refresh"), jwt.encode({"sub": str(u.id), "exp": now + timedelta(minutes=5), "typ": "access"}, None, "none"), "garbage"):
        assert client.get("/api/v1/me", headers={"Authorization": f"Bearer {tok}"}).status_code == 401
    assert client.get("/api/v1/me", headers={"Authorization": f"Bearer {mk(security._secret())}"}).status_code == 200


def test_secrets_are_stored_hashed(client, account, db):
    email, *_ = account(verified=False)
    u = db.scalar(select(User).where(User.email == email))
    assert u.password_hash.startswith("$argon2id$") and PW not in u.password_hash
    assert db.scalar(select(OneTimeCode).where(OneTimeCode.user_id == u.id)).code_hash != last_code(email)
    assert not any(email in a.actor or str(u.id) in a.actor for a in db.scalars(select(AuditLog)))


def test_delete_account_erases_everything(client, account, db):
    email, h, _ = account()
    client.post("/api/v1/analyze/message", headers=h, json={"content": "hello there friend", "save": True})
    assert client.request("DELETE", "/api/v1/me", headers=h, json={"password": "nope"}).status_code == 401
    assert client.request("DELETE", "/api/v1/me", headers=h, json={"password": PW}).status_code == 200
    assert db.scalar(select(User).where(User.email == email)) is None and client.get("/api/v1/me", headers=h).status_code == 401
