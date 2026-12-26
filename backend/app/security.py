"""Password hashing, tokens, encryption at rest, one-time codes and rate limiting."""
import base64
import hashlib
import hmac
import json
import secrets
import threading
import time
import uuid
from collections import defaultdict, deque
from datetime import datetime, timedelta, timezone
from functools import lru_cache

import jwt
from argon2 import PasswordHasher
from argon2.exceptions import Argon2Error, InvalidHashError
from cryptography.fernet import Fernet
from fastapi import Depends, HTTPException, Request
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy import select, update

from .config import settings
from .db import Session, get_db
from .models import AuditLog, OneTimeCode, RefreshToken, User

_ph = PasswordHasher()
_DUMMY = _ph.hash("timing-equaliser")
bearer = HTTPBearer(auto_error=False)


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


@lru_cache
def _secret() -> bytes:
    s = settings().jwt_secret
    return s.encode() if s else secrets.token_bytes(32)  # development: sessions end when the server restarts


@lru_cache
def _fernet() -> Fernet:
    k = settings().data_key
    return Fernet(k.encode() if k else base64.urlsafe_b64encode(hashlib.sha256(b"data" + _secret()).digest()))


def seal(obj) -> bytes:
    return _fernet().encrypt(json.dumps(obj, ensure_ascii=False).encode())


def unseal(b: bytes):
    return json.loads(_fernet().decrypt(b))


def keyed_hash(v: str) -> str:
    return hmac.new(_secret() if not settings().data_key else settings().data_key.encode(), v.encode(), hashlib.sha256).hexdigest()


def hash_password(p: str) -> str:
    return _ph.hash(p)


def verify_password(h: str | None, p: str) -> bool:
    try:
        ok = _ph.verify(h or _DUMMY, p)
        return ok and h is not None
    except (Argon2Error, InvalidHashError):
        return False


def access_token(u: User) -> str:
    n = utcnow()
    return jwt.encode({"sub": str(u.id), "iat": n, "exp": n + timedelta(minutes=settings().access_minutes), "typ": "access"}, _secret(), "HS256")


def new_refresh(db: Session, uid: uuid.UUID, family: uuid.UUID | None = None) -> str:
    raw = secrets.token_urlsafe(48)
    db.add(RefreshToken(user_id=uid, family=family or uuid.uuid4(), token_hash=hashlib.sha256(raw.encode()).hexdigest(), expires_at=utcnow() + timedelta(days=settings().refresh_days)))
    return raw


def rotate_refresh(db: Session, raw: str) -> tuple[User, str]:
    """Each refresh token works once. Re-use means it was copied, so the whole family is revoked."""
    t = db.scalar(select(RefreshToken).where(RefreshToken.token_hash == hashlib.sha256(raw.encode()).hexdigest()).with_for_update())
    if t is None or t.expires_at < utcnow():
        raise HTTPException(401, "Please log in again")
    if t.revoked_at is not None:
        db.execute(update(RefreshToken).where(RefreshToken.family == t.family, RefreshToken.revoked_at.is_(None)).values(revoked_at=utcnow()))
        audit(db, str(t.user_id), "refresh_reuse")
        db.commit()
        raise HTTPException(401, "Please log in again")
    t.revoked_at = utcnow()
    u = db.get(User, t.user_id)
    return u, new_refresh(db, u.id, t.family)


def revoke_all(db: Session, uid: uuid.UUID):
    db.execute(update(RefreshToken).where(RefreshToken.user_id == uid, RefreshToken.revoked_at.is_(None)).values(revoked_at=utcnow()))


def issue_code(db: Session, u: User, purpose: str) -> str:
    code = f"{secrets.randbelow(10**6):06d}"
    db.query(OneTimeCode).filter_by(user_id=u.id, purpose=purpose).delete()
    db.add(OneTimeCode(user_id=u.id, purpose=purpose, code_hash=keyed_hash(f"{u.id}:{purpose}:{code}"), attempts=0, expires_at=utcnow() + timedelta(minutes=15)))
    return code


def use_code(db: Session, u: User | None, purpose: str, code: str) -> None:
    c = db.scalar(select(OneTimeCode).where(OneTimeCode.user_id == u.id, OneTimeCode.purpose == purpose).with_for_update()) if u else None
    if c is None or c.expires_at < utcnow() or c.attempts >= 5:
        raise HTTPException(400, "Code is wrong or expired")
    if not hmac.compare_digest(c.code_hash, keyed_hash(f"{u.id}:{purpose}:{code}")):
        c.attempts += 1
        db.commit()
        raise HTTPException(400, "Code is wrong or expired")
    db.delete(c)


def audit(db: Session, actor: str, action: str):
    db.add(AuditLog(actor=keyed_hash(actor), action=action))


def optional_user(cred: HTTPAuthorizationCredentials | None = Depends(bearer), db: Session = Depends(get_db)) -> User | None:
    if cred is None:
        return None
    try:
        p = jwt.decode(cred.credentials, _secret(), ["HS256"], options={"require": ["exp", "sub"]})
        u = db.get(User, uuid.UUID(p["sub"])) if p.get("typ") == "access" else None
    except (jwt.InvalidTokenError, ValueError):
        u = None
    if u is None:
        raise HTTPException(401, "Session expired", headers={"WWW-Authenticate": "Bearer"})
    return u


def current_user(u: User | None = Depends(optional_user)) -> User:
    if u is None:
        raise HTTPException(401, "Log in first", headers={"WWW-Authenticate": "Bearer"})
    return u


class RateLimiter:
    """Sliding one-minute window per client. In-process: with several workers, put a shared limit on the proxy too."""

    def __init__(self):
        self.hits: dict[str, deque] = defaultdict(deque)
        self.lock = threading.Lock()

    def check(self, key: str, limit: int):
        now = time.monotonic()
        with self.lock:
            q = self.hits[key]
            while q and q[0] < now - 60:
                q.popleft()
            if len(q) >= limit:
                raise HTTPException(429, "Too many requests", headers={"Retry-After": str(int(61 - (now - q[0])))})
            q.append(now)
            if len(self.hits) > 20_000:
                for k in [k for k, v in self.hits.items() if not v or v[-1] < now - 60]:
                    del self.hits[k]


limiter = RateLimiter()


def client_ip(r: Request) -> str:
    if settings().trust_proxy and (f := r.headers.get("x-forwarded-for")):
        return f.split(",")[-1].strip()
    return r.client.host if r.client else "unknown"


def limit_analyze(r: Request):
    limiter.check("a:" + client_ip(r), settings().rate_analyze_per_minute)


def limit_auth(r: Request):
    limiter.check("u:" + client_ip(r), settings().rate_auth_per_minute)
