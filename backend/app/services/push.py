"""Tells every phone that a newer app exists, through one Firebase topic. No list of phones is kept here.

The message carries only a version number. The app decides whether that is newer than itself and opens its own built-in page.
Keep the key safe all the same: whoever has it can send phones a message with any text and link, which Android shows by itself.
"""
import base64
import json

import httpx
from google.auth.transport.requests import Request
from google.oauth2 import service_account
from sqlalchemy import func, select
from sqlalchemy.dialects.postgresql import insert

from ..config import settings
from ..db import factory
from ..models import Announcement

TOPIC = "updates"
SCOPE = "https://www.googleapis.com/auth/firebase.messaging"


def account() -> dict:
    return json.loads(base64.b64decode(settings().fcm_service_account_b64, validate=True))


def token(info: dict) -> str:
    c = service_account.Credentials.from_service_account_info(info, scopes=[SCOPE])
    c.refresh(Request())
    return c.token


def send(version: int) -> None:
    info = account()
    r = httpx.post(f"https://fcm.googleapis.com/v1/projects/{info['project_id']}/messages:send", timeout=20, headers={"Authorization": f"Bearer {token(info)}"},
                   json={"message": {"topic": TOPIC, "data": {"version_code": str(version)}, "android": {"priority": "HIGH", "ttl": "604800s", "collapse_key": "update"}}})
    r.raise_for_status()


def announce() -> str:
    """Sends the notice for LATEST_APP_VERSION once, however often or from however many processes it is called."""
    v = settings().latest_app_version
    if not v or not settings().fcm_service_account_b64:
        return "off: set LATEST_APP_VERSION and FCM_SERVICE_ACCOUNT_B64"
    with factory()() as db:
        if (db.scalar(select(func.max(Announcement.version))) or 0) >= v:
            return f"version {v} or newer was already announced"
        # The row is only kept if sending works. Another process inserting the same version waits here, then finds it taken.
        if not db.execute(insert(Announcement).values(version=v).on_conflict_do_nothing()).rowcount:
            return f"version {v} was already announced"
        send(v)
        db.commit()
    return f"announced version {v}"
