"""Integration test for stats_json.py: --check and --out/--watch produce valid, consistent files."""
from __future__ import annotations

import json
import subprocess
import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[3]
SCRIPT = ROOT / "tools" / "content" / "stats_json.py"


def _run(*args, cwd=None):
    return subprocess.run(
        [sys.executable, str(SCRIPT)] + list(args),
        cwd=cwd or ROOT,
        capture_output=True,
        text=True,
    )


def _load_packs(v1: Path):
    """Return {qid: athlete_dict} from all soccer packs."""
    index = json.loads((v1 / "index.json").read_text(encoding="utf-8"))
    refs = list(index["packs"]) + sorted(index.get("extra_packs", []), key=lambda r: r["pack_id"])
    athletes = {}
    for ref in refs:
        if ref["sport"] != "soccer":
            continue
        pack = json.loads((v1 / ref["path"]).read_text(encoding="utf-8"))
        for athlete in pack["athletes"]:
            athletes.setdefault(athlete["id"], athlete)
    return athletes


@pytest.fixture
def v1():
    return ROOT / "content" / "v1"


@pytest.fixture
def pack_athletes(v1):
    return _load_packs(v1)


def test_check_succeeds(tmp_path):
    """--check exits 0 and writes nothing to the working directory."""
    run = _run("--check", cwd=tmp_path)
    assert run.returncode == 0, run.stderr
    assert list(tmp_path.iterdir()) == []


def test_out_and_watch(tmp_path):
    """--out and --watch write valid JSON files."""
    out = tmp_path / "base.json"
    watch = tmp_path / "watch.json"
    run = _run("--out", str(out), "--watch", str(watch), cwd=tmp_path)
    assert run.returncode == 0, run.stderr
    assert out.exists()
    assert watch.exists()
    base = json.loads(out.read_text(encoding="utf-8"))
    watch_data = json.loads(watch.read_text(encoding="utf-8"))
    assert base["v"] == 1
    assert isinstance(base["teams"], dict)
    assert isinstance(base["players"], dict)
    assert isinstance(watch_data, dict)


def test_base_and_watch_have_same_players_as_packs(tmp_path, pack_athletes):
    """base.json players match the soccer packs; watch.json keys are a subset."""
    out = tmp_path / "base.json"
    watch = tmp_path / "watch.json"
    _run("--out", str(out), "--watch", str(watch), cwd=tmp_path)
    base = json.loads(out.read_text(encoding="utf-8"))
    watch_data = json.loads(watch.read_text(encoding="utf-8"))
    pack_qids = set(pack_athletes)
    base_qids = set(base["players"])
    assert base_qids == pack_qids, f"differ: {pack_qids - base_qids} / {base_qids - pack_qids}"
    assert set(watch_data).issubset(base_qids)


def test_both_files_parse_and_share_players(tmp_path, pack_athletes):
    """base.json and watch.json parse, and their player sets are consistent with the packs."""
    out = tmp_path / "base.json"
    watch = tmp_path / "watch.json"
    _run("--out", str(out), "--watch", str(watch), cwd=tmp_path)
    base = json.loads(out.read_text(encoding="utf-8"))
    watch_data = json.loads(watch.read_text(encoding="utf-8"))
    # Both files parse successfully (asserted above).
    # Their players match the packs.
    assert set(base["players"]) == set(pack_athletes)
    # watch.json is a dict of {qid: title}, a subset of base players.
    assert set(watch_data).issubset(set(base["players"]))
