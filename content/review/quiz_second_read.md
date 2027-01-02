# Daily quiz: second read

Second-pair-of-eyes verification of the generated questions (`content/quiz/<sport>.json`, built on `2027-01-01`).

- **Award questions (`award_year_blank`)**: all 1,507 questions across all 116 award groups were compared by script with the published Wikipedia award/leader lists and team championship tables (plus player articles for Japanese league titles and recent seasons).
- **Club blanks and guests (`club_blank`, `guest`)**: 189 questions were compared by script with the players' Wikipedia articles (the club's name and the year both appear there; for a guest in both articles) — all 69 questions flagged in `content/review/quiz_report.md` as `"renamed club"` (29) or `"together more than once"` (40), plus a mixed unflagged sample of 24 per sport (12 `club_blank` + 12 `guest` per sport = 120).

## Counts per sport

| Sport | Award questions checked | Club/guest checked (sample + flagged) | Wrong | Dropped | Could not be confirmed |
|---|---|---|---|---|---|
| soccer | 280 | 30 (24 sample + 6 flagged) | 2 | 4 | 0 |
| cricket | 24 | 61 (24 sample + 37 flagged) | 0 | 0 | 0 |
| basketball | 418 | 29 (24 sample + 5 flagged) | 1 | 1 | 0 |
| baseball | 530 | 32 (24 sample + 8 flagged) | 0 | 0 | 0 |
| american_football | 255 | 37 (24 sample + 13 flagged) | 0 (2 ambiguous) | 2 | 0 |
| **Total** | **1,507** | **189** | **3** | **7** | **0** |

Notes:
- Soccer: two questions offered a real win as a wrong year. The whole `el_pais_europe` group (4 questions) went with them, by removing it from `content/quiz/lists/awards.json`.
- The other 3 (basketball: 1, american_football: 2) were added to `content/quiz/lists/dropped.json`.
- Dropping a question makes the build pick new wrong years for other questions of that sport (294 here). The rebuilt files were therefore compared with the winner lists once more: all 1,500 award questions, with the year convention of each list (a season such as 2011-12 is 2012 in every group). 57 answers are not in the lists that were read (Ichiro Suzuki's and others' Japanese league titles, a few shared titles); they were compared with the winners' own articles. No further error.
- Weakest source: Gianluigi Buffon's three Best European Goalkeeper years are on the award's page, but his own article marks them "citation needed".
- Close call, kept: 1923 is a wrong year for Lou Gehrig's World Series titles. The Yankees won that year and he had played a few games for them, but he was not in the Series and his article counts six titles, from 1927 on.

## Errors found

1. **`soccer-Q615-award-el_pais_europe-2009`..`2012` (4 questions, Lionel Messi — El País King of European Soccer)**
   - **Error:** Lionel Messi also won the award in **2015**, which is missing from his card. As a result, `2015` was offered as a wrong year in `soccer-Q615-award-el_pais_europe-2010` (`[2006, 2015]`) and `soccer-Q615-award-el_pais_europe-2012` (`[2015, 2016]`).
   - **Fix:** Removed `el_pais_europe` from `content/quiz/lists/awards.json`.
   - **Source:** https://en.wikipedia.org/wiki/El_Pa%C3%ADs_(Uruguay)#European_Footballer_of_the_Year

2. **`basketball-Q926248-award-nba_most_improved-2012` (Kawhi Leonard — NBA Most Improved Player)**
   - **Error:** Kawhi Leonard never won NBA Most Improved Player. The 2011–12 NBA Most Improved Player was Ryan Anderson (Leonard was named to the 2012 NBA All-Rookie First Team).
   - **Fix:** Added to `content/quiz/lists/dropped.json`.
   - **Source:** https://en.wikipedia.org/wiki/NBA_Most_Improved_Player

3. **`american_football-Q348011-award-nfl_comeback-1986` (Joe Montana — NFL Comeback Player of the Year)**
   - **Ambiguous, not false:** Montana shared the football writers' (PFWA) award with Tommy Kramer. The best known comeback award, by the Associated Press, was not given that year.
   - **Fix:** Added to `content/quiz/lists/dropped.json`.
   - **Source:** https://en.wikipedia.org/wiki/List_of_NFL_Comeback_Player_of_the_Year_awards

4. **`american_football-Q462925-award-nfl_comeback-2007` (Randy Moss — NFL Comeback Player of the Year)**
   - **Ambiguous, not false:** Moss won the football writers' (PFWA) award; the Associated Press award went to Greg Ellis.
   - **Fix:** Added to `content/quiz/lists/dropped.json`.
   - **Source:** https://en.wikipedia.org/wiki/List_of_NFL_Comeback_Player_of_the_Year_awards

## Errors on the cards

| Player | Award | Year on the card | Right year | Source |
|---|---|---|---|---|
| Lionel Messi (`Q615`) | El País King of European Soccer | missing (2009–2012 listed) | 2015 | https://en.wikipedia.org/wiki/El_Pa%C3%ADs_(Uruguay)#European_Footballer_of_the_Year |
| Kawhi Leonard (`Q926248`) | NBA Most Improved Player Award | 2012 | none (never won; 2011–12 winner was Ryan Anderson) | https://en.wikipedia.org/wiki/NBA_Most_Improved_Player |
