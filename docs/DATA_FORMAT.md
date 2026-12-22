# Data format (contract)

Every tool and every app task reads and writes these shapes. Change this file first, in its own PR, before changing any of them.

One athlete has the same shape whether it comes from a reviewed pack or from a live lookup. Only `reviewed` and the review fields differ.

## 1. Files

| Path | Written by | Read by |
|---|---|---|
| `content/v1/index.json` | `tools/content/build_pack.py` | app (`ContentIndexRepository`), GitHub Pages |
| `content/v1/<sport>/pack.json` | `tools/content/build_pack.py` | app (`PackRepository`), GitHub Pages |
| `content/v1/<sport>/<name>.json` (an extra pack, section 4a) | its own pipeline, registered with `build_pack.py --register-extra` | app (`ContentRepository.installExtraPack`), GitHub Pages. Never bundled |
| `content/athletes/<sport>/<qid>.json` | pipeline tools (fetch, draft, review) | `validate.py`, `build_pack.py` |
| `content/lists/<sport>.csv` | list curation | pipeline tools |
| `app/src/main/assets/content/index.json` | copied from `content/v1/index.json` | app, as the bundled seed |
| `app/src/main/assets/content/<sport>/pack.json` | copied from `content/v1/<sport>/pack.json` | app, as the bundled seed |

Published base URL: `https://agent7jacob-7177.github.io/fandeck-android/content/v1/`.

Publishing: `.github/workflows/pages.yml` deploys `content/v1/` (and nothing else) to GitHub Pages on every push to `main` that changes it. To ship a pack update, rebuild with `build_pack.py`, bump `pack_version`, copy it into `app/src/main/assets/content/` as the bundled seed, and merge.

JSON is UTF-8, snake_case keys, no trailing commas. Unknown keys are ignored by the app (`ignoreUnknownKeys = true`), so adding an optional field is not a breaking change. Removing or renaming a field needs a new `schema_version` and a new `v2` directory.

## 2. Values used everywhere

- **QID**: a Wikidata id as a string, `"Q615"`. Athlete ids and team ids are QIDs.
- **Partial date**: a string in one of three forms, `"2004"`, `"2004-07"` or `"2004-07-01"`. Never pad a missing month or day with `01`. Wikidata's precision decides the form: precision 9 gives a year, 10 a month, 11 a day.
- **Sport id**: lower-case ASCII with underscores. Known ids: `soccer`, `cricket`, `baseball`, `basketball`, `american_football`, and `other` for everything else.
- **Missing value**: `null` or the key left out. Never an empty string, never `"unknown"`.

## 3. `index.json`

```json
{
  "schema_version": 1,
  "generated_at": "2026-12-01T00:00:00Z",
  "sports": [
    {
      "id": "soccer",
      "name": "Soccer",
      "wikidata_sport_qids": ["Q2736"],
      "position_label": "Position",
      "team_stat_keys": [
        {"key": "appearances", "label": "Appearances"},
        {"key": "goals", "label": "Goals"}
      ],
      "card_stat_keys": ["appearances", "goals"]
    }
  ],
  "packs": [
    {"sport": "soccer", "pack_version": 1, "count": 300, "path": "soccer/pack.json"}
  ]
}
```

- `sports` is the per-sport config. Adding a sport means adding one entry here and one pack. The app has no sport-specific code.
- `wikidata_sport_qids` maps a live athlete's sport statement (`P641`) to a sport id. An athlete whose sport matches no entry gets sport `other`, which has no stat keys.
- `team_stat_keys` are the numbers shown next to a team in the team list and timeline. `card_stat_keys` are the keys summed over all senior club teams for the sports card. Both may be empty.
- A sport may be listed in `sports` with no entry in `packs`: live lookup then works for it and Home shows no featured row.
- `packs` has at most one entry per sport: the featured pack. More packs for a sport go in `extra_packs`.

### `extra_packs` (optional)

```json
"extra_packs": [
  {
    "sport": "soccer",
    "pack_id": "soccer-wc2026",
    "pack_version": 1,
    "count": 1250,
    "path": "soccer/wc2026.json",
    "bundled": false,
    "title": "World Cup 2026"
  }
]
```

