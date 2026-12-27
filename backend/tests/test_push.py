import base64
import json

import httpx
import pytest
from sqlalchemy import delete, select

from app.config import Settings
from app.models import Announcement
from app.services import push

ACCOUNT = base64.b64encode(json.dumps({"project_id": "demo-project"}).encode()).decode()


@pytest.fixture
def setup(monkeypatch, db):
    db.execute(delete(Announcement))
    db.commit()
    sent, state = [], {"version": 24, "status": 200, "account": ACCOUNT}
    monkeypatch.setattr(push, "settings", lambda: Settings(latest_app_version=state["version"], fcm_service_account_b64=state["account"], _env_file=None))
    monkeypatch.setattr(push, "token", lambda info: "short-lived")

    def post(url, **k):
        sent.append((url, k))
        return httpx.Response(state["status"], request=httpx.Request("POST", url))
    monkeypatch.setattr(push.httpx, "post", post)
    return sent, state


def test_a_version_is_announced_once_to_the_topic(setup):
    sent, state = setup
    assert push.announce() == "announced version 24"
    push.announce()
    state["version"] = 23
    push.announce()
    assert len(sent) == 1
    url, k = sent[0]
    assert url == "https://fcm.googleapis.com/v1/projects/demo-project/messages:send"
    assert k["json"]["message"]["topic"] == "updates" and k["json"]["message"]["data"] == {"version_code": "24"}
    state["version"] = 25
    assert push.announce() == "announced version 25" and len(sent) == 2


def test_a_failed_send_is_tried_again(setup, db):
    sent, state = setup
    state["status"] = 503
    with pytest.raises(httpx.HTTPStatusError):
        push.announce()
    assert db.scalars(select(Announcement)).all() == []
    state["status"] = 200
    assert push.announce() == "announced version 24"


def test_nothing_is_sent_without_a_key_or_version(setup):
    sent, state = setup
    state["account"] = ""
    assert push.announce().startswith("off")
    state.update(account=ACCOUNT, version=0)
    assert push.announce().startswith("off") and not sent
