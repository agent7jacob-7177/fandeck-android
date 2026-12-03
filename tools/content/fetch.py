#!/usr/bin/env python3
"""Fetch Wikidata entities, labels, imageinfo, and Wikipedia summaries for athletes.

Writes content/athletes/<sport>/<qid>.json with reviewed=false and review={...}.
Caches raw API responses under content/.cache/ (git-ignored).
"""
from __future__ import annotations

import csv
import json
import re
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

# ---------------------------------------------------------------------------
# Constants
# ---------------------------------------------------------------------------

UA = "FanDeckContentTools/0.1 (https://github.com/agent7jacob-7177/fandeck-android)"
WD = "https://www.wikidata.org/w/api.php"
COMMONS = "https://commons.wikimedia.org/w/api.php"
WIKIPEDIA = "https://en.wikipedia.org/api/rest_v1/page/summary/"
MAX_IN_FLIGHT = 3

BASE = Path(__file__).resolve().parents[2]
CACHE_DIR = BASE / "content" / ".cache"
ATHLETES_DIR = BASE / "content" / "athletes"
LISTS_DIR = BASE / "content" / "lists"

semaphore = None  # lazily initialised in main()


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
    """GET with retry logic and a semaphore for concurrency control."""
    global semaphore
    if semaphore is None:
        semaphore = threading.Semaphore(MAX_IN_FLIGHT)

    while True:
        with semaphore:
            req = urllib.request.Request(
                _url(url, params), headers={"User-Agent": UA}
            )
            try:
                with urllib.request.urlopen(req, timeout=120) as resp:
                    body = resp.read().decode("utf-8")
            except urllib.error.HTTPError as exc:
                if exc.code in (429, 503):
                    wait = float(exc.headers.get("Retry-After", 5))
                    time.sleep(wait)
                    continue
                raise
            return body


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


def fetch_entity(qid: str) -> dict:
    """Fetch a single Wikidata entity; cache raw response."""
    cached = _cache_get("wikidata", f"entity_{qid}")
    if cached:
        return json.loads(cached)
    body = _get(WD, {
        "action": "wbgetentities",
        "ids": qid,
        "props": "labels|descriptions|claims|sitelinks",
        "languages": "en",
        "sitefilter": "enwiki",
        "format": "json",
    })
    _cache_put("wikidata", f"entity_{qid}", body)
    return json.loads(body)


def fetch_entities_batch(qids: list[str]) -> dict:
    """Fetch up to 50 entities in one call."""
    if not qids:
        return {}
    cached = _cache_get("wikidata", f"entities_batch")
    if cached:
        return json.loads(cached)
    body = _get(WD, {
        "action": "wbgetentities",
        "ids": "|".join(qids),
        "props": "labels|descriptions|claims|sitelinks",
        "languages": "en",
        "sitefilter": "enwiki",
        "format": "json",
    })
    _cache_put("wikidata", "entities_batch", body)
    return json.loads(body)


def fetch_labels_batch(qids: list[str]) -> dict[str, str]:
    """Fetch English labels for up to 50 QIDs; return {qid: label}."""
    if not qids:
        return {}
    # Build a unique cache key for this set of QIDs
    key = "labels_" + "_".join(sorted(qids))
    cached = _cache_get("wikidata", key)
    if cached:
        data = json.loads(cached)
        return {
            k: v["labels"]["en"]["value"]
            for k, v in data["entities"].items()
            if "en" in v.get("labels", {})
        }
    body = _get(WD, {
        "action": "wbgetentities",
        "ids": "|".join(qids),
        "props": "labels",
        "languages": "en",
        "format": "json",
    })
    _cache_put("wikidata", key, body)
    data = json.loads(body)
    return {
        k: v["labels"]["en"]["value"]
        for k, v in data["entities"].items()
        if "en" in v.get("labels", {})
    }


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
    """Fetch the plain-text Wikipedia article (extracttext API)."""
    encoded = urllib.parse.quote(title.replace(" ", "_"), safe="")
    url = (
        "https://en.wikipedia.org/w/api.php?action=query&"
        "prop=revisions&rvprop=content&rvslots=main&"
        "format=json&titles=" + encoded
    )
    body = _get(url)
    data = json.loads(body)
    pages = data.get("query", {}).get("pages", {})
    for page in pages.values():
        revs = page.get("revisions", [])
        if revs:
            return revs[0].get("*", "")
    return ""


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
LABEL_PROPS = ("P19", "P27", "P1532", "P413", "P54", "P166")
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


def _awards(entity: dict, labels: dict[str, str]) -> list[dict]:
    awards = []
    for statement in statements(entity, "P166"):
        name = labels.get(_item_id(statement["mainsnak"]) or "")
        if not name:
            continue
        award = {"name": name}
        year = _qualifier_date(statement, "P585")
        if year:
            award["year"] = year
        if award not in awards:
            awards.append(award)
    return awards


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
) -> dict:
    sport_id, sport = _sport_for(entity, sports)
    athlete: dict = {
        "id": entity["id"],
        "name": entity.get("labels", {}).get("en", {}).get("value", entity["id"]),
        "sport": sport_id,
        "reviewed": False,
    }
    description = entity.get("descriptions", {}).get("en", {}).get("value")
    if description:
        athlete["description"] = description
    for key, prop in (("birth_date", "P569"), ("death_date", "P570")):
        found = statements(entity, prop)
        date = partial_date(_value(found[0]["mainsnak"])) if found else None
        if date:
            athlete[key] = date
    places = _labels(entity, "P19", labels)
    if places:
        athlete["birth_place"] = places[0]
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
    athlete["teams"] = _teams(entity, labels, sport)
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


