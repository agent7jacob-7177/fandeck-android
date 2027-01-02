#!/usr/bin/env python3
"""Build a sport pack from checked/approved athletes.

Reads athlete drafts from content/athletes/<sport>/, filters those with
review.status in (checked, approved), writes pack.json and index.json,
copies them into app/src/main/assets/content/, generates a review HTML
page, and optionally approves athletes.

Usage:
    python3 tools/content/build_pack.py              # build soccer pack
    python3 tools/content/build_pack.py --sport cricket
    python3 tools/content/build_pack.py --approve     # approve all checked athletes
    python3 tools/content/build_pack.py --sport soccer --approve
    python3 tools/content/build_pack.py --register-extra soccer/wc2026.json \
        --pack-id soccer-wc2026 --title "World Cup 2026"
    python3 tools/content/build_pack.py --build-extra soccer/wc2026.json --athletes-dir soccer-wc2026 \
        --list wc2026.csv --pack-id soccer-wc2026 --title "World Cup 2026"

`--build-extra` writes an extra pack file (DATA_FORMAT 4a) from the checked or approved drafts in
content/athletes/<athletes-dir>/, in the order of the list, with `team` and `squad_number` from the
list's columns. It applies the pack data rules like a featured build, but leaves index.json and the
app's assets alone: listing the pack is the separate `--register-extra` step.

`--register-extra` lists an extra pack (DATA_FORMAT sections 3 and 4a) that its own pipeline wrote
to content/v1/<path>: it bumps the pack's version in `extra_packs`, writes pack_id, title, sport and
pack_version into the pack file, and copies only index.json into the app's assets (extra packs are
downloaded, never bundled).

`--build-sport-pack` publishes the star pack of cricket, basketball, tennis, baseball or american_football
(DATA_FORMAT sections 3 `sport_packs` and 4b), in one step, from the approved drafts in content/athletes/<sport>/:

    python3 tools/content/build_pack.py --build-sport-pack cricket --pack-id cricket-stars \\
        --title "Cricket stars" --featured [--list cricket_stars.csv]

It writes content/v1/<sport>/stars.json with the athletes in the order of the list (default
content/lists/<sport>_stars.csv), in the format validate.py demands of a featured sport pack: every athlete
`reviewed: true` and `review.status: approved`, `review.evidence` left out. One player of the list who is not
approved (or has no draft) stops the build with his name, and nothing is written. Then it adds or bumps the
`sport_packs` entry in content/v1/index.json (`pack_version` only goes up; count, path, title, featured) and
copies only index.json to the app's assets: sport packs are never bundled. `packs`, `extra_packs`,
`club_decks` and every soccer file stay as they are, and soccer is refused. Soccer's normalisation rules and
team overrides are not applied: positions and career_stats go out exactly as in the draft. The award ops of
content/overrides/<sport>.json are applied.
It ends by running validate.py; the exit code is not 0 when that fails.

`--register-club-deck` lists a deck that is a view over the extra packs by club (DATA_FORMAT section 3,
`club_decks`), from the `team` column of a content/lists/ file:

    python3 tools/content/build_pack.py --register-club-deck soccer-ucl --title "Champions League" \
        --list ucl2026_clubs.csv
"""
from __future__ import annotations

import argparse
import html
import json
import re
import subprocess
import sys
import urllib.parse
from datetime import datetime, timezone
from pathlib import Path

# ---------------------------------------------------------------------------
# Paths
# ---------------------------------------------------------------------------

BASE = Path(__file__).resolve().parents[2]
ATHLETES_DIR = BASE / "content" / "athletes"
V1_DIR = BASE / "content" / "v1"
INDEX_PATH = V1_DIR / "index.json"
ASSETS_DIR = BASE / "app" / "src" / "main" / "assets" / "content"
REVIEW_DIR = BASE / "content" / "review"
VALIDATE_PATH = Path(__file__).resolve().parent / "validate.py"

sys.path.insert(0, str(Path(__file__).resolve().parent))
import signatures  # noqa: E402
from overrides import apply_award_overrides, apply_overrides, load_overrides  # noqa: E402
from wikidata_map import normalise_for_pack  # noqa: E402


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------


def _load_json(path: Path) -> dict:
    """Read and parse a JSON file."""
    return json.loads(path.read_text(encoding="utf-8"))


def _write_json(path: Path, data: dict) -> None:
    """Write data as pretty-printed JSON."""
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def _load_all_athletes(sport: str) -> list[dict]:
    """Load all athlete JSON files for a sport."""
    sport_dir = ATHLETES_DIR / sport
    if not sport_dir.exists():
        return []
    athletes = []
    for json_file in sorted(sport_dir.glob("*.json")):
        try:
            data = json.loads(json_file.read_text(encoding="utf-8"))
            athletes.append(data)
        except (json.JSONDecodeError, OSError):
            continue
    return athletes


