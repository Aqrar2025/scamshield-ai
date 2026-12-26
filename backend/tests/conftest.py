import os
import re
import uuid
from email import message_from_bytes
from pathlib import Path

os.environ.setdefault("DATABASE_URL", "postgresql+psycopg://scamshield@localhost:5432/scamshield_test")
os.environ.update(ENVIRONMENT="test", RDAP_ENABLED="false", BNM_ENABLED="true", RATE_ANALYZE_PER_MINUTE="100000", RATE_AUTH_PER_MINUTE="100000", MAIL_OUTBOX="/tmp/scamshield-outbox")

import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402
from sqlalchemy import text  # noqa: E402

from alembic import command  # noqa: E402
from alembic.config import Config  # noqa: E402
from app.db import factory  # noqa: E402
from app.main import app  # noqa: E402

PW = "correct horse battery"


@pytest.fixture(scope="session", autouse=True)
def schema():
    """Tests run on PostgreSQL through the real migration, not on a stand-in."""
    with factory()() as db:
        db.execute(text("DROP SCHEMA public CASCADE"))
        db.execute(text("CREATE SCHEMA public"))
        db.commit()
    command.upgrade(Config(str(Path(__file__).parents[1] / "alembic.ini")), "head")


@pytest.fixture(scope="session")
def client():
    with TestClient(app) as c:
        yield c


@pytest.fixture
def db():
    with factory()() as s:
        yield s


def last_code(email: str) -> str:
    for f in sorted(Path("/tmp/scamshield-outbox").glob("*.eml"), key=lambda p: p.stat().st_mtime_ns, reverse=True):
        m = message_from_bytes(f.read_bytes())
        if m["To"] == email:
            return re.search(r"\b(\d{6})\b", m.get_payload(decode=True).decode()).group(1)
    raise AssertionError("no mail for " + email)


@pytest.fixture
def account(client):
    """A new verified account: (email, headers, tokens)."""
    def make(verified=True):
        email = f"{uuid.uuid4().hex[:10]}@example.com"
        assert client.post("/api/v1/auth/register", json={"email": email, "password": PW, "display_name": "Aina"}).status_code == 201
        if verified:
            assert client.post("/api/v1/auth/verify", json={"email": email, "code": last_code(email)}).status_code == 200
        t = client.post("/api/v1/auth/login", json={"email": email, "password": PW}).json()
        return email, {"Authorization": f"Bearer {t['access_token']}"}, t
    return make
