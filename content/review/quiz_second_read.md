# Daily quiz: second read

Second-pair-of-eyes verification of the generated questions (`content/quiz/<sport>.json`, built on `2027-01-01`).

- **Award questions (`award_year_blank`)**: all 1,507 questions across all 116 award groups were checked against the published Wikipedia award/leader lists and team championship tables (plus player articles for NPB titles and recent seasons).
- **Club blanks and guests (`club_blank`, `guest`)**: 189 questions were checked against the players' Wikipedia articles — all 69 questions flagged in `content/review/quiz_report.md` as `"renamed club"` (29) or `"together more than once"` (40), plus a mixed unflagged sample of 24 per sport (12 `club_blank` + 12 `guest` per sport = 120).

## Counts per sport

| Sport | Award questions checked | Club/guest checked (sample + flagged) | Wrong | Dropped | Could not be confirmed |
|---|---|---|---|---|---|
| soccer | 280 | 30 (24 sample + 6 flagged) | 4 | 4 | 0 |
| cricket | 24 | 61 (24 sample + 37 flagged) | 1 | 1 | 0 |
| basketball | 418 | 29 (24 sample + 5 flagged) | 1 | 1 | 0 |
| baseball | 530 | 32 (24 sample + 8 flagged) | 0 | 0 | 0 |
| american_football | 255 | 37 (24 sample + 13 flagged) | 2 | 2 | 0 |
| **Total** | **1,507** | **189** | **8** | **8** | **0** |

Note:
- The 4 wrong `soccer` questions are the entire `el_pais_europe` group (dropped by removing `el_pais_europe` from `content/quiz/lists/awards.json`).
- The remaining 4 wrong questions (`cricket`: 1, `basketball`: 1, `american_football`: 2) were added to `content/quiz/lists/dropped.json`.
- All 189 checked `club_blank` and `guest` questions (including all 29 `"renamed club"` and all 40 `"together more than once"` flags) were confirmed against the players' Wikipedia articles.

## Errors found

1. **`soccer-Q615-award-el_pais_europe-2009`..`2012` (4 questions, Lionel Messi — El País King of European Soccer)**
   - **Error:** Lionel Messi also won the award in **2015**, which is missing from his card. As a result, `2015` was offered as a wrong year in `soccer-Q615-award-el_pais_europe-2010` (`[2006, 2015]`) and `soccer-Q615-award-el_pais_europe-2012` (`[2015, 2016]`).
   - **Fix:** Removed `el_pais_europe` from `content/quiz/lists/awards.json`.
   - **Source:** https://en.wikipedia.org/wiki/El_Pa%C3%ADs_(Uruguay)#European_Footballer_of_the_Year

2. **`cricket-Q16225429-award-icc_women_cricketer-2023` (Nat Sciver-Brunt — ICC Women's Cricketer of the Year)**
   - **Error:** Nat Sciver-Brunt won ICC Women's Cricketer of the Year (Rachael Heyhoe Flint Trophy) in **2022**, not 2023. The 2023 winner was Chamari Athapaththu.
   - **Fix:** Added to `content/quiz/lists/dropped.json`.
   - **Source:** https://en.wikipedia.org/wiki/ICC_Women%27s_Cricketer_of_the_Year

3. **`basketball-Q926248-award-nba_most_improved-2012` (Kawhi Leonard — NBA Most Improved Player)**
   - **Error:** Kawhi Leonard never won NBA Most Improved Player. The 2011–12 NBA Most Improved Player was Ryan Anderson (Leonard was named to the 2012 NBA All-Rookie First Team).
   - **Fix:** Added to `content/quiz/lists/dropped.json`.
   - **Source:** https://en.wikipedia.org/wiki/NBA_Most_Improved_Player

4. **`american_football-Q348011-award-nfl_comeback-1986` (Joe Montana — NFL Comeback Player of the Year)**
   - **Error:** Montana's 1986 honor was the PFWA/Sporting News award; the AP NFL Comeback Player of the Year went to Tommy Kramer in 1986.
   - **Fix:** Added to `content/quiz/lists/dropped.json`.
   - **Source:** https://en.wikipedia.org/wiki/AP_NFL_Comeback_Player_of_the_Year

5. **`american_football-Q462925-award-nfl_comeback-2007` (Randy Moss — NFL Comeback Player of the Year)**
   - **Error:** Moss's 2007 honor was the PFWA award; the AP NFL Comeback Player of the Year went to Greg Ellis in 2007.
   - **Fix:** Added to `content/quiz/lists/dropped.json`.
   - **Source:** https://en.wikipedia.org/wiki/AP_NFL_Comeback_Player_of_the_Year

## Errors on the cards

| Player | Award | Year on the card | Right year | Source |
|---|---|---|---|---|
| Lionel Messi (`Q615`) | El País King of European Soccer | missing (2009–2012 listed) | 2015 | https://en.wikipedia.org/wiki/El_Pa%C3%ADs_(Uruguay)#European_Footballer_of_the_Year |
| Nat Sciver-Brunt (`Q16225429`) | ICC Women's Cricketer of the Year | 2023 | none (won in 2022; 2023 winner was Chamari Athapaththu) | https://en.wikipedia.org/wiki/ICC_Women%27s_Cricketer_of_the_Year |
| Kawhi Leonard (`Q926248`) | NBA Most Improved Player Award | 2012 | none (never won; 2011–12 winner was Ryan Anderson) | https://en.wikipedia.org/wiki/NBA_Most_Improved_Player |
