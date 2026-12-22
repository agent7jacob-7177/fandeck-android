# Test fixtures

Recorded by `tools/content/record_fixtures.py` on 2026-12-01. Tests never use the network.

| Path | What |
|---|---|
| `wikidata/entity_<qid>.json` | `wbgetentities` response, trimmed to the properties the mapper reads, references removed |
| `wikidata/labels_<qid>.json` | English labels of the items that entity refers to |
| `wikidata/search_kohli.json` | Athlete search response |
| `wikipedia/summary_<qid>.json` | English Wikipedia REST summary (title, extract, URLs) |
| `commons/imageinfo_<qid>.json` | Commons `imageinfo` with `extmetadata` for the athlete's photo |
| `expected/athlete_<qid>.json` | The Athlete the mapper must produce from the four files above |
| `index.json`, `soccer/pack.json` | A three-athlete pack with placeholder facts |
| `wc2026/index.json`, `soccer/wc2026.json` | Task 534: `index.json` plus one `extra_packs` entry, and a five-player extra pack copied from the bundled soccer pack with `team` and `squad_number` added (illustrative, not checked against the real squads). Messi (Q615) is also in the featured pack, unreviewed here, so the featured copy must win; Harry Kane is the one `reviewed: true` spot check |
| `pack/athlete_Q129118.json` | Ada Hegerberg, copied unchanged from the bundled soccer pack v1. Her 2021 event has kind `other` and is the only entry that year (task 427) |
| `feed/youtube_channel.xml` | A channel feed, real structure, placeholder titles |
| `feed/bluesky_author_feed.json` | An author feed, real structure, placeholder accounts and text. The first item is a repost of someone else's post |

Athletes: Lionel Messi (Q615), Virat Kohli (Q213854), LeBron James (Q36159), Megan Rapinoe (Q260725), Sunil Chhetri (Q561004).

Licences: Wikidata data is CC0. Wikipedia extracts are CC BY-SA 4.0, from the article named in each file's `content_urls`. Commons metadata names each photo's author and licence; no image files are stored here.

Cases worth knowing:
- Messi's current team is the only preferred-rank `P54` statement. A mapper that keeps only preferred statements loses his whole career.
- Kohli's photo has a licence outside the allowed list, so his expected Athlete has no photo.
- Kohli and LeBron have no team stats because their sports define no stat keys.

| League packs (task 819): `leagues/index.json` lists the World Cup 2026 pack, three small hand-written league packs (`soccer/{epl,laliga,ucl_extra}.json`) and a `club_decks` entry. The club placements are test data, not facts.
| `multi_sport/{baseball,tennis,basketball,cricket,american_football,index_example}.json` | Task 2034: five athlete fixtures for the non-soccer sports plus a combined index. Kohli (Q213854) has three career scopes (Test/ODI/T20I), LeBron (Q36159) has 22 NBA All-Star awards, Alcaraz (Q85518537) has `plays: "Right-handed"` and a 329-70 record, Yamamoto (Q30935992) has MLB era 2.61, Mahomes (Q19667998) has through "2026 week 15". The index has ten sport packs (five featured) and card profiles with the baseball `two-way` profile first.
