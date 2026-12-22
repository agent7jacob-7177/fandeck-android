# Curated lists

One CSV per list, read by the pipeline tools (`tools/content/fetch.py`, `draft_facts.py`). The format of the core columns is in `docs/DATA_FORMAT.md`: `qid,name,group,gender,note`.

## soccer.csv

The featured soccer pack (60 people, bundled with the app).

## wc2026.csv

Every player in the 48 squads of the 2026 FIFA World Cup (men's), for the separate downloadable `soccer-wc2026` pack: 1,248 rows, 26 per team. Players who are also in `soccer.csv` are listed here too; the app dedupes by QID.

Core columns as in `soccer.csv` (`group` is `current`, `gender` is `male`; `note` records injury replacements as `replacement for <player> (withdrew injured)`), followed by extra columns the pipeline tools ignore:

| column | meaning |
|---|---|
| `team` | national team, as the Wikipedia section heading names it |
| `squad_number` | shirt number in the final squad list |
| `position` | `GK`, `DF`, `MF` or `FW`, per FIFA's official squad list |
| `club` | club listed for the player at the start of the tournament |
| `enwiki` | English Wikipedia article title the squad list links to (the QID comes from its `wikibase_item`) |

Source: English Wikipedia, [2026 FIFA World Cup squads](https://en.wikipedia.org/wiki/2026_FIFA_World_Cup_squads) (CC BY-SA); QIDs from Wikidata (CC0).

Rebuild and check:

```
python3 tools/content/wc2026_squads.py build            # fetch, resolve, write, then check
python3 tools/content/wc2026_squads.py check            # 48 teams, counts, one QID per row, no duplicates,
                                                        # and live Wikidata: P31=Q5, P106 footballer or P641 football
python3 tools/content/wc2026_squads.py check --offline  # skip the Wikidata calls
```

### The pack built from it (task 535)

Drafts live apart from the featured pack's, in `content/athletes/soccer-wc2026/<qid>.json`, so a player who is in both lists keeps his reviewed featured file. The pipeline is the featured pack's, with list and directory parameters:

```
python3 tools/content/fetch.py --list wc2026.csv --out-dir soccer-wc2026 --skip-existing
FANDECK_LLM_URL=http://localhost:8336/v1 python3 tools/content/draft_facts.py \
    --list wc2026.csv --athletes-dir soccer-wc2026 --skip-drafted     # or --qids-file SHARD per model host
python3 tools/content/check_extra.py --list wc2026.csv --athletes-dir soccer-wc2026 \
    --report content/review/wc2026_check --today YYYY-MM-DD
python3 tools/content/build_pack.py --build-extra soccer/wc2026.json --athletes-dir soccer-wc2026 \
    --list wc2026.csv --pack-id soccer-wc2026 --title "World Cup 2026" --strip-evidence
python3 tools/content/validate.py --extra soccer/wc2026.json
```

- `--skip-existing` never re-fetches a player who already has a draft (a re-fetch would wipe drafted facts); `--skip-drafted` resumes drafting.
- `check_extra.py` is the machine fact check (rules in its docstring). It sets `review.status` to `checked`, keeps `reviewed: false`, writes `team` and `squad_number` from this list, and writes `content/review/wc2026_check.{json,md}`: every kept item with its quote, every dropped item with the reason, the flags, and a 10% spot-check sample spread over the teams.
- `--strip-evidence` keeps the drafting quotes out of the downloaded pack; they stay in the drafts and the check report.
- Listing the pack in `content/v1/index.json` (`build_pack.py --register-extra`) is the publish step (task 538), after the spot check sets `reviewed: true` / `approved` on the cards it read.

### Spot check (task 536)

Every flagged card and the 10% sample are read item by item against their quotes (`tools/content/spot_check.py`, rules in its docstring); the cards that pass become `reviewed: true`, review.status `approved`, `approved_by` "Opus spot check, task 536". The rest stay `reviewed: false` / `checked`.

```
python3 tools/content/spot_check.py export --athletes-dir soccer-wc2026 \
    --report content/review/wc2026_check.json --out /tmp/shards --shards 8   # cards + quotes + hints to read
python3 tools/content/spot_check.py apply --athletes-dir soccer-wc2026 \
    --log content/review/wc2026_spot_check.json /tmp/shards/decisions_*.json  # keep / fix / drop, approve / hold
python3 tools/content/spot_check.py page --athletes-dir soccer-wc2026 \
    --report content/review/wc2026_check.json --log content/review/wc2026_spot_check.json \
    --out content/review/wc2026_sample.html                                   # 20 cards for a human read
```

A later `check_extra.py` run keeps approved cards approved (it refreshes their flags only). Results and open questions: `content/review/WC2026_REVIEW.md`.

## League lists (docs/LEAGUE_PACKS.md)

`mls.csv`, `epl.csv`, `laliga.csv`, `bundesliga.csv` and `ucl_extra.csv` use `wc2026.csv`'s columns, with `team` and `club` both the club name. `ucl2026_clubs.csv` names the 36 Champions League clubs in a `team` column, spelled as in the league lists: the app's Champions League deck matches the names exactly (`build_pack.py --register-club-deck`).

```
python3 tools/content/league_squads.py --league epl             # clubs, 18-40 a club, QIDs, no duplicates, live Wikidata
python3 tools/content/league_squads.py --league epl --offline
```

## <sport>_stars.csv

The star pack of each of the five other sports: 60 people, core columns only. `tools/content/pick_players.py` ranks the sport's people by English Wikipedia page views (top 700 in `content/review/picks/`, December 2025 to November 2026); the 60 are chosen from that by hand: 50 current players with a mix of women and men where the sport has both, and 10 legends (retired, or retired from internationals). People known mainly for something else, or for criminal cases, are left out. Every player has numbers that `sport_stats.py` can read.