More packs for a sport that already has a featured pack, downloaded by the app and never shipped in it. The key may be missing or empty; the app then has no extra packs.

| Field | Type | Required | Notes |
|---|---|---|---|
| `sport` | sport id | yes | Must be listed in `sports` |
| `pack_id` | string | yes | `^[a-z0-9][a-z0-9-]{0,63}$`, unique in the list. The app's file name for the pack, and its id in the app's deck choice |
| `pack_version` | integer | yes | Only goes up, on its own: it is not compared with the featured pack's |
| `count` | integer | yes | Number of athletes in the file |
| `path` | string | yes | Relative to the base URL, `<sport>/<name>.json`; never `pack.json`, never `..` or a leading `/` |
| `bundled` | boolean | no, default `false` | `true` only if the app ships a copy at `assets/content/<path>`; the app reads that copy as a seed the way it reads `packs` |
| `title` | string | yes | Shown in the app's deck choice, e.g. "World Cup 2026" |

Why a second list and not a second entry in `packs`: the content updater in app versions before task 534 (`ContentUpdater`, written in task 218 though not yet run by those versions) keys `packs` by `sport` and installs any downloaded pack whose `pack_version` is higher than the installed pack for that sport. A second soccer entry in `packs` would be ignored only while its `pack_version` stayed at or below the featured pack's; once higher, an old app would download it over its featured pack and deal 1,250 unreviewed athletes as reviewed ones. Old apps ignore the unknown `extra_packs` key (`ignoreUnknownKeys`), so an old app reading a new index keeps working exactly as before.

App rules for extra packs:

- An extra pack is installed only if it parses, its `pack_id` and `sport` match the index entry, `athletes` is not empty and its `pack_version` is higher than the installed copy's. It is stored as downloaded at `files/content/extra/<pack_id>.json`; offline, or when a download fails, the last good copy stays.
- An extra pack the installed index no longer lists is not loaded (the file stays until the entry comes back with a higher version or the app is reinstalled).
- The index is still installed last, and only when every newer pack, featured or extra, went in (section 4).
- Athletes are merged across packs by `id`: a featured pack athlete always wins over the same QID in an extra pack, and between two extra packs the one whose `pack_id` sorts first wins. The merged list has each QID once.
- The featured deal (decision 3 of PLAN.md section 9) still draws only `reviewed: true` athletes from the featured packs. An extra pack is dealt only when the user picks it as the deck.

### `club_decks` (optional)

```json
"club_decks": [
  {"deck_id": "soccer-ucl", "sport": "soccer", "title": "Champions League", "clubs": ["Arsenal", "Bayern Munich"]}
]
```

A deck that is not a file: a view over the installed extra packs, offered in the app's deck choice with them (all in id order). Written by `build_pack.py --register-club-deck` from the `team` column of a list such as `content/lists/ucl2026_clubs.csv`. Apps that do not know the key ignore it.

| Field | Type | Required | Notes |
|---|---|---|---|
| `deck_id` | string | yes | Same pattern as `pack_id`, and not equal to any `pack_id`. The deck's id in the app's deck choice |
| `sport` | sport id | yes | Only extra packs of this sport contribute |
| `title` | string | yes | Shown in the app's deck choice |
| `clubs` | array of string | yes | Matched exactly against an extra-pack athlete's `team` |

The deck holds every athlete of those packs whose `team` is one of `clubs`, each QID once (the copy from the pack whose `pack_id` sorts first, or the featured athlete when there is one). The team choice inside it lists the clubs that have athletes. A club deck with no athletes installed is not offered.

## 4. `pack.json`

```json
{
  "schema_version": 1,
  "pack_version": 1,
  "sport": "soccer",
  "generated_at": "2026-12-01T00:00:00Z",
  "licence": "CC BY-SA 4.0",
  "athletes": [ { "...": "Athlete, section 5" } ]
}
```

- `pack_version` is an integer that only goes up. The app installs a downloaded pack only if its `pack_version` is higher than the one it has and `athletes` is not empty.
- Every athlete in a featured pack (`packs` in the index) has `reviewed: true` and `review.status` equal to `approved`, and at least 3 facts.
- No two athletes in one pack share an `id`.

