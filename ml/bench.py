"""Measure inference time on this machine. python ml/bench.py"""
import json, platform, statistics, sys, time
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]; sys.path.insert(0, str(ROOT / "backend"))
from app.engine import get_analyzer  # noqa: E402
a = get_analyzer(); texts = [l.split("\t")[2] for f in ("challenge_dev", "challenge_frozen") for l in (ROOT / f"ml/data/{f}.tsv").read_text().splitlines()]
for t in texts: a.message(t)
ms = []
for _ in range(10):
    for t in texts: s = time.perf_counter(); a.message(t); ms.append((time.perf_counter() - s) * 1000)
ms.sort(); print(json.dumps({"machine": platform.machine(), "python": platform.python_version(), "messages": len(ms), "median_ms": round(statistics.median(ms), 3), "p95_ms": round(ms[int(.95 * len(ms))], 3)}))
