# stats.json (contract)

The one file behind near-real-time alerts for soccer players in the packs. A Cloudflare Worker sweeps Wikipedia every 4 hours and serves it at
`https://agent7jacob.com/fandeck/stats.json`; the app reads it, works out the card's totals and compares them with the pinned snapshot.
Soccer only. Other sports and players found by live search keep today's check on the phone. Nothing is published yet.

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
2. The file's entry is used when its `revid` is **higher** than the pack's `all_competitions.revid` (a pack without one counts as 0). Equal or lower: the pack, which may hold a reviewed correction.
3. Youth spells, awards, text and photos always come from the pack.
4. Card, pin snapshot and alert all read this merged athlete.

**When the dates differ**, the card shows the `as_of` of the unit it shows. `as_of` is the date of the numbers, never of a download, a sweep or a retirement, and it does not decide which side wins. A player without `all_competitions` has no date on the card, as today.

`stats_json.py` implements the same merge and totals in Python, and `--check` fails if any player's card would differ between file and pack.

Limit of rule 2: a pack stores a revision only in `all_competitions`. For a player without it, any file entry with a `revid` wins, also over a newer pack
(10 of the 60 featured players have no block).

### Who is the source for what

| Data | Source |
|---|---|
| Who is in the file, identity, team QIDs, spell history, awards | The packs (Wikidata, `content/overrides/soccer.json`, review) |
| Numbers in the packs | `refresh_totals.py`, daily: totals of featured players (all drafted players on Mondays), running spells of featured players |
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
- the career table has no readable total, fails `missing_seasons`, or is below the card's own goals (the block is then not updated; spells still can be);
- a new open club row names a club whose article has no Wikidata item.

Published only if the revision is at least **30 minutes** old; a younger one waits for the next sweep. A new club is a change of its own: the open spell gets `e`, the new one is added from the infobox row, its QID looked up from the row's link.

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

### Plan for the watcher (input for #937)

- One Cron Trigger every minute. Twice per sweep a run does the revision check (74 requests, at most 45 per run); other runs parse one queued article (1 request, plus 1 for a new club). 62 changes drain in about an hour, 188 in about 3 hours.
- KV. One `state` value (queue, seen revisions, new lines) written by each run that parsed something; `stats.json` written once per sweep, only if a line changed, with its hash as ETag.
  Writes on a day like Boxing Day: about 188 + 12 + 6, against 1,000. KV can serve the old file for about a minute after a write.
- **KV, not R2**, for this one file: 1 MB against 25 MiB per value, far inside the free amounts, and no card.
- The first check only records the current revisions: the base file already holds the packs' numbers.
