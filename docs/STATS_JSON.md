# stats.json (contract)

The one file behind near-real-time alerts for soccer players in the packs. A Cloudflare Worker sweeps Wikipedia every 4 hours and serves it at
`/fandeck/stats.json` on the app's website (the host of the privacy policy, `docs/play/listing.md`); the app reads it, works out the card's totals and compares them with the pinned snapshot.
Soccer only. Other sports and players found by live search keep today's check on the phone. The file is live since 2026-12-29 (UTC), section 9; no released version of the app reads it yet.

Generator: `tools/content/stats_json.py` (`--check`, `--out FILE`, `--watch FILE`). Shared parser articles: `tools/content/fixtures/stats/`.

## 1. Shape

```json
{"v":1,"teams":{"Q8682":"Real Madrid CF"},"players":{
"Q0":{"revid":1393149888,"teams":[{"i":"Q8682","s":"2023","a":104,"g":40}],"all_competitions":{"goals":97,"appearances":401,"as_of":"2026-12-20"}},
"Q1":{}
}}
```

UTF-8, one player per line. The line layout exists for the watcher (it replaces a line without parsing the file); readers parse it as ordinary JSON.
There is no timestamp and no content version: unchanged numbers give unchanged bytes.

| Field | Meaning |
|---|---|
| `v` | Version of this shape, `1` |
| `teams` | `{team QID: name}` for every team a player line names |
| `players` | `{athlete QID: entry}`, one for every player of every soccer pack, `{}` when there is nothing to carry |
| `revid` | The Wikipedia revision the entry's numbers are known to be current with. Left out: never read, the pack's numbers count |
| `teams[]` (of a player) | Every `club` and `national` spell, finished ones too. Youth spells are not carried |
| `i` | Team QID |
| `n` | `1` for a national team, left out for a club |
| `s`, `e` | `start`, `end` (partial dates); no `e` with an `s` means the player is still there |
| `l` | `1` for a loan |
| `a`, `g` | `appearances`, `goals`. Left out when not known, which is not 0 |
| `all_competitions` | The pack's block (DATA_FORMAT section 5) without `source_url` and `revid`; `as_of` included |

Finished spells are carried because the card's fallback total is the sum of all senior spells: the app must not add the file's running spell to another source's history.

## 2. One set of numbers for card, alert and packs

The card's big number (`CareerTotal.kt`) is `all_competitions` when it has all its parts, else the sum of senior club and national spells.
So the file carries both, and the app treats them as **one unit** with the date inside it:

1. For each athlete the app takes either the pack's club and national spells and `all_competitions`, or the file's. Never a mix.
2. The file's entry is used when its `revid` is **higher** than the pack's. The pack's is the higher one of `all_competitions.revid` and `stats_revid`, 0 without either. Equal or lower: the pack, which may hold a reviewed correction.
3. Youth spells, awards, text and photos always come from the pack.
4. Card, pin snapshot and alert all read this merged athlete.

**When the dates differ**, the card shows the `as_of` of the unit it shows. `as_of` is the date of the numbers, never of a download, a sweep or a retirement, and it does not decide which side wins. A player without `all_competitions` has no date on the card, as today.

`stats_json.py` implements the same merge and totals in Python, and `--check` fails if any player's card would differ between file and pack.

`stats_revid` (athlete, optional) is the revision the running spells were last read from (DATA_FORMAT section 5). The file has no key of that name: its `revid` is the higher one of the two.
A pack published before the first refresh that writes it has a revision only in `all_competitions`, and for a player without that block any file entry with a `revid` wins, also over a newer pack.

### Who is the source for what

| Data | Source |
|---|---|
| Who is in the file, identity, team QIDs, spell history, awards | The packs (Wikidata, `content/overrides/soccer.json`, review) |
| Numbers in the packs | `refresh_totals.py`, daily: totals and running spells of featured players (of all drafted players on Mondays) |
| Numbers in the file, first version | `stats_json.py`, a copy of the packs |
| Numbers in the file, later | The watcher: the same parsers and the same limits, every 4 hours |
| What the phone shows | Rule 2 above |

The watcher changes only `all_competitions`, the running spell's `a` and `g`, and adds or closes a spell on a transfer (section 4). It never rewrites history.
An open infobox row that starts in a later year than the revision's (Sam Kerr's "2027–" Chelsea row, December 2026) is an announcement, not the current club.

