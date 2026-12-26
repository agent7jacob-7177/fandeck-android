# World Cup 2026 pack: Opus spot check (task 536)

Read: every card the machine check flagged (289: 283 `record_claim`, 6 `no_facts`) and its 10% sample (125, spread over the 48 teams, none flagged), 414 cards and 1,972 kept items. Each fact and event was judged against its own Wikipedia quote only, with no outside knowledge. The rules are in the rubric below.

The reading was split into 8 shards of about 52 cards. Each shard was read item by item by an Opus 5.5 reviewer, all using the same rubric. I then checked the decisions mechanically: every number and every event date in a fixed text must be in its quote, and every name added to a text must be in the quote or the card's own teams list or national team. I also read a random sample of 30 decisions, plus every sensitive or held one, myself. Decisions were applied with `tools/content/spot_check.py apply`. The per-card log, with every fix (old → new, category, reason) and every drop, is `content/review/wc2026_spot_check.json`. The same record is in each draft's `review.evidence` (`fixed_from`, `rejected` + `reason: "spot check (task 536): …"`).

## Counts

| | |
|---|---|
| players in the pack | 1,248 |
| cards spot-checked | 414 (289 flagged + 125 sample) |
| approved (`reviewed: true`, `approved`, `approved_by: "Opus spot check, task 536"`) | **412** |
| held (stay `reviewed: false` / `checked`) | 2 |
| not spot-checked (stay `reviewed: false` / `checked`) | 834 |
| items read | 1,972 |
| kept as drafted | 1,401 (71%) |
| fixed | 382 (19%) |
| dropped | 189 (10%) |
| cards with at least one change | 314 of 414 |
| approved cards with no facts or events left (intro and career only, which section 4a allows) | 7 |
| approved cards with 1–2 items | 55 |

Flagged and sample cards separately:

| | cards | items | fixed | dropped | cards changed |
|---|---|---|---|---|---|
| flagged | 289 | 1,396 | 273 | 159 | 236 (82%) |
| 10% sample (unflagged) | 125 | 576 | 109 | 30 | 78 (62%) |

## Common problems

Fixes (382):

| category | n | what it was |
|---|---|---|
| unsupported_detail | 223 | Text says more than the quote. Most often it names the club when the quote says only "the club" and the card's teams list cannot pin it down (two spells that year, or a B team), adds "senior", "professional" or "international" to a plain "debut", or upgrades "goal" to "winning/opening goal", "the tournament" to "the World Cup", or "league title" to "Premier League title". |
| wording | 46 | Events with no subject ("Made his debut…"), a fact about the team rather than the player, names spelled differently from the quote. |
| wrong_kind | 37 | A title, an award or a first goal tagged `record`; joining a club or a call-up tagged `debut`. |
| wrong_date | 27 | A full date where the quote gives only a month, year or season; the date of another part of the sentence (a squad announcement used as the match date). |
| undated_standing | 25 | Rewritten around the date the quote gives ("In January 2022 he became Canada's all-time top scorer"). |
| stale_present / record_overstated / opinion / disrespectful | 23 | "Holds the record" turned into "became … at the time"; "world-record fee" when the quote says a record for a defender; "dramatic", "crucial" removed. |

Drops (189):

| category | n | what it was |
|---|---|---|
| undated_standing | 85 | "Is the all-time top scorer", "has won eight Ballons d'Or", "second-most capped", "has earned over 120 caps": a ranking or running total with no date in the quote, which will go stale. |
| duplicate | 56 | A fact that repeats a dated event on the same card (usually a debut, transfer or award). The event was kept. |
| unsupported_detail / wrong_date | 24 | Could not be fixed without leaving nothing, or the quote gives no usable date (season only). |
| disrespectful / other | 17 | Marriages (4), religion (2), citizenship, a childhood finger injury, a teammate fight, a criminal sentence, a racism accusation, FIFA bans (2), a red card, an own-goal "record", a relegation tally. |
| stale_present, trivial, record_overstated | 7 | |

The machine check (task 535) already ensured the quote is verbatim in the article and a number in the text is in the quote. What it could not see is that the drafting model fills in context the quote leaves out (the club, "senior", the competition). Most of that context is probably right, but it is not supported by the quote, so it went.

## Held (2)

- **Granit Xhaka (Q514427)**: the description says "Swiss footballer (born 1975)", but `birth_date` is 1992-09-27 and the intro agrees with 1992. The description comes from Wikidata, so its wrong year shows on the card. Items fixed; card not approved.
- **Cammy Devlin (Q57017726)**: the Wikipedia intro was vandalised when it was fetched ("He has a very young brother at only 17, named Calum Devlin. He attends a school in Scotland now due to his brother playing for Rangers"). It also names Rangers, while the list says Heart of Midlothian. Items fixed; card not approved.

