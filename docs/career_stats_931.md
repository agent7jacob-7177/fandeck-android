# Featured pack career stats (task 931)

The Career number on the card is club + senior international (task 929). This report covers the gap fill of
`content/v1/soccer/pack.json` (60 athletes). The numbers live in `content/overrides/soccer.json`
(DATA_FORMAT section 5a) and `tools/content/build_pack.py` applies them; `pack.json` is never edited by hand.

## Sources and rules

- **Infobox**: the `{{Infobox football biography}}` of the player's English Wikipedia article, fetched with
  `action=query&prop=revisions` on 2026-12-12 by `tools/content/career_stats.py` (revision id and revision date are in each
  override entry). `clubs/caps/goals` are league matches, `national_team/national_caps/national_goals` senior international.
  The "as of" date is the infobox's own `club_update` / `national_team_update`. Many older players have none (shown as —).
- **Wikidata**: P54 spells with P1350 / P1351 qualifiers, read live on 2026-12-12 and compared with the drafts; the live values equal
  what is in the pack. Only 48 of 425 statements with numbers carry a point-in-time qualifier (P585).
- Senior national teams only. U-xx, Olympic, "B" and Great Britain rows are not used. Catalonia stays as it was (it is `national` in the pack).
- A gap (empty or partial stats) is filled from the infobox row of the same club and years. Two rows for one spell are summed
  (Prinz, 1. FFC Frankfurt 1998-2002 + 2003-2011). A blank or `?` infobox cell is left empty.
- A value that already exists is replaced only when the spell is ongoing in both sources, the infobox is not lower, and the
  infobox as-of date is later than Wikidata's point in time, or Wikidata has no date. **Wikidata has no date for 9 of the 29
  replacements >5% below**, they are marked "undated". For finished spells the two sources count different things in places
  (all competitions vs league), nothing is "newer", so the Wikidata value stays and the difference is listed below.
- Extra changes: Zidane's empty `France B` 1995 spell removed; two spells that duplicated another spell with identical numbers
  removed (Marta, Santos 2009-2009; Hamm, magicJack 2001-2003); England senior spells added for Earps and James (they had no
  national spell); James's Manchester United end set to 2021 and Oshoala's Bay FC end to 2025 to match the infobox rows they were filled from.

## Result

`career_gaps.py` before: club_no_stats=26, national_no_stats=7, no_national_spell=2, extra_empty_national=1.
After: club_no_stats=18, all other issues 0. 46 athletes changed. Sum of Career apps over the 60: 25202 -> 28095.

## All 60 athletes

Columns: club apps/goals, country (senior international) apps/goals, career (= club + country) apps/goals. Changed values are bold with the old value.
Source: wikidata = pack values only, infobox = all numbers from the infobox, both = Wikidata numbers cross-checked or replaced by the infobox.
As of: infobox club date / national date.

