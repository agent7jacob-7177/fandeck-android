"""Map a Wikidata entity to the Athlete shape of docs/DATA_FORMAT.md (section 7).

Pure functions, no network. The Kotlin `AthleteMapper` must give the same result for the
recorded fixtures; `shared/src/androidHostTest/resources/fixtures/expected/` holds this module's output.
"""
from __future__ import annotations

import re
import unicodedata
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
NON_SENIOR_NATIONAL = re.compile(r"\b(?:B|C|A2|youth|League XI)\b|\bA['’](?!\w)")
METRE, CENTIMETRE = "Q11573", "Q174728"


# Properties that list a history. Wikidata marks the current team as preferred, so taking only
# preferred statements here would drop the whole career.
HISTORY_PROPS = {"P54", "P166", "P413"}


def all_statements(entity: dict, prop: str) -> list[dict]:
    """Statements with a value and not deprecated, whatever their rank."""
    return [
        s
        for s in entity.get("claims", {}).get(prop, [])
        if s.get("rank") != "deprecated" and s.get("mainsnak", {}).get("snaktype") == "value"
    ]


def statements(entity: dict, prop: str) -> list[dict]:
    out = all_statements(entity, prop)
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


def _qualifier_dates(statement: dict, prop: str) -> list[str]:
    """Every readable date of a qualifier: one award statement often carries all the years it was won."""
    snaks = statement.get("qualifiers", {}).get(prop, [])
    dates = [partial_date(_value(s)) for s in snaks if s.get("snaktype") == "value"]
    return [d for d in dates if d]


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
        for statement in all_statements(entity, prop) if prop == "P19" else statements(entity, prop):
            item = _item_id(statement["mainsnak"])
            if item:
                seen.setdefault(item)
    return list(seen)


# Reserve sides (Barcelona B, Monaco II, Jong Ajax, Castilla), club youth sides and Olympic teams. Their
# numbers are not senior career numbers. Same rule as `SeniorTeams.kt` in the app.
NOT_SENIOR = re.compile(
    r" (B|C|II|III|2)$|^Jong |\bCastilla\b|\bBar(celona|ça) Atl[eè]tic$|\bReserves?\b|\bNext Gen$| Youth$"
    r"|\bOlympic\b.*\bteam$|\bU-?\d{2}s?$|^Bilbao Athletic$|^Sevilla Atl[eé]tico$|^Atl[eé]tico Madrileño$"
    r"|^Betis Deportivo|^Valencia( CF)? Mestalla$|^Celta Fortuna$|^Milan Futuro$|^RSCA Futures$|^Club NXT$| \(?NPL\)?$| (wo)?men's soccer$"  # the last one: US college teams
)

SENIOR_CLUBS = {"Willem II"}  # first teams whose name looks like a reserve side's


def is_senior_team(name: str) -> bool:
    """False for a reserve, club youth or Olympic team, whose matches no career total counts."""
    name = re.sub(r"^→\s*|\s*\(loan\)$", "", name.strip())  # how Wikipedia tables mark a loan
    return name in SENIOR_CLUBS or not NOT_SENIOR.search(name)


def team_kind(label: str) -> str:
    if YOUTH.search(label):
        return "youth"
    if NATIONAL.search(label):
        if NON_SENIOR_NATIONAL.search(label):
            return "youth"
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
    """One award per date of each `P166` statement, one undated award for a statement without dates."""
    awards: list[dict] = []
    for statement in statements(entity, "P166"):
        name = labels.get(_item_id(statement["mainsnak"]) or "")
        if not name:
            continue
        for year in _qualifier_dates(statement, "P585") or [None]:
            award = {"name": name, "year": year} if year else {"name": name}
            if award not in awards:
                awards.append(award)
    return drop_year_doubles(awards)


def drop_year_doubles(awards: list[dict]) -> list[dict]:
    """Leave out "2015" when the same award is also there as "2015-11": two statements for one win."""
    finer = {(a["name"], a["year"][:4]) for a in awards if len(a.get("year", "")) > 4}
    return [a for a in awards if len(a.get("year", "")) != 4 or (a["name"], a["year"]) not in finer]


# "Hospital Dr. Nélio Mendonça", not "L'Hospitalet de Llobregat".
BUILDING = re.compile(r"\b(hospital|clinic|clínica|clinique|klinik|maternity|infirmary)\b", re.IGNORECASE)


