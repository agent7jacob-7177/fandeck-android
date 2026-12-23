#!/usr/bin/env python3
"""Fetch Wikidata entities, labels, imageinfo, and Wikipedia summaries for athletes.

Writes content/athletes/<sport>/<qid>.json with reviewed=false and review={...}.
Caches raw API responses under content/.cache/ (git-ignored).
"""
from __future__ import annotations

import csv
import json
import re
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from wikidata_map import (  # noqa: E402
    THUMB_URL,
    THUMB_WIDTH,
    _awards,
    birth_place,
    credit_from_artist,
    referenced_ids as _referenced_ids,
)

# ---------------------------------------------------------------------------
# Constants
# ---------------------------------------------------------------------------

def _version_name() -> str:
    """versionName from app/build.gradle.kts, for the User-Agent DATA_FORMAT.md asks for."""
    gradle = Path(__file__).resolve().parents[2] / "app" / "build.gradle.kts"
    match = re.search(r'versionName\s*=\s*"([^"]+)"', gradle.read_text()) if gradle.exists() else None
    return match.group(1) if match else "dev"


UA = f"FanDeck/{_version_name()} (https://github.com/agent7jacob-7177/fandeck-android)"
WD = "https://www.wikidata.org/w/api.php"
COMMONS = "https://commons.wikimedia.org/w/api.php"
WIKIPEDIA = "https://en.wikipedia.org/api/rest_v1/page/summary/"
MAX_IN_FLIGHT = 3

BASE = Path(__file__).resolve().parents[2]
CACHE_DIR = BASE / "content" / ".cache"
ATHLETES_DIR = BASE / "content" / "athletes"
LISTS_DIR = BASE / "content" / "lists"

# At most 3 requests in flight across all threads (DATA_FORMAT.md).
semaphore = threading.Semaphore(MAX_IN_FLIGHT)
BATCH = 50  # wbgetentities limit


# ---------------------------------------------------------------------------
# HTTP helpers
# ---------------------------------------------------------------------------


def _url(base: str, params: dict | None = None) -> str:
    """Build a URL with query parameters."""
    if params:
        base += "?" + urllib.parse.urlencode(params)
    return base


def _request(url: str) -> str:
    """GET *url* with User-Agent; respect Retry-After on 429/503."""
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=120) as resp:
        return resp.read().decode("utf-8")


def _get(url: str, params: dict | None = None) -> str:
    """GET with the shared in-flight limit; on 429/503 wait Retry-After (5 s if absent) and retry once."""
    for attempt in range(2):
        with semaphore:
            req = urllib.request.Request(_url(url, params), headers={"User-Agent": UA})
            try:
                with urllib.request.urlopen(req, timeout=120) as resp:
                    return resp.read().decode("utf-8")
            except urllib.error.HTTPError as exc:
                if exc.code not in (429, 503) or attempt == 1:
                    raise
                wait = float(exc.headers.get("Retry-After") or 5)
        time.sleep(wait)
    raise RuntimeError("unreachable")


# ---------------------------------------------------------------------------
# Cache helpers
# ---------------------------------------------------------------------------


def _cache_dir(prefix: str) -> Path:
    """Return (and create) a cache sub-directory."""
    d = CACHE_DIR / prefix
    d.mkdir(parents=True, exist_ok=True)
    return d


def _cache_get(prefix: str, key: str) -> str | None:
    """Return cached response text, or None."""
    p = _cache_dir(prefix) / key
    if p.exists():
        return p.read_text(encoding="utf-8")
    return None


def _cache_put(prefix: str, key: str, body: str) -> None:
    """Write *body* to the cache."""
    p = _cache_dir(prefix) / key
    p.write_text(body, encoding="utf-8")


# ---------------------------------------------------------------------------
# API wrappers
# ---------------------------------------------------------------------------


def _entity_key(qid: str) -> str:
    return f"entity_en_mul_{qid}"


def _pick_label(entity: dict) -> str:
    """Return the 'en' label value, else 'mul', else empty string."""
    labels = entity.get("labels", {})
    for lang in ("en", "mul"):
        value = (labels.get(lang) or {}).get("value")
        if value:
            return value
    return ""


