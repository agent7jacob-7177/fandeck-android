# Featured pack career stats (task 931)

The Career number on the card is club + senior international (task 929; label "League and international matches"). This report covers the gap fill of
`content/v1/soccer/pack.json` (60 athletes). The numbers live in `content/overrides/soccer.json`
(DATA_FORMAT section 5a) and `tools/content/build_pack.py` applies them; `pack.json` is never edited by hand.
Two passes: the first filled gaps and left finished spells alone; **the second pass (this version) applies one counting rule to every club spell.**

## Sources and rules

- **Infobox**: the `{{Infobox football biography}}` of the player's English Wikipedia article, fetched on 2026-12-12 by `tools/content/career_stats.py`
  (revision id and revision date are in each override entry). `clubs/caps/goals` are league matches, `national_team/national_caps/national_goals` senior international.
  The "as of" date is the infobox's own `club_update` / `national_team_update`; many older players have none (null in the override).
- **Club spells: the infobox league numbers win, finished and ongoing alike**, whenever the infobox has a row for that club. Wikidata (P54 with P1350/P1351)
  stays only where the infobox has no row (or a blank cell). This matches the card label.
- Rows are matched to spells by club and years. Loans are separate infobox rows and stay separate spells. Where one row covers two pack spells they are merged
  into one (Kerr Sydney FC, Kerr Western New York Flash, Pulisic Dortmund, Chhetri Mumbai City); where two rows sit on one spell it is split (Prinz 1. FFC Frankfurt 1998-2002 + 2003-2011, Sawa Nippon TV Beleza 2004-2008 + loan 2009 + 2010). Each op's `note` says what was done.
- Senior national teams only, unchanged from the first pass (U-xx, Olympic, "B" and Great Britain rows are not used; Catalonia stays as it was).
- A blank or `?` infobox cell is not used; the spell keeps what it had.
- Reserve-team rows whose link points at the parent club article ("Monaco B", "Kolbotn 2", "Bryne 2", "Molde 2") and rows without any article link are not added: no QID can be confirmed for the reserve team.
- Missing club spells the infobox lists were added when the club's QID could be confirmed (table below).
- Unchanged from pass one: Zidane's empty `France B` spell removed; Marta's Santos 2009-2009 and Hamm's magicJack 2001-2003 duplicates removed; England senior spells added for Earps and James.

## Result (second pass)

`career_gaps.py` now reports club_no_stats for 17 athletes (first pass 18), everything else 0; the 31 spells are listed below.
Sum of Career apps over the 60: 25202 (original) -> 28095 (first pass) -> 28555 (this pass).
Ops this pass: 43 finished-spell replacements, 28 ongoing-spell replacements, 30 fills, 21 added spells, 4 merged-away spells.

Sanity check on every athlete (career apps >= goals for outfield players, no spell with goals > 3 x apps, no negative number, no end before start): one violation, Khadija Shaw
career 191 apps / 197 goals. Both come straight from the infobox (Jamaica 52 caps / 69 goals; Manchester City 104/96, Bordeaux 35/32) and were left as they are.

## Finished-spell replacements (infobox wins over Wikidata)

