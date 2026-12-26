#!/usr/bin/env python3
"""Draft facts and events for athletes using a local LLM.

For each draft athlete read content/.cache/articles/<qid>.txt, ask the local model
for 3-5 facts and up to 5 events as JSON, each with an exact supporting quote from
the article. Keep an item only if its quote appears verbatim in the article text
(normalised whitespace and curly/straight quotes).

Usage:
    python3 tools/content/draft_facts.py              # all athletes in soccer.csv
    python3 tools/content/draft_facts.py --only Q615   # single athlete
    python3 tools/content/draft_facts.py --limit 10    # limit to 10 athletes
"""
from __future__ import annotations

import argparse
import csv
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

# ---------------------------------------------------------------------------
# Constants
# ---------------------------------------------------------------------------

BASE = Path(__file__).resolve().parents[2]
CACHE_DIR = BASE / "content" / ".cache"
ARTICLES_DIR = CACHE_DIR / "articles"
ATHLETES_DIR = BASE / "content" / "athletes"
LISTS_DIR = BASE / "content" / "lists"

LLM_URL = os.environ.get("FANDECK_LLM_URL", "http://localhost:8336/v1")
# How long to keep retrying an unreachable or failing model server (it can be paused for a while by
# another job on the host) before giving up on one call.
LLM_RETRY_SECONDS = float(os.environ.get("FANDECK_LLM_RETRY_SECONDS", "1800"))
LLM_RETRY_WAIT = 20.0
# The lead and early sections hold the facts we want; long articles would crowd the context window.
ARTICLE_CHARS = 30000
EVENT_KINDS = {"debut", "milestone", "record", "injury", "retirement", "other"}
DATE = re.compile(r"^\d{4}(-(0[1-9]|1[0-2])(-(0[1-9]|[12]\d|3[01]))?)?$")  # the app's rule: "2012-13" is no month


# ---------------------------------------------------------------------------
# LLM client
# ---------------------------------------------------------------------------

def _llm_call(prompt: str) -> str:
    """Send *prompt* to the model, retrying endpoint errors for up to LLM_RETRY_SECONDS."""
    deadline = time.monotonic() + LLM_RETRY_SECONDS
    while True:
        try:
            return _llm_request(prompt)
        except (urllib.error.URLError, ConnectionError, TimeoutError) as exc:
            if isinstance(exc, urllib.error.HTTPError) and exc.code < 500:
                raise
            if time.monotonic() + LLM_RETRY_WAIT > deadline:
                raise
            print(f"model endpoint error ({exc}); retrying in {LLM_RETRY_WAIT:.0f} s", file=sys.stderr)
            time.sleep(LLM_RETRY_WAIT)


def _llm_request(prompt: str) -> str:
    """Send *prompt* to the local OpenAI-compatible endpoint and return the raw response text."""
    url = LLM_URL.rstrip("/") + "/chat/completions"
    body = json.dumps({
        "model": "local",
        "messages": [
            {"role": "system", "content": "You are a sports researcher. Return only valid JSON."},
            {"role": "user", "content": prompt},
        ],
        "temperature": 0.2,
        "max_tokens": 2000,
        "stream": False,
        "chat_template_kwargs": {"enable_thinking": False},
    }).encode("utf-8")
    req = urllib.request.Request(url, data=body, headers={
        "Content-Type": "application/json",
    })
    with urllib.request.urlopen(req, timeout=600) as resp:
        return json.loads(resp.read().decode("utf-8"))["choices"][0]["message"]["content"]


VERIFY_PROMPT = (
    "The quote comes from the Wikipedia article about {name}; \"he\", \"she\" or a surname in it refer to {name}.\n"
    "Claim: {text}\nQuote: {quote}\nDate given for the claim: {date}\n\n"
    "Does the quote alone state everything in the claim (what happened, any numbers, and the date if one is given)? "
    "Ignore wording differences. Return JSON: {{\"supported\": true}} or {{\"supported\": false}}."
)
_VERDICT = re.compile(r"\b(true|false|yes|no)\b", re.IGNORECASE)


def _supported(text: str, quote: str, date: str | None = None, name: str = "the athlete") -> bool:
    """Second pass: the local model must confirm the quote alone supports the claim."""
    answer = _llm_call(VERIFY_PROMPT.format(name=name, text=text, quote=quote, date=date or "(none)"))
    match = _VERDICT.search(answer)
    return bool(match) and match.group(1).lower() in ("true", "yes")


def _year_in_quote(date: str, quote: str) -> bool:
    """An event's year must be written in its quote (dates the model inferred from context are not kept)."""
    return date[:4] in quote


def _extract_json(text: str) -> str:
    """Pull the first JSON object from the LLM response."""
    # Try to find a JSON object enclosed in ```json ... ```
    m = re.search(r"```(?:json)?\s*\n(\{.*?\})\s*```", text, re.DOTALL)
    if m:
        return m.group(1)
    # Fallback: find the first { ... } that contains "facts"
    m = re.search(r"\{[^{}]*\"facts\"[^{}]*\}", text)
    if m:
        return m.group(0)
    # Last resort: find the first { and last }
    start = text.find("{")
    end = text.rfind("}")
    if start != -1 and end != -1 and end > start:
        return text[start : end + 1]
    return text  # hope it's valid JSON