def birth_place(entity: dict, labels: dict[str, str]) -> str | None:
    """The label of `P19`; for a hospital, the town another statement names, when there is one."""
    preferred = _labels(entity, "P19", labels)
    if not preferred:
        return None
    if BUILDING.search(preferred[0]):
        for statement in all_statements(entity, "P19"):
            name = labels.get(_item_id(statement["mainsnak"]) or "")
            if name and not BUILDING.search(name):
                return name
    return preferred[0]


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
    place = birth_place(entity, labels)
    if place:
        athlete["birth_place"] = place
    athlete["countries"] = _labels(entity, "P1532", labels) or _labels(entity, "P27", labels)
    athlete["positions"] = normalise_positions(_labels(entity, "P413", labels), sport_id)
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
    credit = credit_from_artist(meta.get("Artist", {}).get("value"))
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


# ---------------------------------------------------------------------------
# Pack normalisation (DATA_FORMAT section 5, "Pack data rules"). Applied by build_pack.py to every
# athlete that goes into a pack; checked by validate.py. Live lookups (section 7) use the position
# and credit rules too; the app's port is `data/wikidata/DataRules.kt`, and both are tested against
# shared/src/androidHostTest/resources/fixtures/rules/data_rules.json.
# ---------------------------------------------------------------------------

# Position vocabulary per sport id. A sport without an entry keeps its Wikidata labels, minus numbers.
# Each value is the group the position belongs to (None for a group itself).
# Tennis has an empty vocabulary ({}) so normalise_positions always yields [].
POSITIONS: dict[str, dict[str, str | None]] = {
    "soccer": {
        "goalkeeper": None,
        "defender": None,
        "centre-back": "defender",
        "full-back": "defender",
        "wing-back": "defender",
        "sweeper": "defender",
        "midfielder": None,
        "defensive midfielder": "midfielder",
        "central midfielder": "midfielder",
        "attacking midfielder": "midfielder",
        "forward": None,
        "winger": "forward",
        "centre-forward": "forward",
        "striker": "forward",
    },
    "cricket": {
        "batter": None,
        "opening batter": "batter",
        "top-order batter": "batter",
        "middle-order batter": "batter",
        "lower-order batter": "batter",
        "bowler": None,
        "fast bowler": "bowler",
        "medium-pace bowler": "bowler",
        "spin bowler": "bowler",
        "all-rounder": None,
        "batting all-rounder": "all-rounder",
        "bowling all-rounder": "all-rounder",
        "wicket-keeper": None,
    },
    "basketball": {
        "guard": None,
        "point guard": "guard",
        "shooting guard": "guard",
        "forward": None,
        "small forward": "forward",
        "power forward": "forward",
        "center": None,
    },
    "tennis": {},
    "baseball": {
        "pitcher": None,
        "starting pitcher": "pitcher",
        "relief pitcher": "pitcher",
        "closer": "pitcher",
        "catcher": None,
        "infielder": None,
        "first baseman": "infielder",
        "second baseman": "infielder",
        "third baseman": "infielder",
        "shortstop": "infielder",
        "outfielder": None,
        "left fielder": "outfielder",
        "center fielder": "outfielder",
        "right fielder": "outfielder",
        "designated hitter": None,
        "two-way player": None,
    },
    "american_football": {
        "quarterback": None,
        "running back": None,
        "fullback": "running back",
        "wide receiver": None,
        "tight end": None,
        "offensive lineman": None,
        "offensive tackle": "offensive lineman",
        "offensive guard": "offensive lineman",
        "center": "offensive lineman",
        "defensive lineman": None,
        "defensive end": "defensive lineman",
        "defensive tackle": "defensive lineman",
        "linebacker": None,
        "inside linebacker": "linebacker",
        "outside linebacker": "linebacker",
        "defensive back": None,
        "cornerback": "defensive back",
        "safety": "defensive back",
        "kicker": None,
        "punter": None,
    },
}