def fetch_entities(qids: list[str]) -> dict[str, dict]:
    """Full entities (labels, claims, enwiki sitelink) by QID, cached one file per QID, fetched 50 at a time."""
    out: dict[str, dict] = {}
    missing = []
    for qid in dict.fromkeys(qids):
        cached = _cache_get("wikidata", _entity_key(qid))
        if cached:
            out[qid] = json.loads(cached)
        else:
            missing.append(qid)
    for start in range(0, len(missing), BATCH):
        batch = missing[start : start + BATCH]
        body = _get(WD, {
            "action": "wbgetentities",
            "ids": "|".join(batch),
            "props": "labels|descriptions|claims|sitelinks",
            "languages": "en|mul",
            "sitefilter": "enwiki",
            "format": "json",
        })
        for qid, entity in json.loads(body).get("entities", {}).items():
            if "missing" in entity:
                continue
            _cache_put("wikidata", _entity_key(qid), json.dumps(entity, ensure_ascii=False))
            out[qid] = entity
    return out


def fetch_entity(qid: str) -> dict:
    """One entity (the entity object, not the API envelope)."""
    return fetch_entities([qid]).get(qid, {})


def fetch_labels(qids: list[str]) -> dict[str, str]:
    """English (else 'mul') labels by QID, cached one file per QID, fetched 50 at a time."""
    out: dict[str, str] = {}
    missing = []
    for qid in dict.fromkeys(qids):
        cached = _cache_get("labels_en_mul", qid)
        if cached is not None:
            if cached:
                out[qid] = cached
        else:
            missing.append(qid)
    for start in range(0, len(missing), BATCH):
        batch = missing[start : start + BATCH]
        body = _get(WD, {
            "action": "wbgetentities",
            "ids": "|".join(batch),
            "props": "labels",
            "languages": "en|mul",
            "format": "json",
        })
        entities = json.loads(body).get("entities", {})
        for qid in batch:
            label = _pick_label(entities.get(qid, {}))
            _cache_put("labels_en_mul", qid, label)
            if label:
                out[qid] = label
    return out


# Kept for callers of the first version.
fetch_labels_batch = fetch_labels


def fetch_imageinfo(file_name: str) -> dict:
    """Fetch Commons imageinfo with extmetadata; cache raw response."""
    cached = _cache_get("commons", f"imageinfo_{file_name}")
    if cached:
        return json.loads(cached)
    body = _get(COMMONS, {
        "action": "query",
        "titles": "File:" + file_name,
        "prop": "imageinfo",
        "iiprop": "url|extmetadata",
        "iiurlwidth": 640,
        "format": "json",
        "iiextmetadatafilter": "Artist|LicenseShortName|LicenseUrl",
    })
    _cache_put("commons", f"imageinfo_{file_name}", body)
    return json.loads(body)


def fetch_summary(title: str) -> dict:
    """Fetch Wikipedia REST summary; cache raw response."""
    encoded = urllib.parse.quote(title.replace(" ", "_"), safe="")
    url = WIKIPEDIA + encoded
    cached = _cache_get("wikipedia", f"summary_{title.replace(' ', '_')}")
    if cached:
        return json.loads(cached)
    body = _get(url)
    _cache_put("wikipedia", f"summary_{title.replace(' ', '_')}", body)
    return json.loads(body)


def fetch_article_text(title: str) -> str:
    """The article as plain text (TextExtracts), so P4 can check fact sentences verbatim; cached."""
    key = "article_" + title.replace(" ", "_").replace("/", "_")
    cached = _cache_get("wikipedia", key)
    if cached is not None:
        return cached
    body = _get("https://en.wikipedia.org/w/api.php", {
        "action": "query", "prop": "extracts", "explaintext": 1, "redirects": 1,
        "format": "json", "formatversion": 2, "titles": title,
    })
    pages = json.loads(body).get("query", {}).get("pages", [])
    text = pages[0].get("extract", "") if pages else ""
    _cache_put("wikipedia", key, text)
    return text


# ---------------------------------------------------------------------------
# Commons category fallback
# ---------------------------------------------------------------------------

