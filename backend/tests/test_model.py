"""Guards on the shipped model. Floors sit a little below measured results, so a regression fails the build."""
import json
from pathlib import Path

import pytest

from app.engine import get_analyzer

ROOT = Path(__file__).parents[2]
REPORT = ROOT / "ml/reports/evaluation.json"


@pytest.mark.skipif(not REPORT.exists(), reason="run ml/evaluate.py first")
def test_reported_quality_has_not_regressed():
    r = json.loads(REPORT.read_text())
    t = r["test"]["fusion_logistic (shipped)"]
    assert r["model_version"] == get_analyzer().M["version"]
    assert t["all"]["fpr"] <= .03 and t["all"]["recall"] >= .70 and t["authored_malaysian_ms"]["f1"] >= .80 and t["authored_malaysian_en"]["f1"] >= .85
    assert max(v["flagged_at_50"] for v in r["external_malay_benign"].values()) <= .05


def test_parity_vectors_match_the_engine():
    a = get_analyzer()
    for kind, cases in json.loads((ROOT / "shared/parity.json").read_text()).items():
        if kind != "intel":
            for c in cases:
                assert getattr(a, kind)(c["in"], **({"home": c["home"]} if "home" in c else {}))["score"] == c["score"], c["in"]


def test_every_result_can_explain_itself():
    a = get_analyzer()
    r = a.message("Your parcel is held. Pay RM5 fee at http://pos-my.icu/v")
    assert r["indicators"] and abs(sum(r["contributions"].values()) - r["score"]) <= 1
    assert all(i["title"]["en"] and i["title"]["ms"] and i["why"]["en"] and i["why"]["ms"] for i in r["indicators"])
