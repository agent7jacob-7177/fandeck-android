#!/usr/bin/env python3
"""Build and check the daily quiz questions (docs/QUIZ.md).

    python3 tools/content/quiz.py build [--today YYYY-MM-DD]   # content/quiz/<sport>.json and the report
    python3 tools/content/quiz.py check [--strict]             # which questions the packs no longer support

`build` reads the featured packs of content/v1 (it never writes there) and the reviewed lists of
content/quiz/lists/. `check` only reports: the daily numbers change the packs, and an outdated question is
passed over by the app, so it exits 0 unless --strict is given or a quiz file cannot be used at all.
"""
from __future__ import annotations

import argparse
import datetime
import hashlib
import json
import re
import sys
import unicodedata
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import career_stats as cs  # noqa: E402
import refresh_totals as rt  # noqa: E402
from wikidata_map import is_senior_team  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
V1_DIR = ROOT / "content" / "v1"
QUIZ_DIR = ROOT / "content" / "quiz"
SENIOR_LIST = QUIZ_DIR / "lists" / "soccer_senior.json"
REPORT = ROOT / "content" / "review" / "quiz_report.md"
SPORTS = ("soccer", "cricket", "basketball", "baseball", "american_football")
SCHEMA_VERSION = 1
OPEN = 9999  # the end year of a spell that has not ended
CLUB_KEYS = ("club", "senior", "same_as", "names", "guest")  # what the app reads (QUIZ.md section 1)
BANNED = re.compile(
    r"[$€£¥]|\b(million|billion|salary|earnings|contract worth|fee|wife|husband|married|divorce|children|"
    r"god|church|religio\w*|muslim|christian|hindu|injur\w*|surgery|died|death|arrest\w*|ban(ned)?|suspended|"
    r"scandal|lost|worst)\b",
    re.IGNORECASE,
)
# Names that mark a school or college side. `check` reports such a team when the lists do not know it yet.
COLLEGE = re.compile(
    r"\b(men's|women's) (basketball|soccer)$|(?<!Rugby) (baseball|football)$|High School|"
    r"(Crimson Tide|Wildcats|Bulldogs|Tigers|Bears|Cougars) (basketball|baseball|football)$"
)
NATIONAL_TEAM = re.compile(r"\bnational\b", re.IGNORECASE)
INFOBOX_YEARS = re.compile(r"^(\d{4})(?:\s*[–-]\s*(\d{4}|present)?)?$", re.IGNORECASE)


