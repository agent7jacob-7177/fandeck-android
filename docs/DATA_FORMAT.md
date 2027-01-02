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
- **Sport id**: lower-case ASCII with underscores. Known ids: `soccer`, `cricket`, `baseball`, `basketball`, `tennis`, `american_football`, and `other` for everything else.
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
- `packs`, `extra_packs` and `club_decks` stay soccer only. The five other sports use `sport_packs` (below).
- A sport entry may carry `card_profiles`, which says which numbers its card shows (section 5c). It is optional and soccer has none: the soccer card is unchanged.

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

### `sport_packs` (optional)

```json
"sport_packs": [
  {
    "sport": "cricket",
    "pack_id": "cricket-stars",
    "pack_version": 1,
    "count": 60,
    "path": "cricket/stars.json",
    "title": "Cricket stars",
    "featured": true
  },
  {
    "sport": "basketball",
    "pack_id": "basketball-nba-2026-27",
    "pack_version": 1,
    "count": 450,
    "path": "basketball/nba-2026-27.json",
    "title": "NBA 2026-27",
    "featured": false
  }
]
```

Every pack of `cricket`, `basketball`, `tennis`, `baseball` and `american_football`, the featured star pack and the league, cup and tournament packs. Soccer is not listed here. The key may be missing or empty.

| Field | Type | Required | Notes |
|---|---|---|---|
| `sport` | sport id | yes | One of the five sports above, and listed in `sports` |
| `pack_id` | string | yes | `^[a-z0-9][a-z0-9-]{0,63}$`, unique in `sport_packs`, and not equal to any `pack_id` of `extra_packs` or `deck_id` of `club_decks`. The app's file name for the pack and its id in the deck choice |
| `pack_version` | integer | yes | Only goes up, for this pack on its own |
| `count` | integer | yes | Number of athletes in the file |
| `path` | string | yes | Relative to the base URL, `<sport>/<name>.json`; the first part equals `sport`; never `pack.json`, never `..` or a leading `/` |
| `title` | string | yes | Shown in the app's deck choice |
| `featured` | boolean | yes | `true` for the sport's star pack. At most one `true` per sport; none is allowed |

Sport packs are never bundled in the app: there is no `bundled` field.

**Why a new key and not `packs` or `extra_packs`.** Released apps deal every sport they find in `packs` among the soccer cards, and they download every entry of `packs`. A pack of a new sport that they cannot parse (a decimal in `stats`, an unknown shape) marks the whole update failed, and then the index is never installed, so new soccer entries stop arriving too. One pack they cannot parse stops their index from updating. Unknown keys are ignored by them (`ignoreUnknownKeys`), so `sport_packs` is invisible to every released app, and soccer keeps updating as before.

App rules for sport packs:

- Every sport is on by default, for new and for existing users. The user can switch a sport off. A sport switched off is not downloaded, and its packs are not dealt, searched or listed.
- Featured packs (`featured: true`) of sports that are on download by default, when the index lists a higher `pack_version` than the installed copy.
- League packs (`featured: false`) download when the user opens that deck in the deck choice, and are then kept up to date like the featured packs.
- A pack is installed only if it parses, its `pack_id` and `sport` match the index entry, `athletes` is not empty and its `pack_version` is higher than the installed copy's. It is stored as downloaded at `files/content/sport/<pack_id>.json`; offline, or when a download fails, the last good copy stays.
- A failed sport pack never blocks the index or the other packs. The index is installed after the soccer packs as before, whether or not any `sport_packs` download failed; a sport pack that failed is tried again at the next update. A sport pack the installed index no longer lists is not loaded.
- Athletes are merged by `id` within one sport: a featured pack athlete wins over the same QID in a league pack, and between two league packs the `pack_id` that sorts first wins. One person is one card per sport.
- The featured deal draws only `reviewed: true` athletes, from the featured packs of the sports that are on. A league pack is dealt only when the user picks it as the deck.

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

## 4b. Sport pack file

```json
{
  "schema_version": 1,
  "pack_id": "cricket-stars",
  "pack_version": 1,
  "sport": "cricket",
  "title": "Cricket stars",
  "generated_at": "2026-12-22T00:00:00Z",
  "licence": "CC BY-SA 4.0",
  "athletes": [ { "...": "Athlete, section 5" } ]
}
```