## 4a. Extra pack file

```json
{
  "schema_version": 1,
  "pack_id": "soccer-wc2026",
  "pack_version": 1,
  "sport": "soccer",
  "title": "World Cup 2026",
  "generated_at": "2026-12-06T00:00:00Z",
  "licence": "CC BY-SA 4.0",
  "athletes": [ { "...": "Athlete, section 5, with team and squad_number" } ]
}
```

The same shape as a pack, plus `pack_id` and `title`, which must equal the index entry's. The differences from a featured pack:

- `reviewed` may be `false`. A `false` athlete has `review.status` `checked` (machine fact-checked); `true` still means `approved`. The app shows every `reviewed: false` athlete the way it shows a live lookup (the "Unreviewed" tag), wherever it appears.
- Every athlete has `team` (the national team whose squad the pack lists). `squad_number` is optional.
- `facts` may have fewer than 3 entries, or none.
- The pack data rules of section 5 apply as to any pack.

## 5. Athlete

| Field | Type | Required | Notes |
|---|---|---|---|
| `id` | QID | yes | |
| `name` | string | yes | English label |
| `description` | string | no | One line, e.g. "Argentine footballer (born 1987)" |
| `sport` | sport id | yes | |
| `reviewed` | boolean | yes | `true` only inside a pack |
| `birth_date` | partial date | no | |
| `death_date` | partial date | no | |
| `birth_place` | string | no | |
| `countries` | array of string | yes, may be empty | Country names of citizenship or sporting nationality |
| `positions` | array of string | yes, may be empty | |
| `height_cm` | integer | no | |
| `intro` | Text | no | First paragraph from Wikipedia |
| `photo` | Photo | no | |
| `teams` | array of TeamSpell | yes, may be empty | Sorted by `start`, undated last |
| `awards` | array of Award | yes, may be empty | |
| `facts` | array of Fact | yes, may be empty | Pack only. At least 3 in a pack |
| `events` | array of Event | yes, may be empty | Pack only. Career moments that are not a team change or an award |
| `links` | Links | yes | All members optional |
| `sources` | array of URL string | yes | Every `source_url` used in this athlete appears here |
| `review` | Review | pack only | |
| `team` | string | extra packs: yes; otherwise no | The team this pack lists the athlete for, as a display name, e.g. "Argentina". In the World Cup 2026 pack, the national team's country name. The app's deck filter groups by it, exactly as written |
| `squad_number` | integer | no | Shirt number in that team's squad, 1 to 99. Left out when not known |
| `all_competitions` | AllCompetitions | no | Career totals across all club competitions plus senior international |

**Text**: `{"text": "...", "source_url": "https://en.wikipedia.org/wiki/...", "licence": "CC BY-SA 4.0"}`

**Photo**

```json
{
  "url": "https://upload.wikimedia.org/...",
  "page_url": "https://commons.wikimedia.org/wiki/File:...",
  "credit": "Jane Doe",
  "licence": "CC BY-SA 4.0",
  "licence_url": "https://creativecommons.org/licenses/by-sa/4.0/"
}
```

A photo is used only when `credit`, `licence` and `page_url` are all present and the licence is public domain, CC0, CC BY or CC BY-SA (any version). Anything else, including fair-use and non-commercial licences, means `photo` is `null`. Team and league logos are never used.

**TeamSpell**

```json
{
  "team_id": "Q7156",
  "team_name": "FC Barcelona",
  "kind": "club",
  "start": "2004",
  "end": "2021",
  "loan": false,
  "stats": {"appearances": 520, "goals": 474}
}
```

- `kind` is one of `club`, `national`, `youth`. National under-age teams are `youth`.
- `end` missing with `start` present means the athlete is still there.
- `stats` keys are the sport's `team_stat_keys`. Leave out keys with no value.

**Award**: `{"name": "Ballon d'Or", "year": "2009"}`. `year` is a partial date and optional.

**Fact**: `{"text": "...", "source_url": "https://..."}`. One sentence or two, a statement the source makes.

**Event**: `{"date": "2022-12-18", "kind": "milestone", "text": "...", "source_url": "https://..."}`. `kind` is one of `debut`, `milestone`, `record`, `injury`, `retirement`, `other`.