def _filter_reviewed(athletes: list[dict], statuses: list[str]) -> list[dict]:
    """Return athletes whose review.status is in the given statuses."""
    result = []
    for ath in athletes:
        review = ath.get("review")
        if isinstance(review, dict) and review.get("status") in statuses:
            result.append(ath)
    return result


def _bump_pack_version(index: dict, sport: str) -> int:
    """Increment pack_version for a sport; create entry if missing."""
    for pack in index.get("packs", []):
        if pack.get("sport") == sport:
            pack["pack_version"] = pack.get("pack_version", 0) + 1
            return pack["pack_version"]
    # Add new pack entry
    index.setdefault("packs", [])
    index["packs"].append({
        "sport": sport,
        "pack_version": 1,
        "count": 0,
        "path": f"{sport}/pack.json",
    })
    return 1


def _copy_to_assets(src: Path, dst: Path) -> None:
    """Copy a file to the assets directory, preserving directory structure."""
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_text(src.read_text(encoding="utf-8"), encoding="utf-8")


def _signatures_dir() -> Path:
    return BASE / "content" / "signatures"


def _sync_signatures() -> None:
    """Give every listed pack the signatures of this build, so one player carries the same in all of them."""
    for path in signatures.sync(V1_DIR, ASSETS_DIR, _signatures_dir()):
        print(f"Signatures written into {path}")


def _run_validate() -> bool:
    """Run validate.py; return True if it passes."""
    result = subprocess.run(
        [sys.executable, str(VALIDATE_PATH)],
        cwd=str(BASE),
        capture_output=True,
        text=True,
    )
    if result.returncode == 0:
        print(result.stdout.strip())
        return True
    print(result.stderr.strip())
    return False


# ---------------------------------------------------------------------------
# HTML review page generation
# ---------------------------------------------------------------------------


def _generate_review_html(sport: str, athletes: list[dict]) -> Path:
    """Generate an HTML review page for a sport."""
    REVIEW_DIR.mkdir(parents=True, exist_ok=True)
    path = REVIEW_DIR / f"{sport}.html"

    # Build sport name from index
    index = _load_json(INDEX_PATH)
    sport_name = sport
    for s in index.get("sports", []):
        if s.get("id") == sport:
            sport_name = s.get("name", sport)
            break

    cards = []
    for ath in athletes:
        card = _build_card(ath)
        cards.append(card)

    html_content = _render_review_html(sport_name, athletes, cards)
    path.write_text(html_content, encoding="utf-8")
    return path


def _build_card(ath: dict) -> dict:
    """Build a card data structure for an athlete."""
    review = ath.get("review") or {}
    return {
        "id": ath.get("id", ""),
        "name": ath.get("name", ""),
        "description": ath.get("description"),
        "sport": ath.get("sport", ""),
        "reviewed": ath.get("reviewed", False),
        "review_status": review.get("status", "draft"),
        "review_flags": review.get("flags", []),
        "checked_by": review.get("checked_by"),
        "approved_by": review.get("approved_by"),
        "photo": ath.get("photo"),
        "birth_date": ath.get("birth_date"),
        "birth_place": ath.get("birth_place"),
        "countries": ath.get("countries") or [],
        "positions": ath.get("positions") or [],
        "height_cm": ath.get("height_cm"),
        "intro": ath.get("intro"),
        "teams": ath.get("teams") or [],
        "awards": ath.get("awards") or [],
        "facts": ath.get("facts") or [],
        "events": ath.get("events") or [],
        "links": ath.get("links") or {},
        "sources": ath.get("sources") or [],
    }


def _render_review_html(sport_name: str, athletes: list[dict], cards: list[dict]) -> str:
    """Render the full HTML review page."""
    status_colors = {
        "draft": "#6c757d",
        "checked": "#0d6efd",
        "approved": "#198754",
    }

    # Count by status
    counts = {"draft": 0, "checked": 0, "approved": 0}
    for c in cards:
        st = c["review_status"]
        if st in counts:
            counts[st] += 1

    cards_html = ""
    for card in cards:
        cards_html += _render_card(card, status_colors)

    return f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{sport_name} Review</title>