- Pelé – Santos: 659/643 → 583/569
- Pelé – New York Cosmos: 65/111 → 64/37
- Ada Hegerberg – Kolbotn: 30/15 → 31/15
- Mohamed Salah – Al-Mokawloon: 37/11 → 40/11
- Johan Cruyff – Ajax: 240/190 → 245/193
- Johan Cruyff – Los Angeles Aztecs: 23/13 → 22/14
- Johan Cruyff – Washington Diplomats: 30/12 → 29/12
- Xavi Hernández – Barcelona B: 61/3 → 55/3
- Xavi Hernández – Al Sadd: 82/21 → 82/20
- Asisat Oshoala – Liverpool: 12/3 → 9/3
- Asisat Oshoala – Barcelona: 32/33 → 101/85
- Alisson Becker – Internacional: 44/0 → 80/0
- Mia Hamm – Washington Freedom: 49/25 → 49/28
- Christian Pulisic – Borussia Dortmund: 81/10 → 90/13
- Marta – Tyresö: 35/24 → 38/27
- Christine Sinclair – Portland Thorns: 218/75 → 204/82
- Andrés Iniesta – Barcelona B: 54/5 → 49/5
- Franz Beckenbauer – Bayern Munich: 439/64 → 427/60
- Thierry Henry – Arsenal: 377/228 → 254/174
- Alexia Putellas – Espanyol: 24/3 → 25/3
- Alexia Putellas – Barcelona: 355/151 → 350/156
- Paolo Maldini – Milan: 647/None → 647/29
- Didier Drogba – Montreal Impact: 39/24 → 33/21
- Didier Drogba – Phoenix Rising: 26/17 → 21/13
- Caroline Graham Hansen – Barcelona: 37/15 → 151/81
- Ronaldo – Cruzeiro: 14/12 → 34/34
- Ronaldo – Real Madrid: 177/104 → 127/83
- Ronaldo – Corinthians: 69/35 → 52/29
- Sunil Chhetri – Mohun Bagan: 20/10 → 18/10
- Sunil Chhetri – JCT: 48/22 → 48/21
- Sunil Chhetri – East Bengal: 14/11 → 17/9
- Sunil Chhetri – Dempo: 13/9 → 13/8
- Sunil Chhetri – Chirag United: 27/18 → 7/7
- Sunil Chhetri – Mohun Bagan: 14/10 → 14/6
- Sunil Chhetri – Bengaluru: 140/58 → 43/16
- Sunil Chhetri – Mumbai City: 11/7 → 15/7
- Sunil Chhetri – → Bengaluru (loan): 12/5 → 14/5
- Salma Paralluelo – Barcelona: 131/72 → 75/44
- Lucy Bronze – Everton: 24/3 → 20/2
- Gianluigi Buffon – Parma: 169/0 → 168/0
- Sam Kerr – Sydney FC: 12/9 → 24/13
- Sam Kerr – Western New York Flash: 19/6 → 41/15
- Sam Kerr – Chelsea: 20/13 → 93/65

## Ongoing-spell replacements

- Lamine Yamal – Barcelona: 109/37 → 116/42
- Cristiano Ronaldo – Al-Nassr: 117/110 → 121/113
- Virgil van Dijk – Liverpool: 278/27 → 286/27
- Mohamed Salah – Trabzonspor: 0/0 → 14/10
- Alisson Becker – Liverpool: 261/1 → 270/1
- Rodri – Barcelona: 7/0 → 13/1
- Lautaro Martínez – Inter Milan: 272/136 → 275/137
- Kylian Mbappé – Real Madrid: 79/70 → 81/70
- Christian Pulisic – AC Milan: 103/32 → 111/36
- Victor Osimhen – Galatasaray: 24/19 → 29/23
- Achraf Hakimi – Paris Saint-Germain: 133/19 → 139/22
- Takefusa Kubo – Real Sociedad: 130/23 → 135/24
- Aitana Bonmatí – Barcelona: 168/52 → 215/78
- Erling Haaland – Manchester City: 138/118 → 146/124
- Vinícius Júnior – Real Madrid: 250/78 → 254/79
- Sophia Wilson – Portland Thorns: 62/30 → 103/59
- Kevin De Bruyne – Napoli: 24/8 → 30/9
- Ronaldinho – Ravenna: 0/0 → 1/0
- Son Heung-min – Los Angeles FC: 23/9 → 41/16
- Mohammed Kudus – Tottenham Hotspur: 23/2 → 32/3
- Bukayo Saka – Arsenal: 232/63 → 233/63
- Lionel Messi – Inter Miami: 72/68 → 84/76
- Jude Bellingham – Real Madrid: 95/37 → 102/39
- Pedri – Barcelona: 173/23 → 181/23
- Thibaut Courtois – Real Madrid: 240/0 → 247/0
- Florian Wirtz – Liverpool: 39/5 → 48/8
- Jamal Musiala – Bayern Munich: 154/48 → 158/49
- Harry Kane – Bayern Munich: 99/101 → 104/102