**Links**

```json
{
  "wikipedia": "https://en.wikipedia.org/wiki/Lionel_Messi",
  "official_site": null,
  "x": "handle",
  "instagram": "handle",
  "facebook": "handle",
  "youtube_channel_id": "UC...",
  "bluesky": "name.bsky.social"
}
```

Handles are stored without `@` and without a URL. In a pack, every handle has been checked to belong to the athlete personally. A foundation, club or fan account is not the athlete's account and is left out.

**Review**: `{"status": "approved", "checked_by": "model name", "approved_by": "who approved what", "flags": []}`. `status` is `draft`, `checked` or `approved`.

**AllCompetitions**

```json
{
  "goals": 989,
  "appearances": 1351,
  "as_of": "2026-12-12",
  "source_url": "https://en.wikipedia.org/wiki/Cristiano_Ronaldo#Career_statistics",
  "revid": 1391448785
}
```

- `goals`: positive integer; club goals across all competitions (the Career statistics club table's career-total row) plus senior international goals (at least the athlete's card goals).
- `appearances`: optional positive integer in the same scope; left out when the tables do not give appearances.
- `as_of`: ISO date (`YYYY-MM-DD`, not in the future) from the article's "As of match played ..." / `{{updated|...}}` line above the tables, or the fetch date when none is present.
- `source_url`: `https://en.wikipedia.org/wiki/...#Career_statistics` whose base page URL (without `#fragment`) is listed in `sources`.
- `revid`: integer MediaWiki revision id the numbers were read from.

### Pack data rules

`build_pack.py` applies these to every athlete it puts in a pack (`wikidata_map.normalise_for_pack`) and writes the result back to the draft; `validate.py` fails a pack that breaks one. Live lookups (section 7) apply the position and photo credit rules too, but not the URL or same-club ones.

- **Positions** use the sport's vocabulary in `wikidata_map.POSITIONS`. Soccer: goalkeeper; defender, centre-back, full-back, wing-back, sweeper; midfielder, defensive midfielder, central midfielder, attacking midfielder; forward, winger, centre-forward, striker. A sport with no vocabulary keeps its labels.
  1. An alias becomes its vocabulary position: `10` (Wikidata uses the number ten, `Q23806`) is attacking midfielder, `center-back` is centre-back.
  2. An archaic position (`wing half`, `centerhalf`, `half-back`, `inside forward`, `outside forward`) is dropped when a modern one is listed, otherwise replaced by its modern position (wing half and centerhalf, the 2-3-5 half-backs, by midfielder).
  3. A bare number is never a position. Duplicates go.
  4. A position comes just before its group (sweeper before defender, winger before forward, attacking midfielder before midfielder); otherwise Wikidata's order is kept.