| Athlete | Club | Country | Career | Source | Infobox as of | Notes |
|---|---|---|---|---|---|---|
| Abby Wambach (Q233112) | 116/70 | 255/184 | 371/254 | both | — / — |  no source: magicJack, Florida Gators women's soc |
| Achraf Hakimi (Q26932598) | **267/39** (was 261/36) | **105/14** (was 102/12) | **372/53** (was 363/48) | both | 2026-12-12 / 2026-11-17 | **changed** updated (infobox newer): Morocco men's 102/12→105/14, Paris Saint-Germain FC 133/19→139/22 |
| Ada Hegerberg (Q129118) | **265/238** (was 73/50) | **103/57** (was 0/0) | **368/295** (was 73/50) | both | 2026-11-22 / 2026-12-05 | **changed** filled: Norway women's 103/57, OL Lyonnes 192/188 |
| Aitana Bonmatí (Q27995553) | **215/78** (was 168/52) | **93/33** (was 56/20) | **308/111** (was 224/72) | both | 2025-11-23 / 2026-12-06 | **changed** updated (infobox newer): FC Barcelona 168/52→215/78, Spain women's 54/19→91/32; no source: Deportiu Ribes, CF Cubelles, FC Barcelona, FC Barcelona B |
| Alexia Putellas (Q4721366) | 420/172 | 94/22 | 514/194 | both | 2026-10-28 / 2026-10-13 |  no source: CE Sabadell, FC Barcelona, RCD Espanyol Femenino, RCD Espanyol Femenino |
| Alisson Becker (Q18237361) | **351/1** (was 342/1) | 83/0 | **434/1** (was 425/1) | both | 2026-12-05 / 2026-07-05 | **changed** updated (infobox newer): Liverpool F.C. 261/1→270/1; DISAGREES >5% (Wikidata kept): S.C. Internacional wd 44/0 vs ib 80/0 |
| Andrés Iniesta (Q43729) | 630/66 | 132/13 | 762/79 | both | — / — |   |
| Asisat Oshoala (Q17747951) | **113/75** (was 75/67) | **74/40** (was 17/11) | **187/115** (was 92/78) | both | — / 2026-08-16 | **changed** filled: Bay FC 38/8; updated (infobox newer): Nigeria women's 17/11→74/40; DISAGREES >5% (Wikidata kept): Liverpool F.C. Women wd 12/3 vs ib 9/3, FC Barcelona wd 32/33 vs ib 101/85; no source: FC Robo, Rivers Angels F.C. |
| Birgit Prinz (Q109868) | **285/283** (was 95/69) | 214/128 | **499/411** (was 309/197) | both | — / — | **changed** filled: 1. FFC Frankfurt 190/214 |
| Bukayo Saka (Q59306386) | **233/63** (was 232/63) | 59/19 | **292/82** (was 291/82) | both | 2026-10-18 / 2026-10-03 | **changed** updated (infobox newer): Arsenal F.C. 232/63→233/63 |
| Caroline Graham Hansen (Q5045087) | 212/81 | **129/56** (was 87/38) | **341/137** (was 299/119) | both | 2026-11-21 / 2026-12-05 | **changed** updated (infobox newer): Norway women's 87/38→129/56 |
| Christian Pulisic (Q22279773) | **299/69** (was 291/65) | **92/36** (was 90/33) | **391/105** (was 381/98) | both | 2026-12-06 / 2026-11-17 | **changed** updated (infobox newer): United States soccer team 90/33→92/36, AC Milan 103/32→111/36; DISAGREES >5% (Wikidata kept): Borussia Dortmund wd 81/10 vs ib 90/13 |
| Christine Sinclair (Q262802) | 398/230 | 319/190 | 717/420 | both | — / — |  DISAGREES >5% (Wikidata kept): Portland Thorns FC wd 218/75 vs ib 204/82 |
| Cristiano Ronaldo (Q11571) | **775/613** (was 771/610) | 234/146 | **1009/759** (was 1005/756) | both | 2026-12-12 / — | **changed** updated (infobox newer): Al-Nassr 117/110→121/113; no source: CF Andorinha, C.D. Nacional, Sporting C.P. Youth and Ac |
| Didier Drogba (Q48892) | 511/219 | 104/65 | 615/284 | both | — / — |  DISAGREES >5% (Wikidata kept): CF Montréal wd 39/24 vs ib 33/21, Phoenix Rising FC wd 26/17 vs ib 21/13; no source: Levallois SC |
| Diego Maradona (Q17515) | 491/259 | 91/34 | 582/293 | both | — / — |  no source: Argentinos Juniors |
| Erling Haaland (Q28967995) | **284/217** (was 276/211) | **61/68** (was 59/65) | **345/285** (was 335/276) | both | 2026-12-05 / 2026-11-17 | **changed** updated (infobox newer): Norway men's 59/65→61/68, Manchester City F.C. 138/118→146/124 |
| Florian Wirtz (Q94699949) | **188/43** (was 179/40) | **50/15** (was 48/12) | **238/58** (was 227/52) | both | 2026-12-12 / 2026-11-16 | **changed** updated (infobox newer): Germany men's 48/12→50/15, Liverpool F.C. 39/5→48/8 |
| Franz Beckenbauer (Q4457) | 572/83 | 105/14 | 677/97 | both | — / — |   |
| George Weah (Q173139) | **442/210** (was 350/134) | 75/18 | **517/228** (was 425/152) | both | — / — | **changed** filled: Bong Range United 2/1, Mighty Barrolle 10/7, Invincible Eleven 23/24, Tonnerre Yaoundé 18/14, Al Jazira 39/30; no source: Young Survivors |
| Gianluigi Buffon (Q68060) | 755/0 | 176/0 | 931/0 | both | — / — |   |
| Harry Kane (Q969725) | **477/329** (was 472/328) | **127/93** (was 125/91) | **604/422** (was 597/419) | both | 2026-11-20 / 2026-11-15 | **changed** updated (infobox newer): England men's 125/91→127/93, FC Bayern Munich 99/101→104/102; no source: Tottenham Hotspur F.C. Res |
| Homare Sawa (Q230865) | 411/157 | 204/83 | 615/240 | both | — / — |  no source: Denver Diamonds |
| Jamal Musiala (Q96072055) | **168/51** (was 164/50) | **46/10** (was 42/9) | **214/61** (was 206/59) | both | 2026-11-20 / 2026-06-30 | **changed** updated (infobox newer): FC Bayern Munich 154/48→158/49, Germany men's 42/9→46/10 |
| Johan Cruyff (Q17163) | 515/290 | 50/33 | 565/323 | both | — / — |  DISAGREES >5% (Wikidata kept): Los Angeles Aztecs wd 23/13 vs ib 22/14 |
| Jude Bellingham (Q66241169) | **235/55** (was 228/53) | **62/14** (was 60/14) | **297/69** (was 288/67) | both | 2026-12-06 / 2026-11-15 | **changed** updated (infobox newer): England men's 60/14→62/14, Real Madrid 95/37→102/39 |
| Kevin De Bruyne (Q357984) | **403/104** (was 397/103) | **129/41** (was 127/40) | **532/145** (was 524/143) | both | 2026-11-21 / 2026-11-15 | **changed** updated (infobox newer): Belgium men's 127/40→129/41, SSC Napoli 24/8→30/9 |
| Khadija Shaw (Q57915853) | **139/128** (was 0/0) | **52/69** (was 0/0) | **191/197** (was 0/0) | both | 2026-11-22 / 2026-12-05 | **changed** filled: Jamaica women's 52/69, Girondins de Bordeaux 35/32, Manchester City W.F.C. 104/96; no source: Tennessee Lady Volunteers  |
| Kylian Mbappé (Q21621995) | **339/265** (was 337/265) | **108/67** (was 107/67) | **447/332** (was 444/332) | both | 2026-12-06 / 2026-11-15 | **changed** updated (infobox newer): France men's 107/67→108/67, Real Madrid 79/70→81/70 |
| Lamine Yamal (Q113704154) | **117/42** (was 110/37) | **38/11** (was 37/11) | **155/53** (was 147/48) | both | 2026-12-02 / 2026-11-15 | **changed** updated (infobox newer): FC Barcelona 109/37→116/42, Spain men's 37/11→38/11; no source: FC Barcelona Juvenil A |
| Lauren James (Q42416276) | **45/22** (was 0/0) | **42/11** (was 0/0) | **87/33** (was 0/0) | both | 2026-11-01 / 2026-10-13 | **changed** filled: Arsenal F.C. 5/0, Manchester United W.F.C. 40/22; added senior team 42/11 |
| Lautaro Martínez (Q21484126) | **323/159** (was 320/158) | 87/42 | **410/201** (was 407/200) | both | 2026-12-05 / 2026-10-07 | **changed** updated (infobox newer): Inter Milan 272/136→275/137 |
| Lena Oberdorf (Q56928666) | **36/12** (was 0/0) | **51/4** (was 0/0) | **87/16** (was 0/0) | both | 2026-12-11 / 2024-07-16 | **changed** filled: Germany women's 51/4; no source: SGS Essen |
| Lionel Messi (Q615) | **694/583** (was 682/575) | 208/126 | **902/709** (was 890/701) | both | 2026-11-08 / — | **changed** updated (infobox newer): Inter Miami CF 72/68→84/76 |
| Lucy Bronze (Q6698219) | **233/25** (was 52/6) | **150/22** (was 0/0) | **383/47** (was 52/6) | both | 2026-11-21 / 2026-12-05 | **changed** filled: Sunderland A.F.C. Women 25/5, England women's 150/22, Manchester City W.F.C. 34/5, OL Lyonnes 50/3, Manchester City W.F.C. 31/2, FC Barcelona 41/4; DISAGREES >5% (Wikidata kept): Everton F.C. Women wd 24/3 vs ib 20/2 |
| Marta (Q228616) | **473/302** (was 289/259) | **214/122** (was 0/0) | **687/424** (was 289/259) | both | 2026-11-08 / 2024-08-10 | **changed** filled: Brazil women's 214/122, FC Rosengård 43/23, Orlando Pride 155/46; removed duplicate/empty spell; DISAGREES >5% (Wikidata kept): Tyresö FF wd 35/24 vs ib 38/27 |
| Mary Earps (Q24150891) | **210/0** (was 0/0) | **53/0** (was 0/0) | **263/0** (was 0/0) | both | 2026-11-15 / 2026-11-15 | **changed** filled: Leicester City F.C. 0/0, Nottingham Forest Women F. 4/0, Doncaster Rovers Belles L. 27/0, Birmingham City F.C. 11/0, Bristol City W.F.C. 28/0, Reading F.C. 34/0, VfL Wolfsburg 4/0, Manchester United W.F.C. 102/0; added senior team 53/0 |
| Mia Hamm (Q222086) | **49/25** (was 98/50) | 275/158 | **324/183** (was 373/208) | both | 2007-06-28 / 2007-06-29 | **changed** removed duplicate/empty spell; DISAGREES >5% (Wikidata kept): Washington Freedom wd 49/25 vs ib 49/28; no source: North Carolina Tar Heels w |
| Mohamed Salah (Q1354960) | **507/258** (was 493/248) | **124/70** (was 115/67) | **631/328** (was 608/315) | both | 2026-12-06 / 2026-11-17 | **changed** updated (infobox newer): Egypt men's 115/67→124/70, Trabzonspor 0/0→14/10; DISAGREES >5% (Wikidata kept): Al Mokawloon Al Arab SC wd 37/11 vs ib 40/11 |
| Mohammed Kudus (Q56877051) | **213/47** (was 204/46) | 46/13 | **259/60** (was 250/59) | both | 2026-12-07 / 2025-10-12 | **changed** updated (infobox newer): Tottenham Hotspur F.C. 23/2→32/3 |
| Paolo Maldini (Q483027) | **647/29** (was 647/0) | 126/7 | **773/36** (was 773/7) | both | — / — | **changed** filled: AC Milan 647/29 |
| Pedri (Q66606355) | **217/27** (was 209/27) | **55/6** (was 53/6) | **272/33** (was 262/33) | both | 2026-12-05 / 2026-11-15 | **changed** updated (infobox newer): FC Barcelona 173/23→181/23, Spain men's 53/6→55/6; no source: UD Tegueste, CD Laguna de Tenerife, UD Las Palmas |
| Pelé (Q12897) | 724/754 | 92/77 | 816/831 | both | — / — |  DISAGREES >5% (Wikidata kept): Santos F.C. wd 659/643 vs ib 583/569, New York Cosmos wd 65/111 vs ib 64/37; no source: Bauru Atlético Clube |
| Rodri (Q20994118) | **345/29** (was 339/28) | 74/5 | **419/34** (was 413/33) | both | 2026-12-05 / 2026-10-07 | **changed** updated (infobox newer): FC Barcelona 7/0→13/1; DISAGREES >5% (Wikidata kept): Villarreal CF wd 63/1 vs ib 39/1; no source: CF Rayo Majadahonda, Atlético Madrid Juvenil, Villarreal CF Youth |
| Ronaldinho (Q39444) | **512/205** (was 511/205) | 97/33 | **609/238** (was 608/238) | both | 2026-11-15 / — | **changed** updated (infobox newer): S.C. Ravenna Sport 0/0→1/0 |
| Ronaldo (Q529207) | 431/285 | 98/62 | 529/347 | both | — / — |  DISAGREES >5% (Wikidata kept): Cruzeiro E.C. wd 14/12 vs ib 34/34, Real Madrid wd 177/104 vs ib 127/83, S.C. Corinthians Paulista wd 69/35 vs ib 52/29 |
| Salma Paralluelo (Q61762234) | **172/97** (was 168/95) | **55/17** (was 1/3) | **227/114** (was 169/98) | both | 2026-10-19 / 2026-12-06 | **changed** filled: OL Lyonnes 4/2; updated (infobox newer): Spain women's 1/3→55/17; DISAGREES >5% (Wikidata kept): FC Barcelona wd 131/72 vs ib 75/44; no source: Playas de Castellon |
| Sam Kerr (Q919634) | 237/161 | **144/76** (was 88/42) | **381/237** (was 325/203) | both | 2026-11-01 / 2026-11-29 | **changed** updated (infobox newer): Australia women's 88/42→144/76; DISAGREES >5% (Wikidata kept): Sydney FC wd 12/9 vs ib 24/13, Western New York Flash wd 19/6 vs ib 41/15, Chelsea F.C. Women wd 20/13 vs ib 93/65 |
| Son Heung-min (Q439722) | **509/184** (was 491/177) | **153/59** (was 144/56) | **662/243** (was 635/233) | both | 2026-11-07 / 2026-11-17 | **changed** updated (infobox newer): South Korea men's 144/56→153/59, Los Angeles FC 23/9→41/16 |
| Sophia Wilson (Q29074804) | **137/83** (was 96/54) | **68/26** (was 0/14) | **205/109** (was 96/68) | both | 2026-11-05 / 2026-12-05 | **changed** filled: United States soccer team 68/26; updated (infobox newer): Portland Thorns FC 62/30→103/59 |
| Sunil Chhetri (Q561004) | 310/154 | **157/95** (was 0/0) | **467/249** (was 310/154) | both | 2025-04-12 / — | **changed** filled: India men's 157/95; DISAGREES >5% (Wikidata kept): Mohun Bagan AC wd 20/10 vs ib 18/10, East Bengal wd 14/11 vs ib 17/9, Dempo S.C. wd 13/9 vs ib 13/8, Mohun Bagan AC wd 14/10 vs ib 14/6, Bengaluru FC wd 140/58 vs ib 43/16, Mumbai City FC wd 11/7 vs ib 15/7, Bengaluru FC wd 12/5 vs ib 14/5; no source: Mumbai City FC |
| Takefusa Kubo (Q27067753) | **253/35** (was 248/34) | **56/8** (was 54/7) | **309/43** (was 302/41) | both | 2026-11-29 / 2026-11-17 | **changed** updated (infobox newer): Japan men's 54/7→56/8, Real Sociedad 130/23→135/24 |
| Thibaut Courtois (Q73360) | **525/0** (was 518/0) | 115/0 | **640/0** (was 633/0) | both | 2026-12-06 / 2026-07-10 | **changed** updated (infobox newer): Real Madrid 240/0→247/0 |
| Thierry Henry (Q45901) | 704/338 | 123/51 | 827/389 | both | — / — |  DISAGREES >5% (Wikidata kept): Arsenal F.C. wd 377/228 vs ib 254/174 |
| Trinity Rodman (Q97760769) | **127/40** (was 0/0) | **59/13** (was 0/0) | **186/53** (was 0/0) | both | 2026-11-04 / 2026-10-13 | **changed** filled: Washington Spirit 127/40, United States soccer team 59/13 |
| Victor Osimhen (Q25253293) | **233/139** (was 228/135) | 51/35 | **284/174** (was 279/170) | both | 2026-10-30 / 2026-01-14 | **changed** updated (infobox newer): Galatasaray S.K. 24/19→29/23 |
| Vinícius Júnior (Q28973866) | **309/94** (was 305/93) | **59/19** (was 57/14) | **368/113** (was 362/107) | both | 2026-12-06 / 2026-11-17 | **changed** updated (infobox newer): Real Madrid 250/78→254/79, Brazil men's 57/14→59/19 |
| Virgil van Dijk (Q133903) | **491/47** (was 483/47) | 100/14 | **591/61** (was 583/61) | both | 2026-12-05 / 2026-10-04 | **changed** updated (infobox newer): Liverpool F.C. 278/27→286/27 |
| Xavi Hernández (Q17500) | 648/82 | 145/15 | 793/97 | both | — / — |  DISAGREES >5% (Wikidata kept): FC Barcelona Atlètic wd 61/3 vs ib 55/3 |
| Zinedine Zidane (Q1835) | 506/95 | 108/31 | 614/126 | both | — / — | **changed** removed duplicate/empty spell; no source: France B |

