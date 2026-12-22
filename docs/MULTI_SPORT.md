# FanDeck multi-sport plan (v1.0, approved by Jacob 2026-12-22)

Date: 2026-12-22. Project `sports-fan`, phase "6 More sports". Repo `agent7jacob-7177/fandeck-android`.
This file moves to `docs/MULTI_SPORT.md`.

## 1. Goal
Add cricket, basketball, tennis, baseball and American football next to soccer:
1. One baseline in the app and the content tools that supports every sport.
2. The user can tell cards apart by sport and choose which sports to see.
3. First packs: the most popular players of each sport, with stats.
4. Then packs for each sport's biggest leagues, cups and international tournaments.

Out of scope: other sports, live scores, season-by-season stats, paid data, team or league logos.

## 2. What was checked (2026-12-22)

### App code
- The index already lists cricket, baseball, basketball and American football, with no stats and no packs. Tennis is missing.
- Card numbers are built for soccer only: `AllCompetitions` holds goals and appearances, `careerTotals` knows no other key, and `TeamSpell.stats` holds whole numbers only. It cannot hold .291, 24.1 or 1184-243.
- Position names exist for soccer only (`DataRules.kt`, `wikidata_map.py`).
- `draft_facts.py` is hardcoded to "soccer".
- The deck list has no sport grouping, and `Decks.featured` mixes every featured pack into one deal.
- **Installed apps must be protected.** From reading `ContentUpdater`: a new sport in `packs` would be downloaded by today's app and dealt among the soccer cards. A pack it cannot parse (a decimal in `stats`) marks the update failed, and the index then never installs, so new index entries for soccer stop arriving too.
- The six extra soccer packs are about 17.7 MB of JSON, and every phone downloads all of them. Five more sports the same way is too much.

### Data (20 players read live from Wikipedia, 10 from Wikidata)

| Sport | Where the numbers are | Result |
|---|---|---|
| Cricket | Infobox, per format | 4 of 4: matches, runs, 100s/50s, wickets for Test, ODI, T20I. No IPL column in these four |
| Basketball | "Career" row of the statistics table in the article | Current players checked have no numbers in the infobox. The row was found for 6 of 6 NBA players; WNBA articles use another table layout and need their own reader |
| Tennis | Infobox | 4 of 4: titles, win-loss, best and current ranking, Grand Slam results |
| Baseball | Infobox | 4 of 4: hitters and pitchers have different numbers; Japan (NPB) and MLB are separate |
| American football | Infobox | 4 of 4: numbers differ by position |

- Wikidata alone is not enough: no awards for Alcaraz, Garrett or Jefferson, and Garrett's current team is missing. Teams and honours need the Wikipedia infobox as a second source.
- Mahomes is listed under two sports, so a card's sport must come from our player list.
- Cost of all sources: $0.

### Photos (found while making the sample cards)
- The Wikidata photos of Kohli and Bumrah carry India's GODL licence, which our rule (public domain, CC0, CC BY, CC BY-SA) rejects. Other Commons photos with an allowed licence exist for both; the fetch tool must look in the player's Commons category when the main photo fails the rule.
- Photos need a crop around the face, or wide card photos cut heads off.

## 3. Design

### 3.1 Data format
- **New index key `sport_packs`** for all packs of the five new sports, featured and league. Installed apps ignore unknown keys, so they keep working as they do today. `packs` and `extra_packs` stay soccer only.
- **New optional athlete field `career_stats`**: a list of blocks, one per scope (Test, ODI, MLB, NPB, Grand Slams...), each with labelled values stored as text, plus `as_of`, `source_url` and `revid`.
- **New sport config `card_profiles`**: which numbers a card shows, by role.
- Soccer's fields and look do not change.

Example:

```json
"career_stats": [
  {"scope": "Test", "stats": {"matches": "123", "runs": "9230", "hundreds": "30", "wickets": "0"},
   "as_of": "2026-12-19", "source_url": "https://en.wikipedia.org/wiki/Virat_Kohli"}
]
```

### 3.2 Numbers on each card