# Patterns that disqualify a category member as a portrait photo.
_DISQUALIFIED = re.compile(
    r"(signature|autograph|logo|statue|map|stamp|cartoon|illustration|diagram|chart|graph|screenshot|cover)",
    re.IGNORECASE,
)


def fetch_category_files(category_qid: str) -> list[dict]:
    """List files in a Commons category (P373), sorted newest first.

    Uses the CategoryJSON API (generator) to enumerate files, then fetches
    imageinfo for each to get metadata.  Cached per category QID.
    Returns a list of ``{"file_name": ..., "info": ...}`` dicts, ordered by
    ``timestamp`` descending (newest first).
    """
    cached = _cache_get("category", category_qid)
    if cached:
        return json.loads(cached)

    pages: list[dict] = []
    gen = "allcategoryfiles"
    params = {
        "action": "query",
        "generator": gen,
        "gcmtitle": "Category:" + category_qid,
        "gcmtype": "file",
        "gcmlimit": "max",
        "format": "json",
    }
    body = _get(COMMONS, params)
    for page in body.get("query", {}).get("pages", {}).values():
        pages.append(page)

    # Fetch imageinfo for each file
    file_names = [p["title"].removeprefix("File:") for p in pages]
    infos: list[dict] = []
    for start in range(0, len(file_names), BATCH):
        batch = file_names[start : start + BATCH]
        body = _get(COMMONS, {
            "action": "query",
            "titles": "|".join(f"File:{fn}" for fn in batch),
            "prop": "imageinfo",
            "iiprop": "url|extmetadata|timestamp|size",
            "iiurlwidth": 640,
            "format": "json",
            "iiextmetadatafilter": "Artist|LicenseShortName|LicenseUrl",
        })
        for page in body.get("query", {}).get("pages", {}).values():
            images = page.get("imageinfo") or []
            if images:
                infos.append({"file_name": page["title"].removeprefix("File:"), "info": images[0]})

    # Sort newest first by timestamp
    infos.sort(key=lambda x: x["info"].get("timestamp", ""), reverse=True)

    _cache_put("category", category_qid, json.dumps(infos))
    return infos


def _is_allowed_file(info: dict) -> bool:
    """Return True when the file has an allowed licence and passes size/name filters."""
    meta = info.get("extmetadata", {})
    licence = (meta.get("LicenseShortName", {}).get("value") or "").strip()
    if not ALLOWED_LICENCE.match(licence):
        return False
    # Width / height: at least 600 px on the short side.
    width = info.get("thumbwidth") or info.get("width")
    height = info.get("thumbheight") or info.get("height")
    if width and height:
        if min(int(width), int(height)) < 600:
            return False
    # Extension: jpg or png only
    url = (info.get("thumburl") or info.get("url") or "")
    if not (url.lower().endswith((".jpg", ".jpeg", ".png"))):
        return False
    # Name filter: disqualify names with signature, autograph, logo, statue, map, stamp
    file_name = (info.get("descriptionurl") or "").split("/")[-1]  # e.g. "File:Foo.jpg"
    if _DISQUALIFIED.search(file_name):
        return False
    return True


def _best_from_category(category_files: list[dict]) -> dict | None:
    """Pick the first allowed file from a category listing."""
    for entry in category_files:
        if _is_allowed_file(entry["info"]):
            return entry
    return None


# ---------------------------------------------------------------------------
# Mapper helpers (from wikidata_map.py)
# ---------------------------------------------------------------------------

PROP_STATS = {"appearances": "P1350", "goals": "P1351"}
LOAN = "Q2914547"
LINK_PROPS = {
    "official_site": "P856",
    "x": "P2002",
    "instagram": "P2003",
    "facebook": "P2013",
    "youtube_channel_id": "P2397",
    "bluesky": "P12361",
}
FIVE_SPORTS = ("cricket", "basketball", "tennis", "baseball", "american_football")
YOUTH = re.compile(r"under-\d+|\bU-?\d{2}\b", re.IGNORECASE)
NATIONAL = re.compile(r"\bnational\b", re.IGNORECASE)
HISTORY_PROPS = {"P54", "P166", "P413"}
METRE, CENTIMETRE = "Q11573", "Q174728"
ALLOWED_LICENCE = re.compile(
    r"^(CC BY(-SA)? \d(\.\d)?( [a-z-]+)?|CC0( \d\.?\d)?|Public domain|PD.*)$",
    re.IGNORECASE,
)
TAG = re.compile(r"<[^>]+>")