<style>
  * {{ box-sizing: border-box; margin: 0; padding: 0; }}
  body {{ font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; background: #f8f9fa; padding: 24px; }}
  h1 {{ margin-bottom: 8px; font-size: 24px; }}
  .summary {{ margin-bottom: 24px; color: #666; font-size: 14px; }}
  .summary span {{ margin-right: 16px; }}
  .summary .badge {{ display: inline-block; padding: 2px 8px; border-radius: 10px; color: #fff; font-size: 12px; }}
  .card {{ background: #fff; border: 1px solid #dee2e6; border-radius: 8px; padding: 16px; margin-bottom: 16px; }}
  .card-header {{ display: flex; align-items: center; gap: 12px; margin-bottom: 8px; }}
  .card-photo {{ width: 64px; height: 64px; border-radius: 50%; object-fit: cover; background: #e9ecef; }}
  .card-name {{ font-size: 18px; font-weight: 600; }}
  .card-desc {{ color: #666; font-size: 13px; }}
  .card-status {{ display: inline-block; padding: 2px 8px; border-radius: 10px; color: #fff; font-size: 11px; margin-left: 8px; }}
  .section {{ margin: 8px 0; font-size: 14px; }}
  .section h3 {{ font-size: 14px; font-weight: 600; margin-bottom: 4px; color: #495057; }}
  .fact {{ margin: 4px 0; padding: 4px 8px; background: #f8f9fa; border-left: 3px solid #0d6efd; border-radius: 3px; font-size: 13px; }}
  .fact a {{ color: #0d6efd; text-decoration: none; }}
  .flag {{ color: #dc3545; font-size: 12px; margin: 2px 0; }}
  .team {{ margin: 2px 0; font-size: 13px; }}
  .award {{ margin: 2px 0; font-size: 13px; }}
  .approved {{ color: #198754; font-size: 12px; }}
  .checked {{ color: #0d6efd; font-size: 12px; }}
</style>
</head>
<body>
<h1>{_esc(sport_name)} Review</h1>
<div class="summary">
  <span>Total: {len(cards)}</span>
  {''.join(f'<span><span class="badge" style="background:{status_colors[s]}">{_esc(s)}</span> {_esc(str(c))}</span>' for s, c in counts.items() if c)}
</div>
{cards_html}
</body>
</html>"""


def _render_card(card: dict, status_colors: dict) -> str:
    """Render a single athlete card."""
    photo_html = ""
    if card.get("photo"):
        photo = card["photo"]
        photo_html = f'<img class="card-photo" src="{_esc(photo.get("url", ""))}" alt="{_esc(card["name"])}" title="{_esc(photo.get("credit", ""))}">'

    status = card["review_status"]
    color = status_colors.get(status, "#6c757d")
    status_html = f'<span class="card-status" style="background:{color}">{_esc(status)}</span>'

    desc_html = f'<div class="card-desc">{_esc(card.get("description", ""))}</div>' if card.get("description") else ""

    # Teams
    teams_html = ""
    for t in card.get("teams", []):
        parts = [_esc(t.get("team_name", ""))]
        if t.get("start"):
            parts.append(f"({_esc(t['start'])}")
            parts.append(_esc(t.get("end", "present")) + ")")
        stats = t.get("stats")
        if stats:
            parts.append(f" [{', '.join(f'{k}: {v}' for k, v in stats.items())}]")
        teams_html += f'<div class="team">{"".join(parts)}</div>'

    # Awards
    awards_html = ""
    for a in card.get("awards", []):
        part = _esc(a.get("name", ""))
        if a.get("year"):
            part += f" ({_esc(a['year'])})"
        awards_html += f'<div class="award">{part}</div>'

    # Facts
    facts_html = ""
    for f in card.get("facts", []):
        text = _esc(f.get("text", ""))
        src = f.get("source_url")
        if src:
            text += f' <a href="{_esc(src)}">[src]</a>'
        facts_html += f'<div class="fact">{text}</div>'

    # Flags
    flags_html = ""
    for flag in card.get("review_flags", []):
        flags_html += f'<div class="flag">Flag: {_esc(flag)}</div>'

    # Approved by
    approved_html = ""
    if card.get("approved_by"):
        approved_html = f'<div class="approved">Approved by {_esc(card["approved_by"])}</div>'
    elif card.get("checked_by"):
        approved_html = f'<div class="checked">Checked by {_esc(card["checked_by"])}</div>'

    return f"""<div class="card">
  <div class="card-header">
    {photo_html}
    <div>
      <span class="card-name">{_esc(card["name"])}</span>
      {status_html}
    </div>
  </div>
  {desc_html}
  {teams_html and '<div class="section"><h3>Teams</h3>' + teams_html + '</div>'}
  {awards_html and '<div class="section"><h3>Awards</h3>' + awards_html + '</div>'}
  {facts_html and '<div class="section"><h3>Facts</h3>' + facts_html + '</div>'}
  {flags_html}
  {approved_html}
</div>"""


def _esc(text: str) -> str:
    """HTML-escape a string."""
    if not text:
        return ""
    return html.escape(str(text), quote=True)


# ---------------------------------------------------------------------------
# Approve
# ---------------------------------------------------------------------------


def approve_athletes(sport: str) -> int:
    """Set review.status=approved, reviewed=true, approved_by for checked athletes.

    Returns the number of athletes approved.
    """
    athletes = _load_all_athletes(sport)
    approved = 0
    for ath in athletes:
        review = ath.get("review") or {}
        if review.get("status") == "checked":
            review["status"] = "approved"
            ath["reviewed"] = True
            review["approved_by"] = "owner"
            ath["review"] = review
            approved += 1
            # Write back
            qid = ath["id"]
            ath_path = ATHLETES_DIR / sport / f"{qid}.json"
            if ath_path.exists():
                _write_json(ath_path, ath)
    return approved


# ---------------------------------------------------------------------------
# Normalise
# ---------------------------------------------------------------------------


def _describe_changes(before: dict, after: dict) -> list[str]:
    """Readable lines for what normalisation changed in one athlete."""
    lines = []
    if before.get("positions") != after.get("positions"):
        lines.append(f"positions {before.get('positions')} -> {after.get('positions')}")
    if before.get("teams") != after.get("teams"):
        kept = {t["team_id"] for t in after.get("teams", [])}
        for team in before.get("teams", []):
            if team["team_id"] not in kept:
                lines.append(f"merged club spell {team['team_name']} ({team['team_id']}) into a same-club spell")
        for team in after.get("teams", []):
            if team not in before.get("teams", []):
                lines.append(f"club spell {team['team_name']} is now {team.get('start')}-{team.get('end', 'now')}")
    if (before.get("photo") or {}).get("credit") != (after.get("photo") or {}).get("credit"):
        lines.append(f"photo credit {before['photo'].get('credit')!r} -> {after['photo'].get('credit')!r}")
    if (before.get("photo") or {}).get("url") != (after.get("photo") or {}).get("url"):
        lines.append(f"photo url {before['photo'].get('url')} -> {after['photo'].get('url')}")
    return lines


def normalise_athletes(sport: str, athletes: list[dict], write: bool = True) -> dict[str, list[str]]:
    """Apply the pack data rules (DATA_FORMAT section 5) to each athlete in place.

    Changed drafts are written back to content/athletes/<sport>/, so drafts and pack agree.
    Returns {"Name (QID)": [change, ...]} for the athletes that changed.
    """
    changes: dict[str, list[str]] = {}
    for i, ath in enumerate(athletes):
        after = normalise_for_pack(ath)
        if after == ath:
            continue
        changes[f"{ath.get('name')} ({ath.get('id')})"] = _describe_changes(ath, after)
        athletes[i] = after
        path = ATHLETES_DIR / sport / f"{ath['id']}.json"
        if write and path.exists():
            _write_json(path, after)
    return changes


# ---------------------------------------------------------------------------
# Build
# ---------------------------------------------------------------------------


def with_stats_revid(athletes: list[dict], overrides: dict) -> list[dict]:
    """The athletes with the override entry's revision, the one refresh_totals.py read the running spells from."""
    return [dict(a, stats_revid=overrides[a["id"]]["revid"]) if overrides.get(a["id"], {}).get("revid") else a
            for a in athletes]


def build_pack(sport: str, approve: bool = False) -> dict:
    """Build a pack for the given sport.

    Returns a dict with summary info.
    """
    result = {
        "sport": sport,
        "total": 0,
        "approved": 0,
        "pack_version": 0,
        "copy_success": False,
        "validate_ok": False,
        "normalised": {},
    }

    # Load all athletes
    all_athletes = _load_all_athletes(sport)
    result["total"] = len(all_athletes)

    if approve:
        n = approve_athletes(sport)
        print(f"Approved {n} athlete(s)")
        all_athletes = _load_all_athletes(sport)

    approved_athletes = [a for a in _filter_reviewed(all_athletes, ["approved"]) if a.get("reviewed") is True]
    changes = normalise_athletes(sport, approved_athletes)
    result["normalised"] = changes
    # Curated fixes (content/overrides/<sport>.json) go on a copy, after the drafts are written back,
    # so the drafts keep the raw Wikidata data and the pack is always drafts + normalise + overrides.
    overrides = load_overrides(sport, BASE / "content" / "overrides")
    approved_athletes = [apply_overrides(a, overrides.get(a["id"])) for a in approved_athletes]
    result["overridden"] = sum(1 for a in approved_athletes if a["id"] in overrides)
    approved_athletes = with_stats_revid(approved_athletes, overrides)
    approved_athletes = signatures.apply(approved_athletes, sport, _signatures_dir())
    for name, lines in changes.items():
        print(f"Normalised {name}: " + "; ".join(lines))
    # The review page shows everything checked or approved; only approved athletes go in a pack
    # (DATA_FORMAT: a pack holds reviewed=true, review.status=approved athletes only). It is written
    # after normalising, from the drafts as they are now, so it matches the pack.
    review_athletes = _filter_reviewed(_load_all_athletes(sport), ["checked", "approved"])
    if review_athletes:
        review_path = _generate_review_html(sport, review_athletes)
        print(f"Review page: {review_path}")

    result["approved"] = len(approved_athletes)
    if not approved_athletes:
        print(f"No approved athletes for {sport}; pack not built (review the page, then rerun with --approve)")
        return result

    # Build pack.json
    generated_at = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    pack_data = {
        "schema_version": 1,
        "pack_version": 0,  # will be bumped in index
        "sport": sport,
        "generated_at": generated_at,
        "licence": "CC BY-SA 4.0",
        "athletes": approved_athletes,
    }

    # Load and update index.json
    index = _load_json(INDEX_PATH)
    new_version = _bump_pack_version(index, sport)
    pack_data["pack_version"] = new_version

    # Update count in index
    for pack in index.get("packs", []):
        if pack.get("sport") == sport:
            pack["count"] = len(approved_athletes)
            break

    # Write pack.json
    pack_path = V1_DIR / sport / "pack.json"
    _write_json(pack_path, pack_data)
    print(f"Wrote {pack_path}")

    # Write updated index.json
    _write_json(INDEX_PATH, index)
    print(f"Updated {INDEX_PATH}")

    # Copy to assets
    _copy_to_assets(pack_path, ASSETS_DIR / sport / "pack.json")
    _copy_to_assets(INDEX_PATH, ASSETS_DIR / "index.json")
    print(f"Copied to app/src/main/assets/content/")

    result["pack_version"] = new_version
    result["copy_success"] = True
    _sync_signatures()

    # Run validate
    if _run_validate():
        result["validate_ok"] = True
        print("Validation passed")
    else:
        print("Validation failed")

    return result


# ---------------------------------------------------------------------------
# Extra packs (DATA_FORMAT sections 3 and 4a)
# ---------------------------------------------------------------------------


def _bump_extra_pack(index: dict, pack_id: str, sport: str, path: str, title: str, count: int) -> int:
    """Bump (or add, at version 1) the `extra_packs` entry for pack_id; return its new version."""
    extras = index.setdefault("extra_packs", [])
    for ref in extras:
        if ref.get("pack_id") == pack_id:
            if ref.get("sport") != sport or ref.get("path") != path:
                raise ValueError(f"{pack_id} is already listed for {ref.get('sport')} at {ref.get('path')}")
            ref["pack_version"] = ref.get("pack_version", 0) + 1
            ref.update({"count": count, "title": title, "bundled": False})
            return ref["pack_version"]
    extras.append({
        "sport": sport,
        "pack_id": pack_id,
        "pack_version": 1,
        "count": count,
        "path": path,
        "bundled": False,
        "title": title,
    })
    return 1


def register_extra_pack(path: str, pack_id: str, title: str) -> dict:
    """List the extra pack at content/v1/<path> in index.json with a higher pack_version.

    The pack file must already hold `sport` and a non-empty `athletes` list. Returns a summary with
    the new `pack_version` and whether validate.py passed.
    """
    pack_path = V1_DIR / path
    pack = _load_json(pack_path)
    sport = pack.get("sport")
    athletes = pack.get("athletes") or []
    if not isinstance(sport, str) or not athletes:
        raise ValueError(f"{path} needs a sport and at least one athlete")
    index = _load_json(INDEX_PATH)
    if sport not in {s.get("id") for s in index.get("sports", [])}:
        raise ValueError(f"sport '{sport}' is not listed in index.json")
    version = _bump_extra_pack(index, pack_id, sport, path, title, len(athletes))
    pack.update({"pack_id": pack_id, "title": title, "pack_version": version})
    _write_json(pack_path, pack)
    _write_json(INDEX_PATH, index)
    _copy_to_assets(INDEX_PATH, ASSETS_DIR / "index.json")
    print(f"Listed {path} as {pack_id} version {version} ({len(athletes)} athletes)")
    _sync_signatures()
    version = next(r["pack_version"] for r in _load_json(INDEX_PATH)["extra_packs"] if r["pack_id"] == pack_id)
    return {"pack_id": pack_id, "pack_version": version, "count": len(athletes), "validate_ok": _run_validate()}


SPORT_PACK_SPORTS = ("cricket", "basketball", "tennis", "baseball", "american_football")
PACK_ID_RE = re.compile(r"^[a-z0-9][a-z0-9-]{0,63}$")


def build_sport_pack(sport: str, pack_id: str, title: str, featured: bool = False, list_csv: str | None = None) -> dict:
    """Write content/v1/<sport>/stars.json and list it in `sport_packs` (see the module docstring).

    Raises ValueError, before anything is written, for soccer or an unknown sport, a bad pack_id or title, a
    list player without an approved draft (the message names them), or a clash in index.json. Returns a
    summary with `pack_version`, `count` and whether validate.py passed (`validate_ok`).
    """
    import csv

    if sport == "soccer":
        raise ValueError("soccer has no sport pack: its packs are packs, extra_packs and club_decks")
    if sport not in SPORT_PACK_SPORTS:
        raise ValueError(f"'{sport}' is not one of {', '.join(SPORT_PACK_SPORTS)}")
    if not PACK_ID_RE.fullmatch(pack_id or "") or not (title or "").strip():
        raise ValueError("a sport pack needs a pack_id like 'cricket-stars' and a title")
    with open(BASE / "content" / "lists" / (list_csv or f"{sport}_stars.csv"), newline="", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    drafts = {a["id"]: a for a in _load_all_athletes(sport) if a.get("id")}
    athletes, blocked, seen = [], [], set()
    for row in rows:
        qid = (row.get("qid") or "").strip()
        if not qid:
            blocked.append(f"{row.get('name')} (no QID)")
            continue
        if qid in seen:
            continue
        seen.add(qid)
        ath = drafts.get(qid)
        review = (ath or {}).get("review")
        status = review.get("status") if isinstance(review, dict) else None
        if ath is None or status != "approved" or ath.get("reviewed") is not True or ath.get("sport") != sport:
            blocked.append(f"{row.get('name')} ({qid}: {'no draft' if ath is None else status or 'no review'})")
            continue
        athletes.append(dict(ath, review={k: v for k, v in review.items() if k != "evidence"}))
    if blocked:
        raise ValueError(f"{len(blocked)} player(s) of the list are not approved, nothing written: " + "; ".join(blocked))
    if not athletes:
        raise ValueError("the list is empty")
    # Award fixes only, on a copy: the drafts keep what sport_stats.py read.
    overrides = load_overrides(sport, BASE / "content" / "overrides")
    athletes = [dict(a, awards=apply_award_overrides(a.get("awards") or [], overrides[a["id"]]))
                if overrides.get(a["id"], {}).get("awards") else a for a in athletes]
    athletes = signatures.apply(athletes, sport, _signatures_dir())

    index = _load_json(INDEX_PATH)
    if sport not in {s.get("id") for s in index.get("sports", [])}:
        raise ValueError(f"sport '{sport}' is not listed in index.json")
    path = f"{sport}/stars.json"
    refs = index.get("sport_packs") or []
    if pack_id in {p.get("pack_id") for p in index.get("extra_packs", [])} | {
            d.get("deck_id") for d in index.get("club_decks", [])}:
        raise ValueError(f"{pack_id} is already an extra pack or club deck")
    mine = next((r for r in refs if r.get("pack_id") == pack_id), None)
    if mine and (mine.get("sport"), mine.get("path")) != (sport, path):
        raise ValueError(f"{pack_id} is already listed for {mine.get('sport')} at {mine.get('path')}")
    if any(r.get("path") == path and r.get("pack_id") != pack_id for r in refs):
        raise ValueError(f"{path} is already listed under another pack_id")
    if featured and any(r.get("sport") == sport and r.get("featured") is True and r.get("pack_id") != pack_id
                        for r in refs):
        raise ValueError(f"{sport} already has another featured sport pack")
    pack_path = V1_DIR / path
    old_file = _load_json(pack_path).get("pack_version", 0) if pack_path.exists() else 0
    old = max((mine or {}).get("pack_version", 0), old_file if isinstance(old_file, int) else 0)
    version = old + 1
    pack = {
        "schema_version": 1,
        "pack_id": pack_id,
        "pack_version": version,
        "sport": sport,
        "title": title,
        "generated_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "licence": "CC BY-SA 4.0",
        "athletes": athletes,
    }
    entry = {"sport": sport, "pack_id": pack_id, "pack_version": version, "count": len(athletes), "path": path,
             "title": title, "featured": featured}
    if mine:
        refs = [entry if r is mine else r for r in refs]
    else:
        refs = refs + [entry]
    index["sport_packs"] = refs
    _write_json(pack_path, pack)
    _write_json(INDEX_PATH, index)
    _copy_to_assets(INDEX_PATH, ASSETS_DIR / "index.json")  # only the index: sport packs are never bundled
    print(f"Wrote {pack_path} ({len(athletes)} athletes); listed {pack_id} version {version}")
    _sync_signatures()
    version = next(r["pack_version"] for r in _load_json(INDEX_PATH)["sport_packs"] if r["pack_id"] == pack_id)
    return {"pack_id": pack_id, "pack_version": version, "count": len(athletes), "path": path,
            "validate_ok": _run_validate()}


def register_club_deck(deck_id: str, title: str, list_csv: str, sport: str) -> dict:
    """List (or replace) a club deck in index.json from the `team` column of content/lists/<list_csv>."""
    import csv

    with open(BASE / "content" / "lists" / list_csv, newline="", encoding="utf-8") as f:
        clubs = [(row.get("team") or "").strip() for row in csv.DictReader(f)]
    clubs = list(dict.fromkeys(c for c in clubs if c))
    if not re.fullmatch(r"[a-z0-9][a-z0-9-]{0,63}", deck_id) or not title.strip() or not clubs:
        raise ValueError(f"a club deck needs a valid id, a title and a `team` column in {list_csv}")
    index = _load_json(INDEX_PATH)
    if sport not in {s.get("id") for s in index.get("sports", [])}:
        raise ValueError(f"sport '{sport}' is not listed in index.json")
    if deck_id in {p.get("pack_id") for p in index.get("extra_packs", [])}:
        raise ValueError(f"{deck_id} is already an extra pack")
    entry = {"deck_id": deck_id, "sport": sport, "title": title, "clubs": clubs}
    decks = [d for d in index.get("club_decks", []) if d.get("deck_id") != deck_id]
    index["club_decks"] = decks + [entry]
    _write_json(INDEX_PATH, index)
    _copy_to_assets(INDEX_PATH, ASSETS_DIR / "index.json")
    print(f"Listed club deck {deck_id} with {len(clubs)} clubs")
    return entry


def build_extra_pack(
    path: str,
    athletes_dir: str,
    list_csv: str,
    pack_id: str,
    title: str,
    strip_evidence: bool = False,
    exclude: frozenset[str] = frozenset(),
) -> dict:
    """Write content/v1/<path> from the checked/approved drafts in content/athletes/<athletes_dir>/.

    Athletes follow the list's row order; `team` and `squad_number` come from the list (columns `team`,
    `squad_number`). A draft still at `draft` status, or missing, is left out and reported. The
    pack_version is one above the index's entry for pack_id (1 when not listed yet), which is the
    version `--register-extra` gives it. With `strip_evidence`, `review.evidence` (the drafting quotes,
    kept in the drafts and the check report) is left out of the pack to keep the download small.

    `athletes_dir` may name several directories, comma-separated (`soccer-epl,soccer-wc2026,soccer`): a list
    row is taken from the first one that holds its QID, so a league pack carries the players already drafted
    for another pack. Only the first directory's drafts are written back by the data rules; a shared draft
    from a later directory is used as a copy, so its own pack (and its `team`) is not changed. QIDs in
    `exclude` (cards held at spot check) are left out and reported.
    """
    import csv

    with open(BASE / "content" / "lists" / list_csv, newline="", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    dirs = [d.strip() for d in athletes_dir.split(",") if d.strip()]
    by_id: dict[str, dict] = {}
    shared: set[str] = set()
    for i, d in enumerate(dirs):
        for a in _load_all_athletes(d):
            if a.get("id") and a["id"] not in by_id:
                by_id[a["id"]] = a
                if i:
                    shared.add(a["id"])
    athletes, left_out = [], []
    sports = set()
    for row in rows:
        ath = by_id.get(row["qid"])
        status = ((ath or {}).get("review") or {}).get("status")
        if row["qid"] in exclude:
            left_out.append({"id": row["qid"], "name": row.get("name"), "status": "excluded"})
            continue
        if ath is None or status not in ("checked", "approved"):
            left_out.append({"id": row["qid"], "name": row.get("name"), "status": status or "missing"})
            continue
        if any(a["id"] == ath["id"] for a in athletes):
            continue
        ath["team"] = row["team"]
        number = (row.get("squad_number") or "").strip()
        if number.isdigit() and 1 <= int(number) <= 99:
            ath["squad_number"] = int(number)
        ath["reviewed"] = status == "approved"
        athletes.append(ath)
        sports.add(ath.get("sport"))
    if not athletes:
        raise ValueError(f"no checked or approved drafts in content/athletes/{athletes_dir}/")
    if len(sports) != 1:
        raise ValueError(f"an extra pack holds one sport; drafts have {sorted(map(str, sports))}")
    own = [a for a in athletes if a["id"] not in shared]
    copies = [a for a in athletes if a["id"] in shared]
    changes = normalise_athletes(dirs[0], own)
    changes.update(normalise_athletes(dirs[0], copies, write=False))
    order = {a["id"]: i for i, a in enumerate(athletes)}
    athletes = sorted(own + copies, key=lambda a: order[a["id"]])
    sport = sports.pop()
    index = _load_json(INDEX_PATH)
    version = 1 + max([r.get("pack_version", 0) for r in index.get("extra_packs", []) if r.get("pack_id") == pack_id] or [0])
    out = []
    for ath in athletes:
        if strip_evidence and isinstance(ath.get("review"), dict):
            ath = dict(ath, review={k: v for k, v in ath["review"].items() if k != "evidence"})
        out.append(ath)
    out = signatures.apply(out, sport, _signatures_dir())
    pack = {
        "schema_version": 1,
        "pack_id": pack_id,
        "pack_version": version,
        "sport": sport,
        "title": title,
        "generated_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "licence": "CC BY-SA 4.0",
        "athletes": out,
    }
    pack_path = V1_DIR / path
    _write_json(pack_path, pack)
    print(f"Wrote {pack_path} ({len(out)} athletes, {pack_path.stat().st_size / 1e6:.1f} MB); "
          f"left out {len(left_out)}; normalised {len(changes)}")
    return {"path": path, "count": len(out), "pack_version": version, "left_out": left_out,
            "normalised": len(changes), "bytes": pack_path.stat().st_size}


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------


def main() -> None:
    parser = argparse.ArgumentParser(description="Build a FanDeck sport pack")
    parser.add_argument(
        "--sport",
        default=None,
        help="Sport id to build (default: soccer)",
    )
    parser.add_argument("--build-sport-pack", metavar="SPORT",
                        help="Write and list the star pack of cricket, basketball, tennis, baseball or "
                             "american_football (needs --pack-id and --title; --featured, --list optional)")
    parser.add_argument("--featured", action="store_true", help="--build-sport-pack: the sport's featured star pack")
    parser.add_argument(
        "--approve",
        action="store_true",
        help="Approve all checked athletes before building",
    )
    parser.add_argument(
        "--register-extra",
        metavar="PATH",
        help="List the extra pack at content/v1/PATH in index.json (needs --pack-id and --title)",
    )
    parser.add_argument("--register-club-deck", metavar="DECK_ID",
                        help="List a deck over the extra packs by the clubs in --list")
    parser.add_argument("--pack-id", help="The extra pack's pack_id, e.g. soccer-wc2026")
    parser.add_argument("--title", help="The extra pack's title, e.g. 'World Cup 2026'")
    parser.add_argument(
        "--build-extra",
        metavar="PATH",
        help="Write the extra pack content/v1/PATH from checked drafts (needs --athletes-dir, --list, --pack-id, --title)",
    )
    parser.add_argument("--athletes-dir", help="Directory under content/athletes/ with the extra pack's drafts")
    parser.add_argument("--list", help="CSV under content/lists/ with the pack's rows (--build-extra: team, squad_number; --build-sport-pack: default <sport>_stars.csv)")
    parser.add_argument("--strip-evidence", action="store_true", help="Leave review.evidence out of the extra pack")
    parser.add_argument("--exclude", default="", help="Comma-separated QIDs to leave out of --build-extra (held cards)")
    args = parser.parse_args()

    if args.build_sport_pack:
        if not (args.pack_id and args.title):
            parser.error("--build-sport-pack needs --pack-id and --title")
        if args.sport not in (None, args.build_sport_pack):
            parser.error("--sport does not go with --build-sport-pack")
        try:
            result = build_sport_pack(args.build_sport_pack, args.pack_id, args.title, args.featured, args.list)
        except ValueError as exc:
            print(f"error: {exc}", file=sys.stderr)
            sys.exit(2)
        print(json.dumps(result, indent=2))
        sys.exit(0 if result["validate_ok"] else 1)
    args.sport = args.sport or "soccer"

    if args.build_extra:
        if not (args.athletes_dir and args.list and args.pack_id and args.title):
            parser.error("--build-extra needs --athletes-dir, --list, --pack-id and --title")
        result = build_extra_pack(args.build_extra, args.athletes_dir, args.list, args.pack_id, args.title,
                                  strip_evidence=args.strip_evidence,
                                  exclude=frozenset(q.strip() for q in args.exclude.split(",") if q.strip()))
        print(json.dumps({k: v for k, v in result.items() if k != "left_out"} | {"left_out": len(result["left_out"])}, indent=2))
        sys.exit(0)

    if args.register_club_deck:
        if not args.title or not args.list:
            parser.error("--register-club-deck needs --title and --list")
        register_club_deck(args.register_club_deck, args.title, args.list, args.sport)
        return
    if args.register_extra:
        if not args.pack_id or not args.title:
            parser.error("--register-extra needs --pack-id and --title")
        result = register_extra_pack(args.register_extra, args.pack_id, args.title)
        print(json.dumps(result, indent=2))
        sys.exit(0 if result["validate_ok"] else 1)

    result = build_pack(args.sport, approve=args.approve)
    print(json.dumps(result, indent=2))

    if not result["validate_ok"]:
        sys.exit(1)


if __name__ == "__main__":
    main()
