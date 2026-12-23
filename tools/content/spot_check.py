#!/usr/bin/env python3
"""Spot check of an extra pack's machine-checked drafts (task 536), after check_extra.py.

Three steps:

  export   writes the cards to read (every athlete with a review flag in the check report, plus its
           spot-check sample) as shard files: each kept fact and event with its quote, and mechanical
           hints for the reader (a date or a name the quote does not show, an undated running total,
           a record word, present tense). The hints only point; the reader decides.
  apply    applies the reader's decisions to the drafts. Each item is kept, fixed (new text, and for
           an event a new date or kind) or dropped; the card is then approved (`reviewed: true`,
           review.status `approved`, approved_by APPROVED_BY) or held (stays `checked`). Fixed and
           dropped items are recorded in review.evidence (`fixed_from`, `rejected` + `reason`), and
           every decision in a JSON log. Re-running apply on an approved card does nothing.
  page     writes a self-contained HTML review page for 20 approved cards chosen across teams and card
           kinds, with each item's quote, a link to that sentence in the article, the changes made and
           counts at the top. Photos are embedded as small data: URIs (fetched once into
           content/.cache/review_thumbs), so the page opens from the file system and prints offline.

Decision file (one per shard), a JSON list:
    [{"id": "Q615", "card": "approve" | "hold", "note": "...",
      "items": [{"type": "fact" | "event", "n": 0, "action": "keep" | "fix" | "drop",
                 "text": "...", "date": "YYYY[-MM[-DD]]", "kind": "...", "reason": "..."}]}]
`n` is the item's index in the export; an item missing from `items` is kept.

A star list (cricket, basketball, tennis, baseball, american_football) has no team: export, apply and page
work the same with a check report whose entries have `team: null`; the page spreads its sample over the list's
`group` and shows the card without a team or number.

Usage:
    python3 tools/content/spot_check.py export --athletes-dir soccer-wc2026 \\
        --report content/review/wc2026_check.json --out /tmp/shards --shards 8
    python3 tools/content/spot_check.py apply --athletes-dir soccer-wc2026 \\
        --log content/review/wc2026_spot_check.json /tmp/shards/decisions_*.json
"""
from __future__ import annotations

import argparse
import base64
import html
import json
import os
import re
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from check_extra import RECORD, NOT_RECORD, _number_words_ok, _plain  # noqa: E402

BASE = Path(__file__).resolve().parents[2]
ATHLETES_DIR = BASE / "content" / "athletes"
APPROVED_BY = os.environ.get("FANDECK_APPROVED_BY", "Opus spot check, task 536")
REASON_TAG = "spot check (task " + APPROVED_BY.rsplit("task ", 1)[-1] + ")"
EVENT_KINDS = {"debut", "milestone", "record", "injury", "retirement", "other"}
MONTHS = ["january", "february", "march", "april", "may", "june", "july", "august", "september",
          "october", "november", "december"]
TALLY = re.compile(r"\b(has|have)\s+(also\s+)?(won|scored|made|played|earned|collected|amassed|recorded|kept|"
                   r"provided|registered|been capped|appeared|represented|captained|become|been)\b", re.IGNORECASE)
PRESENT = re.compile(r"\b(is|are|remains|holds|plays|serves|leads)\b", re.IGNORECASE)
SMALL = {"the", "a", "an", "of", "in", "on", "at", "for", "and", "with", "to", "he", "his", "him", "after",
         "during", "this", "that", "it", "fc", "cf", "sc", "ac"}


# ---------------------------------------------------------------------------
# Hints
# ---------------------------------------------------------------------------


def _date_hint(date: str, quote: str) -> str | None:
    q = _plain(quote)
    parts = (date or "").split("-")
    if not parts or not parts[0]:
        return "event has no date"
    year = parts[0]
    seasons = {s + e for s, e in re.findall(r"\b(\d{2})\d{2}[–\-/](\d{2})\b", quote or "")}
    if year not in q and year not in seasons:
        return f"year {year} not in quote"
    if len(parts) >= 2:
        if not parts[1].isdigit() or not 1 <= int(parts[1]) <= 12:
            return f"bad month in date {date}"
        month = MONTHS[int(parts[1]) - 1]
        if month not in q and month[:3] + " " not in q:
            return f"month {month} not in quote"
    if len(parts) == 3:
        day = str(int(parts[2]))
        if not re.search(rf"\b{day}(st|nd|rd|th)?\b", q):
            return f"day {day} not in quote"
    return None