def _load(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


def pack_path(v1: Path, sport: str) -> Path:
    return v1 / sport / ("pack.json" if sport == "soccer" else "stars.json")


def load_lists(directory: Path = QUIZ_DIR / "lists") -> dict:
    return {name: _load(directory / f"{name}.json") for name in ("awards", "clubs", "sides", "dropped", "reveals")}


def fold(text: str) -> str:
    """Without case and accents, for "is the answer written here"."""
    plain = unicodedata.normalize("NFKD", text)
    return "".join(c for c in plain if not unicodedata.combining(c)).casefold()


def contains_name(text: str, name: str) -> bool:
    return re.search(rf"(?<!\w){re.escape(fold(name))}(?!\w)", fold(text)) is not None


def _pick(seed: str, items: list, count: int) -> list:
    """`count` items in an order that depends only on the question and the item: the same on every run."""
    return sorted(items, key=lambda item: hashlib.sha256(f"{seed}|{item}".encode()).hexdigest())[:count]


def _year(value) -> int | None:
    match = re.match(r"\d{4}", value or "")
    return int(match.group()) if match else None


class Clubs:
    """The reviewed club list of one sport."""

    def __init__(self, entries: list[dict]):
        self.by_id = {entry["club"]: entry for entry in entries}

    def canonical(self, club: str) -> str:
        return self.by_id.get(club, {}).get("same_as", club)

    def senior(self, team: dict) -> bool:
        return self.by_id.get(team["team_id"], {}).get("senior", True) and is_senior_team(team["team_name"])

    def plays_together(self, club: str) -> bool:
        return self.by_id.get(club, {}).get("guest", True)

    def name(self, club: str, year: int, card_name: str) -> str:
        """The name as it was then, looked up by the id before same_as (QUIZ.md section 1)."""
        for entry in self.by_id.get(club, {}).get("names", []):
            if "until" not in entry or year <= entry["until"]:
                return entry["name"]
        return card_name

    def every_name(self, club: str) -> list[str]:
        return [entry["name"] for entry in self.by_id.get(club, {}).get("names", [])]


def entries(athlete: dict, clubs: Clubs) -> list[dict]:
    """QUIZ.md 2.1 steps 1 and 2: the dated first-team club spells, by start, before joining."""
    out = []
    for team in athlete.get("teams", []):
        if team.get("kind") != "club" or not team.get("start") or not clubs.senior(team):
            continue
        out.append({
            "club": clubs.canonical(team["team_id"]),
            "raw": team["team_id"],
            "start": team["start"],
            "from": _year(team["start"]),
            "to": _year(team.get("end")) or OPEN,
            "loan": bool(team.get("loan")),
            "card_name": team["team_name"],
        })
    return sorted(out, key=lambda e: e["start"])  # stable: equal starts keep the card's order


def moves(athlete: dict, clubs: Clubs) -> list[dict]:
    """QUIZ.md 2.1: the career list, as rows of {year, club, name, to}."""
    spells = entries(athlete, clubs)
    rows: list[dict] = []
    for spell in spells:
        other_that_year = any(o["club"] != spell["club"] and o["from"] == spell["from"] for o in spells)
        if rows and rows[-1]["club"] == spell["club"] and not other_that_year:
            rows[-1]["to"] = max(rows[-1]["to"], spell["to"])
            continue
        rows.append({
            "year": spell["from"],
            "club": spell["club"],
            "name": clubs.name(spell["raw"], spell["from"], spell["card_name"]),
            "to": spell["to"],
        })
    return rows


def club_spans(athlete: dict, clubs: Clubs) -> dict[str, list[tuple[int, int]]]:
    """QUIZ.md 2.5 steps 1 to 3: the years the player was really at each club."""
    spells = entries(athlete, clubs)
    loans = [s for s in spells if s["loan"]]
    spans: dict[str, list[tuple[int, int]]] = {}
    for spell in spells:
        pieces = [(spell["from"], spell["to"])]
        for loan in loans:
            if loan["club"] == spell["club"]:
                continue
            cut = []
            for start, end in pieces:
                if loan["to"] <= start or loan["from"] >= end:
                    cut.append((start, end))
                    continue
                if start < loan["from"]:
                    cut.append((start, loan["from"]))
                if loan["to"] < end:
                    cut.append((loan["to"], end))
            pieces = cut
        spans.setdefault(spell["club"], []).extend(pieces)
    out = {}
    for club, pieces in spans.items():
        joined: list[tuple[int, int]] = []
        for start, end in sorted(pieces):
            if joined and start <= joined[-1][1]:
                joined[-1] = (joined[-1][0], max(joined[-1][1], end))
            else:
                joined.append((start, end))
        joined = [(start, end) for start, end in joined if end > start]
        if joined:
            out[club] = joined
    return out


def together(a: dict, b: dict, clubs: Clubs) -> dict[str, list[tuple[int, int]]]:
    """{club: [(from, to)]} where the two were teammates (QUIZ.md 2.5); `to` is OPEN while both are there."""
    spans_a, spans_b = club_spans(a, clubs), club_spans(b, clubs)
    out = {}
    for club in sorted(spans_a.keys() & spans_b.keys()):
        if not clubs.plays_together(club):
            continue
        shared = sorted(
            (max(s1, s2), min(e1, e2))
            for s1, e1 in spans_a[club]
            for s2, e2 in spans_b[club]
            if max(s1, s2) < min(e1, e2)
        )
        if shared:
            out[club] = shared
    return out


def all_clubs(athlete: dict, clubs: Clubs) -> set[str]:
    """Every team the player ever had, of any kind, dated or not."""
    return {clubs.canonical(t["team_id"]) for t in athlete.get("teams", [])}


def all_club_names(athlete: dict, clubs: Clubs) -> set[str]:
    """Every name those teams go by, so that a namesake with another id is never a wrong choice."""
    names = set()
    for team in athlete.get("teams", []):
        names.add(fold(team["team_name"]))
        names.update(fold(n) for n in clubs.every_name(team["team_id"]))
    return names


def award_years(athlete: dict, names: list[str]) -> list[int | None]:
    return [_year(a.get("year")) for a in athlete.get("awards", []) if a.get("name") in names]


class Sport:
    def __init__(self, sport: str, pack: dict, lists: dict, today: datetime.date):
        self.sport, self.pack, self.today = sport, pack, today
        self.players = {a["id"]: a for a in pack["athletes"]}
        self.clubs = Clubs(lists["clubs"].get(sport, []))
        self.awards = lists["awards"].get(sport, [])
        self.sides = lists["sides"].get(sport, {})
        self.dropped_ids = lists["dropped"].get("questions", {})
        self.reveals = lists["reveals"].get("reveals", {})
        self.dropped: list[tuple[str, str]] = []  # (question or candidate, reason)
        self.flags: dict[str, list[str]] = {}
        self._award_count = 0

    def drop(self, candidate: str, reason: str) -> None:
        self.dropped.append((candidate, reason))

    def flag(self, qid: str, reason: str) -> None:
        self.flags.setdefault(qid, []).append(reason)

    def _credit_gives_away(self, player: dict, answers: list[str]) -> bool:
        credit = (player.get("photo") or {}).get("credit") or ""
        return any(contains_name(credit, answer) for answer in answers)

    def _finish(self, question: dict, candidate: str) -> dict | None:
        """The rules every type shares: the reviewer's list and the reveal."""
        if candidate in self.dropped_ids:
            self.drop(candidate, f"rejected in review: {self.dropped_ids[candidate]}")
            return None
        question["reveal"] = self.reveals.get(candidate)
        return question

    # ── club blank (2.2, 2.4) ───────────────────────────────────────────────

    def _existing_clubs(self, side: str, year: int) -> dict[str, tuple[str, int]]:
        """{club: (name in that year, players)} of first teams of that side shown to exist in `year`."""
        found: dict[str, Counter] = {}
        players: Counter = Counter()
        for qid, athlete in sorted(self.players.items()):
            if self.sides.get(qid) != side:
                continue
            spells = entries(athlete, self.clubs)
            players.update({s["club"] for s in spells})
            for s in spells:
                listed = self.clubs.by_id.get(s["raw"], {}).get("years")
                shown = s["from"] <= year <= s["to"] or (listed and listed[0] <= year <= listed[1])
                if shown:
                    found.setdefault(s["club"], Counter())[self.clubs.name(s["raw"], year, s["card_name"])] += 1
        return {club: (min(names, key=lambda n: (-names[n], n)), players[club]) for club, names in found.items()}

    def club_blanks(self, player: dict) -> list[tuple[tuple, dict]]:
        pid, side = player["id"], self.sides[player["id"]]
        rows = moves(player, self.clubs)
        out = []
        for row in rows:
            year, club, name = row["year"], row["club"], row["name"]
            qid = f"{self.sport}-{pid}-club-{year}-{club}"
            if len(rows) < 2:
                self.drop(qid, "club: the career list has one row only")
                continue
            if sum(r["year"] == year for r in rows) > 1:
                self.drop(qid, "club: more than one move in that year")
                continue
            if sum(r["club"] == club for r in rows) > 1:
                self.drop(qid, "club: the club stands in another row")
                continue
            answers = [name] + [t["team_name"] for t in player["teams"] if self.clubs.canonical(t["team_id"]) == club]
            answers += self.clubs.every_name(club)
            if any(fold(r["name"]) == fold(name) for r in rows if r is not row):
                self.drop(qid, "club: another row has the same name")
                continue
            if self._credit_gives_away(player, answers):
                self.drop(qid, "club: the photo credit names the answer")
                continue
            mine, my_names = all_clubs(player, self.clubs), all_club_names(player, self.clubs)
            existing = self._existing_clubs(side, year)
            fair = {c: v for c, v in existing.items() if c not in mine and fold(v[0]) not in my_names}
            # A club of many featured players is a fair wrong choice; one that a single player passed through
            # gives itself away. So the bar is lowered only as far as two choices need it.
            for bar in (3, 2, 1):
                known = [c for c, (_, count) in fair.items() if count >= bar]
                if len({fair[c][0] for c in known}) >= 2:
                    break
            candidates: dict[str, str] = {}
            # Among equally known clubs the question decides, not the id.
            for other in sorted(_pick(qid, known, len(known)), key=lambda c: -fair[c][1])[:12]:
                if fair[other][0] not in candidates.values():
                    candidates[other] = fair[other][0]
            if len(candidates) < 2:
                self.drop(qid, "club: fewer than two wrong clubs existed then")
                continue
            question = {
                "id": qid, "type": "club_blank", "player": pid, "year": year,
                "answer": {"club": club, "name": name},
                "wrong": [{"club": c, "name": candidates[c]} for c in _pick(qid, list(candidates), 2)],
            }
            if self._finish(question, qid) is None:
                continue
            if any(name != s["card_name"] for s in entries(player, self.clubs) if s["club"] == club and s["from"] == year):
                self.flag(qid, f'renamed club, asked as "{name}" in {year}')
            # The current club last; before it the less common clubs, which are harder.
            out.append(((row["to"] == OPEN, existing.get(club, ("", 0))[1], year), question))
        return out

    # ── award year (2.3, 2.4) ───────────────────────────────────────────────

    def _wrong_years(self, qid: str, right: int, free: list[int]) -> list[int] | None:
        """Two of `free`, placed so that over all questions the right year is first, middle and last."""
        earlier = sorted((y for y in free if y < right), reverse=True)[:4]
        later = sorted(y for y in free if y > right)[:4]
        target = self._award_count % 3
        for position in (target, (target + 1) % 3, (target + 2) % 3):
            if position == 0 and len(later) >= 2:
                return sorted(_pick(qid, later, 2))
            if position == 1 and earlier and later:
                return [_pick(qid, earlier, 1)[0], _pick(qid, later, 1)[0]]
            if position == 2 and len(earlier) >= 2:
                return sorted(_pick(qid, earlier, 2))
        return None

    def award_blanks(self, player: dict) -> list[tuple[tuple, dict]]:
        pid = player["id"]
        rows = moves(player, self.clubs)
        out = []
        for group in self.awards:
            years = award_years(player, group["names"])
            if not years:
                continue
            base = f"{self.sport}-{pid}-award-{group['group']}"
            if None in years:
                self.drop(base, "award: a win without a year")
                continue
            if not rows:
                self.drop(base, "award: no first-team row to start the wrong years from")
                continue
            last = self.today.year - 1
            free = [y for y in range(rows[0]["year"], last + 1) if all(abs(y - won) >= 2 for won in years)]
            if "held" in group:  # a World Cup award: a year without a World Cup gives itself away
                free = [y for y in free if y in group["held"].get(self.sides[pid], [])]
            # Years after the career give themselves away; they are used only when the career has too few.
            end = max([min(r["to"], last) for r in rows] + years)
            during = [y for y in free if y <= end]
            for year in sorted(set(years)):
                qid = f"{base}-{year}"
                if years.count(year) > 1:
                    self.drop(qid, "award: two wins in that year")
                    continue
                if self._credit_gives_away(player, [f"{year} {group['title']}", f"{group['title']} {year}"]):
                    self.drop(qid, "award: the photo credit names the answer")
                    continue
                wrong = self._wrong_years(qid, year, during) or self._wrong_years(qid, year, free)
                if wrong is None:
                    self.drop(qid, "award: fewer than two wrong years")
                    continue
                question = {
                    "id": qid, "type": "award_year_blank", "player": pid,
                    "award": {"group": group["group"], "title": group["title"], "names": group["names"]},
                    "answer": {"year": year}, "wrong": [{"year": y} for y in wrong],
                }
                if self._finish(question, qid) is None:
                    continue
                self._award_count += 1
                if group.get("check"):
                    self.flag(qid, f"{group['title']}: {group['check']}")
                texts = [f"{x.get('date', '')} {x.get('text', '')}"
                         for x in player.get("facts", []) + player.get("events", [])]
                for y in wrong:
                    if any(str(y) in t and contains_name(t, n) for t in texts for n in group["names"]):
                        self.flag(qid, f"a fact on the card names the award and the wrong year {y}")
                out.append(((False, len(years), year), question))
        return out

    # ── guest (2.5, 2.4) ────────────────────────────────────────────────────

    def _wrong_guests(self, pin: dict, guest: dict, club: str, shared: tuple[int, int]) -> list[str]:
        """Same side, never at that club in a year the pin was there, and playing in the shared years."""
        pin_spells = [s for s in entries(pin, self.clubs) if s["club"] == club]
        out = []
        for qid, other in sorted(self.players.items()):
            if qid in (pin["id"], guest["id"]) or self.sides.get(qid) != self.sides[pin["id"]]:
                continue
            if any(other["name"] == p["name"] for p in (pin, guest)):
                continue
            spells = entries(other, self.clubs)
            if any(self.clubs.canonical(t["team_id"]) == club and not t.get("start") for t in other["teams"]):
                continue
            if any(o["club"] == club and o["from"] <= p["to"] and p["from"] <= o["to"]
                   for o in spells for p in pin_spells):
                continue
            if not any(max(o["from"], shared[0]) < min(o["to"], shared[1]) for o in spells):
                continue
            out.append(qid)
        return out

    def guests(self, pin: dict) -> list[tuple[tuple, dict]]:
        pid = pin["id"]
        rows = moves(pin, self.clubs)
        current = {r["club"] for r in rows if r["to"] == OPEN}
        pin_clubs = {s["club"] for s in entries(pin, self.clubs)}
        out = []
        for gid, guest in sorted(self.players.items()):
            if gid == pid:
                continue
            common = pin_clubs & {s["club"] for s in entries(guest, self.clubs)}
            if not common:
                continue
            shared_clubs = together(pin, guest, self.clubs)
            for club in sorted(common):
                qid = f"{self.sport}-{pid}-guest-{gid}-{club}"
                if self.sides.get(gid) != self.sides[pid]:
                    self.drop(qid, "guest: men's and women's sides")
                    continue
                if not self.clubs.plays_together(club):
                    self.drop(qid, "guest: being there in the same years does not mean playing together")
                    continue
                if club not in shared_clubs:
                    self.drop(qid, "guest: no shared years (changeover year, loan or different times)")
                    continue
                shared = shared_clubs[club][0]
                if self._credit_gives_away(pin, [guest["name"]]):
                    self.drop(qid, "guest: the photo credit names the answer")
                    continue
                wrong = self._wrong_guests(pin, guest, club, shared)
                if len(wrong) < 2:
                    self.drop(qid, "guest: fewer than two wrong guests")
                    continue
                spell = next(s for s in entries(pin, self.clubs) if s["club"] == club)
                question = {
                    "id": qid, "type": "guest", "player": pid,
                    "club": {"club": club, "name": self.clubs.name(spell["raw"], shared[0], spell["card_name"])},
                    "shared": {"from": shared[0], "to": None if shared[1] == OPEN else shared[1]},
                    "answer": {"player": gid, "name": guest["name"]},
                    "wrong": [{"player": w, "name": self.players[w]["name"]} for w in _pick(qid, wrong, 2)],
                }
                if self._finish(question, qid) is None:
                    continue
                if len(shared_clubs[club]) > 1:
                    self.flag(qid, f"together more than once at this club; only {shared[0]} is told")
                # A long time together is easier to guess; the pin's current club comes last.
                out.append(((club in current, min(shared[1], self.today.year) - shared[0], gid), question))
        return out

    def build(self) -> dict:
        questions = []
        for player in self.pack["athletes"]:
            if player["id"] not in self.sides:
                self.drop(f"{self.sport}-{player['id']}", "player: no reviewed side")
                continue
            blanks = self.club_blanks(player) + self.award_blanks(player)
            for group in (blanks, self.guests(player)):
                questions.extend(q for _, q in sorted(group, key=lambda pair: pair[0]))
        listed = [{k: e[k] for k in CLUB_KEYS if k in e} for e in self.clubs.by_id.values()]
        return {
            "schema_version": SCHEMA_VERSION,
            "sport": self.sport,
            "pack_version": self.pack["pack_version"],
            "made_on": self.today.isoformat(),
            "clubs": [e for e in sorted(listed, key=lambda e: e["club"]) if len(e) > 1],
            "questions": questions,
        }


# ── the phone's check (QUIZ.md 1.5) ─────────────────────────────────────────


def outdated(question: dict, players: dict[str, dict], clubs: Clubs) -> str | None:
    """Why the app would pass this question over on a card of these packs, or None."""
    player = players.get(question["player"])
    if player is None:
        return "the player is not in the featured pack"
    credit = (player.get("photo") or {}).get("credit") or ""
    kind, answer = question["type"], question["answer"]
    if kind == "club_blank":
        rows = moves(player, clubs)
        in_year = [r for r in rows if r["year"] == question["year"]]
        if len(rows) < 2 or len(in_year) != 1 or in_year[0]["club"] != answer["club"]:
            return f"the move of {question['year']} is no longer the only one, or not to {answer['name']}"
        if sum(r["club"] == answer["club"] for r in rows) > 1:
            return "the club now stands in another row"
        if any(w["club"] in all_clubs(player, clubs) for w in question["wrong"]):
            return "a wrong choice became true"
        if contains_name(credit, answer["name"]):
            return "the photo credit names the answer"
    elif kind == "award_year_blank":
        years = award_years(player, question["award"]["names"])
        if None in years:
            return "a win without a year"
        if years.count(answer["year"]) != 1:
            return f"not exactly one win in {answer['year']}"
        if any(w["year"] in years for w in question["wrong"]):
            return "a wrong year became a win"
        title = question["award"]["title"]
        if any(contains_name(credit, t) for t in (f"{answer['year']} {title}", f"{title} {answer['year']}")):
            return "the photo credit names the answer"
    elif kind == "guest":
        guest = players.get(answer["player"])
        if guest is None:
            return "the guest is not in the featured pack"
        shared = question["shared"]
        want = (shared["from"], OPEN if shared["to"] is None else shared["to"])
        spans = together(player, guest, clubs).get(question["club"]["club"], [])
        if want not in spans[:1]:
            return "the shared years changed"
        if contains_name(credit, answer["name"]):
            return "the photo credit names the answer"
    else:
        return f"unknown type {kind!r}"
    return None


def unusable(data: dict, sport: str) -> list[str]:
    """Problems of a quiz file itself, whatever the packs say."""
    problems = []
    if data.get("schema_version") != SCHEMA_VERSION or data.get("sport") != sport:
        problems.append("wrong schema_version or sport")
    ids = [q.get("id") for q in data.get("questions", [])]
    problems += [f"{i}: id used twice" for i, n in Counter(ids).items() if n > 1]
    for q in data.get("questions", []):
        key = {"club_blank": "club", "award_year_blank": "year", "guest": "player"}.get(q.get("type"))
        if key is None or not q.get("player"):
            problems.append(f"{q.get('id')}: unknown type or no player")
            continue
        choices = [q.get("answer", {}).get(key)] + [w.get(key) for w in q.get("wrong", [])]
        if len(choices) != 3 or None in choices or len(set(choices)) != 3:
            problems.append(f"{q['id']}: needs one answer and two different wrong choices")
        reveal = q.get("reveal")
        if reveal is not None:
            text, url = reveal.get("text", ""), reveal.get("source_url", "")
            if not 1 <= len(text) <= 110 or not url.startswith("https://") or BANNED.search(text):
                problems.append(f"{q['id']}: reveal is too long, has no https source or a banned subject")
    return problems


def parse_senior_rows(wikitext: str) -> list[dict]:
    """Senior career club rows from a Wikipedia football infobox."""
    rows = []
    for row in cs.parse_infobox(wikitext)["clubs"]:
        team = re.sub(r"^→\s*|\s*\(loan\)$", "", row["team"].strip())
        link = row["link"] or ""
        if not (is_senior_team(team) and is_senior_team(link)):
            continue
        match = INFOBOX_YEARS.match(row["years"].strip())
        if not match:
            continue
        end_raw = match.group(2)
        if (end_raw is None and ("–" in row["years"] or "-" in row["years"])) or (end_raw or "").lower() == "present":
            end = OPEN
        else:
            end = int(end_raw) if end_raw else int(match.group(1))
        rows.append({"start": int(match.group(1)), "end": end, "team": team, "link": link})
    return rows


def matches_senior_row(question: dict, player: dict, clubs: Clubs, rows: list[dict]) -> bool:
    """True when a soccer club blank matches an infobox senior row on club and start year."""
    answer = question["answer"]
    names = ([answer["name"]]
             + [t["team_name"] for t in player.get("teams", []) if clubs.canonical(t["team_id"]) == answer["club"]]
             + clubs.every_name(answer["club"]))
    return any(
        row["start"] == question["year"]
        and any(rt.same_team({"team_name": name, "kind": "club"}, row) for name in names)
        for row in rows
    )


def _wiki_title(player: dict) -> str | None:
    for url in player.get("sources", []):
        if "en.wikipedia.org/wiki/" in url:
            return cs.title_from_url(url)
    return None


def build_soccer_senior(v1: Path | None = None, fetch: bool = True) -> dict[str, list[dict]]:
    """Parse Wikipedia infobox senior rows for every player in the soccer featured pack."""
    pack = _load(pack_path(v1 or V1_DIR, "soccer"))
    titles = {a["id"]: _wiki_title(a) for a in pack["athletes"]}
    wanted = [t for t in titles.values() if t]
    pages = cs.fetch_cached(wanted, sleep=0.5) if fetch else {
        t: _load(cs.cache_path(t)) for t in wanted if cs.cache_path(t).exists()
    }
    return {
        pid: parse_senior_rows(pages[title]["wikitext"])
        for pid, title in sorted(titles.items())
        if title and title in pages
    }


def load_soccer_senior(players: dict[str, dict], fetch: bool = False,
                       pages_dir: Path | None = None) -> dict[str, list[dict]]:
    """Senior rows for soccer players from pages_dir, the reviewed snapshot, or (only with `fetch`) Wikipedia."""
    if pages_dir is not None:
        out = {}
        for pid, player in players.items():
            title = _wiki_title(player)
            candidates = [pages_dir / f"{pid}.json"] + ([pages_dir / cs.cache_path(title).name] if title else [])
            path = next((p for p in candidates if p.exists()), None)
            if path is not None:
                out[pid] = parse_senior_rows(_load(path)["wikitext"])
        return out
    out = dict(_load(SENIOR_LIST)) if SENIOR_LIST.exists() and not fetch else {}
    if fetch:
        titles = {p["id"]: _wiki_title(p) for p in players.values()}
        wanted = [t for t in titles.values() if t]
        if wanted:
            pages = cs.fetch_cached(wanted, sleep=0.5)
            for pid, title in titles.items():
                if title and title in pages:
                    out[pid] = parse_senior_rows(pages[title]["wikitext"])
    return out


def young_club_blanks(quiz_dir: Path | None = None, v1: Path | None = None, max_age: int = 16) -> list[str]:
    """Every club blank where the player was `max_age` or younger in the question's year."""
    quiz_dir, v1 = quiz_dir or QUIZ_DIR, v1 or V1_DIR
    out = []
    for sport in SPORTS:
        path = quiz_dir / f"{sport}.json"
        try:
            data = _load(path)
            players = {a["id"]: a for a in _load(pack_path(v1, sport))["athletes"]}
        except (OSError, ValueError, KeyError):
            continue
        for question in data.get("questions", []):
            if question.get("type") != "club_blank":
                continue
            player = players.get(question.get("player"))
            byear = _year((player or {}).get("birth_date"))
            if byear is None:
                continue
            age = question["year"] - byear
            if age <= max_age:
                out.append(f"{question['id']}: {player['name']} age {age} in {question['year']} ({question['answer']['name']})")
    return out


def check(quiz_dir: Path | None = None, v1: Path | None = None,
          senior_rows: dict[str, list[dict]] | None = None,
          pages_dir: Path | None = None, fetch: bool = False) -> tuple[list[str], list[str]]:
    """(problems of the files, outdated questions and unreviewed teams)."""
    quiz_dir, v1 = quiz_dir or QUIZ_DIR, v1 or V1_DIR
    broken, stale = [], []
    for sport in SPORTS:
        path = quiz_dir / f"{sport}.json"
        try:
            data = _load(path)
        except (OSError, ValueError) as error:
            broken.append(f"{path.name}: {error}")
            continue
        broken += [f"{path.name}: {p}" for p in unusable(data, sport)]
        pack = _load(pack_path(v1, sport))
        players = {a["id"]: a for a in pack["athletes"]}
        clubs = Clubs(data.get("clubs", []))
        senior = (senior_rows if senior_rows is not None
                  else load_soccer_senior(players, fetch=fetch, pages_dir=pages_dir)) if sport == "soccer" else {}
        nat_ids = {t["team_id"] for a in players.values() for t in a["teams"] if t.get("kind") == "national"}
        for question in data.get("questions", []):
            try:
                reason = outdated(question, players, clubs)
            except KeyError as error:
                reason = f"field {error} is missing"
            if reason:
                stale.append(f"{question['id']}: {reason}")
            if question.get("type") == "club_blank":
                answer = question.get("answer", {})
                if answer.get("club") in nat_ids or NATIONAL_TEAM.search(answer.get("name", "")):
                    broken.append(f"{question['id']}: national team asked as a club")
                if sport == "soccer" and question.get("player") in players:
                    rows = senior.get(question["player"])
                    if rows is None or not matches_senior_row(question, players[question["player"]], clubs, rows):
                        broken.append(f"{question['id']}: no matching senior row in Wikipedia infobox "
                                      "(lists/soccer_senior.json, made by `quiz.py senior`)")
            reveal = question.get("reveal")
            if reveal and question["player"] in players:
                answered = question["answer"].get("player")
                sources = players[question["player"]].get("sources", [])
                sources = sources + players.get(answered, {}).get("sources", [])
                if reveal["source_url"] not in sources:
                    stale.append(f"{question['id']}: the reveal's source is no longer on the card")
        teams = {t["team_id"]: t["team_name"] for a in players.values() for t in a["teams"] if t["kind"] == "club"}
        stale += [f"{sport}: {club} {name!r} looks like a college or school team and is not on the list"
                  for club, name in sorted(teams.items())
                  if COLLEGE.search(name) and clubs.by_id.get(club, {}).get("senior", True)]
        stale += [f"{sport}: {club} {name!r} looks like a national team and is not on the list"
                  for club, name in sorted(teams.items())
                  if (NATIONAL_TEAM.search(name) or club in nat_ids) and clubs.by_id.get(club, {}).get("senior", True)]
    return broken, stale


# ── report and command line ─────────────────────────────────────────────────


def report(results: dict[str, tuple[Sport, dict]], today: datetime.date) -> str:
    out = ["# Daily quiz: build report", "",
           f"Made on {today.isoformat()} by `python3 tools/content/quiz.py build`. Rules: `docs/QUIZ.md`.", "",
           "## Counts", "",
           "| Sport | Pack | Club blanks | Award years | Guests | Total | Players with a question | With a club blank "
           "| With an award year | With a guest | Flagged | Dropped |", "|---" * 12 + "|"]
    for sport, (state, data) in results.items():
        questions = data["questions"]
        kinds = Counter(q["type"] for q in questions)
        holders = {t: len({q["player"] for q in questions if q["type"] == t}) for t in kinds}
        out.append(
            f"| {sport} | {data['pack_version']} | {kinds['club_blank']} | {kinds['award_year_blank']} | "
            f"{kinds['guest']} | {len(questions)} | {len({q['player'] for q in questions})} of {len(state.players)} | "
            f"{holders.get('club_blank', 0)} | {holders.get('award_year_blank', 0)} | {holders.get('guest', 0)} | "
            f"{len(state.flags)} | {len(state.dropped)} |")
    for sport, (state, data) in results.items():
        with_questions = {q["player"] for q in data["questions"]}
        without = [f"{a['name']} ({a['id']})" for i, a in state.players.items() if i not in with_questions]
        out += ["", f"## {sport}", "", "Players without any question: " + (", ".join(without) or "none") + "."]
        out += ["", "### Flagged", ""]
        flagged: dict[str, list[str]] = {}
        for qid, why in state.flags.items():
            for reason in why:
                flagged.setdefault(reason, []).append(qid)
        if not flagged:
            out.append("None.")
        for reason, ids in sorted(flagged.items()):
            listed = (f"`{i.removeprefix(sport + '-')}` ({state.players[i.split('-')[1]]['name']})" for i in sorted(ids))
            out += ["", f"**{reason}** ({len(ids)})", "", ", ".join(listed)]
        out += ["", "### Dropped", "", "A candidate without a year stands for the whole award of that player."]
        reasons: dict[str, list[str]] = {}
        for candidate, reason in state.dropped:
            reasons.setdefault(reason, []).append(candidate.removeprefix(f"{sport}-"))
        for reason, ids in sorted(reasons.items()):
            out += ["", f"**{reason}** ({len(ids)})", "", ", ".join(f"`{i}`" for i in sorted(ids))]
    return "\n".join(out) + "\n"


def dump(data: dict) -> str:
    """One question a line, so that a rebuild shows in a diff which questions changed."""
    def compact(value) -> str:
        return json.dumps(value, ensure_ascii=False, separators=(", ", ": "))

    head = [f'  "{k}": {compact(data[k])}' for k in ("schema_version", "sport", "pack_version", "made_on")]
    for key in ("clubs", "questions"):
        rows = ",\n".join(f"    {compact(item)}" for item in data[key])
        head.append(f'  "{key}": [\n{rows}\n  ]' if rows else f'  "{key}": []')
    return "{\n" + ",\n".join(head) + "\n}\n"


def build(v1: Path, lists: dict, today: datetime.date) -> dict[str, tuple[Sport, dict]]:
    results = {}
    for sport in SPORTS:
        state = Sport(sport, _load(pack_path(v1, sport)), lists, today)
        results[sport] = (state, state.build())
    return results


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    sub = parser.add_subparsers(dest="command", required=True)
    build_cmd = sub.add_parser("build")
    build_cmd.add_argument("--today", type=datetime.date.fromisoformat, default=datetime.date.today())
    check_cmd = sub.add_parser("check")
    check_cmd.add_argument("--strict", action="store_true", help="exit 1 when a question is outdated")
    check_cmd.add_argument("--pages", type=Path, help="directory of cached Wikipedia article JSONs")
    check_cmd.add_argument("--fetch", action="store_true", help="refresh soccer senior rows from Wikipedia")
    sub.add_parser("senior", help="record Wikipedia infobox senior rows for soccer players")
    args = parser.parse_args(argv)
    if args.command == "build":
        results = build(V1_DIR, load_lists(), args.today)
        broken = []
        for sport, (_, data) in results.items():
            broken += unusable(data, sport)
            (QUIZ_DIR / f"{sport}.json").write_text(dump(data), encoding="utf-8")
            print(f"{sport}: {len(data['questions'])} questions")
        REPORT.write_text(report(results, args.today), encoding="utf-8")
        print("\n".join(broken))
        return 1 if broken else 0
    if args.command == "senior":
        SENIOR_LIST.write_text(json.dumps(build_soccer_senior(), indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
        print(f"wrote {SENIOR_LIST}")
        return 0
    broken, stale = (check() if args.pages is None and not args.fetch
                     else check(pages_dir=args.pages, fetch=args.fetch))
    for line in broken:
        print(f"::error::quiz: {line}")
    for line in stale:
        print(f"::warning::quiz: {line}")
    young = young_club_blanks()
    if young:
        print(f"quiz review: {len(young)} club blanks at age 16 or younger")
        for line in young:
            print(f"  {line}")
    print(f"quiz check: {len(broken)} problems in the files, {len(stale)} outdated or unreviewed")
    return 1 if broken or (args.strict and stale) else 0


if __name__ == "__main__":
    sys.exit(main())
