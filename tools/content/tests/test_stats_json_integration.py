"""The two publishing steps of pages.yml: the packs unchanged, plus stats/base.json and stats/watch.json."""
from __future__ import annotations

import json
import re
import subprocess
import sys
import textwrap
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "tools" / "content"))
import stats_json as sj  # noqa: E402

WORKFLOW = (ROOT / ".github" / "workflows" / "pages.yml").read_text(encoding="utf-8")
STEPS = ("Validate and stage content", "Build stats.json")


def _script(step: str) -> str:
    """The shell lines of a named step, as GitHub runs them."""
    found = re.search(rf"^      - name: {re.escape(step)}\n        run: \|\n((?:          .*\n)+)", WORKFLOW, re.M)
    assert found, f"pages.yml has no step {step!r}"
    return textwrap.dedent(found.group(1))


def _files(folder: Path) -> dict[str, bytes]:
    return {str(p.relative_to(folder)): p.read_bytes() for p in folder.rglob("*") if p.is_file()}


def test_the_workflow_publishes_both_files_beside_unchanged_packs(tmp_path):
    for name in ("content", "tools"):
        (tmp_path / name).symlink_to(ROOT / name)
    for step in STEPS:
        run = subprocess.run(["bash", "-e", "-c", _script(step)], cwd=tmp_path, capture_output=True, text=True)
        assert run.returncode == 0, f"{step}: {run.stdout}{run.stderr}"

    published = _files(tmp_path / "_site" / "content" / "v1")
    base = json.loads(published.pop("stats/base.json"))
    watch = json.loads(published.pop("stats/watch.json"))
    assert published == _files(sj.V1_DIR)

    athletes = sj.load_athletes()
    assert base["v"] == sj.VERSION
    assert set(base["players"]) == set(athletes)
    assert set(watch) == {qid for qid, a in athletes.items() if (a.get("links") or {}).get("wikipedia")}


def test_the_steps_run_before_the_upload_and_when_the_generator_changes():
    places = [WORKFLOW.index(f"- name: {step}") for step in STEPS]
    assert places == sorted(places) and places[-1] < WORKFLOW.index("actions/upload-pages-artifact")
    assert '- "tools/content/stats_json.py"' in WORKFLOW.split("workflow_dispatch")[0]