The shape of an extra pack file (4a), for a pack listed in `sport_packs`. `pack_id`, `sport` and `title` must equal the index entry's, and every athlete's `sport` equals the file's `sport`. A featured pack follows the rules of a featured pack (section 4): every athlete `reviewed: true`, `review.status` `approved`, at least 3 facts. A league pack follows 4a, except that `team` is optional (when present, the deck's team filter groups by it).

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
| `all_competitions` | AllCompetitions | no | Career totals across all club competitions plus senior international. Soccer only |
| `stats_revid` | integer | no | Soccer only. The Wikipedia revision the running club and national spells were last read from (`tools/content/refresh_totals.py`); for featured players the override entry's `revid` (section 5a) |
| `plays` | string | no | Tennis only: `Right-handed` or `Left-handed`; the card shows it before the country |
| `career_stats` | array of CareerStats | no | Numbers by scope, for the five sports other than soccer (section 5b). Left out when there are none |
| `signature` | Signature | no | Pack only. What the player is known for: a shout, a phrase or a gesture (`docs/CARD_FEEL.md`, section 5). Left out when there is none with a reliable source |

**The sport of a card comes from the player list** (`content/lists/<sport>.csv`), never from Wikidata. A person can be an athlete in two sports on Wikidata (Patrick Mahomes) and is then one card in each list's sport, with that sport's `positions` and `career_stats` only.

**Text**: `{"text": "...", "source_url": "https://en.wikipedia.org/wiki/...", "licence": "CC BY-SA 4.0"}`

**Signature**

```json
{
  "words": "SIUUU!",
  "note": "His shout after a goal, since 2013",
  "style": "shout",
  "sound": "crowd_siuuu",
  "source_url": "https://example.org/article"
}
```

- `words` (1 to 16 characters), `note` (1 to 40 characters, one line, no full stop), `style` (`shout`, `soft`, `stomp`) and `source_url` are required. An unknown `style` is shown as `soft`.
- `sound` is optional: the name of a file in `files/sounds/signature/`, without `.wav` (lower case letters, digits and `_`). An app that lacks the file shows the line without sound.
- `source_url` is https, names the signature as the player's own habit (a one-off does not count), and also stands in the athlete's `sources`.
- The same player carries the same `signature` in every pack. The list it comes from is `content/signatures/<sport>.csv`.
- An invalid `signature` is dropped by the app, never the athlete or the pack.

**Photo**

```json
{
  "url": "https://upload.wikimedia.org/...",
  "page_url": "https://commons.wikimedia.org/wiki/File:...",
  "credit": "Jane Doe",
  "licence": "CC BY-SA 4.0",
  "licence_url": "https://creativecommons.org/licenses/by-sa/4.0/",
  "focus": {"x": 0.5, "y": 0.3}
}
```

`focus` is optional: the centre of the face as a fraction of the picture's width and height, each 0 to 1 (0,0 is the top left). The card crops around it, as far as the picture allows and never showing empty space; without it the crop is the fixed one (top-centre). It exists for the five sports other than soccer only; soccer photos never carry it. `validate.py` checks that both values are numbers from 0 to 1. Contract fixture: `docs/fixtures/multi_sport/photo_focus.json`. Two sources: `content/photos/chosen.json` may give an entry a hand-set `"focus": {"x": .., "y": ..}`, which `fetch.py` copies to the photo it chose; and `tools/content/photo_focus.py <sport>` fills the rest by face detection, leaving it out (and listing the athlete for a manual check) when it finds no face, or several of about the same size, and never overwriting a focus that is set.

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

**Review**: `{"status": "approved", "checked_by": "model name", "approved_by": "owner", "flags": []}`. `status` is `draft`, `checked` or `approved`. `drafted_by`, `checked_by`, and `approved_by` use neutral model or role names (e.g. `"owner"`, `"qwen3.6-35b-a3b"`, `"claude-sonnet"`), never personal names or machine hostnames.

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