## Disagreements above 5%, Wikidata value kept (finished spells)

Decision for the owner: these could all move to the infobox (league-only) numbers. They were left alone because nothing says the infobox is newer.

| Athlete | Spell | Wikidata (pack) | Infobox |
|---|---|---|---|
| Pelé | Santos F.C. 1956–1974 | 659/643 | 583/569 (1956–1974) |
| Pelé | New York Cosmos 1975–1977 | 65/111 | 64/37 (1975–1977) |
| Mohamed Salah | Al Mokawloon Al Arab SC 2010–2012 | 37/11 | 40/11 (2010–2012) |
| Johan Cruyff | Los Angeles Aztecs 1979–1979 | 23/13 | 22/14 (1979) |
| Xavi Hernández | FC Barcelona Atlètic 1997–2000 | 61/3 | 55/3 (1997–1999) |
| Asisat Oshoala | Liverpool F.C. Women 2015–2015 | 12/3 | 9/3 (2015–2016) |
| Asisat Oshoala | FC Barcelona Femení 2019–2024 | 32/33 | 101/85 (2019–2024) |
| Alisson Becker | S.C. Internacional 2013–2016 | 44/0 | 80/0 (2013–2016) |
| Rodri | Villarreal CF 2015–2018 | 63/1 | 39/1 (2015–2016) |
| Mia Hamm | Washington Freedom 2001–2003 | 49/25 | 49/28 (2001–2003) |
| Christian Pulisic | Borussia Dortmund 2016–2019-01-02 | 81/10 | 90/13 (2016–2019) |
| Marta | Tyresö FF 2012–2014 | 35/24 | 38/27 (2012–2014) |
| Christine Sinclair | Portland Thorns FC 2013-01-11–2024 | 218/75 | 204/82 (2013–2024) |
| Thierry Henry | Arsenal F.C. 1999-08-03–2007 | 377/228 | 254/174 (1999–2007) |
| Didier Drogba | CF Montréal 2015-07-27–2016-12-31 | 39/24 | 33/21 (2015–2016) |
| Didier Drogba | Phoenix Rising FC 2017–2018-11 | 26/17 | 21/13 (2017–2018) |
| Ronaldo | Cruzeiro E.C. 1993–1994 | 14/12 | 34/34 (1993–1994) |
| Ronaldo | Real Madrid Club de Fútbol 2002–2007 | 177/104 | 127/83 (2002–2007) |
| Ronaldo | S.C. Corinthians Paulista 2009–2011 | 69/35 | 52/29 (2009–2011) |
| Sunil Chhetri | Mohun Bagan AC 2002–2005 | 20/10 | 18/10 (2002–2005) |
| Sunil Chhetri | East Bengal Club 2008–2009 | 14/11 | 17/9 (2008–2009) |
| Sunil Chhetri | Dempo S.C. 2009–2010 | 13/9 | 13/8 (2009–2010) |
| Sunil Chhetri | Mohun Bagan AC 2011–2012 | 14/10 | 14/6 (2011–2012) |
| Sunil Chhetri | Bengaluru FC 2013–2015 | 140/58 | 43/16 (2013–2015) |
| Sunil Chhetri | Mumbai City FC 2015–2015 | 11/7 | 15/7 (2015–2016) |
| Sunil Chhetri | Bengaluru FC 2016–2016 | 12/5 | 14/5 (2016) |
| Salma Paralluelo | FC Barcelona Femení 2022–2026 | 131/72 | 75/44 (2022–2026) |
| Lucy Bronze | Everton F.C. Women 2010–2012 | 24/3 | 20/2 (2010–2012) |
| Sam Kerr | Sydney FC 2012–2013 | 12/9 | 24/13 (2012–2014) |
| Sam Kerr | Western New York Flash 2013–2013 | 19/6 | 41/15 (2013–2014) |
| Sam Kerr | Chelsea F.C. Women 2020-01-01–2026 | 20/13 | 93/65 (2020–2026) |

