# League player packs (task 542)

Jacob asked for cards for players from MLS, the Premier League, La Liga, the Bundesliga and the UEFA
Champions League, on top of the World Cup 2026 pack. He approved going ahead with sensible defaults
(note N63) and splitting the work across the agents (note N90). These are those defaults; he will adjust
later.

## Decisions

| Question | Decision |
|---|---|
| Season | 2026-27 first-team squads, snapshot date recorded in each roster file's checker output |
| Packs | One extra pack per league (DATA_FORMAT.md section 4a): `soccer-mls`, `soccer-epl`, `soccer-laliga`, `soccer-bundesliga`, plus `soccer-ucl-extra` for Champions League clubs outside those four leagues |
| Champions League | Not a pack of its own: a deck/filter over the installed packs by club, using the 36 league-phase clubs listed in `content/lists/ucl2026_clubs.csv`. Clubs from the four leagues come from their league pack, the rest from `soccer-ucl-extra` |
| Overlap | One athlete file per Wikidata QID (`content/athletes/soccer/<qid>.json`), shared by every pack that lists the player. A player in WC2026 and a league pack is drafted and reviewed once. The app shows one card per QID in any combined deck |
| Size | About 2,800 players: MLS ~900 (30 clubs), EPL ~500 (20), La Liga ~500 (20), Bundesliga ~480 (18), UCL extra ~400 (~16 clubs). Roughly 600 already exist from WC2026 |
| Updates | Re-run the roster step after each transfer window (early February and early September), draft only new QIDs, bump that pack's `pack_version`. Departed players stay in the pack with their club updated |
| Review | Same as WC2026: local-model drafts (`draft_facts.py`), machine check (`validate.py`), Opus spot check of 10% plus every flagged card (`spot_check.py`), Jacob samples about 20 before publish |
| Order | Independent of the WC2026 pack except for the shared athlete files, so it runs in parallel. Publish after WC2026 so its reviewed athletes are reused |

## Roster files

`content/lists/<league>.csv` with the same columns as `wc2026.csv`:
`qid,name,group,gender,note,team,squad_number,position,club,enwiki`, where `team` and `club` are both the
club name, and `note` contains `wc2026` when the QID is also in `wc2026.csv`. File names: `mls.csv`,
`epl.csv`, `laliga.csv`, `bundesliga.csv`, `ucl_extra.csv`.

Checker: generalise `tools/content/wc2026_squads.py` into `tools/content/league_squads.py --league <name>`:
expected club count, 18-40 players per club, every row resolved to one QID that is human (Q5) and an
association football player, no duplicate QIDs within a file, unresolved names listed. Offline tests
with recorded fixtures, as for WC2026.

Sources: Wikipedia "List of <season> <league> club squads"-style pages or each club's 2026-27 season
article, cross-checked against Wikidata `member of sports team` (P54) with no end date.

## Rows

| Task | Agent | Work |
|---|---|---|
| 820 | agent007 | MLS roster + check |
| 821 | agent007 | Premier League roster + check |
| 822 | agent7 | La Liga roster + check |
| 823 | agent7 | Bundesliga roster + check |
| 824 | agent007 | UCL clubs list + extra-clubs roster + check |
| 819 | agent7 | App: several league packs side by side, UCL filter, one card per QID |
| 825, 828, 829 | agenta7 | Draft cards: MLS, Bundesliga, UCL extra (local model) |
| 826, 827 | agent07 | Draft cards: EPL, La Liga (local model) |
| 830 | agent07 (Opus) | Spot check 10% + flagged, review page |
| 831 | Jacob | Sample and approve |
| 832 | agent07 | Build and publish the packs (`build_pack.py --register-extra`) |

The first roster task to land writes `league_squads.py`; the others reuse it (rebase on main before
starting).