`content/overrides/<sport>.json` holds curated fixes to an athlete's `teams` that must survive a rebuild: stats Wikidata lacks or has wrong, a national spell it lacks, duplicate or empty spells. `build_pack.py` applies them to a copy of each approved draft after the pack data rules (section 5), so `content/athletes/` keeps the raw Wikidata data and `pack.json` is always draft + rules + overrides. Never edit `pack.json` by hand: `validate.py` rebuilds each overridden athlete's `teams` and fails when the pack differs. Extra packs (4a) and sport packs do not use team overrides; their award corrections are described below.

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
- The entry has the article's `source_url`, the `revid` of the revision its running spells were last read from, its `revision_date` and the `retrieved` date.
- `tools/content/career_stats.py` fetches the infobox and the Wikidata P54 spells (cached under `content/.cache/`, which is git-ignored) for finding the numbers. `tools/content/career_gaps.py` lists what is still empty. Pack `pack_version` goes up with the normal `build_pack.py` run.
- `tools/content/all_competitions.py` reads the career tables of a Wikipedia article: the club "Career total" row, its League columns and the senior international total. Besides `goals` and `appearances`, `all_competitions` holds `league_goals`, `league_appearances`, `country_goals` and `country_appearances` (all four or none). The card shows cups as total - league - country. A block without the four parts is not shown: the card falls back to league and country and says so.
- A table is used only when the article's infobox agrees: league matches and goals within 5% (or 3), and the country numbers within 3 caps and 2 goals, else the infobox's country numbers are taken (two national sides next to each other in one table misled the parser). A table older than 200 days with fewer matches than the infobox is not used, nor a total below the card's own goals.
- **Senior matches only.** Reserve sides (Barcelona B, Monaco II, Castilla), club youth sides, US college and Olympic teams stay in `teams` and on the timeline, but no goal total counts them: not the card's league + international number (`SeniorTeams.kt`), not `all_competitions` (its reserve rows are subtracted from Wikipedia's "Career total"). The name rule is `is_senior_team` in `tools/content/wikidata_map.py`; keep the two copies the same.
- `tools/content/refresh_totals.py` updates `all_competitions` and the running club and national spell of the featured players; `--all` does the totals and running spells of every drafted player (spells of players outside the featured pack in the athlete file) and adds a block where the table qualifies. `--first-reading` accepts, for a player without `stats_revid`, a spell's larger rise or goals without a new match, and names every held spell. A spell is held when the infobox row names another team: after a move within one year both have the same start year. Outside the override file a spell is also held when its goals would lift the card's above `all_competitions.goals`, which `validate.py` refuses. It holds a value that goes down or jumps too far (`HELD` lines). When an infobox row holds a club's all-competitions numbers by mistake, the league numbers come from the career table. A scheduled daily job runs it, on Mondays with `--all` (`fandeck_totals.sh` in code7): changed numbers become a pull request that merges when the checks pass.
- `tools/content/refresh_awards.py` rewrites only `awards` and `birth_place` of the drafts from Wikidata. Labels the review dropped as vague stay out, and a list that would get shorter is held.
- `tools/content/rebuild_extras.py` copies awards, birthplaces and totals from the drafts into the extra packs, the team spells of players who are also in the featured pack from there, the running spells' numbers of everyone else from the drafts, and `stats_revid`, and raises the version of each pack that changed in more than `stats_revid`. For a soccer player in an extra pack who is also in the World Cup pack (`content/athletes/soccer-wc2026/`) and not in the featured pack, it also syncs senior `national` spells (`kind` `national`, matched by `team_id`) from the World Cup draft: missing spells are inserted in `start` date order (with `source`, `as_of`, `source_url` and `revid`), and when both have different numbers the one with the newer `as_of` wins (if neither has `as_of`, nothing changes and the player is listed). Youth (`kind` `youth`) and club spells stay as they are.
- **Award corrections.** An entry in `content/overrides/<sport>.json` can hold `awards`: `{"op": "add" | "remove", "name", "years": ["2016"], "source_url", "note"}`. The year is that of the award's edition; a season award (Golden Boot, PFA, Pichichi) counts for the year the season ended. The major awards of the 60 featured players were checked against the awards' own pages on 2026-12-21. `rebuild_extras.py` applies them to the extra packs and `build_pack.py --build-sport-pack` to the sport packs; `validate.py` fails a featured soccer pack or a sport pack that lacks them.

## 5b. Career stats (cricket, basketball, tennis, baseball, American football)

```json
"career_stats": [
  {
    "scope": "ODI",
    "stats": {"runs": "15449", "batting_average": "58.74"},
    "as_of": "2026-12-14",
    "source_url": "https://en.wikipedia.org/wiki/Virat_Kohli",
    "revid": 1392413243
  }
]
```