| Sport | Role | Large numbers | Smaller |
|---|---|---|---|
| Cricket | Batter | International runs (split Test / ODI / T20I) | 100s, matches, ODI average |
| | Bowler | International wickets (same split) | Matches, Test average, 5-wicket hauls |
| | All-rounder | Runs, wickets | Matches, 100s |
| Basketball | All | Points per game | Rebounds, assists, games |
| Tennis | All | Grand Slam singles titles (split by tournament) | Singles titles, win-loss, best ranking |
| Baseball | Hitter | Home runs, batting average | RBI, hits |
| | Pitcher | Win-loss, ERA | Strikeouts |
| American football | Quarterback | Passing yards, touchdowns | Interceptions, rating |
| | Runner / receiver | Yards, touchdowns | Carries or receptions |
| | Defender | Tackles, sacks | Interceptions, forced fumbles |
| | Offensive line | Games, Pro Bowls | |

Every number says what it covers ("NBA regular season", "MLB") and its date. A missing number is left out, never guessed.

### 3.3 Telling sports apart
1. **On every card:** a sport icon, the sport's name and an accent colour. Never colour alone.
2. **Sport filter on the table:** All, Soccer, Cricket, Basketball, Tennis, Baseball, Football. The choice is remembered.
3. **"Which sports do you follow?"** on first start, all preselected, changeable in Settings. Sports switched off are not downloaded.
4. **Deck list grouped by sport**, and the same filter in search.
5. **Existing users** get all sports after the update, with a one-time notice that says where to switch sports off. The five star packs are downloaded by default (the 60-player soccer pack is 0.6 MB); league packs of the new sports download when the user opens that deck.

Tennis has no clubs: the card shows the country, and the timeline shows Grand Slam results and titles by year.

You approve mockups of the badge, filter and one card per sport before screens are built.

## 4. Packs

### Wave 1: most popular players
- 60 players per sport, 300 in total (the soccer featured pack also has 60).
- Chosen by a rule: Wikipedia page views over the last 12 months, then a check for balance. Women and men, mostly current players, up to 10 legends per sport.
- Same review level as the featured soccer pack: at least 3 checked facts and a licensed photo where one exists. You approve the lists and a sample.

### Wave 2: leagues, cups and tournaments

| Order | Pack | Approx. players | Why then |
|---|---|---|---|
| 1 | NBA 2026-27 | 450-540 | Season is on; Finals in June |
| 2 | Tennis: ATP top 100 + WTA top 100 | 200 | Covers all four Grand Slams; Australian Open 17-31 Jan |
| 3 | IPL 2027 | 250 | Squads set at the 16 Dec auction; plays 27 Mar - 30 May |
| 4 | MLB 2027 | 780 | Season starts late March |
| 5 | NFL key players | about 320 (10 per team) | Full rosters are about 1,700, mostly little known. Super Bowl 14 Feb |
| 6 | WNBA and Women's Premier League (cricket) | about 280 | Women's leagues |
| 7 | FIBA World Cup 2027 | when squads are named | 27 Aug - 12 Sep |
| 8 | Men's Cricket World Cup 2027 | when squads are named | 2 Oct - 21 Nov |

Player counts are estimates until the roster files are built. Later, if wanted: EuroLeague, The Hundred, Big Bash, NPB, World Baseball Classic, Davis Cup and Billie Jean King Cup.

One card per person in a sport: a player in the star pack and a league pack is drafted once.

## 5. Tasks
Lanes follow the standing rule: XS/S local agents, M Claude Code Sonnet on agent7, L Opus.

### Phase A: baseline
| # | Task | Size | Needs |
|---|---|---|---|
| A1 | Contract: `sport_packs`, `career_stats`, `card_profiles` in DATA_FORMAT.md, with one fixture athlete per sport | M | approval |
| A2 | Test with the currently released app code: it reads the new index and still updates soccer | S | A1 |
| A3 | Mockups: sport badge, filter, sport picker, grouped decks, one card per sport, tennis timeline | M | approval |
| A4 | **Jacob approves mockups** | admin | A3 |
| A5 | App models and parsing for the new fields | S | A1 |
| A6 | Content repository and updater: `sport_packs`, star packs of followed sports, league packs on demand | L | A5 |
| A7 | Position names for the 5 sports, tools and app, shared fixture | S | A1 |
| A8 | Sport config: 5 entries, tennis added, card profiles | S | A1 |
| A9 | Followed-sports setting, first-start picker, notice for existing users | M | A4, A6 |
| A10 | Sport badge on table card, big card and search result | S | A4 |
| A11 | Card stats block driven by `card_profiles`; soccer unchanged | L | A4, A5, A8 |
| A12 | Timeline and year view for sports without per-team numbers, and for tennis | M | A11 |
| A13 | Sport filter on the table and in the deal | M | A6, A10 |
| A14 | Deck list grouped by sport | S | A13 |
| A15 | Sport filter in search | S | A10 |
| A16 | Pin alerts: compare `career_stats` | S | A5 |
| A17 | Accessibility: labels, text size 2x, contrast of the six accents | S | A11, A13 |

