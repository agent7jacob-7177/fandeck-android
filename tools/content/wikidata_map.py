"""Map a Wikidata entity to the Athlete shape of docs/DATA_FORMAT.md (section 7).

Pure functions, no network. The Kotlin `AthleteMapper` must give the same result for the
recorded fixtures; `app/src/test/resources/fixtures/expected/` holds this module's output.
"""
from __future__ import annotations

import re
from urllib.parse import quote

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
METRE, CENTIMETRE = "Q11573", "Q174728"


# Properties that list a history. Wikidata marks the current team as preferred, so taking only
# preferred statements here would drop the whole career.
HISTORY_PROPS = {"P54", "P166", "P413"}


def statements(entity: dict, prop: str) -> list[dict]:
    """Statements with a value, deprecated rank dropped.

    For history properties all of them; for every other property only the preferred ones when any exist.
    """
    out = [
        s
        for s in entity.get("claims", {}).get(prop, [])
        if s.get("rank") != "deprecated" and s.get("mainsnak", {}).get("snaktype") == "value"
    ]
    if prop in HISTORY_PROPS:
        return out
    preferred = [s for s in out if s.get("rank") == "preferred"]
    return preferred or out


def _value(snak: dict):
    return snak.get("datavalue", {}).get("value")


def _item_id(snak: dict) -> str | None:
    value = _value(snak)
    return value.get("id") if isinstance(value, dict) else None


def partial_date(value: dict | None) -> str | None:
    """Wikidata time value to "YYYY", "YYYY-MM" or "YYYY-MM-DD"; None below year precision or BCE."""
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
    """Sort key: undated last; a year-only date before a fuller date in the same year."""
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


def referenced_ids(entity: dict) -> list[str]:
    """Ids whose English labels the mapper needs, in first-seen order."""
    seen: dict[str, None] = {}
    for prop in LABEL_PROPS:
        for statement in statements(entity, prop):
            item = _item_id(statement["mainsnak"])
            if item:
                seen.setdefault(item)
    return list(seen)


def team_kind(label: str) -> str:
    if YOUTH.search(label):
        return "youth"
    if NATIONAL.search(label):
        return "national"
    return "club"


def sport_for(entity: dict, sports: list[dict]) -> tuple[str, dict | None]:
    ids = [_item_id(s["mainsnak"]) for s in statements(entity, "P641")]
    for item in ids:
        for sport in sports:
            if item in sport.get("wikidata_sport_qids", []):
                return sport["id"], sport
    return "other", None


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
        links["wikipedia"] = "https://en.wikipedia.org/wiki/" + quote(title.replace(" ", "_"), safe="_(),.'-:")
    for key, prop in LINK_PROPS.items():
        for statement in statements(entity, prop):
            value = _value(statement["mainsnak"])
            if isinstance(value, str) and value:
                links[key] = value
                break
    return links


def map_athlete(
    entity: dict,
    labels: dict[str, str],
    sports: list[dict],
    intro: dict | None = None,
    photo: dict | None = None,
) -> dict:
    """Entity plus the labels of `referenced_ids(entity)` to an unreviewed Athlete dict.

    Optional values that are missing are left out. A referenced item with no English label is skipped.
    """
    sport_id, sport = sport_for(entity, sports)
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
    athlete["countries"] = _labels(entity, "P1532", labels) or _labels(entity, "P27", labels)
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


ALLOWED_LICENCE = re.compile(r"^(CC BY(-SA)? \d(\.\d)?( [a-z-]+)?|CC0( \d\.\d)?|Public domain|PD.*)$", re.IGNORECASE)
TAG = re.compile(r"<[^>]+>")


def photo_from_imageinfo(info: dict | None) -> dict | None:
    """Commons `imageinfo` (with `extmetadata` and a thumb URL) to Photo, or None when not usable."""
    if not info:
        return None
    meta = info.get("extmetadata", {})
    licence = (meta.get("LicenseShortName", {}).get("value") or "").strip()
    credit = " ".join(TAG.sub("", meta.get("Artist", {}).get("value") or "").split())
    page_url = info.get("descriptionurl")
    url = info.get("thumburl") or info.get("url")
    if not (licence and credit and page_url and url) or not ALLOWED_LICENCE.match(licence):
        return None
    photo = {"url": url, "page_url": page_url, "credit": credit, "licence": licence}
    licence_url = meta.get("LicenseUrl", {}).get("value")
    if licence_url:
        photo["licence_url"] = licence_url
    return photo


def intro_from_summary(summary: dict | None) -> dict | None:
    """Wikipedia REST summary to Text, or None."""
    if not summary or not summary.get("extract"):
        return None
    url = summary.get("content_urls", {}).get("desktop", {}).get("page")
    if not url:
        return None
    return {"text": summary["extract"], "source_url": url, "licence": "CC BY-SA 4.0"}