One block per scope (a format, a league, "Singles"). A block has:

- `scope`: one of the sport's allowed scopes below. At most one block per scope.
- `stats`: a map from the sport's stat keys to strings. The value is plain text exactly as the source shows it, without thousands separators (`"9230"`, not `"9,230"`). Decimals keep the source's form: `".291"` stays `".291"` (no leading zero added), `"2.61"`, `"130.5"`. A win-loss record is written with an ASCII hyphen: `"33-19"`, never an en dash. A missing value is left out of the map, never `""`, never `"0"` for unknown. The map may be empty only if the block is left out instead.
- `as_of`: partial date the numbers are current to. A date when the source gives one ("As of 14 December 2026"). When it names a season or a year ("through 2025-26", "to 2026 week 15"), the year in which the last counted season ended, or the season's own year while it is being played (`"2026"`). When the source gives none, the date of the revision read.
- `through` (optional): the period as the card words it, when `as_of` cannot say it: `"2025–26"`, `"2026 week 15"`. The card shows it in place of the `as_of` date ("NBA regular season, through 2025–26").
- `source_url`: the Wikipedia article (a `#fragment` is allowed) whose base URL is listed in `sources`.
- `revid`: integer MediaWiki revision id the numbers were read from.

`TeamSpell.stats` stays whole numbers and is not used for these five sports. `all_competitions` is not used for them.

Stat key kinds: `count` (a whole or half number that adds up, e.g. runs, sacks `130.5`), `average` (an average, rate or rating), `record` (win-loss, ranking). Only `count` keys may be summed over scopes or keys by a card profile (section 5c); an `average` or `record` never is.

The sport's scopes and keys are the whole list: a key or scope not listed is invalid. A card shows what it covers and the `as_of` date.

### Cricket

