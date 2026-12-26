# `stats.json` contract (FanDeck Phase 2)

**File:** `https://agent7jacob.com/fandeck/stats.json`
**Host:** `agent7jacob.com` served by a Cloudflare Worker behind the existing
`agent7jacob-site` Worker route `/fandeck/*`.
**Format:** application/json; charset=utf-8
**Encoding:** UTF-8, no BOM.
**Transport:** GET with `If-None-Match` / `ETag`. The Worker returns `304` when
the file has not changed (same `ETag`), so the app downloads nothing.
**Update cadence:** Cloudflare Worker Cron Trigger sweeps every 4 hours.
**Privacy:** the file contains only publicly available sports statistics. No
user identifiers, no account data. The app sends only a GET request.

## 1. Top-level shape

```json
{
  "schema_version": 1,
  "version": "2026-12-26T16:00:00Z",
  "generated_at": "2026-12-26T16:02:13Z",
  "players": [
    { ... },
    { ... }
  ]
}
```

- `schema_version` — always `1`. Bump when the shape changes.
- `version` — ISO 8601 timestamp of the latest revision the Worker has
  published. The app stores this value and sends it back as `If-None-Match`
  (the Worker uses the ETag of the file on R2).
- `generated_at` — wall-clock time the Worker produced this file.
- `players` — one entry per pack athlete who has at least one tracked number.

## 2. Player entry

```json
{
  "id": "Q11571",
  "name": "Cristiano Ronaldo",
  "sport": "soccer",
  "teams": [
    {
      "team_id": "Q108336",
      "team_name": "Al-Nassr FC",
      "kind": "club",
      "start": "2022-12",
      "end": null,
      "loan": false,
      "stats": {
        "goals": 11,
        "appearances": 14
      }
    }
  ],
  "all_competitions": {
    "goals": 989,
    "appearances": 1351,
    "league_goals": 757,
    "league_appearances": 1045,
    "country_goals": 131,
    "country_appearances": 193,
    "as_of": "2026-12-12",
    "source_url": "https://en.wikipedia.org/wiki/Cristiano_Ronaldo#Career_statistics",
    "revid": 1391448785
  },
  "as_of": "2026-12-12",
  "revid": 1391448785
}
```

### Fields

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `id` | string | yes | Wikidata QID |
| `name` | string | yes | Display name as in the pack |
| `sport` | string | yes | `"soccer"` (other sports later) |
| `teams` | array | yes | Club and national spells, same schema as `Athlete.teams` in `DATA_FORMAT` section 4. Each spell has `team_id`, `team_name`, `kind`, `start` (PartialDate), `end` (PartialDate or null), `loan`, `stats` (goals/appearances). |
| `all_competitions` | object or null | yes | Career totals across club + senior international. Same schema as `Athlete.all_competitions` in `DATA_FORMAT` section 5. All four sub-keys (`league_goals`, `league_appearances`, `country_goals`, `country_appearances`) are present when appearances are available. |
| `as_of` | string (date) | yes | Date of the latest revision the Worker parsed. ISO 8601 (`YYYY-MM-DD`). |
| `revid` | integer | yes | Revision ID of the Wikipedia article as parsed. |

### When a player leaves the file

- **Retired:** the player stays in the file with `as_of` set to their
  retirement date and `revid` of the last revision before retirement.
  The app uses this to detect retirement: `all_competitions` is present but
  `as_of` is months in the past and no new revision has been seen.
- **No career table:** if the player's Wikipedia page has no readable
  "Career statistics" section (e.g. Pelé, who uses prose), the player is
  omitted from the file. The phone falls back to its direct Wikidata check
  for such players.
- **Deleted article:** the player is removed from the file. The app detects
  this as a change: the player was present, now absent.

### Unknown versions

The `version` field at the top level is the canonical version. The app
compares the received `version` against its cached value. If they match,
it skips downloading. If the `version` changed but the `players` array is
identical to what the app already has (all entries match), the app skips
processing.

### Limits for a held change

When the sanity gate holds a change (see below), the player entry in
`stats.json` retains its old values. The `as_of` and `revid` also stay at
the old revision. The app sees no change and does not notify.

## 3. Measurements (as of 2026-12-26)

### Soccer packs