## Spells added (club QID checks)

How each QID was checked: the infobox link target is resolved on enwiki (`action=query&redirects=1&prop=pageprops`, `wikibase_item`), the Wikidata item's enwiki
sitelink must equal the resolved title, its P31 must be association football club (Q476028) or a class Wikidata uses for women's/reserve teams (Q51481377 women's association football club,
Q28140340 women's association football team, Q15944511 association football team), and `wbsearchentities` on the item label must return the item. Where the pack already had a spell for the same club, the QID must equal the pack's.

| Athlete | Spell | Apps/goals | QID | Check |
|---|---|---|---|---|
| Birgit Prinz | 1. FFC Frankfurt 2003–2011 | 114/136 | Q162449 | split of the pack's own 1. FFC Frankfurt spell (same QID Q162449, same infobox link) |
| Cristiano Ronaldo | Sporting CP B 2002–2003 | 2/0 | Q3494112 | enwiki `Sporting CP B` → item Q3494112; item's enwiki sitelink = that title; P31 Q476028; wbsearchentities returns it |
| George Weah | Africa Sports 1987 | 2/1 | Q383943 | enwiki `Africa Sports d'Abidjan` → item Q383943; item's enwiki sitelink = that title; P31 Q476028; wbsearchentities returns it |
| Asisat Oshoala | → Barcelona (loan) 2019 (loan) | 7/7 | Q522899 | enwiki `FC Barcelona Femení` → item Q522899; item's enwiki sitelink = that title; P31 Q28140340; wbsearchentities returns it |
| Asisat Oshoala | Al Hilal 2025– | 24/25 | Q114566920 | enwiki `Al Hilal SFC (women)` → item Q114566920; item's enwiki sitelink = that title; P31 Q15944511; wbsearchentities returns it |
| Homare Sawa | → Nippon TV Beleza (loan) 2009 (loan) | 4/2 | Q3071871 | enwiki `Tokyo Verdy Beleza` → item Q3071871; item's enwiki sitelink = that title; P31 Q51481377; wbsearchentities returns it; link is a redirect, accepted because the pack already uses Q3071871 for this club |
| Homare Sawa | Nippon TV Beleza 2010 | 0/0 | Q3071871 | enwiki `Tokyo Verdy Beleza` → item Q3071871; item's enwiki sitelink = that title; P31 Q51481377; wbsearchentities returns it; link is a redirect, accepted because the pack already uses Q3071871 for this club |
| Abby Wambach | Ajax America Women 2005 | 3/5 | Q16154053 | enwiki `Ajax America Women` → item Q16154053; item's enwiki sitelink = that title; P31 Q15944511; wbsearchentities returns it |
| Mary Earps | Paris Saint-Germain 2024–2026 | 42/0 | Q3365295 | enwiki `Paris Saint-Germain FC (women)` → item Q3365295; item's enwiki sitelink = that title; P31 Q51481377; wbsearchentities returns it |
| Mary Earps | London City Lionesses 2026– | 3/0 | Q65070115 | enwiki `London City Lionesses` → item Q65070115; item's enwiki sitelink = that title; P31 Q51481377; wbsearchentities returns it |
| Victor Osimhen | Charleroi 2019 | 0/0 | Q19585 | enwiki `Royal Charleroi SC` → item Q19585; item's enwiki sitelink = that title; P31 Q476028; wbsearchentities returns it; link is a redirect, accepted because the pack already uses Q19585 for this club |
| Christine Sinclair | Vancouver Angels 2000 | 19/11 | Q20204840 | enwiki `Vancouver Angels` → item Q20204840; item's enwiki sitelink = that title; P31 Q28140340; wbsearchentities returns it |
| Takefusa Kubo | FC Tokyo U-23 2016–2018 | 34/5 | Q28129709 | enwiki `FC Tokyo U-23` → item Q28129709; item's enwiki sitelink = that title; P31 Q476028; wbsearchentities returns it |
| Kevin De Bruyne | Genk 2008–2012 | 97/16 | Q216032 | enwiki `KRC Genk` → item Q216032; item's enwiki sitelink = that title; P31 Q476028; wbsearchentities returns it |
| Lauren James | Chelsea 2021– | 68/31 | Q2422811 | enwiki `Chelsea F.C. Women` → item Q2422811; item's enwiki sitelink = that title; P31 Q28140340; wbsearchentities returns it |
| Son Heung-min | Hamburger SV II 2010 | 6/1 | Q5644342 | enwiki `Hamburger SV II` → item Q5644342; item's enwiki sitelink = that title; P31 Q15944511, Q103229495; wbsearchentities returns it |
| Sunil Chhetri | Bengaluru 2017– | 179/67 | Q16243716 | enwiki `Bengaluru FC` → item Q16243716; item's enwiki sitelink = that title; P31 Q476028; wbsearchentities returns it |
| Lena Oberdorf | VfL Wolfsburg 2020–2024 | 71/17 | Q285131 | enwiki `VfL Wolfsburg (women)` → item Q285131; item's enwiki sitelink = that title; P31 Q51481377, Q28140340; wbsearchentities returns it |
| Lena Oberdorf | Bayern Munich 2024– | 9/3 | Q540384 | enwiki `FC Bayern Munich (women)` → item Q540384; item's enwiki sitelink = that title; P31 Q28140340; wbsearchentities returns it |
| Lucy Bronze | Chelsea 2024– | 42/3 | Q2422811 | enwiki `Chelsea F.C. Women` → item Q2422811; item's enwiki sitelink = that title; P31 Q28140340; wbsearchentities returns it |
| Sam Kerr | Gotham FC 2026– | 17/4 | Q1447181 | enwiki `Gotham FC` → item Q1447181; item's enwiki sitelink = that title; P31 Q51481377, Q28140340; wbsearchentities returns it |