**Scopes:** `Test`, `ODI`, `T20I` (women's formats use the same names. No IPL or other league scope).

| key | label | kind |
|---|---|---|
| `matches` | Matches | count |
| `runs` | Runs | count |
| `hundreds` | Hundreds | count |
| `batting_average` | Batting average | average |
| `wickets` | Wickets | count |
| `bowling_average` | Bowling average | average |
| `five_wicket_hauls` | 5-wicket hauls | count |

### Basketball

**Scopes:** `NBA`, `WNBA` (regular season).

| key | label | kind |
|---|---|---|
| `games` | Games | count |
| `points_per_game` | Points per game | average |
| `rebounds_per_game` | Rebounds | average |
| `assists_per_game` | Assists | average |

### Tennis

**Scopes:** `Singles`, `Ranking` (only `current_ranking`; its `as_of` is the date of that ranking, which differs from the date of the singles numbers).

| key | label | kind |
|---|---|---|
| `australian_open_titles` | Australian Open titles | count |
| `french_open_titles` | French Open titles | count |
| `wimbledon_titles` | Wimbledon titles | count |
| `us_open_titles` | US Open titles | count |
| `singles_titles` | Singles titles | count |
| `win_loss` | Won-lost | record |
| `best_ranking` | Best ranking | record |
| `current_ranking` | World No. | record |

`current_ranking` is not a profile tile: the card shows it with its date in the line where other sports show the current team ("World No. 3 · 9 Nov 2026"). Left out for retired players. `best_ranking` is the number (`"1"`); the card shows it as "No. 1". A Grand Slam title count of a tournament the player never won is `"0"` when the source says so. A card profile may sum the four Grand Slam keys and counts a missing one as 0. `tools/content/sport_stats.py` writes `"0"` when the infobox gives a best result short of a title.

### Baseball

**Scopes:** `MLB`, `NPB`.

| key | label | kind |
|---|---|---|
| `home_runs` | Home runs | count |
| `batting_average` | Batting average | average |
| `rbi` | RBI | count |
| `hits` | Hits | count |
| `win_loss` | Won-lost | record |
| `era` | Earned run average | average |
| `strikeouts` | Strikeouts | count |

### American football

**Scopes:** `NFL`.

| key | label | kind |
|---|---|---|
| `games` | Games | count |
| `passing_yards` | Passing yards | count |
| `passing_touchdowns` | Passing touchdowns | count |
| `passing_interceptions` | Interceptions thrown | count |
| `passer_rating` | Passer rating | average |
| `rushing_yards` | Rushing yards | count |
| `rushing_touchdowns` | Rushing touchdowns | count |
| `carries` | Carries | count |
| `receiving_yards` | Receiving yards | count |
| `receiving_touchdowns` | Receiving touchdowns | count |
| `receptions` | Receptions | count |
| `tackles` | Tackles | count |
| `sacks` | Sacks | count |
| `interceptions` | Interceptions | count |
| `forced_fumbles` | Forced fumbles | count |

Honours (Pro Bowls, titles, MVPs, All-Star selections) are not `career_stats`. They are `awards`, one entry per year, and a card profile counts them (section 5c).

## 5c. Card profiles

`card_profiles` is a list in a sport's entry of `sports` (section 3). It says which numbers the card shows for which kind of player. The soccer entry has none.

```json
"card_profiles": [
  {
    "id": "bowler",
    "positions": ["bowler"],
    "covers": "Internationals",
    "hero": [
      {"key": "wickets", "label": "Wickets", "scopes": ["Test", "ODI", "T20I"], "combine": "sum", "split": true}
    ],
    "tiles": [
      {"key": "matches", "label": "Matches", "scopes": ["Test", "ODI", "T20I"], "combine": "sum"},
      {"key": "bowling_average", "label": "Test average", "scopes": ["Test"], "combine": "single"}
    ]
  }
]
```

| Field | Type | Required | Notes |
|---|---|---|---|
| `id` | string | yes | Unique in the sport |
| `positions` | array of string | yes | Positions or position groups (section 5d) this profile applies to. Empty = the default profile. At most one default, and it is last |
| `covers` | string | no | Text under the numbers, shown with the `as_of` date. With a summed hero it is used only when the athlete has a block for every scope of that hero; otherwise the card names the scopes it added ("Test and ODI"), since some articles leave out a format. `{scope}` becomes the scope the number came from. Without it the card shows the scope names |
| `hero` | array, 1 or 2 | yes | The large numbers |
| `tiles` | array, 0 to 6 | yes | The smaller numbers, in order. One row of 3, or two rows with one hero (basketball), as in `docs/design/multi-sport/cards.jpg` |

A **hero** or **tile** is one of:

- `{"key", "label", "scopes", "combine", "split"}`: `key` is one stat key of the sport; `scopes` is a non-empty list of that sport's scopes; `combine` is `sum` (add the key over the athlete's blocks in `scopes`) or `single` (the value from the first scope in `scopes` the athlete has); `split` (hero only, default `false`) shows the parts, one per scope, under a sum.
- hero only: `{"keys": [{"key", "label"}, ...], "label", "scopes", "combine": "sum", "split"}`: adds several keys of one scope (tennis: the four Grand Slams); `split` shows one part per key, with the key's `label` as the part's name. When the sum is 0 the card leads with the first tile that is not 0 instead (tennis: singles titles, else the won–lost record), and that tile is not repeated.
- tile only: `{"awards": ["<Award name>", ...], "label"}`: the number of entries in `awards` whose name is one of the list (e.g. the American and National League MVP). With none, the tile is skipped. The content tools must write exactly these names; a tile whose names no athlete of the sport has is a validation warning (task B8).

Rules:

- `sum` is allowed only for `count` keys. Averages, rates, ratings and records are `single`, always.
- A sum is shown only if every block of the athlete in `scopes` has the key (a scope the athlete has no block for adds nothing). Otherwise the number is left out; it is never a partial total presented as the whole. The exception is the tennis Grand Slam keys (section 5b), where a missing key counts as 0.
- A number the athlete does not have is left out and the tile is skipped. Nothing is guessed.
- How numbers are written: digits grouped with commas; a win-loss record with an en dash (`329–70`); a ranking as `No. 1`; averages exactly as stored. A split leaves out parts that are 0 only for the Grand Slams.
- The text under the numbers ends with how current they are: `, through <through>` when one scope names a period (`, to <through>` when it names a week), else `, through <year>` for a year-only `as_of`, else ` · 14 Dec 2026` with the latest `as_of` of the scopes added.
- The profile for an athlete is the first one in the list whose `positions` contains one of the athlete's positions or the group of one of them; otherwise the default; otherwise the card has no stats block.

## 5d. Positions of the five sports