# Wikidata and Wikipedia labels that name a vocabulary position in other words.
# Kept per sport because 'center' and 'forward' mean different things per sport.
POSITION_ALIASES: dict[str, dict[str, str]] = {
    "soccer": {
        "10": "attacking midfielder",  # Q23806, the number ten, used as a position for a playmaker
        "number 10": "attacking midfielder",
        "playmaker": "attacking midfielder",
        "center-back": "centre-back",
        "centre back": "centre-back",
        "center back": "centre-back",
        "central defender": "centre-back",
        "fullback": "full-back",
        "full back": "full-back",
        "wingback": "wing-back",
        "libero": "sweeper",
        "center forward": "centre-forward",
        "centre forward": "centre-forward",
        "center-forward": "centre-forward",
        "left winger": "winger",
        "right winger": "winger",
        "inverted winger": "winger",
        "left-back": "full-back",
        "right-back": "full-back",
        "left back": "full-back",
        "right back": "full-back",
        "attacker": "forward",
        "stopper": "centre-back",
    },
    "cricket": {
        "batsman": "batter",
        "batswoman": "batter",
        "opening batsman": "opening batter",
        "opening batswoman": "opening batter",
        "top-order batsman": "top-order batter",
        "top-order batswoman": "top-order batter",
        "top order batter": "top-order batter",
        "top order batsman": "top-order batter",
        "middle-order batsman": "middle-order batter",
        "middle-order batswoman": "middle-order batter",
        "middle order batter": "middle-order batter",
        "middle order batsman": "middle-order batter",
        "lower-order batsman": "lower-order batter",
        "lower-order batswoman": "lower-order batter",
        "lower order batter": "lower-order batter",
        "lower order batsman": "lower-order batter",
        "wicketkeeper": "wicket-keeper",
        "wicket keeper": "wicket-keeper",
        "wicket-keeper-batter": "wicket-keeper",
        "wicket-keeper batter": "wicket-keeper",
        "wicketkeeper-batter": "wicket-keeper",
        "wicketkeeper batter": "wicket-keeper",
        "wicket-keeper-batsman": "wicket-keeper",
        "wicket-keeper batsman": "wicket-keeper",
        "wicketkeeper-batsman": "wicket-keeper",
        "wicketkeeper batsman": "wicket-keeper",
        "wicket-keeper-batswoman": "wicket-keeper",
        "wicketkeeper-batswoman": "wicket-keeper",
        "allrounder": "all-rounder",
        "all rounder": "all-rounder",
        "batting allrounder": "batting all-rounder",
        "batting all rounder": "batting all-rounder",
        "bowling allrounder": "bowling all-rounder",
        "bowling all rounder": "bowling all-rounder",
        "pace bowler": "fast bowler",
        "medium bowler": "medium-pace bowler",
        "medium pace bowler": "medium-pace bowler",
        "spinner": "spin bowler",
        "off-spin bowler": "spin bowler",
        "leg-spin bowler": "spin bowler",
    },
    "basketball": {
        "centre": "center",
        "basketball center": "center",
        "basketball centre": "center",
        "point-guard": "point guard",
        "shooting-guard": "shooting guard",
        "small-forward": "small forward",
        "power-forward": "power forward",
        "combo guard": "guard",
    },
    "baseball": {
        "centre fielder": "center fielder",
        "centre-fielder": "center fielder",
        "center-fielder": "center fielder",
        "left-fielder": "left fielder",
        "right-fielder": "right fielder",
        "first-baseman": "first baseman",
        "second-baseman": "second baseman",
        "third-baseman": "third baseman",
        "short stop": "shortstop",
        "short-stop": "shortstop",
        "starting-pitcher": "starting pitcher",
        "starter": "starting pitcher",
        "relief-pitcher": "relief pitcher",
        "reliever": "relief pitcher",
        "closing pitcher": "closer",
        "designated-hitter": "designated hitter",
        "dh": "designated hitter",
        "two way player": "two-way player",
        "corner infielder": "infielder",
        "middle infielder": "infielder",
        "corner outfielder": "outfielder",
    },
    "american_football": {
        "centre": "center",
        "quarter-back": "quarterback",
        "quarter back": "quarterback",
        "running-back": "running back",
        "halfback": "running back",
        "half-back": "running back",
        "half back": "running back",
        "tailback": "running back",
        "full-back": "fullback",
        "full back": "fullback",
        "wide-receiver": "wide receiver",
        "tight-end": "tight end",
        "offensive-lineman": "offensive lineman",
        "offensive line": "offensive lineman",
        "offensive-tackle": "offensive tackle",
        "left tackle": "offensive tackle",
        "right tackle": "offensive tackle",
        "offensive-guard": "offensive guard",
        "left guard": "offensive guard",
        "right guard": "offensive guard",
        "guard": "offensive guard",
        "defensive-lineman": "defensive lineman",
        "defensive line": "defensive lineman",
        "defensive-end": "defensive end",
        "defensive-tackle": "defensive tackle",
        "nose tackle": "defensive tackle",
        "nose guard": "defensive tackle",
        "line-backer": "linebacker",
        "inside-linebacker": "inside linebacker",
        "middle linebacker": "inside linebacker",
        "outside-linebacker": "outside linebacker",
        "strongside linebacker": "outside linebacker",
        "strong-side linebacker": "outside linebacker",
        "weakside linebacker": "outside linebacker",
        "weak-side linebacker": "outside linebacker",
        "defensive-back": "defensive back",
        "corner-back": "cornerback",
        "corner back": "cornerback",
        "free safety": "safety",
        "strong safety": "safety",
        "placekicker": "kicker",
        "place-kicker": "kicker",
        "place kicker": "kicker",
    },
}