# ---------------------------------------------------------------------------
# Quote normalisation and matching
# ---------------------------------------------------------------------------

def _normalise(text: str) -> str:
    """Normalise whitespace and curly/straight quotes for comparison."""
    # Replace curly quotes with straight
    text = text.replace("\u201c", '"').replace("\u201d", '"')
    text = text.replace("\u2018", "'").replace("\u2019", "'")
    text = text.replace("\u2014", "-").replace("\u2013", "-")
    # Collapse whitespace
    text = re.sub(r"\s+", " ", text).strip()
    return text


def _quote_matches(quote: str, article: str) -> bool:
    """Check if *quote* appears verbatim in *article* after normalisation."""
    if not quote:
        return False
    norm_quote = _normalise(quote)
    norm_article = _normalise(article)
    return norm_quote in norm_article


# ---------------------------------------------------------------------------
# Draft logic
# ---------------------------------------------------------------------------

def _read_article(qid: str) -> str | None:
    """Read the cached article text for *qid*, or None."""
    path = ARTICLES_DIR / f"{qid}.txt"
    if path.exists():
        return path.read_text(encoding="utf-8")
    return None


def _read_athlete(qid: str, sport: str) -> dict | None:
    """Read the athlete JSON for *qid*."""
    path = ATHLETES_DIR / sport / f"{qid}.json"
    if path.exists():
        return json.loads(path.read_text(encoding="utf-8"))
    return None