### Phase B: content tools
| # | Task | Size | Needs |
|---|---|---|---|
| B1 | Remove "soccer" assumptions from the fetch, draft and check tools; sport comes from the list | S | A1 |
| B2 | Infobox reader: cricket | S | A1 |
| B3 | Infobox reader: tennis | S | A1 |
| B4 | Infobox reader: baseball | S | A1 |
| B5 | Infobox reader: American football | S | A1 |
| B6 | Career table reader: NBA, then WNBA | M | A1 |
| B7 | Teams and honours from the infobox, compared with Wikidata | M | B1 |
| B8 | Validator: ranges and required numbers per role, `sport_packs` rules | M | B2-B6 |
| B9 | Player picker: page views, balance rules, output list | S | B1 |
| B11 | Photo fallback: Commons category when the main photo fails the licence rule; face-centred crop position | M | B1 |
| B10 | Daily refresh for the new sports, holding back jumps and drops | M | B8 |

### Phase C: star packs (same six steps for each sport)
Order: cricket, basketball, tennis, baseball, American football.

| Step | Work | Size |
|---|---|---|
| 1 | List of 60 (B9 output, curated) | S |
| 2 | **Jacob approves the list** (all five together) | admin |
| 3 | Fetch and draft on local Qwen | S |
| 4 | Machine check; every number compared with its source | S |
| 5 | Spot check and review page; **Jacob samples about 10 per sport** | S + admin |
| 6 | Build and publish | S |

### Phase D: release 1.1
| # | Task | Size | Needs |
|---|---|---|---|
| D1 | Regression flows for the filter, picker and one card per sport, Android and iOS | M | A, one pack from C |
| D2 | Full regression on phone and tablet, iPhone and iPad | M | D1 |
| D3 | TestFlight and Android test build | S | D2 |
| D4 | Store text and screenshots: the app is no longer soccer only | S | D2 |
| D5 | **Jacob approves the release** | admin | D3, D4 |

### Phase E: league and tournament packs
Per pack: roster and check, fetch and draft, machine check, spot check, Jacob's sample, publish. No app update needed. Rows are created when Phase D closes, in the order of section 4.

Totals: 28 build tasks in A and B, 5 star packs, 5 release tasks.

## 6. Time and cost
- Local Qwen drafts one player in 10-11 s, so 60 players take about 11 minutes and all 300 under an hour. NBA is about 1.5 hours, MLB about 2.5 hours.
- Your approvals (mockups, lists, samples, release) and Apple's review are outside these figures.
- $0 for data, hosting and drafting. Sonnet and Opus runs use the existing Max subscription. No paid API.

## 7. Risks
- **Player names and photos.** US leagues and player unions license trading cards commercially, so three US sports raise this risk compared with soccer. Same rules as today: free app, no logos, credited Commons photos, no selling or trading of cards. I am not a lawyer; consider advice before adding any paid feature.
- **Old numbers.** Wikipedia tables can lag during a season (NBA career rows especially). Cards show the date.
- **Layout changes on Wikipedia.** The refresh holds back missing or strange values and keeps the last good number.
- **Release overlap.** The pending 1.0.1 (awards and new stats block) ships first and unchanged. Multi-sport is 1.1.
- **Android** is not public on Play yet; it gets the same build through the test track.

## 8. Decisions (Jacob, 2026-12-22)
1. Star pack size: 60 per sport.
2. First release: all five sports together in 1.1.
3. Existing users: all sports on after the update. New users too, unless they switch some off.
4. NFL league pack: start with about 320 key players.

## 9. What only Jacob does
Approve the mockups, the five player lists, the samples and the release.