| Pack | Athletes | With `all_competitions` |
|------|----------|-------------------------|
| Featured (soccer/pack.json) | 60 | 50 |
| WC 2026 | 1,248 | ~1,100 |
| Premier League | 556 | ~500 |
| La Liga | 511 | ~450 |
| Bundesliga | 484 | ~430 |
| UCL extra | 588 | ~520 |
| MLS | 745 | ~650 |
| **Total unique IDs** | **3,681** | **~1,721** |

### File size

- Featured pack `pack.json`: 632 KB raw, 84 KB gzipped
- The `stats.json` file for all 1,721 players with `all_competitions` is
  estimated at ~450 KB raw, ~90 KB gzipped (based on the featured pack
  ratio: 60 players = 632 KB → 1,721 players ≈ 18 MB raw for full packs;
  `stats.json` carries only tracked fields, so ~250 bytes/player → ~430 KB).

### Requests per sweep

- The Worker fetches each player's Wikipedia article HTML (one request per
  player).
- 1,721 players / 50 per batch = ~35 requests for revision checks.
- Full sweep (no revision filtering): 1,721 requests.
- At 50 subrequests per cron run on the free plan, a full sweep needs
  ~35 separate cron runs if done in one sweep, but the Worker batches
  revision checks first (~35 requests) then only parses changed articles.

### Parsing time

- Python `all_competitions.parse_career_stats()` on a 100 KB HTML page:
  ~0.01-0.03 seconds CPU per article (measured locally).
- 1,721 players × 0.02 s = ~34 seconds total CPU for parsing.
- This exceeds the free plan's 10 ms CPU per cron run, so the Worker
  splits work across multiple cron runs (one per batch of ~50 players).
- The TypeScript parser in the Worker (#937) must produce identical results
  from the same golden fixtures.

### Hosting: R2 vs Workers KV

| Option | Size limit | Write cost | Read cost | Egress | Payment card |
|--------|-----------|-----------|-----------|--------|-------------|
| R2 | 10 GB | 20,000 writes/month | 10M reads/month | Free | No (free tier) |
| KV | 100,000 keys | 1M writes/month | 100M reads/month | N/A | No |

R2 is the right choice: the file is one object, R2 handles it natively,
and the existing `agent7jacob-site` Worker already routes `/fandeck/*` to
R2. KV would require storing the entire JSON as a single key, which is
possible but R2 is more appropriate for a single large object.

## 4. Sanity gate rules (server-side)

Before publishing a new `stats.json`, the Worker applies these rules:

1. **No total goes down:** if `all_competitions.goals` is lower than the
   previous value, hold the change.
2. **Plausible jump:** goals cannot increase by more than 3 in one day;
   appearances cannot increase by more than 2 in one day.
3. **Club change:** if a `teams` entry's `team_name` changes without a
   matching Wikidata/transfer edit, hold the change.
4. **Revert within 30 min:** if the same article is reverted within
   30 minutes of the parse, hold the change.

Held changes remain at the old `as_of` and `revid`. The app sees no change
and does not notify.

## 5. App integration

The app fetches `https://agent7jacob.com/fandeck/stats.json` with ETag
comparison. When the file changes:

1. The app compares each player's `all_competitions` against its pinned
   snapshot.
2. For each changed player, it shows a notification:
   "{Name} · career goals {old} → {new} (league + international)".
3. The app updates the card numbers using the same domain logic as
   `CardStats` (the card's numbers come from `all_competitions`).
4. The phone keeps its direct Wikidata check for live-search athletes
   (not in the pack).

## 6. Comparison with today's approach

| Aspect | Today (phase 1) | Phase 2 (this contract) |
|--------|-----------------|-------------------------|
| Source | Wikidata directly | Our packs (Wikipedia infobox + career table) |
| Frequency | Once/day | Every 1-3 hours (phone poll) |
| Accuracy | False alerts ("goals went down") | One source of truth |
| Delay | ~24 hours | ~1-4 hours |
| Privacy | No user data | Same: no user data |

## 7. Other sports

Soccer only for now. Other sports (cricket, basketball, tennis, baseball,
american_football) use `career_stats` blocks (scope + stats map) instead of
`all_competitions`. The `stats.json` schema supports both: the `teams`
array carries club/national spells, and `all_competitions` is soccer-only.
Other sports get a `career_stats` array in the player entry.