def _name_hint(text: str, quote: str, name: str) -> list[str]:
    """Capitalised words in the text that the quote does not contain (a club or team the quote does not name)."""
    q = _plain(quote)
    own = set(_plain(name).split())
    words = re.findall(r"(?<![.!?]\s)(?<!^)\b([A-Z][\w'’\-.]+)", text or "")
    missing = []
    for word in words:
        w = _plain(word).strip(".'’")
        if not w or w in SMALL or w in own or w in q:
            continue
        missing.append(word.strip("."))
    return sorted(set(missing))


def item_hints(item: dict, quote: str, kind: str, name: str) -> list[str]:
    text = item.get("text", "")
    hints = []
    if kind == "event":
        h = _date_hint(item.get("date", ""), quote)
        if h:
            hints.append(h)
    missing = _name_hint(text, quote, name)
    if missing:
        hints.append("not in quote: " + ", ".join(missing))
    nums = _number_words_ok(text, quote)
    if nums:
        hints.append("number not in quote: " + ", ".join(sorted(nums)))
    if RECORD.search(NOT_RECORD.sub("", text)):
        hints.append("record word")
    if TALLY.search(text):
        hints.append("present perfect: undated running total or state?")
    elif kind == "fact" and PRESENT.search(text):
        hints.append("present tense")
    return hints


# ---------------------------------------------------------------------------
# Export
# ---------------------------------------------------------------------------


def _quote(evidence: list[dict], kind: str, text: str) -> str:
    for e in evidence:
        if e.get("type") == kind and e.get("text") == text and not e.get("rejected"):
            return e.get("quote") or ""
    return ""


def card_for_review(ath: dict, entry: dict, why: str) -> dict:
    evidence = (ath.get("review") or {}).get("evidence", [])
    name = ath.get("name", "")
    facts = []
    for n, f in enumerate(ath.get("facts", [])):
        quote = _quote(evidence, "fact", f["text"])
        facts.append({"n": n, "text": f["text"], "quote": quote, "hints": item_hints(f, quote, "fact", name)})
    events = []
    for n, e in enumerate(ath.get("events", [])):
        quote = _quote(evidence, "event", e["text"])
        events.append({"n": n, "date": e.get("date"), "kind": e.get("kind"), "text": e["text"], "quote": quote,
                       "hints": item_hints(e, quote, "event", name)})
    return {
        "id": ath["id"], "name": name, "team": entry.get("team"), "why": why,
        "review_flags": entry.get("review_flags", []), "birth_date": ath.get("birth_date"),
        "list_club": entry.get("list_club"), "description": ath.get("description"),
        "intro": (ath.get("intro") or {}).get("text", ""),
        "teams": [f"{t.get('team_name')} ({t.get('kind')}, {t.get('start') or '?'}-{t.get('end') or ''})"
                  for t in ath.get("teams", [])],
        "facts": facts, "events": events,
    }