## 3. Versions, players leaving, the phone

- **ETag.** The app sends `If-None-Match` with the last `ETag` exactly as received (compression may make it weak); `304` means nothing to do. `v` is about the shape, the ETag about the content.
- **Unknown `v`.** The app ignores the whole file, keeps its snapshots, sends no alert and does not fall back to Wikidata for pack players. Unknown keys are ignored. Adding an optional key keeps `v`; anything else is a new `v` at a new path, with the old path served on.
- **Leaving.** A player leaves only when a new base file is built from packs that no longer list them. Retired players stay with unchanged numbers.
- **A player missing from the file is never an alert.** The app keeps the snapshot and shows the pack's numbers. The same holds for a failed download or a file that does not parse.
- **First reading.** Today's snapshots come from Wikidata. The first reading from this file (or the merged pack) only saves a new snapshot, per pin, and alerts nothing. The snapshot also has to start holding `all_competitions`.

## 4. Changes the watcher holds

It starts from `refresh_totals.py`, per entry. A held entry keeps its old numbers and `revid` as a whole, and is tried again when the article changes.

Held when:
- `goals` or `appearances` go down, or can no longer be read;
- they rise by more than **8 goals or 10 appearances** in one step (`MAX_GOALS`, `MAX_APPS`);
- a spell or block gains goals without a new appearance;
- the open infobox row names another team than the open spell (`same_team`), also when both start in the same year. Its numbers never go onto the old spell; a new club is handled as below;
- the career table has no readable total, fails `missing_seasons`, or is below the card's own goals (the block is then not updated; spells still can be);
- a new open club row names a club whose article has no Wikidata item;
- a club between the old and the new one is not in the file (loans and reserve sides do not count). The card would jump over it; the base file is corrected instead (decision 10): `tools/content/correct_clubs.py` adds the missing spells from the infobox and lists the players it leaves alone.

It counts as a new club only when an earlier row of the old club, with the spell's start year, is closed and the open row does not start before it. The old spell's end is that row's last year. Otherwise the other name may be an unknown spelling, and the entry is held. The limits compare with numbers the file already has, so a new spell has none to jump from.

Published only if the revision is at least **30 minutes** old; a younger one is looked at again when it is (section 6). A new club is a change of its own: the open spell gets `e`, the new one is added from the infobox row, its QID looked up from the row's link.

## 5. Measurements (2026-12-26)

Seven soccer packs (`soccer`, `wc2026`, `epl`, `laliga`, `bundesliga`, `ucl_extra`, `mls`):

| What | Value |
|---|---|
| Different players | 3,681 (4,192 entries), 1,721 with `all_competitions` |
| File | **1,031,369 bytes raw, 195,864 gzipped** |
| Watch list (`--watch`: QID and title) | 115 KB raw, 51 KB gzipped |
| Revision check per sweep | **74 requests** of 50 titles |
| Articles edited in the last 4 h / 24 h / 7 days (up to Sat 19:51 UTC, Boxing Day) | 62 / 188 / 1,247 |
| Article size (wikitext) | median 15 KB, 95th percentile 76 KB, largest 472 KB |

A normal Saturday (19 December 12:00 to 20 December 12:00 UTC), from a random sample: 13 of 200 articles were edited, **about 240 of 3,681** (95 % range roughly 140 to 390).

### What the phone pays

About 196 KB per changed file, `304` with no body otherwise. If all 6 daily sweeps change something and the app fetches each one: 1.2 MB a day, 35 MB a month.
Parsing the whole file takes 5.5 ms in Node 22 on a desktop Ryzen 9; **not measured on a phone**. The app needs only the pinned players' entries.
Shorter keys for `all_competitions` (arrays) would save about a quarter of the raw size but only about 11 KB gzipped, and lose the reuse of the app's `AllCompetitions` class.

### Parsing time against 10 ms of CPU

Python parsers (`parse_infobox`, `parse_career_stats`, `missing_seasons`), desktop Ryzen 9 5900XT. **The TypeScript parser does not exist yet; its time on Cloudflare is unknown.**

