#!/usr/bin/env python3
"""Produce a CSV gap report for athletes in FanDeck pack files.

Usage:
    python3 tools/content/career_gaps.py content/v1/soccer/pack.json [more …] --out report.csv

For each athlete in every pack file it writes one CSV row with club/national
spell counts, stat sums (youth excluded), and issue flags describing missing
or empty national data.

Exit 0 always; problems are reported in the ``issues`` column.
"""
from __future__ import annotations

import argparse
import csv
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


# ── Row builder ──────────────────────────────────────────────────────────────


def _build_row(pack_path: str, athlete: dict) -> dict:
    """Build one CSV-row dict for *athlete* from *pack_path*."""
    teams = athlete.get("teams", [])
    club_spells = [t for t in teams if isinstance(t, dict) and t.get("kind") == "club"]
    national_spells = [t for t in teams if isinstance(t, dict) and t.get("kind") == "national"]

    n_club = len(club_spells)
    n_national = len(national_spells)

    # Club stats (sum across club spells)
    club_apps = 0
    club_goals = 0
    for s in club_spells:
        stats = s.get("stats", {})
        if isinstance(stats, dict):
            club_apps += stats.get("appearances", 0) or 0
            club_goals += stats.get("goals", 0) or 0

    # National stats (sum across national spells)
    national_apps = 0
    national_goals = 0
    for s in national_spells:
        stats = s.get("stats", {})
        if isinstance(stats, dict):
            national_apps += stats.get("appearances", 0) or 0
            national_goals += stats.get("goals", 0) or 0

    career_apps = club_apps + national_apps
    career_goals = club_goals + national_goals

    # ── Issue detection ────────────────────────────────────────────────────
    issues: list[str] = []

    # no_national_spell: athlete has no national spell at all
    if not national_spells:
        issues.append("no_national_spell")

    # national_no_stats: has a national spell but none of them have stats
    if national_spells and all(
        not s.get("stats") or not isinstance(s.get("stats"), dict) or not s["stats"]
        for s in national_spells
    ):
        issues.append("national_no_stats")

    # club_no_stats: any club spell without stats
    if any(
        not s.get("stats") or not isinstance(s.get("stats"), dict) or not s["stats"]
        for s in club_spells
    ):
        issues.append("club_no_stats")

    # extra_empty_national: more than one national spell and one is empty
    if n_national > 1 and any(
        not s.get("stats") or not isinstance(s.get("stats"), dict) or not s["stats"]
        for s in national_spells
    ):
        issues.append("extra_empty_national")

    return {
        "pack": pack_path,
        "id": athlete.get("id", ""),
        "name": athlete.get("name", ""),
        "squad_team": athlete.get("team", ""),
        "n_club": n_club,
        "n_club_no_stats": sum(
            1
            for s in club_spells
            if not s.get("stats")
            or not isinstance(s.get("stats"), dict)
            or not s["stats"]
        ),
        "n_national": n_national,
        "n_national_no_stats": sum(
            1
            for s in national_spells
            if not s.get("stats")
            or not isinstance(s.get("stats"), dict)
            or not s["stats"]
        ),
        "club_apps": club_apps,
        "club_goals": club_goals,
        "national_apps": national_apps,
        "national_goals": national_goals,
        "career_apps": career_apps,
        "career_goals": career_goals,
        "issues": ";".join(issues),
    }


# ── Main ─────────────────────────────────────────────────────────────────────


def main(argv: list[str] | None = None) -> None:
    parser = argparse.ArgumentParser(
        description="Career-stats gap report for FanDeck pack files"
    )
    parser.add_argument("packs", nargs="+", help="pack.json files to process")
    parser.add_argument("--out", default=None, help="output CSV path (default: stdout)")
    args = parser.parse_args(argv)

    fieldnames = [
        "pack",
        "id",
        "name",
        "squad_team",
        "n_club",
        "n_club_no_stats",
        "n_national",
        "n_national_no_stats",
        "club_apps",
        "club_goals",
        "national_apps",
        "national_goals",
        "career_apps",
        "career_goals",
        "issues",
    ]

    all_rows: list[dict] = []

    for pack_file in args.packs:
        p = ROOT / pack_file
        if not p.exists():
            print(f"WARNING: {pack_file} not found", file=sys.stderr)
            continue

        data = json.loads(p.read_text(encoding="utf-8"))
        athletes = data.get("athletes", [])
        pack_label = pack_file

        # Per-pack summary
        issue_counts: dict[str, int] = {}
        for ath in athletes:
            row = _build_row(pack_label, ath)
            all_rows.append(row)
            if row["issues"]:
                for iss in row["issues"].split(";"):
                    issue_counts[iss] = issue_counts.get(iss, 0) + 1

        summary_parts = [f"  {pack_label}: {len(athletes)} athletes"]
        if issue_counts:
            summary_parts.append(
                "  issues: " + ", ".join(f"{k}={v}" for k, v in sorted(issue_counts.items()))
            )
        print("\n".join(summary_parts), file=sys.stderr)

    writer = csv.DictWriter(sys.stdout if args.out is None else open(args.out, "w", newline="", encoding="utf-8"), fieldnames=fieldnames)
    writer.writeheader()
    writer.writerows(all_rows)


if __name__ == "__main__":
    main()
