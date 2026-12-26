"""Loads the shared rule file and the exported model."""
import json
import os
from functools import lru_cache
from pathlib import Path


def shared_dir() -> Path:
    if env := os.environ.get("SHARED_DIR"):
        return Path(env)
    for p in Path(__file__).resolve().parents:
        if (p / "shared" / "detection.json").exists():
            return p / "shared"
    raise FileNotFoundError("shared/detection.json not found; set SHARED_DIR")


@lru_cache
def detection() -> dict:
    return json.loads((shared_dir() / "detection.json").read_text("utf-8"))


@lru_cache
def model() -> dict | None:
    p = shared_dir() / "model.json"
    return json.loads(p.read_text("utf-8")) if p.exists() else None
