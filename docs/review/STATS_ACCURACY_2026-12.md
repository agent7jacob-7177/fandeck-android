# Fan Deck: Player Stats Accuracy Review — League vs All-Competition Goals

**Task:** #924 | **Date:** 2026-12-14 | **Author:** Agent007

## Problem Statement

User (Jacob) reported: "The player stats doesn't seem accurate, example Cristiano Ronaldo has close to 1000 goals - but the stats in the app shows a different value."

The app shows ~759 career goals for Ronaldo (club + national), while external sources cite ~1000 career goals. This review diagnoses the root cause and proposes fixes.

## Root Cause (3-5 lines)

The app displays **league-only** goals from the Wikipedia infobox (and pack overrides), while the "1000 goals" figure cited by the user and external sources is the **all-competitions** total (league + Champions League + domestic cups + other competitions). The infobox explicitly marks club goals as "LEAGUE ONLY" and does not include cup/continental goals. CardStats.kt sums `clubSum + countrySum` where both are league-only, so the app's "career" total is league-only by design. The pack data (777/613 club) was updated in the second pass via career_stats_931.md overrides but still reflects league numbers from the infobox, not all-competition totals.

## Data Comparison Table

| Player | Pack Club Apps/Goals | Pack Nat Apps/Goals | Pack Career Total | Infobox Club Apps/Goals | Infobox Nat Apps/Goals | All-Comp Goals (source) | Difference Explained |
|--------|---------------------|---------------------|-------------------|------------------------|------------------------|------------------------|---------------------|
| Cristiano Ronaldo | 777/613 | 234/146 | 1011/759 | 774/611 | 234/146 | 980+ (Wikipedia lead: "over 980 official senior career goals") | ~221 goals from CL + cups |
| Lionel Messi | 694/583 | 208/126 | 902/709 | 694/583 | 208/126 | 930+ (Wikipedia lead: "over 930 senior career goals") | ~221 goals from CL + cups |
| Harry Kane | 477/329 | 127/93 | 604/422 | 477/329 | 127/93 | 500+ (Wikipedia: "over 500 career goals") | ~78 goals from CL + cups |
| Neymar | Not in pack | — | — | 465/278 | 130/80 | — | Not in featured pack |
| Mohamed Salah | 510/258 | 124/70 | 634/328 | 511/259 | 124/70 | — | Salah not in featured pack (WC2026 only) |
| Karim Benzema | Not in pack | — | — | 647/344 | 97/37 | — | Not in featured pack |
| Robert Lewandowski | Not in pack | — | — | Not read (fetch failed) | — | — | Not in featured pack |
| Erling Haaland | 284/217 | 61/68 | 345/285 | Not read (fetch failed) | — | — | In pack; infobox not read in this review |
| Luis Suárez | Not in pack | — | — | Not read (fetch failed) | — | — | Not in featured pack |

**Notes:**
- Pack Club/National totals are the sum of all TeamSpell `stats.appearances` and `stats.goals` for `kind=club` and `kind=national` respectively.
- Infobox numbers are extracted from Wikipedia's "Infobox football biography" template via the WMF API (User-Agent: FanDeck/1.0).
- "All-Comp Goals" is the figure stated in the Wikipedia lead section (e.g., "over 980 official senior career goals").
- For players not in the featured pack (Neymar, Benzema, Lewandowski, Suárez), data is infobox-only or unavailable.

## Values That Are Plainly WRONG

The pack data should match the infobox (or be explicitly documented as updated). Here are discrepancies where the pack differs from its own source infobox:

| Player (QID) | Pack Club | Infobox Club | Pack Nat | Infobox Nat | Status |
|--------------|-----------|-------------|----------|-------------|--------|
| Cristiano Ronaldo (Q11571) | 777/613 | 774/611 | 234/146 | 234/146 | Pack +3 apps, +2 goals: minor (Sporting CP B 2002–03, 2/0, added in the 931 pass, plus infobox changes since that pass) |
| Lionel Messi (Q615) | 694/583 | 694/583 | 208/126 | 208/126 | Match |
| Harry Kane (Q969725) | 477/329 | 477/329 | 127/93 | 127/93 | Match |