def export(athletes_dir: str, report: Path, out: Path, shards: int) -> list[dict]:
    rep = json.loads(report.read_text(encoding="utf-8"))
    entries = {e["id"]: e for e in rep["entries"]}
    sample = set(rep.get("spot_check_sample", []))
    flagged = [e["id"] for e in rep["entries"] if e.get("review_flags")]
    ids = flagged + [q for q in rep.get("spot_check_sample", []) if q not in set(flagged)]
    cards = []
    for qid in ids:
        ath = json.loads((ATHLETES_DIR / athletes_dir / f"{qid}.json").read_text(encoding="utf-8"))
        why = "flagged: " + ", ".join(entries[qid]["review_flags"]) if entries[qid].get("review_flags") else "10% sample"
        if qid in sample and entries[qid].get("review_flags"):
            why += " + 10% sample"
        cards.append(card_for_review(ath, entries[qid], why))
    out.mkdir(parents=True, exist_ok=True)
    # Shards balanced by item count, cards in report order within each.
    loads = [0] * shards
    buckets: list[list[dict]] = [[] for _ in range(shards)]
    for card in sorted(cards, key=lambda c: -(len(c["facts"]) + len(c["events"]))):
        i = loads.index(min(loads))
        buckets[i].append(card)
        loads[i] += len(card["facts"]) + len(card["events"]) + 1
    order = {c["id"]: i for i, c in enumerate(cards)}
    for i, bucket in enumerate(buckets):
        bucket.sort(key=lambda c: order[c["id"]])
        (out / f"shard_{i + 1}.json").write_text(json.dumps(bucket, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"{len(cards)} cards, {sum(len(c['facts']) + len(c['events']) for c in cards)} items, {shards} shards in {out}")
    return cards


# ---------------------------------------------------------------------------
# Apply
# ---------------------------------------------------------------------------

DATE = re.compile(r"^\d{4}(-(0[1-9]|1[0-2])(-(0[1-9]|[12]\d|3[01]))?)?$")  # the app's rule: "2012-13" is no month


def apply_card(ath: dict, decision: dict) -> dict:
    """Apply one card's decisions to the draft in place; return the log record."""
    review = ath.setdefault("review", {})
    if review.get("status") == "approved" and review.get("approved_by") == APPROVED_BY:
        return {"id": ath["id"], "skipped": "already approved"}
    evidence = review.setdefault("evidence", [])
    by_item = {(d["type"], d["n"]): d for d in decision.get("items", [])}
    log = {"id": ath["id"], "name": ath.get("name"), "card": decision["card"], "note": decision.get("note", ""),
           "kept": 0, "fixed": [], "dropped": []}
    for kind, key in (("fact", "facts"), ("event", "events")):
        kept = []
        for n, item in enumerate(ath.get(key, [])):
            d = by_item.pop((kind, n), {"action": "keep"})
            action = d.get("action", "keep")
            ev = next((e for e in evidence if e.get("type") == kind and e.get("text") == item["text"]
                       and not e.get("rejected")), None)
            if action == "drop":
                reason = d.get("reason") or "unsupported"
                if ev is not None:
                    ev["rejected"] = True
                    ev["reason"] = f"{REASON_TAG}: {reason}"
                log["dropped"].append({"type": kind, "text": item["text"], "cat": d.get("cat", "other"), "reason": reason})
                continue
            if action == "fix":
                new = dict(item)
                new["text"] = d["text"].strip()
                if kind == "event":
                    if d.get("date"):
                        if not DATE.match(d["date"]):
                            raise ValueError(f"{ath['id']}: bad date {d['date']!r}")
                        new["date"] = d["date"]
                    if d.get("kind"):
                        if d["kind"] not in EVENT_KINDS:
                            raise ValueError(f"{ath['id']}: bad kind {d['kind']!r}")
                        new["kind"] = d["kind"]
                if ev is not None:
                    ev.setdefault("fixed_from", item["text"])
                    ev["text"] = new["text"]
                    ev["fix_reason"] = f"{REASON_TAG}: {d.get('reason', '')}".rstrip(": ")
                changed = {k: [item.get(k), new.get(k)] for k in ("text", "date", "kind") if item.get(k) != new.get(k)}
                log["fixed"].append({"type": kind, "text": new["text"], "changed": changed, "cat": d.get("cat", "other"), "reason": d.get("reason", "")})
                kept.append(new)
                continue
            if action != "keep":
                raise ValueError(f"{ath['id']}: unknown action {action!r}")
            log["kept"] += 1
            kept.append(item)
        ath[key] = kept
    if by_item:
        raise ValueError(f"{ath['id']}: decisions for items that do not exist: {sorted(by_item)}")
    if decision["card"] == "approve":
        ath["reviewed"] = True
        review["status"] = "approved"
        review["approved_by"] = APPROVED_BY
    elif decision["card"] == "hold":
        review["spot_check_hold"] = decision.get("note", "")
    else:
        raise ValueError(f"{ath['id']}: card must be approve or hold")
    return log


def apply(athletes_dir: str, decision_files: list[Path], log_path: Path) -> list[dict]:
    decisions = []
    for path in decision_files:
        decisions.extend(json.loads(path.read_text(encoding="utf-8")))
    seen = set()
    logs = json.loads(log_path.read_text(encoding="utf-8"))["cards"] if log_path.exists() else []
    for d in decisions:
        if d["id"] in seen:
            raise ValueError(f"{d['id']}: two decisions")
        seen.add(d["id"])
        path = ATHLETES_DIR / athletes_dir / f"{d['id']}.json"
        ath = json.loads(path.read_text(encoding="utf-8"))
        record = apply_card(ath, d)
        if "skipped" in record:
            continue
        path.write_text(json.dumps(ath, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        logs = [r for r in logs if r["id"] != d["id"]] + [record]
    totals = {
        "cards": len(logs),
        "approved": sum(r["card"] == "approve" for r in logs),
        "held": sum(r["card"] == "hold" for r in logs),
        "items_kept": sum(r["kept"] for r in logs),
        "items_fixed": sum(len(r["fixed"]) for r in logs),
        "items_dropped": sum(len(r["dropped"]) for r in logs),
        "cards_changed": sum(bool(r["fixed"] or r["dropped"]) for r in logs),
    }
    log_path.write_text(json.dumps({"by": APPROVED_BY, "totals": totals, "cards": logs}, ensure_ascii=False,
                                   indent=1) + "\n", encoding="utf-8")
    print(json.dumps(totals))
    return logs


# ---------------------------------------------------------------------------
# Review page
# ---------------------------------------------------------------------------


def _esc(text) -> str:
    return html.escape(str(text if text is not None else ""), quote=True)


def text_fragment_url(url: str, quote: str) -> str:
    """The article URL with a #:~:text= fragment that highlights the quote (start,end words when long)."""
    words = re.sub(r"[.;:,]+$", "", " ".join((quote or "").split())).split(" ")
    if not url or not words or words == [""]:
        return url

    def enc(ws: list[str]) -> str:
        return urllib.parse.quote(" ".join(ws), safe="")
    frag = enc(words) if len(words) <= 10 else f"{enc(words[:5])},{enc(words[-5:])}"
    return f"{url}#:~:text={frag}"


def _thumb_data_uri(photo: dict | None, cache: Path) -> str | None:
    """A 120 px Commons thumbnail (a standard Commons step) as a data: URI (so the page and its PDF need no network), or None."""
    if not photo or not photo.get("url"):
        return None
    url = photo["url"]
    m = re.match(r"https://[^/]+/wikipedia/commons/thumb/(.+?)/\d+px-([^/]+)$", url)
    if m:
        url = f"https://upload.wikimedia.org/wikipedia/commons/thumb/{m.group(1)}/120px-{m.group(2)}"
    else:
        m = re.match(r"https://[^/]+/wikipedia/commons/(\w/\w\w/)([^/]+)$", url)
        if m:
            url = f"https://upload.wikimedia.org/wikipedia/commons/thumb/{m.group(1)}{m.group(2)}/120px-{m.group(2)}"
    cache.mkdir(parents=True, exist_ok=True)
    key = cache / (re.sub(r"[^\w.-]", "_", url.rsplit("/", 1)[-1])[-120:])
    if not key.exists():
        from fetch import UA  # noqa: PLC0415 (only the page needs the network)
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA})
            time.sleep(1)  # one at a time, slowly: upload.wikimedia.org answers 429 to bursts
            with urllib.request.urlopen(req, timeout=60) as resp:
                key.write_bytes(resp.read())
        except Exception as exc:  # noqa: BLE001
            print(f"photo not fetched ({exc}): {url}", file=sys.stderr)
            return None
    mime = "image/png" if key.suffix.lower() == ".png" else "image/jpeg"
    return f"data:{mime};base64,{base64.b64encode(key.read_bytes()).decode()}"


def card_kinds(ath: dict, entry: dict, record: dict | None) -> list[str]:
    kinds = []
    kinds.append("flagged" if entry.get("review_flags") else "10% sample")
    if record and (record.get("fixed") or record.get("dropped")):
        kinds.append("fixed")
    elif record:
        kinds.append("passed as drafted")
    kinds.append("photo" if ath.get("photo") else "no photo")
    if len(ath.get("facts", [])) + len(ath.get("events", [])) <= 2:
        kinds.append("few facts")
    return kinds


def choose_cards(athletes: dict, entries: dict, records: dict, count: int = 20, seed: str = "task536") -> list[str]:
    """`count` approved cards from as many teams as possible, covering the card kinds in fixed quotas."""
    import random
    rng = random.Random(seed)
    approved = sorted(q for q, r in records.items() if r.get("card") == "approve" and q in athletes)
    rng.shuffle(approved)
    quotas = [  # (wanted, predicate), filled in order; a card counts once
        (2, lambda a, e, r: not (a.get("facts") or a.get("events"))),                     # no facts left
        (3, lambda a, e, r: 0 < len(a.get("facts", [])) + len(a.get("events", [])) <= 2),  # few facts
        (4, lambda a, e, r: not a.get("photo")),                                          # no photo
        (5, lambda a, e, r: e.get("review_flags") and (r.get("fixed") or r.get("dropped"))),  # flagged, fixed
        (2, lambda a, e, r: e.get("review_flags") and not (r.get("fixed") or r.get("dropped"))),
        (4, lambda a, e, r: not e.get("review_flags")),                                   # unflagged sample
    ]
    picked: list[str] = []
    teams: set[str] = set()
    # A star list has no team: spread over the list's group (current, legend) instead.
    spread = lambda q: entries[q].get("team") or entries[q].get("group") or ""  # noqa: E731
    for wanted, pred in quotas:
        got = 0
        for strict in (True, False):
            for q in approved:
                if got >= wanted or len(picked) >= count:
                    break
                if q in picked or (strict and spread(q) in teams):
                    continue
                if pred(athletes[q], entries[q], records[q]):
                    picked.append(q)
                    teams.add(spread(q))
                    got += 1
    for q in approved:
        if len(picked) >= count:
            break
        if q not in picked and spread(q) not in teams:
            picked.append(q)
            teams.add(spread(q))
    return picked


PAGE_CSS = """
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; background: #f8f9fa; padding: 24px; color: #212529; }
  h1 { margin-bottom: 8px; font-size: 24px; }
  .intro { color: #495057; font-size: 14px; margin-bottom: 12px; max-width: 900px; line-height: 1.45; }
  .counts { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 20px; }
  .count { background: #fff; border: 1px solid #dee2e6; border-radius: 8px; padding: 8px 12px; font-size: 13px; color: #495057; }
  .count b { display: block; font-size: 20px; color: #212529; }
  .card { background: #fff; border: 1px solid #dee2e6; border-radius: 8px; padding: 16px; margin-bottom: 16px; page-break-inside: avoid; break-inside: avoid; }
  .card-header { display: flex; align-items: center; gap: 12px; margin-bottom: 8px; }
  .card-photo { width: 64px; height: 64px; border-radius: 50%; object-fit: cover; background: #e9ecef; flex: none; }
  .no-photo { display: flex; align-items: center; justify-content: center; color: #868e96; font-size: 11px; }
  .card-name { font-size: 18px; font-weight: 600; }
  .card-desc { color: #666; font-size: 13px; }
  .tag { display: inline-block; padding: 2px 8px; border-radius: 10px; color: #fff; font-size: 11px; margin: 2px 4px 0 0; background: #6c757d; }
  .tag.approved { background: #198754; } .tag.flagged { background: #dc3545; } .tag.fixed { background: #fd7e14; }
  .section { margin: 10px 0 4px; font-size: 14px; }
  .section h3 { font-size: 14px; font-weight: 600; margin-bottom: 4px; color: #495057; }
  .fact { margin: 6px 0; padding: 6px 8px; background: #f8f9fa; border-left: 3px solid #0d6efd; border-radius: 3px; font-size: 13px; }
  .fact .date { font-weight: 600; margin-right: 6px; } .fact .kind { color: #868e96; font-size: 11px; margin-left: 4px; }
  .quote { color: #495057; font-size: 12px; margin-top: 3px; font-style: italic; }
  .quote a { color: #0d6efd; text-decoration: none; font-style: normal; }
  .was { color: #b35c00; font-size: 12px; margin-top: 3px; }
  .dropped { margin: 4px 0; padding: 4px 8px; border-left: 3px solid #dc3545; font-size: 12px; color: #6c757d; }
  .dropped s { color: #868e96; }
  .meta { font-size: 12px; color: #6c757d; margin-top: 6px; }
  .empty { font-size: 13px; color: #868e96; font-style: italic; }
  .card-intro { font-size: 13px; color: #495057; margin: 6px 0; line-height: 1.4; }
  @media print { body { padding: 8px; background: #fff; } }
"""


def render_page(chosen: list[str], athletes: dict, entries: dict, records: dict, totals: dict,
                photo_cache: Path, title: str) -> str:
    counts = [(v, k) for k, v in totals.items()]
    out = [
        "<!DOCTYPE html>", '<html lang="en">', "<head>", '<meta charset="utf-8">',
        '<meta name="viewport" content="width=device-width, initial-scale=1">',
        f"<title>{_esc(title)}</title>", f"<style>{PAGE_CSS}</style>", "</head>", "<body>",
        f"<h1>{_esc(title)}</h1>",
        '<p class="intro">20 cards for a human read, chosen across teams and card types from the cards the Opus spot '
        "check approved. Under each fact or event is the Wikipedia sentence it was drafted from; the link opens the "
        "article at that sentence. Orange lines show what the spot check changed; red lines show what it dropped. "
        "Everything not spot-checked stays <i>Unreviewed</i> in the app.</p>",
        '<div class="counts">',
    ]
    for value, label in counts:
        out.append(f'<div class="count"><b>{_esc(value)}</b>{_esc(label)}</div>')
    out.append("</div>")
    for q in chosen:
        out.append(_render_card(athletes[q], entries[q], records.get(q) or {}, photo_cache))
    out += ["</body>", "</html>", ""]
    return "\n".join(out)


def _render_card(ath: dict, entry: dict, record: dict, photo_cache: Path) -> str:
    evidence = (ath.get("review") or {}).get("evidence", [])
    url = (ath.get("links") or {}).get("wikipedia") or entry.get("wikipedia") or ""
    photo = _thumb_data_uri(ath.get("photo"), photo_cache)
    if photo:
        credit = f'{ath["photo"].get("credit", "")} / {ath["photo"].get("licence", "")}'
        img = f'<img class="card-photo" src="{photo}" alt="{_esc(ath["name"])}" title="{_esc(credit)}">'
    else:
        img = '<div class="card-photo no-photo">no photo</div>'
    tags = ['<span class="tag approved">approved</span>' if ath.get("reviewed") else '<span class="tag">checked</span>']
    for kind in card_kinds(ath, entry, record):
        cls = {"flagged": "flagged", "fixed": "fixed"}.get(kind, "")
        tags.append(f'<span class="tag {cls}">{_esc(kind)}</span>')
    number = f' #{ath["squad_number"]}' if ath.get("squad_number") else ""
    flags = ", ".join(entry.get("review_flags", [])) or "none"
    team = f'{ath["team"]}{number}' if ath.get("team") else ""  # a star list has no team
    desc = " · ".join(x for x in (team, ", ".join(ath.get("positions", []))) if x)
    parts = [
        '<div class="card">', '<div class="card-header">', img, "<div>",
        f'<div><span class="card-name">{_esc(ath["name"])}</span></div>',
        f'<div class="card-desc">{_esc(desc)}'
        f' · born {_esc(ath.get("birth_date") or "?")} · {_esc(ath["id"])}</div>',
        f"<div>{''.join(tags)}</div>", "</div>", "</div>",
    ]
    intro = (ath.get("intro") or {}).get("text")
    if intro:
        parts.append(f'<div class="card-intro">{_esc(intro)}</div>')
    fixed_by_text = {(f["type"], f["text"]): f for f in record.get("fixed", [])}
    for kind, key, label in (("fact", "facts", "Facts"), ("event", "events", "Events")):
        items = ath.get(key, [])
        parts.append(f'<div class="section"><h3>{label} ({len(items)})</h3>')
        if not items:
            parts.append('<div class="empty">none</div>')
        for item in items:
            ev = next((e for e in evidence if e.get("type") == kind and e.get("text") == item["text"]
                       and not e.get("rejected")), {})
            quote = ev.get("quote", "")
            head = ""
            if kind == "event":
                head = f'<span class="date">{_esc(item.get("date"))}</span>'
            tail = f'<span class="kind">{_esc(item.get("kind"))}</span>' if kind == "event" else ""
            link = text_fragment_url(item.get("source_url") or url, quote)
            parts.append(f'<div class="fact">{head}{_esc(item["text"])}{tail}')
            parts.append(f'<div class="quote">“{_esc(quote)}” <a href="{_esc(link)}">[source]</a></div>')
            fix = fixed_by_text.get((kind, item["text"]))
            if fix is not None:
                was = "; ".join(f"{k} was “{v[0]}”" for k, v in fix["changed"].items())
                parts.append(f'<div class="was">Spot check fixed ({_esc(fix.get("cat"))}): {_esc(was)}</div>')
            parts.append("</div>")
        parts.append("</div>")
    if record.get("dropped"):
        parts.append('<div class="section"><h3>Dropped by the spot check</h3>')
        for d in record["dropped"]:
            parts.append(f'<div class="dropped"><s>{_esc(d["text"])}</s> ({_esc(d.get("cat"))}: {_esc(d["reason"])})</div>')
        parts.append("</div>")
    teams = [t for t in ath.get("teams", []) if t.get("kind") != "youth"]
    if teams:
        spells = "; ".join(f'{t.get("team_name")} ({t.get("start") or "?"}–{t.get("end") or ""})' for t in teams)
        parts.append(f'<div class="meta"><b>Career (Wikidata):</b> {_esc(spells)}</div>')
    parts.append(f'<div class="meta">Machine-check flags: {_esc(flags)} · selected as: {_esc(entry.get("why", ""))}'
                 f' · <a href="{_esc(url)}">Wikipedia article</a></div>')
    if record.get("note"):
        parts.append(f'<div class="meta">Spot-check note: {_esc(record["note"])}</div>')
    parts.append("</div>")
    return "\n".join(parts)


def page(athletes_dir: str, report: Path, log_path: Path, out: Path, count: int) -> list[str]:
    rep = json.loads(report.read_text(encoding="utf-8"))
    entries = {e["id"]: e for e in rep["entries"]}
    sample = set(rep.get("spot_check_sample", []))
    for q, e in entries.items():
        e["why"] = ("flagged: " + ", ".join(e["review_flags"])) if e.get("review_flags") else (
            "10% sample" if q in sample else "")
    log = json.loads(log_path.read_text(encoding="utf-8"))
    records = {r["id"]: r for r in log["cards"]}
    athletes = {}
    for path in sorted((ATHLETES_DIR / athletes_dir).glob("*.json")):
        ath = json.loads(path.read_text(encoding="utf-8"))
        athletes[ath["id"]] = ath
    t = log["totals"]
    in_pack = sum(1 for q in entries if q in athletes)
    totals = {
        "players in the pack": in_pack,
        "spot-checked (all flagged + 10% sample)": t["cards"],
        "approved (reviewed: true)": sum(1 for a in athletes.values() if a.get("reviewed")),
        "held": t["held"],
        "still unreviewed": sum(1 for a in athletes.values() if not a.get("reviewed")),
        "items kept as drafted": t["items_kept"],
        "items fixed": t["items_fixed"],
        "items dropped": t["items_dropped"],
        "cards on this page": count,
    }
    chosen = choose_cards(athletes, entries, records, count)
    out.write_text(render_page(chosen, athletes, entries, records, totals, BASE / "content" / ".cache" / "review_thumbs",
                               f"{rep.get('title') or 'World Cup 2026'} pack: spot-check sample"), encoding="utf-8")
    print(f"wrote {out}: {', '.join(athletes[q]['name'] + ' (' + (entries[q].get('team') or entries[q].get('group') or '-') + ')' for q in chosen)}")
    return chosen


def main(argv: list[str] | None = None) -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="cmd", required=True)
    ex = sub.add_parser("export")
    ex.add_argument("--athletes-dir", required=True)
    ex.add_argument("--report", required=True, type=Path)
    ex.add_argument("--out", required=True, type=Path)
    ex.add_argument("--shards", type=int, default=8)
    ap = sub.add_parser("apply")
    ap.add_argument("--athletes-dir", required=True)
    ap.add_argument("--log", required=True, type=Path)
    ap.add_argument("decisions", nargs="+", type=Path)
    pg = sub.add_parser("page")
    pg.add_argument("--athletes-dir", required=True)
    pg.add_argument("--report", required=True, type=Path)
    pg.add_argument("--log", required=True, type=Path)
    pg.add_argument("--out", required=True, type=Path)
    pg.add_argument("--count", type=int, default=20)
    args = parser.parse_args(argv)
    if args.cmd == "export":
        export(args.athletes_dir, args.report, args.out, args.shards)
    elif args.cmd == "apply":
        apply(args.athletes_dir, args.decisions, args.log)
    else:
        page(args.athletes_dir, args.report, args.log, args.out, args.count)


if __name__ == "__main__":
    main()