- **Photo credit** is plain text, said once. Text Commons hides (`display: none`) is removed with the tags, and a credit that repeats itself back to back is kept once ("Unknown authorUnknown author" is "Unknown author"). A leading file name ("File:Name.jpg:") and a trailing "Author:" with no name are removed. A photo whose credit is empty after that gets "Unknown author"; a file with no author value at all still has no credit.
- **Photo URL** has no query string and is either the 960-pixel Commons thumbnail or the original file (see `photo.url` in section 7).
- **Same club, two items.** Two `club` spells with different `team_id` are one club when their names have the same stem and the spells touch. The stem is the name in lower case without accents, dots and the words FC, CF, AFC, SC, AC, IL, IF, IK, FK, BK, SK, club, clube, football, fotball, fotboll, fussball, futbol, futebol, calcio ("Kolbotn Fotball" and "Kolbotn IL" are both "kolbotn"; "FC Barcelona C" stays apart from "FC Barcelona"). Spells touch when they share a year (an end year equal to the other's start year counts) or when one has no dates. They merge into one spell: the dated, earlier-starting one (then the one with more appearances) keeps its team, kind and loan; dates span both, an open end staying open; each stat takes the larger of the two values, not the sum, because the two items usually describe the same seasons.

## 5a. Team overrides (featured packs)

`content/overrides/<sport>.json` holds curated fixes to an athlete's `teams` that must survive a rebuild: stats Wikidata lacks or has wrong, a national spell it lacks, duplicate or empty spells. `build_pack.py` applies them to a copy of each approved draft after the pack data rules (section 5), so `content/athletes/` keeps the raw Wikidata data and `pack.json` is always draft + rules + overrides. Never edit `pack.json` by hand: `validate.py` rebuilds each overridden athlete's `teams` and fails when the pack differs. Extra packs (4a) do not use overrides.

```json
{
  "schema_version": 1,
  "athletes": {
    "Q228616": {
      "source_url": "https://en.wikipedia.org/wiki/Marta_(footballer)",
      "revid": 1389389503, "revision_date": "2026-12-03", "retrieved": "2026-12-12",
      "teams": [
        {"op": "update", "match": {"team_id": "Q757014", "kind": "national", "start": "2002"},
         "stats": {"appearances": 214, "goals": 122}, "fields": {"end": "2024"},
         "source": "infobox", "as_of": "2024-08-10", "note": "infobox row 2002- Brazil"}
      ]
    }
  }
}
```

- `op` is `update` (replace `stats`, and set `fields`: `start`, `end` or `loan`), `add` (a whole `team` spell of kind `club` or `national`, inserted in `start` order) or `remove`.
- `match` is `{team_id, kind, start}`, plus `end` when two spells share the first three. It has to select exactly one spell of the draft, otherwise the build and `validate.py` fail.
- `source` is `infobox`, `wikidata` or `both`. `as_of` is the source's own "as of" date (the infobox's `club_update` / `national_team_update`), or `null` when it gives none. `note` says where the numbers come from.
- `stats` has `appearances` and `goals` as non-negative integers. Club numbers are league matches as the infobox gives them; `national` spells are senior teams only (under-age and Olympic teams stay `youth`).
- The entry has the article's `source_url`, the `revid` the numbers were read from, its `revision_date` and the `retrieved` date.
- `tools/content/career_stats.py` fetches the infobox and the Wikidata P54 spells (cached under `content/.cache/`, which is git-ignored) for finding the numbers. `tools/content/career_gaps.py` lists what is still empty. Pack `pack_version` goes up with the normal `build_pack.py` run.
- `tools/content/all_competitions.py` reads the career tables of a Wikipedia article: the club "Career total" row, its League columns and the senior international total. Besides `goals` and `appearances`, `all_competitions` holds `league_goals`, `league_appearances`, `country_goals` and `country_appearances` (all four or none). The card shows cups as total - league - country. A block without the four parts is not shown: the card falls back to league and country and says so.
- A table is used only when the article's infobox agrees: league matches and goals within 5% (or 3), and the country numbers within 3 caps and 2 goals, else the infobox's country numbers are taken (two national sides next to each other in one table misled the parser). A table older than 200 days with fewer matches than the infobox is not used, nor a total below the card's own goals.
- **Senior matches only.** Reserve sides (Barcelona B, Monaco II, Castilla), club youth sides, US college and Olympic teams stay in `teams` and on the timeline, but no goal total counts them: not the card's league + international number (`SeniorTeams.kt`), not `all_competitions` (its reserve rows are subtracted from Wikipedia's "Career total"). The name rule is `is_senior_team` in `tools/content/wikidata_map.py`; keep the two copies the same.
- `tools/content/refresh_totals.py` updates `all_competitions` and the running club and national spell of the featured players; `--all` does the totals of every drafted player and adds a block where the table qualifies. It holds a value that goes down or jumps too far (`HELD` lines). agent07 runs it daily, on Mondays with `--all` (`fandeck_totals.sh` in code7): changed numbers become a pull request that merges when the checks pass.
- `tools/content/refresh_awards.py` rewrites only `awards` and `birth_place` of the drafts from Wikidata. Labels the review dropped as vague stay out, and a list that would get shorter is held.
- `tools/content/rebuild_extras.py` copies awards, birthplaces and totals from the drafts into the extra packs and raises the version of each pack that changed.
- **Award corrections.** An entry in `content/overrides/<sport>.json` can hold `awards`: `{"op": "add" | "remove", "name", "years": ["2016"], "source_url", "note"}`. The year is that of the award's edition; a season award (Golden Boot, PFA, Pichichi) counts for the year the season ended. The major awards of the 60 featured players were checked against the awards' own pages on 2026-12-21.