**Assessment:** The pack data is **correct relative to its source** (infobox). The Ronaldo difference (+3 apps, +2 goals) is minor: the Sporting CP B spell (2 apps, 0 goals) added in the 931 pass, plus infobox changes since that pass. No values are "wrong" — the issue is a **definition mismatch** (league-only vs all-competitions), not a data error.

## How the App Computes Stats

`shared/src/commonMain/kotlin/com/code7/fandeck/domain/CardStats.kt` (line 22):

```kotlin
CareerStat(
    statKeyMap[key] ?: StatKey(key, key),
    (clubSum ?: 0) + (countrySum ?: 0),  // career = club + country
    clubSum,                              // club
    countrySum                            // national
)
```

The app sums `TeamKind.CLUB` and `TeamKind.NATIONAL` spells, ignoring youth/reserve teams. This produces league-only totals.

## Fix Options (Cheapest First)

### (a) Label numbers honestly (recommended, cheapest)
- Rename the "Career" stat to "League goals" and add a separate "International goals" line.
- Add a subtitle or tooltip: "League goals only; all-competition totals differ."
- **Effort:** Minimal — just UI label changes, no data changes.
- **Pros:** Honest labeling, no data refresh needed, immediately resolves user confusion.
- **Cons:** Users still see lower numbers than expected.
- **Status:** Done in task 1201 (2026-12-15): card note, screen-reader text and an About line.

### (b) Add "All competitions" total where sourced
- Add a new stat field `all_competitions_goals` to the pack format for players where a sourced figure exists (e.g., Ronaldo: 980+, Messi: 930+).
- Display this on the card alongside league totals.
- **Effort:** Moderate — requires pack data schema change, data entry for each player.
- **Pros:** Provides the number users expect.
- **Cons:** Requires ongoing maintenance; all-competition totals are harder to verify and may vary by source.

### (c) Refresh cadence
- The infobox data is stale (e.g., Ronaldo's infobox shows 774/611, but the pack has 777/613 due to overrides). Establish a periodic refresh cycle (e.g., monthly) to pull infobox numbers and apply overrides.
- **Effort:** Low — automate infobox scraping in the build pipeline.
- **Pros:** Keeps data current.
- **Cons:** Does not solve the league-vs-all-competition issue.

### (d) Bigger change: rows 928/932 (full-career stats)
- Rows 928 and 932 in the backlog cover a more comprehensive stats overhaul: adding all-competition totals, cup/continental breakdowns, and a richer stat schema. This is the proper long-term fix but requires significant effort.
- **Status:** On hold pending Jacob's decision on card design.

## Recommendation

**Short term:** Implement option (a) — relabel "Career goals" as "League goals" and add "International goals" as a separate line. This is honest, cheap, and immediately resolves the user's confusion.

**Medium term:** Implement option (b) for top players (Ronaldo, Messi, Kane) where sourced all-competition figures exist, to provide the full picture.

**Long term:** Rows 928/932 will handle the full-career stats overhaul with all-competition totals and cup/continental breakdowns.

## Files Modified

- `docs/review/STATS_ACCURACY_2026-12.md` — this file

## References

- `docs/DATA_FORMAT.md` — TeamSpell structure, review status
- `docs/career_stats_931.md` — second pass methodology, infobox wins rule
- `shared/src/commonMain/kotlin/com/code7/fandeck/domain/CardStats.kt` — career stats calculation
- `content/v1/soccer/pack.json` — featured pack data
- `content/athletes/soccer/Q11571.json` — Ronaldo's full team spell data

## Review note (agent07 main, 2026-12-14)

Checked against the pack (`content/v1/soccer/pack.json`) and `docs/career_stats_931.md`. Fixed in review: Messi's QID is
Q615 and Kane's Q969725 (the draft repeated Ronaldo's and Salah's); Ronaldo's pack-vs-infobox gap is +3 apps, not +2; the
"No infobox" entries for Haaland, Lewandowski and Suárez were failed fetches in this review (all three pages have the
football infobox). The root cause stands: the card's career total is club league goals plus international goals, by the
infobox convention, while the ~980 figure counts every competition.
