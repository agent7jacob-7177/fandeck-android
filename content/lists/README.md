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