def _value(snak: dict):
    return snak.get("datavalue", {}).get("value")


def _item_id(snak: dict) -> str | None:
    value = _value(snak)
    return value.get("id") if isinstance(value, dict) else None


def statements(entity: dict, prop: str) -> list[dict]:
    out = [
        s
        for s in entity.get("claims", {}).get(prop, [])
        if s.get("rank") != "deprecated"
        and s.get("mainsnak", {}).get("snaktype") == "value"
    ]
    if prop in HISTORY_PROPS:
        return out
    preferred = [s for s in out if s.get("rank") == "preferred"]
    return preferred or out


def partial_date(value: dict | None) -> str | None:
    if not value:
        return None
    match = re.match(r"^\+(\d{4})-(\d{2})-(\d{2})T", value.get("time", ""))
    precision = value.get("precision", 0)
    if not match or precision < 9:
        return None
    year, month, day = match.groups()
    if precision == 9:
        return year
    if precision == 10:
        return f"{year}-{month}"
    return f"{year}-{month}-{day}"


def date_key(date: str | None) -> tuple:
    if not date:
        return (1, 0, 0, 0)
    parts = [int(p) for p in date.split("-")]
    parts += [0] * (3 - len(parts))
    return (0, *parts)


def _qualifier(statement: dict, prop: str) -> dict | None:
    for snak in statement.get("qualifiers", {}).get(prop, []):
        if snak.get("snaktype") == "value":
            return snak
    return None


def _qualifier_date(statement: dict, prop: str) -> str | None:
    snak = _qualifier(statement, prop)
    return partial_date(_value(snak)) if snak else None


def _qualifier_int(statement: dict, prop: str) -> int | None:
    snak = _qualifier(statement, prop)
    if not snak:
        return None
    try:
        return int(float(_value(snak)["amount"]))
    except (KeyError, TypeError, ValueError):
        return None


def team_kind(label: str) -> str:
    if YOUTH.search(label):
        return "youth"
    if NATIONAL.search(label):
        return "national"
    return "club"


def _labels(entity: dict, prop: str, labels: dict[str, str]) -> list[str]:
    out: list[str] = []
    for statement in statements(entity, prop):
        label = labels.get(_item_id(statement["mainsnak"]) or "")
        if label and label not in out:
            out.append(label)
    return out


def _height_cm(entity: dict) -> int | None:
    for statement in statements(entity, "P2048"):
        value = _value(statement["mainsnak"]) or {}
        unit = value.get("unit", "").rsplit("/", 1)[-1]
        try:
            amount = float(value["amount"])
        except (KeyError, ValueError):
            continue
        if unit == METRE:
            return round(amount * 100)
        if unit == CENTIMETRE:
            return round(amount)
    return None


def _teams(entity: dict, labels: dict[str, str], sport: dict | None) -> list[dict]:
    stat_keys = [k["key"] for k in (sport or {}).get("team_stat_keys", [])]
    teams = []
    for statement in statements(entity, "P54"):
        team_id = _item_id(statement["mainsnak"])
        name = labels.get(team_id or "")
        if not name:
            continue
        spell = {"team_id": team_id, "team_name": name, "kind": team_kind(name)}
        for key, prop in (("start", "P580"), ("end", "P582")):
            date = _qualifier_date(statement, prop)
            if date:
                spell[key] = date
        transaction = _qualifier(statement, "P1642")
        spell["loan"] = bool(transaction and _item_id(transaction) == LOAN)
        stats = {}
        for key in stat_keys:
            prop = PROP_STATS.get(key)
            number = _qualifier_int(statement, prop) if prop else None
            if number is not None:
                stats[key] = number
        spell["stats"] = stats
        teams.append(spell)
    return sorted(teams, key=lambda t: date_key(t.get("start")))


