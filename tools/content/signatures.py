#!/usr/bin/env python3
"""Write content/signatures/<sport>.csv into the published packs (DATA_FORMAT "Signature").

Usage:
    python3 tools/content/signatures.py [--dry-run]

A row counts when its `kind` is not `none` and its `approved` column is `yes`. A missing file, or one without
that column, approves nothing. Every pack index.json lists is made to carry exactly the approved signature of
each player: it is added with its source_url in `sources`, updated, or removed. A changed pack gets the next
pack_version; index.json and the bundled copies follow. An approved row that breaks a rule stops the run
before anything is written.

build_pack.py and rebuild_extras.py run the same step, so a rebuild (the daily refresh) keeps the signatures.
"""
from __future__ import annotations

import argparse
import csv
import json
import re
import sys
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SIGNATURES_DIR = ROOT / "content" / "signatures"
SOUNDS_DIR = ROOT / "shared" / "src" / "commonMain" / "composeResources" / "files" / "sounds" / "signature"
STYLES = ("shout", "soft", "stomp")
FIELDS = ("words", "note", "style", "sound", "source_url")
SOUND_RE = re.compile(r"[a-z0-9_]+")


def _length(text: str) -> int:
    """UTF-16 units, as the app counts."""
    return len(text.encode("utf-16-le")) // 2


def problems(signature, sounds_dir: Path | None = None) -> list[str]:
    """The rules a signature object breaks, `sources` aside (that needs the athlete)."""
    if not isinstance(signature, dict):
        return ["signature must be an object"]
    found = [f"signature.{key} is not a known field" for key in sorted(set(signature) - set(FIELDS))]
    for key, limit in (("words", 16), ("note", 40)):
        value = signature.get(key)
        if not isinstance(value, str) or not value.strip() or _length(value) > limit:
            found.append(f"signature.{key} must be 1 to {limit} characters")
    note = signature.get("note")
    if isinstance(note, str):
        if len(note.splitlines()) > 1:
            found.append("signature.note must be one line")
        if note.rstrip().endswith("."):
            found.append("signature.note must not end with a full stop")
    if signature.get("style") not in STYLES:
        found.append(f"signature.style must be one of {', '.join(STYLES)}")
    url = signature.get("source_url")
    if not isinstance(url, str) or not re.fullmatch(r"https://[^\s/]+\S*", url):
        found.append("signature.source_url must be an https URL")
    if "sound" in signature:
        sound = signature["sound"]
        if not isinstance(sound, str) or not SOUND_RE.fullmatch(sound):
            found.append("signature.sound must be lower case letters, digits and _")
        elif not ((sounds_dir or SOUNDS_DIR) / f"{sound}.wav").is_file():
            found.append(f"signature.sound '{sound}' has no file {sound}.wav in files/sounds/signature/")
    return found


def load(sport: str, directory: Path | None = None) -> dict[str, dict]:
    """{qid: signature} of the sport's approved rows. ValueError names every approved row that is wrong."""
    path = (directory or SIGNATURES_DIR) / f"{sport}.csv"
    if not path.is_file():
        return {}
    with open(path, newline="", encoding="utf-8-sig") as f:
        rows = list(csv.DictReader(f))
    found: dict[str, dict] = {}
    wrong: list[str] = []
    for row in rows:
        cell = {k: (v or "").strip() for k, v in row.items() if isinstance(k, str) and not isinstance(v, list)}
        if cell.get("approved", "").lower() != "yes" or cell.get("kind", "").lower() in ("", "none"):
            continue
        qid = cell.get("qid", "")
        signature = {key: cell[key] for key in FIELDS if cell.get(key)}
        row_problems = problems(signature)
        if not re.fullmatch(r"Q\d+", qid):
            row_problems.append("qid must be a QID")
        if qid in found:
            row_problems.append("the player has two approved rows")
        wrong += [f"{path.name} {qid} {cell.get('name', '')}: {p}" for p in row_problems]
        found[qid] = signature
    if wrong:
        raise ValueError("; ".join(wrong))
    return found


def apply(athletes: list[dict], sport: str, directory: Path | None = None) -> list[dict]:
    """The athletes of a `sport` pack with exactly its approved signatures. The input is not changed."""
    table = load(sport, directory)
    out = []
    for athlete in athletes:
        signature = table.get(athlete.get("id"))
        if signature is None:
            if "signature" in athlete:
                athlete = {k: v for k, v in athlete.items() if k != "signature"}
        else:
            athlete = dict(athlete, signature=signature)
            sources = athlete.get("sources") or []
            if signature["source_url"] not in sources:
                athlete["sources"] = sources + [signature["source_url"]]
        out.append(athlete)
    return out


def listed_packs(index: dict) -> list[dict]:
    """Every entry of the index that names a pack file."""
    featured = [dict(ref=ref, path=ref["path"], bundled=True) for ref in index.get("packs", [])]
    others = [dict(ref=ref, path=ref["path"], bundled=bool(ref.get("bundled")))
              for ref in (index.get("extra_packs") or []) + (index.get("sport_packs") or [])]
    return featured + others


def _write(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def sync(v1_dir: Path, assets_dir: Path, directory: Path | None = None, dry_run: bool = False) -> list[str]:
    """Bring every listed pack up to date with the lists. Returns the paths of the packs that changed."""
    index_path = v1_dir / "index.json"
    index = json.loads(index_path.read_text(encoding="utf-8"))
    changed = []
    # Every pack is worked out before the first write, so a wrong row leaves all files as they were.
    for entry in listed_packs(index):
        file = v1_dir / entry["path"]
        if not file.is_file():
            continue
        pack = json.loads(file.read_text(encoding="utf-8"))
        if not isinstance(pack.get("athletes"), list):
            continue  # validate.py reports it
        athletes = apply(pack["athletes"], entry["ref"]["sport"], directory)
        if athletes != pack["athletes"]:
            changed.append((entry, file, pack, athletes))
    if dry_run or not changed:
        return [entry["path"] for entry, *_ in changed]
    now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    for entry, file, pack, athletes in changed:
        entry["ref"]["pack_version"] += 1
        pack.update(athletes=athletes, pack_version=entry["ref"]["pack_version"], generated_at=now)
        _write(file, pack)
        if entry["bundled"]:
            _write(assets_dir / entry["path"], pack)
    _write(index_path, index)
    _write(assets_dir / "index.json", index)
    return [entry["path"] for entry, *_ in changed]


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Write the approved signatures into the published packs")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args(argv)
    try:
        changed = sync(ROOT / "content" / "v1", ROOT / "app" / "src" / "main" / "assets" / "content",
                       dry_run=args.dry_run)
    except ValueError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    for path in changed:
        print(path)
    print(f"{len(changed)} pack(s) {'would change' if args.dry_run else 'changed'}", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