Same style as the soccer vocabulary (section 5, pack data rules): lower case, a position may name a group, and a position comes just before its group in an athlete's `positions`. The group is optional in an athlete's list. Tennis has no positions: `positions` is `[]`.

### Cricket

| position | group |
|---|---|
| `batter` | |
| `opening batter` | `batter` |
| `top-order batter` | `batter` |
| `middle-order batter` | `batter` |
| `lower-order batter` | `batter` |
| `bowler` | |
| `fast bowler` | `bowler` |
| `medium-pace bowler` | `bowler` |
| `spin bowler` | `bowler` |
| `all-rounder` | |
| `batting all-rounder` | `all-rounder` |
| `bowling all-rounder` | `all-rounder` |
| `wicket-keeper` | |

### Basketball

| position | group |
|---|---|
| `guard` | |
| `point guard` | `guard` |
| `shooting guard` | `guard` |
| `forward` | |
| `small forward` | `forward` |
| `power forward` | `forward` |
| `center` | |

### Baseball

| position | group |
|---|---|
| `pitcher` | |
| `starting pitcher` | `pitcher` |
| `relief pitcher` | `pitcher` |
| `closer` | `pitcher` |
| `catcher` | |
| `infielder` | |
| `first baseman` | `infielder` |
| `second baseman` | `infielder` |
| `third baseman` | `infielder` |
| `shortstop` | `infielder` |
| `outfielder` | |
| `left fielder` | `outfielder` |
| `center fielder` | `outfielder` |
| `right fielder` | `outfielder` |
| `designated hitter` | |
| `two-way player` | |

### American football

| position | group |
|---|---|
| `quarterback` | |
| `running back` | |
| `fullback` | `running back` |
| `wide receiver` | |
| `tight end` | |
| `offensive lineman` | |
| `offensive tackle` | `offensive lineman` |
| `offensive guard` | `offensive lineman` |
| `center` | `offensive lineman` |
| `defensive lineman` | |
| `defensive end` | `defensive lineman` |
| `defensive tackle` | `defensive lineman` |
| `linebacker` | |
| `inside linebacker` | `linebacker` |
| `outside linebacker` | `linebacker` |
| `defensive back` | |
| `cornerback` | `defensive back` |
| `safety` | `defensive back` |
| `kicker` | |
| `punter` | |

## 6. Timeline (derived, not stored)

The app builds the timeline from one athlete. Each entry has a partial date, a kind and a text:

1. birth, from `birth_date`;
2. one "joined" entry per TeamSpell with a `start`;
3. one "left" entry per TeamSpell with an `end`, except when another spell at the same team starts in the same year;
4. one entry per Award with a `year`;
5. every Event;
6. death, from `death_date`.

Entries sort by date, oldest first. A year-only date sorts before a fuller date in the same year. Entries with the same date keep the order of the list above. Entries without a date are left out of the timeline and stay visible in the team and award lists.

Tennis has no clubs: `teams` may be empty, the card shows the country (`countries`), and the timeline is built from birth, `awards`, `events` and death only. Every other sport with an empty `teams` list is treated the same way.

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
- `kind` for a team is decided from its English label, because team items use a different class per sport (checked: Argentina national football team, India national cricket team). Test in this order: `youth` when the label matches `under-\d+` or `\bU-?\d{2}\b` (case-insensitive); `youth` when it contains the word `national` and also matches `\b(?:B|C|A2|youth|League XI)\b|\bA['’](?!\w)` (B, C, A' and A2 national sides, unnumbered youth sides, league selections: none of them count as senior caps); `national` when it contains the word `national`; otherwise `club`.
- Live results always have `reviewed: false`, empty `facts` and empty `events`.

## 8. Request rules for Wikimedia

- Every request sends `User-Agent: FanDeck/<versionName> (https://github.com/agent7jacob-7177/fandeck-android)`.
- At most 3 requests in flight. On `429` or `503`, wait for `Retry-After` (5 seconds if absent) and retry once.
- Search: `action=query&list=search&srsearch=<term> haswbstatement:P31=Q5 haswbstatement:P641` on `www.wikidata.org/w/api.php`.
- Entities: `action=wbgetentities`, at most 50 ids per call. Team, place, country, position and award labels are fetched in one batched call per athlete.
- A fetched athlete is cached on the device for 7 days.