## Disagreements above 5%, replaced by the infobox (ongoing spells)

| Athlete | Spell | Was (Wikidata) | Now (infobox) | Wikidata point in time |
|---|---|---|---|---|
| Lamine Yamal | FC Barcelona | 109/37 | 116/42 | 2026-10-10 |
| Mohamed Salah | Egypt men's national football team | 115/67 | 124/70 | 2026-01-17 |
| Mohamed Salah | Trabzonspor | 0/0 | 14/10 | undated |
| Asisat Oshoala | Nigeria women's national football team | 17/11 | 74/40 | undated |
| Rodri | FC Barcelona | 7/0 | 13/1 | 2026-10-10 |
| Christian Pulisic | United States men's national soccer team | 90/33 | 92/36 | 2026-07-06 |
| Christian Pulisic | AC Milan | 103/32 | 111/36 | 2026-10-12 |
| Victor Osimhen | Galatasaray S.K. | 24/19 | 29/23 | 2026-08-14 |
| Achraf Hakimi | Morocco men's national football team | 102/12 | 105/14 | 2026-07-09 |
| Achraf Hakimi | Paris Saint-Germain FC | 133/19 | 139/22 | 2026-10-10 |
| Takefusa Kubo | Japan men's national football team | 54/7 | 56/8 | 2026-10-05 |
| Aitana Bonmatí | FC Barcelona Femení | 168/52 | 215/78 | undated |
| Aitana Bonmatí | Spain women's national association football team | 54/19 | 91/32 | undated |
| Erling Haaland | Manchester City F.C. | 138/118 | 146/124 | 2026-10-12 |
| Vinícius Júnior | Brazil men's national football team | 57/14 | 59/19 | 2026-10-04 |
| Sophia Wilson | Portland Thorns FC | 62/30 | 103/59 | undated |
| Kevin De Bruyne | SSC Napoli | 24/8 | 30/9 | 2026-09-20 |
| Ronaldinho | S.C. Ravenna Sport | 0/0 | 1/0 | undated |
| Son Heung-min | South Korea men's national football team | 144/56 | 153/59 | 2026-06-03 |
| Son Heung-min | Los Angeles FC | 23/9 | 41/16 | 2026-05-24 |
| Caroline Graham Hansen | Norway women's national football team | 87/38 | 129/56 | undated |
| Mohammed Kudus | Tottenham Hotspur F.C. | 23/2 | 32/3 | 2026-09-19 |
| Lionel Messi | Inter Miami CF | 72/68 | 84/76 | 2026-08-30 |
| Salma Paralluelo | Spain women's national association football team | 1/3 | 55/17 | undated |
| Jude Bellingham | Real Madrid Club de Fútbol | 95/37 | 102/39 | 2026-10-10 |
| Sam Kerr | Australia women's national association football team | 88/42 | 144/76 | undated |
| Florian Wirtz | Germany men's national association football team | 48/12 | 50/15 | 2026-10-04 |
| Florian Wirtz | Liverpool F.C. | 39/5 | 48/8 | 2026-10-13 |
| Jamal Musiala | Germany men's national association football team | 42/9 | 46/10 | 2026-06-06 |

