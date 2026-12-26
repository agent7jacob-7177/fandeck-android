# League packs: Opus spot check (task 830)

Claude Code Opus read every review-flagged card plus a 10% sample in each league pack, with the World Cup rubric (`WC2026_REVIEW.md`). The owner's decision (2026-12-13): cards with few or no facts ship as they are, so no card was held for being thin. Cost: $12.44 API-equivalent, billed to the Max subscription.

| Pack | Players | Read | Approved | Held | Kept | Fixed | Dropped |
|---|---|---|---|---|---|---|---|
| Premier League 2026-27 | 393 | 139 | 139 | 0 | 472 | 123 | 96 |
| La Liga 2026-27 | 438 | 88 | 88 | 0 | 276 | 72 | 49 |
| Bundesliga 2026-27 | 394 | 100 | 99 | 1 | 322 | 78 | 70 |
| Champions League 2026-27 extra clubs | 476 | 99 | 98 | 1 | 352 | 65 | 53 |
| MLS 2026 | 700 | 193 | 192 | 1 | 677 | 161 | 101 |
| **Total** | **2,401** | **619** | **616** | **3** | **2,099** | **499** | **369** |

The common problems match the World Cup check: the drafting model added detail the quote leaves out (the club, "senior", the competition name), dates more precise than the quote, and undated running totals or records. All of these were fixed against the quote or dropped.

## Held (3)

- **Mikey Moore (Q119700600, Bundesliga):** Wikidata `birth_date` is 2018-12-09, which is impossible for a player who debuted in May 2024.
- **João Afonso (Q141305910, Champions League extra clubs):** Wikidata gives no description, birth date or country, and the sport is `other`.
- **Tim Parker (Q19901593, MLS):** the intro says "former professional soccer player", and nothing ties him to the New York Red Bulls in 2026. He is probably a stale roster row.

## Reviewer choices to know about

- Each league was read by one Opus run, with no second reader, plus a mechanical check: every number and date in a fix appears in its quote, and no fix adds a name.
- Undated "first … to" achievements were kept, because later events can't make them false. Breakable records with no date ("youngest", "most") were dropped.
- Eight cards had a bare QID as their name, a fetch bug. Their names now come from the roster lists: Benjamin Šeško, Harry Maguire, Jaka Bijol, Vanja Drkušić, Rocco Reitz, Danijel Šturm, Dro Fernández and David Brekalo across the packs.
- Intros were not edited.

## Files

- `content/review/<pack>_spot_check.json`: every card read, with its decisions.
- `content/review/<pack>_sample.html`: 20 approved cards per league for the owner's sample (#831). Each opens from the file system.
- `content/review/leagues_sample.pdf`: the five pages in one PDF.
- Packs are not built or registered yet; that is #832.