# Archaic positions (the 2-3-5 era) and the modern position used only when no modern one is listed.
ARCHAIC_POSITIONS: dict[str, dict[str, str]] = {
    "soccer": {
        "wing half": "midfielder",  # Q8025128, a subclass of midfielder on Wikidata
        "centerhalf": "midfielder",  # Q1109563, the 2-3-5 centre half (de: Mittelläufer), a half-back
        "half-back": "midfielder",
        "inside forward": "forward",
        "outside forward": "winger",
    },
}

NUMBER = re.compile(r"^\d+$")


def normalise_positions(positions: list[str], sport: str) -> list[str]:
    """Positions in the sport's vocabulary, most specific first.

    1. Aliases map to their vocabulary position ("10" -> "attacking midfielder").
    2. Archaic positions are dropped when a modern one is listed, else replaced by their modern position.
    3. Bare numbers are dropped; for sports in POSITIONS other than soccer, unknown labels are also
       dropped (tennis has an empty vocabulary and always yields []).
    4. Duplicates are dropped; a position is moved just before its group ("sweeper" before "defender").
       Otherwise the Wikidata order is kept.
    """
    aliases = POSITION_ALIASES.get(sport, {})
    archaic = ARCHAIC_POSITIONS.get(sport, {})
    groups = POSITIONS.get(sport)
    drop_unknown = groups is not None and sport != "soccer"
    vocab = groups or {}
    modern: list[str] = []
    fallback: list[str] = []
    for label in positions:
        key = " ".join(label.split()).lower()
        key = aliases.get(key, key)
        if key in archaic:
            fallback.append(archaic[key])
        elif drop_unknown:
            if key in vocab:
                modern.append(key)
        elif not NUMBER.match(key):
            modern.append(key)
    chosen = list(dict.fromkeys(modern or fallback))
    out: list[str] = []
    for position in chosen:
        if position in out:
            continue
        out += [c for c in chosen if vocab.get(c) == position and c not in out]
        out.append(position)
    return out


# Words that only say "club" or "football" in a club's name; removed to find the club's stem.
CLUB_WORDS = {
    "fc", "cf", "afc", "sc", "ac", "il", "if", "ik", "fk", "bk", "sk",
    "club", "clube", "football", "fotball", "fotboll", "fussball", "futbol", "futebol", "calcio",
}


def club_stem(name: str) -> str:
    """Lower-case name without accents, dots and CLUB_WORDS: "Kolbotn Fotball" and "Kolbotn IL" -> "kolbotn"."""
    plain = unicodedata.normalize("NFKD", name).encode("ascii", "ignore").decode().lower().replace(".", "")
    words = re.split(r"[^a-z0-9]+", plain)
    return " ".join(w for w in words if w and w not in CLUB_WORDS)


def _years(spell: dict) -> tuple[int, int] | None:
    start, end = spell.get("start"), spell.get("end")
    if not start and not end:
        return None
    first = int((start or end)[:4])
    last = int(end[:4]) if end else (9999 if start else first)
    return first, last


def spells_touch(a: dict, b: dict) -> bool:
    """True when the spells share a year (an end year equal to a start year counts), or either is undated."""
    ya, yb = _years(a), _years(b)
    if ya is None or yb is None:
        return True
    return ya[0] <= yb[1] and yb[0] <= ya[1]


def same_club(a: dict, b: dict) -> bool:
    """Two club spells at different Wikidata items that are one club: same stem and the spells touch."""
    return (
        a.get("kind") == "club"
        and b.get("kind") == "club"
        and a.get("team_id") != b.get("team_id")
        and club_stem(a.get("team_name", "")) == club_stem(b.get("team_name", ""))
        and spells_touch(a, b)
    )


