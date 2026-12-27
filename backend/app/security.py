"""Encryption at rest, keyed hashes and rate limiting."""
import base64
import hashlib
import hmac
import json
import secrets
import threading
import time
from collections import defaultdict, deque
from datetime import datetime, timezone
from functools import lru_cache

from cryptography.fernet import Fernet
from fastapi import HTTPException, Request

from .config import settings


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


@lru_cache
def _key() -> bytes:
    k = settings().data_key
    return k.encode() if k else base64.urlsafe_b64encode(secrets.token_bytes(32))  # development: unreadable after a restart


def seal(obj) -> bytes:
    return Fernet(_key()).encrypt(json.dumps(obj, ensure_ascii=False).encode())


def unseal(b: bytes):
    return json.loads(Fernet(_key()).decrypt(b))


def keyed_hash(v: str) -> str:
    return hmac.new(_key(), v.encode(), hashlib.sha256).hexdigest()


class RateLimiter:
    """Sliding one-minute window per client. In-process: with several workers, put a shared limit on the proxy too."""

    def __init__(self):
        self.hits: dict[str, deque] = defaultdict(deque)
        self.lock = threading.Lock()

    def check(self, key: str, limit: int, cost: int = 1):
        now = time.monotonic()
        with self.lock:
            q = self.hits[key]
            while q and q[0] < now - 60:
                q.popleft()
            if len(q) + cost > limit:
                raise HTTPException(429, "Too many requests", headers={"Retry-After": str(int(61 - (now - q[0])) if q else 60)})
            q.extend([now] * cost)
            if len(self.hits) > 20_000:
                for k in [k for k, v in self.hits.items() if not v or v[-1] < now - 60]:
                    del self.hits[k]


limiter = RateLimiter()


def client_ip(r: Request) -> str:
    if settings().trust_proxy and (f := r.headers.get("x-forwarded-for")):
        return f.split(",")[-1].strip()
    return r.client.host if r.client else "unknown"


def limit_analyze(r: Request, cost: int = 1):
    limiter.check("a:" + client_ip(r), settings().rate_analyze_per_minute, cost)


def limit_report(r: Request):
    limiter.check("r:" + client_ip(r), settings().rate_report_per_minute)