def _links(entity: dict) -> dict:
    links = {}
    title = entity.get("sitelinks", {}).get("enwiki", {}).get("title")
    if title:
        links["wikipedia"] = (
            "https://en.wikipedia.org/wiki/"
            + urllib.parse.quote(title.replace(" ", "_"), safe="_,().'-:")
        )
    for key, prop in LINK_PROPS.items():
        for statement in statements(entity, prop):
            value = _value(statement["mainsnak"])
            if isinstance(value, str) and value:
                links[key] = value
                break
    return links


# ---------------------------------------------------------------------------
# Map & review
# ---------------------------------------------------------------------------


def map_athlete(
    entity: dict,
    labels: dict[str, str],
    sports: list[dict],
    intro: dict | None = None,
    photo: dict | None = None,
    sport: str | None = None,
) -> dict:
    sport_id, sport_cfg = _sport_for(entity, sports, force=sport)
    athlete: dict = {
        "id": entity["id"],
        "sport": sport_id,
        "reviewed": False,
    }
    name = _pick_label(entity)
    if name:
        athlete["name"] = name
    description = entity.get("descriptions", {}).get("en", {}).get("value")
    if description:
        athlete["description"] = description
    for key, prop in (("birth_date", "P569"), ("death_date", "P570")):
        found = statements(entity, prop)
        date = partial_date(_value(found[0]["mainsnak"])) if found else None
        if date:
            athlete[key] = date
    place = birth_place(entity, labels)
    if place:
        athlete["birth_place"] = place
    athlete["countries"] = (
        _labels(entity, "P1532", labels) or _labels(entity, "P27", labels)
    )
    athlete["positions"] = _labels(entity, "P413", labels)
    height = _height_cm(entity)
    if height:
        athlete["height_cm"] = height
    if intro:
        athlete["intro"] = intro
    if photo:
        athlete["photo"] = photo
    athlete["teams"] = _teams(entity, labels, sport_cfg)
    athlete["awards"] = _awards(entity, labels)
    athlete["facts"] = []
    athlete["events"] = []
    athlete["links"] = _links(entity)
    sources = ["https://www.wikidata.org/wiki/" + entity["id"]]
    if "wikipedia" in athlete["links"]:
        sources.append(athlete["links"]["wikipedia"])
    if photo and photo.get("page_url"):
        sources.append(photo["page_url"])
    athlete["sources"] = sources
    return athlete


def _sport_for(entity: dict, sports: list[dict], force: str | None = None) -> tuple[str, dict | None]:
    if force:
        for sport in sports:
            if sport["id"] == force:
                return force, sport
        return force, None
    ids = [_item_id(s["mainsnak"]) for s in statements(entity, "P641")]
    for item in ids:
        for sport in sports:
            if item in sport.get("wikidata_sport_qids", []):
                return sport["id"], sport
    return "other", None


def photo_from_imageinfo(info: dict | None) -> dict | None:
    if not info:
        return None
    meta = info.get("extmetadata", {})
    licence = (meta.get("LicenseShortName", {}).get("value") or "").strip()
    credit = credit_from_artist(meta.get("Artist", {}).get("value"))
    page_url = info.get("descriptionurl")
    url = (info.get("thumburl") or info.get("url") or "").split("?", 1)[0]  # drop Commons' utm_* parameters
    thumb = THUMB_URL.match(url)
    if thumb and int(thumb.group(2)) != THUMB_WIDTH and info.get("url"):
        # For a file narrower than 960 px Commons may hand back a smaller standard step (500 px) instead
        # of the original; the contract wants the 960 step or the original (DATA_FORMAT section 7).
        url = info["url"].split("?", 1)[0]
    if not (licence and credit and page_url and url):
        return None
    if not ALLOWED_LICENCE.match(licence):
        return None
    photo = {
        "url": url,
        "page_url": page_url,
        "credit": credit,
        "licence": licence,
    }
    licence_url = meta.get("LicenseUrl", {}).get("value")
    if licence_url:
        photo["licence_url"] = licence_url
    return photo


def intro_from_summary(summary: dict | None) -> dict | None:
    if not summary or not summary.get("extract"):
        return None
    url = summary.get("content_urls", {}).get("desktop", {}).get("page")
    if not url:
        return None
    return {"text": summary["extract"], "source_url": url, "licence": "CC BY-SA 4.0"}