## Still empty after the change (18 athletes)

All of these are youth, academy, college or reserve spells with no league row in the infobox, or a blank infobox cell:
Yamal (Juvenil A), Ronaldo (Andorinha, Nacional, Sporting youth), Pelé (Bauru), Weah (Young Survivors), Maradona (Argentinos Juniors 1969-1976),
Oshoala (FC Robo; Rivers Angels has goals 6 and no appearances in either source), Rodri (Rayo Majadahonda, Atlético Juvenil, Villarreal Youth),
Hamm (North Carolina), Sawa (Denver Diamonds), Wambach (magicJack 2002-2004, Florida Gators), Bonmatí (Ribes, Cubelles, Barcelona 2012-14, Barcelona B),
Putellas (Sabadell, Barcelona 2005-06, Espanyol x2), Drogba (Levallois), Shaw (Tennessee), Paralluelo (Playas de Castellón),
Pedri (Tegueste, Laguna de Tenerife, Las Palmas 2018-19), Kane (Tottenham Reserves and Academy), Chhetri (Mumbai City 2016-).

Chhetri's open `Mumbai City FC 2016-` spell is a Wikidata error: the infobox has Bengaluru 2017- with 179/67, and Mumbai City 2015-2016 with 15/7. Not changed.

## Not done

- Clubs the infobox lists that the pack has no spell for were not added (needs a team QID per club): Chhetri Bengaluru 2017- (179/67),
  Lauren James Chelsea 2021- (68/31), Earps Paris Saint-Germain 2024-2026 (42/0) and London City Lionesses 2026- (3/0), Bronze Chelsea 2024- (42/3),
  Oberdorf Wolfsburg 2020-2024 (71/17) and Bayern 2024- (9/3), Oshoala Al Hilal 2025- (24/25), Weah Africa Sports 1987 (2/1), Wambach Ajax America 2005 (3/5).
  The list is from the cached infobox rows I looked at, not an exhaustive diff.
- Spells with stats whose club has no matching infobox row (Beckenbauer Bayern, Iniesta Barcelona Atlètic, Pulisic Dortmund loan, Sinclair Pilots, Kerr Sydney/Flash/Gotham 2013-2017, ...) were left as they are.
- The review page `content/review/soccer.html` is built from the drafts, so it does not show the override numbers.