Not added (QID not confirmed): Mary Earps, Coventry City (loan) 2011, 0/0 - the infobox link `Coventry United L.F.C.` is a redirect to the renamed `Rugby Borough W.F.C.` and the pack has no spell to corroborate it.

Infobox rows not used (reserve team, no link, or blank numbers): Q129118: Kolbotn 2 (reserve team, row links to the parent club article); Q28967995: Bryne 2 (reserve team, row links to the parent club article), Molde 2 (reserve team, row links to the parent club article); Q45901: Monaco B (reserve team, row links to the parent club article); Q17747951: FC Robo: blank numbers, Rivers Angels: apps blank, goals 6 only; Q173139: Young Survivors: blank numbers; Q230865: Denver Diamonds: blank numbers; Q262802: Vancouver UBC Alumni: no article link; Q27995553: Barcelona B: blank numbers; Q4721366: Espanyol B: blank numbers; Q57915853: Florida Krush: no article link; Q61762234: Zaragoza CFF B: no years, blank numbers, Zaragoza CFF: no years, blank numbers

## Still without numbers (club_no_stats, 31 spells)

Youth, academy, college or reserve spells for which the infobox has no row or a blank cell, so there is nothing to fall back on (Wikidata has none either):

- Lamine Yamal: FC Barcelona Juvenil A 2014–2023 (stats none)
- Cristiano Ronaldo: CF Andorinha 1992–1995 (stats none)
- Cristiano Ronaldo: C.D. Nacional 1995–1997 (stats none)
- Cristiano Ronaldo: Sporting C.P. Youth and Academy 1997–2002 (stats none)
- Pelé: Bauru Atlético Clube 1953–1956 (stats none)
- George Weah: Young Survivors 1981–1984 (stats none)
- Diego Maradona: Argentinos Juniors 1969–1976 (stats none)
- Asisat Oshoala: FC Robo 2009–2013 (stats none)
- Asisat Oshoala: Rivers Angels F.C. 2013–2015 (stats {'goals': 6})
- Rodri: CF Rayo Majadahonda 2006–2007 (stats none)
- Rodri: Atlético Madrid Juvenil 2007–2013 (stats none)
- Rodri: Villarreal CF Youth 2013–2015 (stats none)
- Mia Hamm: North Carolina Tar Heels women's soccer None– (stats none)
- Homare Sawa: Denver Diamonds 1999–2000 (stats none)
- Abby Wambach: magicJack 2002–2004 (stats none)
- Abby Wambach: Florida Gators women's soccer None– (stats none)
- Aitana Bonmatí: Club Deportiu Ribes 2005–2009 (stats none)
- Aitana Bonmatí: CF Cubelles 2010–2012 (stats none)
- Aitana Bonmatí: FC Barcelona 2012–2014 (stats none)
- Aitana Bonmatí: FC Barcelona B 2014–2016 (stats none)
- Alexia Putellas: CE Sabadell 2001–2005 (stats none)
- Alexia Putellas: FC Barcelona Femení 2005–2006 (stats none)
- Alexia Putellas: RCD Espanyol Femenino 2006–2008 (stats none)
- Alexia Putellas: RCD Espanyol Femenino 2008–2010 (stats none)
- Didier Drogba: Levallois SC 1993-07-01–1997-07-01 (stats none)
- Khadija Shaw: Tennessee Lady Volunteers soccer 2017–2018 (stats none)
- Salma Paralluelo: Playas de Castellon 2020-01-01–2022-07 (stats none)
- Pedri: UD Tegueste 2013–2015 (stats none)
- Pedri: CD Laguna de Tenerife 2015–2018 (stats none)
- Pedri: UD Las Palmas 2018–2019 (stats none)
- Harry Kane: Tottenham Hotspur F.C. Reserves and Academy 2004–2009 (stats none)