def _review_flags(athlete: dict, sport: dict | None) -> list[str]:
    flags: list[str] = []
    if not athlete.get("name"):
        flags.append("no_name")
    if not athlete.get("photo"):
        flags.append("no_photo")
    teams = athlete.get("teams") or []
    if not teams:
        flags.append("no_teams")
    else:
        for t in teams:
            if t["kind"] == "club" and t.get("stats"):
                break
        else:
            flags.append("no_club_stats")
    return flags


def write_athlete(athlete: dict, flags: list[str], sport: str, qid: str, athletes_dir: Path | None = None) -> None:
    """Write <qid>.json to content/athletes/<sport>/."""
    if athletes_dir is None:
        out = ATHLETES_DIR / sport
    else:
        out = athletes_dir / sport
    out.mkdir(parents=True, exist_ok=True)
    data = dict(athlete)
    data["review"] = {"status": "draft", "flags": flags}
    (out / f"{qid}.json").write_text(
        json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )


# ---------------------------------------------------------------------------
# Pipeline
# ---------------------------------------------------------------------------


def fetch_athlete(qid: str, sports: list[dict], out_dir: str | None = None, sport: str | None = None,
                  entity_override: dict | None = None, labels_override: dict | None = None,
                  summary_override: dict | None = None, imageinfo_override: dict | None = None,
                  category_files_override: list[dict] | None = None,
                  category_qid_override: str | None = None) -> dict:
    """Fetch a single athlete, map, review, write, and cache article.

    The draft goes to content/athletes/<out_dir>/, or content/athletes/<sport>/ when out_dir is None.
    *sport* overrides the P641-derived sport for the athlete's ``sport`` field and config lookup.

    Override parameters allow tests to inject recorded responses without hitting the network.
    """
    entity = entity_override or fetch_entity(qid)
    refs = _referenced_ids(entity)
    labels = labels_override or fetch_labels(refs)
    title = entity.get("sitelinks", {}).get("enwiki", {}).get("title")
    summary = summary_override or (fetch_summary(title) if title else None)
    intro = intro_from_summary(summary) if summary else None
    photo = None
    fallback_used = False
    for st in statements(entity, "P18"):
        fname = _value(st["mainsnak"])
        if fname:
            info = imageinfo_override or fetch_imageinfo(fname)
            pages = info.get("query", {}).get("pages", {})
            for page in pages.values():
                images = page.get("imageinfo") or []
                if images:
                    photo = photo_from_imageinfo(images[0])
                    break
            if photo:
                break
    # Category fallback: P18 missing or licence refused, try P373
    if not photo:
        cat_qid = category_qid_override or None
        if cat_qid is None:
            for st in statements(entity, "P373"):
                cat_qid = _item_id(st["mainsnak"])
                break
        if cat_qid:
            cat_files = category_files_override or fetch_category_files(cat_qid)
            best = _best_from_category(cat_files)
            if best:
                info = best["info"]
                photo = photo_from_imageinfo(info)
                if photo:
                    fallback_used = True
    athlete = map_athlete(entity, labels, sports, intro=intro, photo=photo, sport=sport)
    extra: list[str] = []
    if sport in FIVE_SPORTS and title:
        # Teams, honours, country and position from the Wikipedia infobox (task 2053); soccer is not touched.
        import sport_career
        extra = sport_career.enrich_from_wikipedia(athlete, sport, title)
    flags = _review_flags(athlete, _sport_for(entity, sports, force=sport)[1])
    if fallback_used:
        flags.append("photo_fallback")
    if sport in FIVE_SPORTS:  # these sports have no team stats, and tennis has no teams
        flags = [f for f in flags if f != "no_club_stats" and not (f == "no_teams" and sport == "tennis")] + extra
    write_athlete(athlete, flags, out_dir or athlete["sport"], qid)
    # Cache the Wikipedia article text
    if title:
        article_text = fetch_article_text(title)
        articles_dir = CACHE_DIR / "articles"
        articles_dir.mkdir(parents=True, exist_ok=True)
        (articles_dir / f"{qid}.txt").write_text(
            article_text, encoding="utf-8"
        )
    return athlete