def _sport_for(entity: dict, sports: list[dict]) -> tuple[str, dict | None]:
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
    credit = " ".join(
        TAG.sub("", meta.get("Artist", {}).get("value") or "").split()
    )
    page_url = info.get("descriptionurl")
    url = info.get("thumburl") or info.get("url")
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


def fetch_athlete(qid: str, sports: list[dict]) -> dict:
    """Fetch a single athlete, map, review, write, and cache article."""
    entity = fetch_entity(qid)
    refs = _referenced_ids(entity)
    labels = fetch_labels_batch(refs)
    title = entity.get("sitelinks", {}).get("enwiki", {}).get("title")
    summary = fetch_summary(title) if title else None
    intro = intro_from_summary(summary) if summary else None
    photo = None
    for st in statements(entity, "P18"):
        fname = _value(st["mainsnak"])
        if fname:
            info = fetch_imageinfo(fname)
            pages = info.get("query", {}).get("pages", {})
            for page in pages.values():
                images = page.get("imageinfo") or []
                if images:
                    photo = photo_from_imageinfo(images[0])
                    break
            if photo:
                break
    athlete = map_athlete(entity, labels, sports, intro=intro, photo=photo)
    flags = _review_flags(athlete, sports[0] if sports else None)
    write_athlete(athlete, flags, athlete["sport"], qid)
    # Cache the Wikipedia article text
    if title:
        article_text = fetch_article_text(title)
        articles_dir = CACHE_DIR / "articles"
        articles_dir.mkdir(parents=True, exist_ok=True)
        (articles_dir / f"{qid}.txt").write_text(
            article_text, encoding="utf-8"
        )
    return athlete


def _referenced_ids(entity: dict) -> list[str]:
    seen: dict[str, None] = {}
    for prop in LABEL_PROPS:
        for statement in statements(entity, prop):
            item = _item_id(statement["mainsnak"])
            if item:
                seen.setdefault(item)
    return list(seen)


def pipeline(sport_csv: str = "soccer.csv") -> None:
    """Run the full fetch pipeline for one sport CSV."""
    semaphore = threading.Semaphore(MAX_IN_FLIGHT)

    index = json.loads((BASE / "content/v1/index.json").read_text())
    sports = index["sports"]

    rows = []
    with open(LISTS_DIR / sport_csv, newline="", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            rows.append(row)

    qids = [r["qid"] for r in rows]

    # Fetch all entities
    entities: dict[str, dict] = {}
    for start in range(0, len(qids), 50):
        batch = qids[start : start + 50]
        data = fetch_entities_batch(batch)
        entities.update(data.get("entities", {}))

    # Fetch all Wikipedia summaries
    titles = [
        e.get("sitelinks", {}).get("enwiki", {}).get("title")
        for e in entities.values()
        if e.get("sitelinks", {}).get("enwiki")
    ]
    for title in titles:
        fetch_summary(title)

    # Fetch image info for entities that have P18
    for qid, entity in entities.items():
        for st in statements(entity, "P18"):
            fname = _value(st["mainsnak"])
            if fname:
                fetch_imageinfo(fname)
                break

    # Fetch all referenced labels
    all_refs: dict[str, None] = {}
    for entity in entities.values():
        for prop in LABEL_PROPS:
            for st in statements(entity, prop):
                item = _item_id(st["mainsnak"])
                if item:
                    all_refs.setdefault(item)
    if all_refs:
        for start in range(0, len(all_refs), 50):
            batch = list(all_refs.keys())[start : start + 50]
            fetch_labels_batch(batch)

    # Process each row
    flagged = 0
    for row in rows:
        qid = row["qid"]
        entity = entities.get(qid, {})
        refs = _referenced_ids(entity)
        labels = {
            k: v["labels"]["en"]["value"]
            for k, v in fetch_entities_batch(refs).get("entities", {}).items()
            if "en" in v.get("labels", {})
        }
        title = entity.get("sitelinks", {}).get("enwiki", {}).get("title")
        summary = fetch_summary(title) if title else None
        intro = intro_from_summary(summary) if summary else None
        photo = None
        for st in statements(entity, "P18"):
            fname = _value(st["mainsnak"])
            if fname:
                info = fetch_imageinfo(fname)
                pages = info.get("query", {}).get("pages", {})
                for page in pages.values():
                    images = page.get("imageinfo") or []
                    if images:
                        photo = photo_from_imageinfo(images[0])
                        break
                if photo:
                    break
        athlete = map_athlete(entity, labels, sports, intro=intro, photo=photo)
        flags = _review_flags(athlete, sports[0] if sports else None)
        write_athlete(athlete, flags, athlete["sport"], qid)
        if title:
            article_text = fetch_article_text(title)
            articles_dir = CACHE_DIR / "articles"
            articles_dir.mkdir(parents=True, exist_ok=True)
            (articles_dir / f"{qid}.txt").write_text(article_text, encoding="utf-8")
        if flags:
            flagged += 1

    print(f"Total athletes: {len(rows)}")
    print(f"Flagged athletes: {flagged}")


if __name__ == "__main__":
    pipeline()