def _write_athlete(athlete: dict, sport: str, qid: str) -> None:
    """Write the athlete JSON back to disk."""
    out = ATHLETES_DIR / sport
    out.mkdir(parents=True, exist_ok=True)
    out_path = out / f"{qid}.json"
    out_path.write_text(json.dumps(athlete, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def draft_for_athlete(athlete: dict, article: str, sport_name: str) -> dict:
    """Ask the LLM for facts and events, validate quotes, return updated athlete dict.

    *sport_name* is the sport config's ``name`` field lowercased (e.g. ``"soccer"``).
    """
    qid = athlete["id"]
    name = athlete["name"]
    prompt = (
        f"Research the {sport_name} athlete {name} (QID: {qid}). "
        f"Write 3-5 facts and up to 5 events based ONLY on the article text below.\n"
        f"Prefer dated career facts (debuts, transfers with their year, titles won, records with the year). "
        f"Do not write opinions or praise (\"one of the best\", \"widely regarded\"), and do not write "
        f"present-tense claims about the current club or role, because they go out of date.\n\n"
        f"Return exactly this JSON structure:\n"
        f"{{\n"
        f'  "facts": [\n'
        f'    {{"text": "a short self-contained sentence about {name}", "quote": "exact quote from the article"}}\n'
        f"  ],\n"
        f'  "events": [\n'
        f'    {{"date": "YYYY-MM-DD or YYYY or null", "kind": "debut|milestone|record|injury|retirement|other", "text": "event description", "quote": "exact quote from the article"}}\n'
        f"  ]\n"
        f"}}\n\n"
        f"Article:\n{article[:ARTICLE_CHARS]}"
    )

    raw = _llm_call(prompt)
    parsed = json.loads(_extract_json(raw))
    facts = parsed.get("facts", [])
    events = parsed.get("events", [])

    kept_facts = []
    kept_events = []
    evidence = []

    source_url = (athlete.get("links") or {}).get("wikipedia") or (athlete.get("intro") or {}).get("source_url")
    if not source_url:
        # Every fact needs the article it came from (DATA_FORMAT 4); without one keep nothing.
        facts, events = [], []
    for fact in facts:
        quote = fact.get("quote", "")
        if quote and _quote_matches(quote, article) and _supported(fact.get("text", ""), quote, name=athlete.get("name") or "the athlete"):
            kept_facts.append({
                "text": fact["text"],
                "source_url": source_url,
            })
            evidence.append({"type": "fact", "text": fact["text"], "quote": quote})
        else:
            evidence.append({"type": "fact", "text": fact.get("text", ""), "quote": quote, "rejected": True})

    for event in events:
        quote = event.get("quote", "")
        date = event.get("date")
        date = str(date) if date is not None else None
        valid = bool(date and DATE.match(date)) and event.get("kind", "other") in EVENT_KINDS
        if (
            valid
            and quote
            and _quote_matches(quote, article)
            and _year_in_quote(date, quote)
            and _supported(event.get("text", ""), quote, date, name=athlete.get("name") or "the athlete")
        ):
            event_out = {
                "date": event.get("date"),
                "kind": event.get("kind", "other"),
                "text": event["text"],
                "source_url": source_url,
            }
            kept_events.append(event_out)
            evidence.append({"type": "event", "text": event["text"], "quote": quote})
        else:
            evidence.append({"type": "event", "text": event.get("text", ""), "quote": quote, "rejected": True})

    athlete["facts"] = kept_facts
    athlete["events"] = kept_events
    athlete.setdefault("review", {})
    athlete["review"]["flags"] = [f for f in athlete["review"].get("flags", []) if f != "fewer_than_3_facts"]
    if not source_url:
        athlete["review"]["flags"].append("no_wikipedia_source")
    if len(kept_facts) < 3:
        athlete["review"]["flags"].append("fewer_than_3_facts")
    athlete["review"]["evidence"] = evidence
    if source_url and source_url not in athlete.setdefault("sources", []):
        athlete["sources"].append(source_url)
    return athlete


def run(
    qids: list[str] | None = None,
    limit: int | None = None,
    list_csv: str = "soccer.csv",
    athletes_dir: str = "soccer",
    skip_drafted: bool = False,
    sport: str = "soccer",
) -> dict:
    """Process athletes and write draft facts/events.

    *sport* is the sport id from ``index.json`` (default ``"soccer"``). The sport config's
    ``name`` field lowercased is used in the LLM prompt.

    `list_csv` is the list under content/lists/ used when `qids` is None, and `athletes_dir` the
    directory under content/athletes/ holding the drafts (an extra pack keeps its own, e.g.
    `soccer-wc2026`). `skip_drafted` leaves athletes that already carry `review.evidence` alone, so
    an interrupted run resumes where it stopped.

    Returns a dict with summary counts.
    """
    # Load sport config
    index_path = BASE / "content/v1/index.json"
    index = json.loads(index_path.read_text(encoding="utf-8"))
    sport_config = None
    for s in index.get("sports", []):
        if s["id"] == sport:
            sport_config = s
            break
    if sport_config is None:
        raise ValueError(f"Unknown sport id '{sport}': known ids are "
                         f"{', '.join(s['id'] for s in index.get('sports', []))}")
    sport_name = sport_config["name"].lower()

    # Load qid list
    if qids is None:
        csv_path = LISTS_DIR / list_csv
        with open(csv_path, newline="", encoding="utf-8") as f:
            qids = list(dict.fromkeys(row["qid"] for row in csv.DictReader(f)))

    if limit is not None:
        qids = qids[:limit]

    results = {
        "total": len(qids),
        "with_article": 0,
        "with_facts": 0,
        "fewer_than_3": 0,
        "errors": 0,
        "skipped_drafted": 0,
    }

    for qid in qids:
        article = _read_article(qid)
        if article is None:
            continue
        results["with_article"] += 1

        athlete = _read_athlete(qid, athletes_dir)
        if athlete is None:
            continue
        if skip_drafted and "evidence" in (athlete.get("review") or {}):
            results["skipped_drafted"] += 1
            continue

        try:
            started = time.monotonic()
            athlete = draft_for_athlete(athlete, article, sport_name)
            if os.environ.get("FANDECK_LLM_NAME"):
                llm_name = re.sub(r"\s+(?:on\s+\S+|\([^)]*\))$", "", os.environ["FANDECK_LLM_NAME"].strip()).strip()
                athlete["review"]["drafted_by"] = llm_name
            _write_athlete(athlete, athletes_dir, qid)
            print(f"{qid} {len(athlete['facts'])} facts {len(athlete['events'])} events "
                  f"{time.monotonic() - started:.1f}s", flush=True)

            if len(athlete["facts"]) >= 3:
                results["with_facts"] += 1
            else:
                results["fewer_than_3"] += 1
        except Exception as e:
            results["errors"] += 1
            print(f"ERROR processing {qid}: {e}", file=sys.stderr)

    print(f"Total: {results['total']}")
    print(f"With article: {results['with_article']}")
    print(f"With 3+ facts: {results['with_facts']}")
    print(f"Fewer than 3 facts: {results['fewer_than_3']}")
    print(f"Errors: {results['errors']}")
    if results["skipped_drafted"]:
        print(f"Skipped (already drafted): {results['skipped_drafted']}")
    return results


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Draft facts and events for athletes")
    parser.add_argument("--only", help="Process only the athlete with this QID")
    parser.add_argument("--limit", type=int, help="Limit processing to N athletes from the list")
    parser.add_argument("--list", default="soccer.csv", help="CSV under content/lists/ (default soccer.csv)")
    parser.add_argument("--athletes-dir", default="soccer",
                        help="directory under content/athletes/ with the drafts (default soccer)")
    parser.add_argument("--qids-file", help="file with one QID per line (a shard); overrides --list")
    parser.add_argument("--skip-drafted", action="store_true",
                        help="skip athletes whose draft already has review.evidence (resume a run)")
    parser.add_argument("--sport", default="soccer",
                        help="sport id from index.json (default soccer)")
    args = parser.parse_args()

    if args.only:
        qids = [args.only]
    elif args.qids_file:
        qids = [q.strip() for q in Path(args.qids_file).read_text(encoding="utf-8").split() if q.strip()]
    else:
        qids = None

    run(qids=qids, limit=args.limit, list_csv=args.list, athletes_dir=args.athletes_dir,
        skip_drafted=args.skip_drafted, sport=args.sport)