def pipeline(sport_csv: str = "soccer.csv", out_dir: str | None = None, skip_existing: bool = False,
             sport: str | None = None) -> dict:
    """Draft athlete files for every row of content/lists/<sport_csv> (P2 of the featured pack).

    *sport* overrides the P641-derived sport for the athlete's ``sport`` field and config lookup.
    `out_dir` names the directory under content/athletes/ (an extra pack keeps its drafts apart from
    the featured pack's, e.g. `soccer-wc2026`). `skip_existing` leaves athletes that already have a
    draft file alone, so a re-run never overwrites drafted facts. One athlete failing (a network
    error after the retry) is reported and does not stop the others; re-run to fetch it.
    """
    index = json.loads((BASE / "content/v1/index.json").read_text())
    sports = index["sports"]
    if sport:
        sport_cfg = None
        for s in sports:
            if s["id"] == sport:
                sport_cfg = s
                break
        if sport_cfg is None:
            raise ValueError(f"Unknown sport id '{sport}': known ids are "
                             f"{', '.join(s['id'] for s in sports)}")
    with open(LISTS_DIR / sport_csv, newline="", encoding="utf-8") as f:
        qids = list(dict.fromkeys(row["qid"] for row in csv.DictReader(f)))

    if skip_existing and out_dir:
        done = {p.stem for p in (ATHLETES_DIR / out_dir).glob("*.json")}
        skipped = [q for q in qids if q in done]
        qids = [q for q in qids if q not in done]
    else:
        skipped = []

    entities = fetch_entities(qids)  # warms the per-QID cache in batches of 50
    fetch_labels([ref for qid in qids for ref in _referenced_ids(entities.get(qid, {}))])

    missing = [qid for qid in qids if qid not in entities]
    flagged = 0
    errors: dict[str, str] = {}
    with ThreadPoolExecutor(max_workers=MAX_IN_FLIGHT) as pool:
        futures = {pool.submit(fetch_athlete, qid, sports, out_dir, sport): qid for qid in qids if qid in entities}
        for future in as_completed(futures):
            qid = futures[future]
            try:
                athlete = future.result()
            except Exception as exc:  # noqa: BLE001 - reported, re-run fetches it
                errors[qid] = f"{type(exc).__name__}: {exc}"
                print(f"ERROR {qid}: {errors[qid]}", file=sys.stderr)
                continue
            if _review_flags(athlete, _sport_for(entities[qid], sports, force=sport)[1]):
                flagged += 1

    print(f"Total athletes: {len(qids) - len(missing) - len(errors)}")
    print(f"Flagged athletes: {flagged}")
    if skipped:
        print(f"Skipped (draft exists): {len(skipped)}")
    if missing:
        print("Missing on Wikidata: " + ", ".join(missing))
    if errors:
        print("Failed (re-run to retry): " + ", ".join(sorted(errors)))
    return {"fetched": len(qids) - len(missing) - len(errors), "flagged": flagged,
            "skipped": len(skipped), "missing": missing, "errors": errors}


def main(argv: list[str] | None = None) -> None:
    import argparse

    parser = argparse.ArgumentParser(description="Fetch athlete drafts from Wikidata, Wikipedia and Commons")
    parser.add_argument("--list", default="soccer.csv", help="CSV under content/lists/ (default soccer.csv)")
    parser.add_argument("--out-dir", help="directory under content/athletes/ (default: the athlete's sport)")
    parser.add_argument("--skip-existing", action="store_true",
                        help="leave athletes with a draft file in --out-dir alone (never overwrite drafted facts)")
    parser.add_argument("--sport", default=None,
                        help="sport id from index.json (default: derive from P641)")
    args = parser.parse_args(argv)
    if args.skip_existing and not args.out_dir:
        parser.error("--skip-existing needs --out-dir")
    result = pipeline(args.list, out_dir=args.out_dir, skip_existing=args.skip_existing, sport=args.sport)
    sys.exit(1 if result["errors"] else 0)


if __name__ == "__main__":
    main()