Both need a re-fetch of the Wikidata description or Wikipedia intro (or a hand edit) before they can be approved. They are in the pack as `checked`, shown as Unreviewed.

**Fixed outside the facts:** Federico Valverde (Q19509544) had the bare QID as his `name` (a fetch bug, since the Wikidata label was missing). I set it to "Federico Valverde" from `wc2026.csv` and approved the card. The same bug hit one card outside the spot check, Haissem Hassan (Q58303188, Egypt). I set his name from the list too, and his card stays unreviewed. `grep -l '"name": "Q[0-9]*"' content/athletes/soccer-wc2026/*.json` now finds none. `validate.py` does not catch a name equal to the QID (a gap worth closing before task 538).

## For the owner to decide

1. **Intros are not edited.** 237 of the 414 cards' Wikipedia intros say "plays for X" / "captains X" (stale after transfers) or carry praise ("widely regarded as one of the best"). The spot check judged facts and events only; intros are the article's first paragraph, verbatim, and the featured pack's intros are the same. Keep as is, or trim intros to the first sentence for the extra pack?
2. **Strictness costs famous facts.** The "dated, against the quote only" rule removed things like Messi's eight Ballons d'Or and Barcelona's first treble (the quote gives only the 2008–09 season). They were not wrong, just undated. If you prefer, a later pass could re-draft such items with a date ("by 2023"), using a quote that has one.
3. **Kept but sensitive:** Jayden Adams (South Africa, Q105520386) died on 11 July 2026. His card keeps "Adams passed away on 11 July 2026 at the age of 25" (quote: "found dead … from undisclosed causes"), and Wikidata gives a `death_date`. Do you want a deceased player in a deck dealt during play?
4. **Dropped as sensitive, your call:** Djed Spence "first Muslim player to represent the senior England team" (dropped as religion). Others in the table above.
5. **Name spelling:** Q19362872's `name` is "Jorge Carrascalle", while the intro and quotes say "Carrascal". Adel Boulbina's intro says "Adil", and Aria Yousefi's says "Arya". Approved as is (the name comes from Wikidata).
6. **The 834 unreviewed cards.** In the 10% sample, 62% of cards and 24% of items needed a change, mostly small (an unsupported club name or "senior"), but some misreadings: in the sample, Gorré "scored" a goal he set up; among the flagged cards, Buchanan "received" a fee Club Brugge paid. The unreviewed cards are probably similar. They show the Unreviewed tag, as section 4a intends. Publishing them as they are is your call for task 538; reading them all would cost about two more runs like this one.
7. **Quiñones's opener:** "scored the opening goal of the tournament" (on 11 June 2026). The quote never names the competition, so the card cannot say "World Cup". It reads oddly, but it is accurate.

## Rubric (as given to the reviewers)

An item is kept only if: (1) every claim is in its quote, where "the national team" may be named as the card's team and "the club" as the one club the card's teams list has at that date; (2) records, rankings and running totals carry a date from the quote ("at the time" records are past events), and an event's date matches the quote's precision; (3) it is not an opinion or praise; (4) it makes no present-tense club or role claim; (5) it is respectful and about football (no private life, religion, legal matters or disciplinary incidents); (6) it is not a duplicate or trivial; (7) it is readable English on its own. A fix may only shorten or reword; it never adds what the quote does not say. A card is approved once its remaining items pass, and held only for a problem outside facts and events.

## Files

- `content/review/wc2026_spot_check.json`: every card read, with its fixes, drops, note and totals.
- `content/review/wc2026_sample.html`: 20 approved cards from 20 teams for your read: 2 with no facts left, 3 with few facts, 5 without a photo, flagged-and-fixed, flagged-unchanged and unflagged-sample cards. Each item has its quote, a link that opens the article at that sentence (text fragment), and what the spot check changed or dropped. Photos are embedded, so it opens from the file system with no server or network. Rebuild it with `spot_check.py page`.
- `content/review/wc2026_sample.pdf`: the same page as a PDF (17 pages), to send on WhatsApp.
- `content/v1/soccer/wc2026.json`: rebuilt (`--build-extra --strip-evidence`), 1,248 athletes, 412 `reviewed: true`. Passes `validate.py --extra`. **Not** listed in `index.json`; that is task 538.
