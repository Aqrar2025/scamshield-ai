import os
from pathlib import Path

os.environ.setdefault("DATABASE_URL", "postgresql+psycopg://scamshield@localhost:5432/scamshield_test")
os.environ.update(ENVIRONMENT="test", RDAP_ENABLED="false", RATE_ANALYZE_PER_MINUTE="100000", RATE_REPORT_PER_MINUTE="100000", SCAMAI_API_KEY="")

import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402
from sqlalchemy import text  # noqa: E402

from alembic import command  # noqa: E402
from alembic.config import Config  # noqa: E402
from app.db import factory  # noqa: E402
from app.main import app  # noqa: E402


@pytest.fixture(scope="session", autouse=True)
def schema():
    """Tests run on PostgreSQL through the real migrations, not on a stand-in."""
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