| Article | Time |
|---|---|
| Random 200 pack players: median / mean / 95th / max | 2.9 / 2.7 / 5.7 / 8.3 ms |
| Neymar (470 KB) | 8.9 ms |
| Lionel Messi | 11.8 ms |
| Cristiano Ronaldo | 12.2 ms |

Cutting the text to infobox and career table saves only about 1 ms: the tables are the cost. So the most followed players may not fit in one free run.
A match day is small in total (188 articles × 2.7 ms = 0.5 s in Python; all 3,681 would be 10 s), but the limit is per run.

Patching the file by line costs 1.6 ms (Node) for 185 changed players; parsing and re-serialising it costs 11 ms, so the watcher must not do that.

### Cloudflare free plan (pages read 2026-12-26)

| Limit | Value | Page |
|---|---|---|
| CPU per Cron Trigger and per request | 10 ms | [Workers limits](https://developers.cloudflare.com/workers/platform/limits/) (updated 2026-12-22) |
| Subrequests per invocation; Cron Triggers per account | 50; 5 | same |
| Requests per day | 100,000 | same |
| KV reads / writes per day, writes to one key, storage, value size | 100,000 / 1,000, 1 per second, 1 GB, 25 MiB | [KV limits](https://developers.cloudflare.com/kv/platform/limits/) (updated 2026-10-30) |
| R2 per month | 10 GB, 1 M class A, 10 M class B, no egress fee | [R2 pricing](https://developers.cloudflare.com/r2/pricing/) (updated 2026-12-15) |
| R2 sign-up | an R2 subscription through a checkout, also for free use | [R2 get started](https://developers.cloudflare.com/r2/get-started/) |

The R2 pages do not say in words that a card is needed. Users report that the checkout asks for one
([Cloudflare Community](https://community.cloudflare.com/t/why-using-r2-free-tier-involves-giving-card-info/945179), seen in search results only, the page refused the fetch). Treat R2 as **needing a card**.

## 6. Decisions (#934, 2026-12-26)

These replace the open choices of pull request 213. Limits quoted here were read on 2026-12-26.

### Watcher

1. **The sweep runs in one SQLite-backed Durable Object**, not in cron runs with their state in KV.
   - KV is [eventually consistent](https://developers.cloudflare.com/kv/concepts/how-kv-works/): a run can read the state from before the previous run and lose its work. A Durable Object has one copy.
   - The free plan includes Durable Objects with SQLite: 100,000 requests, 13,000 GB-s, 5 million rows read and 100,000 rows written a day ([pricing](https://developers.cloudflare.com/durable-objects/platform/pricing/)). One object awake all day uses 10,800 GB-s.
   - Their [limits page](https://developers.cloudflare.com/durable-objects/platform/limits/) gives 30 seconds of CPU per invocation, alarms included, and names no lower value for the free plan. It also says the limits are those of any Worker, and there the free plan has 10 ms for requests and Cron Triggers. Measured in #939: an alarm has the 30 seconds, also on the free plan (section 9).
2. **Steps.** A Cron Trigger every 4 hours starts a sweep; the object's alarm does the rest, one step at a time, at most 45 outside requests per step. Changed articles are fetched several per request. `ARTICLES_PER_STEP` is a setting (start with 10), so the same code still works with 1 if the 10 ms limit applies after all.
3. **An article that breaks a step** must not stop the sweep. The object notes the attempt before parsing; after 2 failed attempts the article is skipped until its next revision and listed in the status file.
4. **Settling.** A revision younger than 30 minutes is looked at again when it is 30 minutes old. An article that keeps being edited is read after 2 hours at the latest; section 4 still guards it.
5. **Limits stay 8 goals and 10 appearances** per step, the same as `refresh_totals.py`, so packs and file accept the same changes.
6. **Transfers** as in section 4: the watcher closes the old spell and adds the new one.
7. **Workers Paid (5 dollars a month) only on the owner's yes**, and only if #939 shows that the free plan does not carry the sweep.

### Base file

8. `pages.yml` builds `stats/base.json` and `stats/watch.json` with `stats_json.py` at each deployment and publishes them next to the packs (#2844). They are not committed.
9. The object asks for both with their ETag at the start of a sweep. For each player it keeps its own entry only if its `revid` is higher than the base's; otherwise the base's entry counts. Players no longer in the base leave the file.
10. **No list of pinned values.** A correction made by hand carries the revision it was read from (Courtois, 824). The watcher held that change, so its own entry has an older `revid` and the base wins.

### Serving

11. **KV holds the finished file**, written only when its bytes changed and at most every 30 minutes. No R2.
12. Paths under `/fandeck/`: `stats.json`, `held.json` (player, old and new numbers, reason, revision) and `status.json` (last full sweep, changed, held, skipped, errors).
13. The Worker answers through the [Cache API](https://developers.cloudflare.com/workers/runtime-apis/cache/), which handles `If-None-Match` itself, so most requests do not read KV. Headers: `Cache-Control: public, max-age=7200, s-maxage=600` and a strong `ETag` (hash of the bytes).
14. The route fails **closed**: over the daily limit the phone gets an error, not the website's 404 page.
    - **No log of who asks** (#941). New Workers [log every request by default](https://developers.cloudflare.com/workers/observability/logs/workers-logs/), for up to 7 days, and those logs can hold IP addresses. The privacy policy will say that we keep no such log, so the Worker's configuration sets `invocation_logs = false` under `[observability.logs]`, the code never logs request headers or IP addresses, and nothing is exported (no Logpush).

### App

15. **`max-age` is the time until the next check**, kept between 2 and 24 hours, 2 hours when it is missing. We can slow all phones down without an app update.
16. Background checks run only while a soccer pack player is pinned with alerts on. Otherwise the app asks when it is opened, not more often than `max-age`. Each phone starts at a random offset within the interval.
17. Any answer other than `200` or `304`, a body that does not parse, or an unknown `v`: keep the last good file, show nothing, try again at the next regular time.
18. **What alerts:** a new club, and a rise of goals or appearances counted as `max(S, L) + C`. `S` is the sum of the senior club and national spells, `L` the block's league plus country, `C` its cups (total minus league minus country). Editors change infobox and career table at different times; this way one match is one alert. Without a block it is `S`. A number that goes down updates the card and the snapshot silently.
19. One switch per card, as today. One notification per player and check.
20. **Silent from 22:00 to 08:00 local time.** Cards update at once; the alert comes at 08:00, one per player with everything that changed in the night.
21. **Awards keep today's daily Wikidata check**, for awards only: for soccer pack players its teams and numbers are ignored. Other sports and players from live search stay on the daily check as a whole.

### Growth

| | Free limit | Load | Reached at about |
|---|---|---|---|
| `stats.json` through the Worker | 100,000 requests a day, `304` included | up to 12 a day per phone | 8,300 phones, 16,600 with `max-age` 4 h |
| Decks on GitHub Pages, today | 100 GB a month (soft) | 86 KB daily, up to 1.95 MB on Mondays: 10.6 MB a month | 9,400 phones |
| Decks, featured weekly and all monthly | same | 2.2 MB a month | 44,000 phones |

- **A Worker, not a static asset.** Static assets are free without a limit, but every new file would be a deployment, which needs a deploy key inside the sweep.
- At **50,000 requests a day** raise `max-age` to 4 hours. If they reach 50,000 again, ask the owner about Workers Paid (10 million requests a month included).
- **Packs stay daily for now**: installed versions of the app get their numbers only from there. Four weeks after both stores have the version that reads `stats.json`, `refresh_totals.py` runs weekly for the featured players and monthly with `--all`.
- The decks stay on GitHub Pages.

## 7. Notes per task

Where a task's brief differs, this section counts.

- **#937 (TypeScript reader).** Port `career_stats.parse_infobox`, `all_competitions.parse_career_stats`, `block`, `missing_seasons` and `club_spell`, which needs about 700 lines of Python read closely. Several modules of under 200 lines, each with its golden tests before the next. "Today" is a parameter, never the clock. All 14 fixtures must give exactly `expected`. Print the time per fixture; it is information, not a limit.
- **#936 (sweep).** Decisions 1 to 4, 8, 9 and 11 to 14. Tests run the real Durable Object code with a fake network and clock (`@cloudflare/vitest-pool-workers`), including: a restart in the middle of a sweep, an article that always throws, a revision that is too young, an unchanged sweep that writes nothing to KV.
- **#938 (holding, status).** Section 4, decisions 5, 6 and 12. Port `hold_reason`, `league_from_table` and the row matching of `refresh_spells`; the same cases as `test_refresh_totals.py`.
- **#939 (live).** First the CPU limit: run the largest golden articles in the deployed object before the route exists. Then the storage: one Durable Object, one KV namespace, nothing with a payment card. #2843 and #2844 must be finished and the refreshed packs published before the first sweep. Alert on `status.json`: no full sweep for 12 hours. After the deployment, check that a request for the file leaves no entry in the Worker's logs (decision 14).
- **#940 (app).** Section 2, section 3 and decisions 15 to 21. The file gets its own background job; the existing daily job keeps its name and does awards, other sports and live search players, because installed apps have it scheduled with `KEEP`. Both write a pin's snapshot: update only their own part of it, in one transaction. Read `stats_revid` from the packs as optional. iOS decides when background work runs, so an alert can take a day there; the morning alert can be a local notification scheduled for 08:00.
- **#2863 (background checks and notifications).** Built; section 8.

## 8. On the phone (#2863)

One shared check (`NumbersCheck`): fetch, compare every pin of a soccer pack player that has alerts on, keep what is new with the pin, tell it.

| When | Android | iOS |
|---|---|---|
| In the background, only while such a pin exists and soccer is followed | Chain of one-off jobs `stats-check` (network needed): the first at a random offset within 2 hours, each next one `max-age` after the last | The one `BGAppRefreshTask`, asked for after `max-age` |
| On opening the app, with or without pins | At most once per `max-age` | Same |
| A new pin | Takes the stored file's numbers at once as its baseline | Same |
| Night (22:00 to 08:00, the device's clock and zone) | A one-off job `pinned-alerts-morning` for 08:00 | A local notification with a calendar trigger for 08:00, replaced when more changes come |

- **iOS decides when a background refresh runs.** `max-age` is only the earliest time; how often the app is used decides the rest. **An alert on iOS can take a day**, or wait until the app is opened.
- Android may delay a job while the phone sleeps, so an alert, also the 08:00 one, can come later than planned.
- **Nothing is lost on the way.** An alert is written with the snapshot that made it (`favorites.pending_alert`, database version 5) and cleared only after it was posted. A process killed in between posts it again, as the same notification.
- **The daily check** (`pinned-stats`) does the awards of soccer pack players. It leaves their teams and numbers alone once a stored file lists them or their snapshot holds numbers from the packs; before that it compares them with Wikidata as it did.
- A failed download, a file that does not parse or an unknown `v` leaves the stored file in use.
- Not tried: a real download from the published address, anything on an iPhone or iPad.

## 9. Live (#939, measured 2026-12-28 and 29)

**Deploy:** `tools/stats-worker/deploy.sh` (`--dry-run` builds only). Host, zone and KV id come from the environment and are not in this repository. The script refuses to deploy with request logs switched on.
**Way back:** delete the route `/fandeck/*` in the zone. The website then answers these paths with its 404 page, and the app keeps its last good file (decision 17).

| What | Measured |
|---|---|
| CPU of one alarm on the free plan | A throwaway object parsed the full articles of Messi, Ronaldo and Neymar 512 times each in one alarm, about 4 seconds of CPU on a desktop, without being stopped. The 10 ms limit does not apply to alarms |
| `stats.json` | 1,181,763 bytes, 248,737 with zstd, 3,681 players |
| `If-None-Match` | `304` for the strong and the weak form of the tag |
| Against the packs | 20 random players of all seven packs: spells and totals equal |
| First full sweep (every article newer than the base) | 04:00 to 04:31 UTC: 120 calls without an error, 206 outside requests, about 6.3 s of CPU, 298,000 rows read and 12,300 written (free: 5 million and 100,000 a day) |
| Its result | 51 players changed (7 with another or a filled-in club), no number went down, 64 held, none skipped. 7 of 8 changed players compared with their articles show the infobox's numbers |
| The eighth | Diogo Costa: our club spell starts in 2021, the infobox row in 2019, so the spell's games stay as they are (section 4). His total, which the card shows, is current |
| Request logs | Off: no observability setting, no Logpush and no tail consumer on the deployed Worker. The stored logs themselves were not queried: the deploy token may not read them |

Durable Objects need a `workers.dev` name on the account, so one exists; the Worker's own address there is switched off.