def _merge_spells(a: dict, b: dict) -> dict:
    """One spell from two: the dated, earlier-starting spell (then the one with more appearances) keeps
    its team, kind and loan; dates span both; each stat takes the larger value, never the sum, because
    the two items usually describe the same seasons."""
    def rank(s: dict) -> tuple:
        return (_years(s) is None, date_key(s.get("start")), -(s.get("stats") or {}).get("appearances", 0))

    keep, other = sorted((a, b), key=rank)
    merged = dict(keep)
    dated = [s for s in (a, b) if _years(s) is not None]
    starts = [s["start"] for s in dated if s.get("start")]
    if starts:
        merged["start"] = min(starts, key=date_key)
    if any(s.get("start") and not s.get("end") for s in dated):
        merged.pop("end", None)
    else:
        ends = [s["end"] for s in dated if s.get("end")]
        if ends:
            merged["end"] = max(ends, key=date_key)
    stats = dict(keep.get("stats") or {})
    for key, value in (other.get("stats") or {}).items():
        stats[key] = max(stats.get(key, value), value)
    merged["stats"] = stats
    return merged


def merge_same_club(teams: list[dict]) -> list[dict]:
    """Merge every pair of spells for which `same_club` holds, then sort by start, undated last."""
    out = [dict(t) for t in teams]
    merged = True
    while merged:
        merged = False
        for i, a in enumerate(out):
            j = next((j for j in range(i + 1, len(out)) if same_club(a, out[j])), None)
            if j is not None:
                out[i] = _merge_spells(a, out[j])
                del out[j]
                merged = True
                break
    return sorted(out, key=lambda t: date_key(t.get("start")))


HIDDEN = re.compile(r"<(\w+)\b[^>]*\bstyle=\"[^\"]*display:\s*none[^\"]*\"[^>]*>.*?</\1>", re.IGNORECASE | re.DOTALL)
REPEAT = re.compile(r"(.{3,}?)(?:\s*\1)+")
UNKNOWN_AUTHOR = "Unknown author"
# Commons page furniture left in some Artist values: a leading "File:Name.jpg:" and an "Author:" with no name.
FILE_PREFIX = re.compile(r"^(?:File:.+?\.(?:jpe?g|png|gif|tiff?|svg|webp):\s*)+", re.IGNORECASE)
EMPTY_AUTHOR = re.compile(r"(?:(?:^|\s+)Author:)+$", re.IGNORECASE)


def clean_credit(credit: str | None) -> str | None:
    """Plain-text credit: hidden elements and tags removed, whitespace collapsed, a leading file name and a
    trailing empty "Author:" removed, a text repeated back to back kept once ("Unknown authorUnknown author" -> "Unknown author"). None when nothing is left."""
    text = " ".join(TAG.sub("", HIDDEN.sub("", credit or "")).split())
    text = EMPTY_AUTHOR.sub("", FILE_PREFIX.sub("", text)).strip()
    match = REPEAT.fullmatch(text)
    if match:
        text = match.group(1).strip()
    return text or None


def credit_from_artist(artist: str | None) -> str | None:
    """The credit for a Commons `Artist` value: None when there is none (the photo is then not used),
    "Unknown author" when there is one but nothing readable is left of it."""
    if not (artist or "").strip():
        return None
    return clean_credit(artist) or UNKNOWN_AUTHOR


# Commons serves thumbnails only at standard widths and answers 400 to others, 640 included
# (checked 2026-12-04). For iiurlwidth=640 it returns the 960 step, or the original when the file is narrower.
THUMB_WIDTH = 960
THUMB_URL = re.compile(r"^https://(upload|thumb)\.wikimedia\.org/wikipedia/commons/thumb/\w/\w\w/[^/?]+/(\d+)px-[^/?]+$")
ORIGINAL_URL = re.compile(r"^https://upload\.wikimedia\.org/wikipedia/commons/\w/\w\w/[^/?]+$")


def photo_url_problem(url: str) -> str | None:
    """Why a pack photo URL is not the thumbnail Commons serves for a 640 request, or None when it is."""
    thumb = THUMB_URL.match(url)
    if thumb:
        width = int(thumb.group(2))
        return None if width == THUMB_WIDTH else f"thumbnail width {width}px is not the {THUMB_WIDTH}px step"
    if ORIGINAL_URL.match(url):
        return None
    return "not a Commons upload URL without a query string"


def normalise_for_pack(athlete: dict) -> dict:
    """A copy of the athlete with positions, club spells and photo credit normalised for a pack."""
    out = dict(athlete)
    out["positions"] = normalise_positions(athlete.get("positions") or [], athlete.get("sport", ""))
    out["teams"] = merge_same_club(athlete.get("teams") or [])
    photo = athlete.get("photo")
    if photo:
        photo = dict(photo)
        photo["url"] = photo["url"].split("?", 1)[0]
        photo["credit"] = clean_credit(photo.get("credit")) or UNKNOWN_AUTHOR
        out["photo"] = photo
    return out