## All 60 athletes

Columns: club apps/goals, country (senior international) apps/goals, career (= club + country) apps/goals. Values changed in this pass are bold with the first-pass value.

| Athlete | Club | Country | Career | This pass | Notes |
|---|---|---|---|---|---|
| Abby Wambach (Q233112) | **119/75** (was 116/70) | 255/184 | **374/259** (was 371/254) | **changed** | added: Ajax America Women 3/5 |
| Achraf Hakimi (Q26932598) | 267/39 | 105/14 | 372/53 |  | Paris Saint-Germain 133/19→139/22 |
| Ada Hegerberg (Q129118) | **266/238** (was 265/238) | 103/57 | **369/295** (was 368/295) | **changed** | Kolbotn 30/15→31/15; Lyon filled 192/188 / not used: Kolbotn 2 (reserve team, row links to the parent club article) |
| Aitana Bonmatí (Q27995553) | 215/78 | 93/33 | 308/111 |  | Barcelona 168/52→215/78 / not used: Barcelona B: blank numbers |
| Alexia Putellas (Q4721366) | **416/177** (was 420/172) | 94/22 | **510/199** (was 514/194) | **changed** | Espanyol 24/3→25/3; Barcelona 355/151→350/156 / not used: Espanyol B: blank numbers |
| Alisson Becker (Q18237361) | **387/1** (was 351/1) | 83/0 | **470/1** (was 434/1) | **changed** | Internacional 44/0→80/0; Liverpool 261/1→270/1 |
| Andrés Iniesta (Q43729) | **625/66** (was 630/66) | 132/13 | **757/79** (was 762/79) | **changed** | Barcelona B 54/5→49/5 |
| Asisat Oshoala (Q17747951) | **210/159** (was 113/75) | 74/40 | **284/199** (was 187/115) | **changed** | Liverpool 12/3→9/3; Barcelona 32/33→101/85; Bay FC filled 38/8 / added: → Barcelona (loan) 7/7, Al Hilal 24/25 / not used: FC Robo: blank numbers, Rivers Angels: apps blank, goals 6 only |
| Birgit Prinz (Q109868) | 285/283 | 214/128 | 499/411 |  | 1. FFC Frankfurt filled 76/78 / added: 1. FFC Frankfurt 114/136 |
| Bukayo Saka (Q59306386) | 233/63 | 59/19 | 292/82 |  | Arsenal 232/63→233/63 |
| Caroline Graham Hansen (Q5045087) | **326/147** (was 212/81) | 129/56 | **455/203** (was 341/137) | **changed** | Barcelona 37/15→151/81 |
| Christian Pulisic (Q22279773) | 299/69 | 92/36 | 391/105 |  | Borussia Dortmund 81/10→90/13; AC Milan 103/32→111/36 / merged: spell Borussia Dortmund 2019-01-03-2019-06-30 removed |
| Christine Sinclair (Q262802) | **403/248** (was 398/230) | 319/190 | **722/438** (was 717/420) | **changed** | Portland Thorns 218/75→204/82 / added: Vancouver Angels 19/11 / not used: Vancouver UBC Alumni: no article link |
| Cristiano Ronaldo (Q11571) | **777/613** (was 775/613) | 234/146 | **1011/759** (was 1009/759) | **changed** | Al-Nassr 117/110→121/113 / added: Sporting CP B 2/0 |
| Didier Drogba (Q48892) | **500/212** (was 511/219) | 104/65 | **604/277** (was 615/284) | **changed** | Montreal Impact 39/24→33/21; Phoenix Rising 26/17→21/13 |
| Diego Maradona (Q17515) | 491/259 | 91/34 | 582/293 |  |  |
| Erling Haaland (Q28967995) | 284/217 | 61/68 | 345/285 |  | Manchester City 138/118→146/124 / not used: Bryne 2 (reserve team, row links to the parent club article), Molde 2 (reserve team, row links to the parent club article) |
| Florian Wirtz (Q94699949) | 188/43 | 50/15 | 238/58 |  | Liverpool 39/5→48/8 |
| Franz Beckenbauer (Q4457) | **560/79** (was 572/83) | 105/14 | **665/93** (was 677/97) | **changed** | Bayern Munich 439/64→427/60 |
| George Weah (Q173139) | **444/211** (was 442/210) | 75/18 | **519/229** (was 517/228) | **changed** | Bong Range United filled 2/1; Mighty Barrolle filled 10/7; Invincible Eleven filled 23/24; Tonnerre Yaoundé filled 18/14; Al Jazira filled 39/30 / added: Africa Sports 2/1 / not used: Young Survivors: blank numbers |
| Gianluigi Buffon (Q68060) | **754/0** (was 755/0) | 176/0 | **930/0** (was 931/0) | **changed** | Parma 169/0→168/0 |
| Harry Kane (Q969725) | 477/329 | 127/93 | 604/422 |  | Bayern Munich 99/101→104/102 |
| Homare Sawa (Q230865) | **415/159** (was 411/157) | 204/83 | **619/242** (was 615/240) | **changed** | added: → Nippon TV Beleza (lo 4/2, Nippon TV Beleza 0/0 / not used: Denver Diamonds: blank numbers |
| Jamal Musiala (Q96072055) | 168/51 | 46/10 | 214/61 |  | Bayern Munich 154/48→158/49 |
| Johan Cruyff (Q17163) | **518/294** (was 515/290) | 50/33 | **568/327** (was 565/323) | **changed** | Ajax 240/190→245/193; Los Angeles Aztecs 23/13→22/14; Washington Diplomats 30/12→29/12 |
| Jude Bellingham (Q66241169) | 235/55 | 62/14 | 297/69 |  | Real Madrid 95/37→102/39 |
| Kevin De Bruyne (Q357984) | **500/120** (was 403/104) | 129/41 | **629/161** (was 532/145) | **changed** | Napoli 24/8→30/9 / added: Genk 97/16 |
| Khadija Shaw (Q57915853) | 139/128 | 52/69 | 191/197 |  | Bordeaux filled 35/32; Manchester City filled 104/96 / not used: Florida Krush: no article link |
| Kylian Mbappé (Q21621995) | 339/265 | 108/67 | 447/332 |  | Real Madrid 79/70→81/70 |
| Lamine Yamal (Q113704154) | 117/42 | 38/11 | 155/53 |  | Barcelona 109/37→116/42 |
| Lauren James (Q42416276) | **113/53** (was 45/22) | 42/11 | **155/64** (was 87/33) | **changed** | Arsenal filled 5/0; Manchester United filled 40/22 / added: Chelsea 68/31 |
| Lautaro Martínez (Q21484126) | 323/159 | 87/42 | 410/201 |  | Inter Milan 272/136→275/137 |
| Lena Oberdorf (Q56928666) | **116/32** (was 36/12) | 51/4 | **167/36** (was 87/16) | **changed** | SGS Essen filled 36/12 / added: VfL Wolfsburg 71/17, Bayern Munich 9/3 |
| Lionel Messi (Q615) | 694/583 | 208/126 | 902/709 |  | Inter Miami 72/68→84/76 |
| Lucy Bronze (Q6698219) | **271/27** (was 233/25) | 150/22 | **421/49** (was 383/47) | **changed** | Sunderland filled 25/5; Everton 24/3→20/2; Manchester City filled 34/5; Lyon filled 50/3; Manchester City filled 31/2; Barcelona filled 41/4 / added: Chelsea 42/3 |
| Marta (Q228616) | **476/305** (was 473/302) | 214/122 | **690/427** (was 687/424) | **changed** | Tyresö 35/24→38/27; Rosengård filled 43/23; Orlando Pride filled 155/46 |
| Mary Earps (Q24150891) | **255/0** (was 210/0) | 53/0 | **308/0** (was 263/0) | **changed** | Leicester City filled 0/0; Nottingham Forest filled 4/0; Doncaster Rovers Belle filled 27/0; Birmingham City filled 11/0; Bristol Academy filled 28/0; Reading filled 34/0; VfL Wolfsburg filled 4/0; Manchester United filled 102/0 / added: Paris Saint-Germain 42/0, London City Lionesses 3/0 |
| Mia Hamm (Q222086) | **49/28** (was 49/25) | 275/158 | **324/186** (was 324/183) | **changed** | Washington Freedom 49/25→49/28 |
| Mohamed Salah (Q1354960) | **510/258** (was 507/258) | 124/70 | **634/328** (was 631/328) | **changed** | Al-Mokawloon 37/11→40/11; Trabzonspor 0/0→14/10 |
| Mohammed Kudus (Q56877051) | 213/47 | 46/13 | 259/60 |  | Tottenham Hotspur 23/2→32/3 |
| Paolo Maldini (Q483027) | 647/29 | 126/7 | 773/36 |  | Milan 647/None→647/29 |
| Pedri (Q66606355) | 217/27 | 55/6 | 272/33 |  | Barcelona 173/23→181/23 |
| Pelé (Q12897) | **647/606** (was 724/754) | 92/77 | **739/683** (was 816/831) | **changed** | Santos 659/643→583/569; New York Cosmos 65/111→64/37 |
| Rodri (Q20994118) | 345/29 | 74/5 | 419/34 |  | Barcelona 7/0→13/1 |
| Ronaldinho (Q39444) | 512/205 | 97/33 | 609/238 |  | Ravenna 0/0→1/0 |
| Ronaldo (Q529207) | **384/280** (was 431/285) | 98/62 | **482/342** (was 529/347) | **changed** | Cruzeiro 14/12→34/34; Real Madrid 177/104→127/83; Corinthians 69/35→52/29 |
| Salma Paralluelo (Q61762234) | **116/69** (was 172/97) | 55/17 | **171/86** (was 227/114) | **changed** | Barcelona 131/72→75/44; OL Lyonnes filled 4/2 / not used: Zaragoza CFF B: no years, blank numbers, Zaragoza CFF: no years, blank numbers |
| Sam Kerr (Q919634) | **329/217** (was 237/161) | 144/76 | **473/293** (was 381/237) | **changed** | Sydney FC 12/9→24/13; Western New York Flash 19/6→41/15; Chelsea 20/13→93/65 / added: Gotham FC 17/4 / merged: spell Sydney FC 2013-2014 removed, spell Western New York Flash 2014-2014 removed |
| Son Heung-min (Q439722) | **515/185** (was 509/184) | 153/59 | **668/244** (was 662/243) | **changed** | Los Angeles FC 23/9→41/16 / added: Hamburger SV II 6/1 |
| Sophia Wilson (Q29074804) | 137/83 | 68/26 | 205/109 |  | Portland Thorns 62/30→103/59 |
| Sunil Chhetri (Q561004) | **379/160** (was 310/154) | 157/95 | **536/255** (was 467/249) | **changed** | Mohun Bagan 20/10→18/10; JCT 48/22→48/21; East Bengal 14/11→17/9; Dempo 13/9→13/8; Chirag United 27/18→7/7; Mohun Bagan 14/10→14/6; Bengaluru 140/58→43/16; Mumbai City 11/7→15/7; → Bengaluru (loan) 12/5→14/5 / added: Bengaluru 179/67 / merged: spell Mumbai City FC 2016-None removed |
| Takefusa Kubo (Q27067753) | **287/40** (was 253/35) | 56/8 | **343/48** (was 309/43) | **changed** | Real Sociedad 130/23→135/24 / added: FC Tokyo U-23 34/5 |
| Thibaut Courtois (Q73360) | 525/0 | 115/0 | 640/0 |  | Real Madrid 240/0→247/0 |
| Thierry Henry (Q45901) | **581/284** (was 704/338) | 123/51 | **704/335** (was 827/389) | **changed** | Arsenal 377/228→254/174 / not used: Monaco B (reserve team, row links to the parent club article) |
| Trinity Rodman (Q97760769) | 127/40 | 59/13 | 186/53 |  | Washington Spirit filled 127/40 |
| Victor Osimhen (Q25253293) | 233/139 | 51/35 | 284/174 |  | Galatasaray 24/19→29/23 / added: Charleroi 0/0 |
| Vinícius Júnior (Q28973866) | 309/94 | 59/19 | 368/113 |  | Real Madrid 250/78→254/79 |
| Virgil van Dijk (Q133903) | 491/47 | 100/14 | 591/61 |  | Liverpool 278/27→286/27 |
| Xavi Hernández (Q17500) | **642/81** (was 648/82) | 145/15 | **787/96** (was 793/97) | **changed** | Barcelona B 61/3→55/3; Al Sadd 82/21→82/20 |
| Zinedine Zidane (Q1835) | 506/95 | 108/31 | 614/126 |  |  |

## Notes

- The Notes column of the table lists every override against the Wikidata draft ("filled" includes fills already made in the first pass); the bold values and "This pass" show what changed against the first pass.
- Portugal Olympic football team (Ronaldo, 2004, 3/2) is stored as a `club` spell in the pack; not touched here.
- The review page `content/review/soccer.html` is built from the drafts, so it does not show the override numbers.