## 6. Timeline (derived, not stored)

The app builds the timeline from one athlete. Each entry has a partial date, a kind and a text:

1. birth, from `birth_date`;
2. one "joined" entry per TeamSpell with a `start`;
3. one "left" entry per TeamSpell with an `end`, except when another spell at the same team starts in the same year;
4. one entry per Award with a `year`;
5. every Event;
6. death, from `death_date`.

Entries sort by date, oldest first. A year-only date sorts before a fuller date in the same year. Entries with the same date keep the order of the list above. Entries without a date are left out of the timeline and stay visible in the team and award lists.

## 7. Live lookup mapping (Wikidata to Athlete)

| Athlete field | Wikidata |
|---|---|
| `name`, `description` | English label and description |
| `sport` | `P641`, mapped through `wikidata_sport_qids` |
| `birth_date`, `death_date` | `P569`, `P570` with their precision |
| `birth_place` | label of `P19`; a town named by another statement when the preferred one is a hospital |
| `countries` | labels of `P1532` (country for sport) if present, else `P27` |
| `positions` | labels of `P413`, then the position rules of section 5 |
| `height_cm` | `P2048`, converted to centimetres |
| `teams` | `P54`, qualifiers `P580` start, `P582` end, `P1350` appearances, `P1351` goals; `loan` when qualifier `P1642` is loan (`Q2914547`) |
| `awards` | `P166`, one award per `P585` date of the statement (one statement often carries every year it was won) |
| `links` | `P2002` X, `P2003` Instagram, `P2013` Facebook, `P2397` YouTube channel, `P12361` Bluesky handle, `P856` official website, English Wikipedia sitelink |
| `photo` | `P18`, then Commons `imageinfo` with `extmetadata` for credit and licence |
| `intro` | Wikipedia REST summary of the English sitelink |

- All property and item ids in this table were checked against wikidata.org on 2026-12-01.
- Statements with deprecated rank, and statements with no value, are never used.
- For the history properties `P54` (teams), `P166` (awards) and `P413` (positions), use every remaining statement. Wikidata marks the current team as preferred, so keeping only preferred statements would drop the whole career (Lionel Messi is the fixture for this).
- For every other property, use only the preferred statements when there are any, otherwise all.
- A referenced item with no English label is left out (a team, award, position, place or country).
- Awards that are identical in name and year are listed once.
- `photo.url` is the `thumburl` Commons returns for `iiurlwidth=640`, without its query string. Commons serves thumbnails only at standard widths and answers 400 to any other width, 640 included (its 400 page says to use the standard thumbnail sizes), so for a 640 request it returns the 960-pixel step, or the original file when that is narrower than 960 pixels. Never build a `640px-` URL by hand.
- The photo credit follows the credit rule of section 5. The app's port of both rules is `data/wikidata/DataRules.kt`, tested with the Python original against `fixtures/rules/data_rules.json`.
- The reference implementation is `tools/content/wikidata_map.py`. For the recorded fixtures in `shared/src/androidHostTest/resources/fixtures/`, the app's mapper must produce exactly the Athlete in `expected/athlete_<qid>.json`.
- `kind` for a team is decided from its English label, because team items use a different class per sport (checked: Argentina national football team, India national cricket team). Test in this order: `youth` when the label matches `under-\d+` or `\bU-?\d{2}\b` (case-insensitive); `national` when it contains the word `national`; otherwise `club`.
- Live results always have `reviewed: false`, empty `facts` and empty `events`.

## 8. Request rules for Wikimedia

- Every request sends `User-Agent: FanDeck/<versionName> (https://github.com/agent7jacob-7177/fandeck-android)`.
- At most 3 requests in flight. On `429` or `503`, wait for `Retry-After` (5 seconds if absent) and retry once.
- Search: `action=query&list=search&srsearch=<term> haswbstatement:P31=Q5 haswbstatement:P641` on `www.wikidata.org/w/api.php`.
- Entities: `action=wbgetentities`, at most 50 ids per call. Team, place, country, position and award labels are fetched in one batched call per athlete.
- A fetched athlete is cached on the device for 7 days.
