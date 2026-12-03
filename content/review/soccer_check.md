# Soccer fact check (task 402)

Checked by claude-sonnet (agent7) against the cached English Wikipedia articles and Wikidata entities. All 60 are `review.status = checked`, `reviewed = false`.

## Rules applied
- Dropped present-tense club or role claims, subjective praise, trivia and duplicates. Running totals of goals or caps with no date were removed from the text (the quote keeps the number).
- Records worded with "is the all-time ..." or "is the only/first ..." are kept as the article states them. They can change, so re-check them before a later pack version.
- Events that were only a transfer or an award were dropped where they repeated the team or award list (DATA_FORMAT section 5).
- Vague awards (PLAN section 11, decision 7): labels that do not say which award or competition were dropped, one list title was renamed. Each is in `review.flags`.
- Social handles: the evidence is the cached Wikidata statement. Foundation and unsure accounts are null. No handle was checked on the platform itself, and none was added.
- Dropped facts and events stay in `review.evidence` with `rejected: true` and a reason.

## Athletes still under 3 facts
None.

## Per athlete

### Abby Wambach (Q233112), 4 facts
- reworded fact to "Wambach scored 184 international goals.": all-time ranking without a date removed
- dropped award "2015 FIFA Women's World Cup": vague label

### Achraf Hakimi (Q26932598), 3 facts
- dropped fact "Achraf Hakimi is a professional footballer who plays as a right-back for Paris Saint-Germain and captains the Morocco national team.": present-tense club/role claim, no date
- dropped fact "He is the African player with the most European titles and is widely regarded as one of the best right-backs of all time.": overlaps the most-decorated fact; partly opinion
- reworded fact to "In 2026, Hakimi became the first Moroccan player to win the African Player of the Year award twice.": award name and year were not in the quote; fuller sentence recorded
- set links.facebook (was AchrafHakimi2) to null: unsure: Wikidata qualifies it with an object role (Q101420143) that is not resolved in the cache

### Ada Hegerberg (Q129118), 3 facts
- dropped fact "Ada Hegerberg is a Norwegian professional footballer who plays as a striker for Lyon and captains the Norway national team.": present-tense club/role claim, no date
- dropped event "Hegerberg became the first ever winner of the Ballon d'Or Féminin.": duplicates another item (first Ballon d'Or Féminin fact and award)

### Aitana Bonmatí (Q27995553), 3 facts
- reworded fact to "Bonmatí is the first player to win the Ballon d'Or Féminin three times, and three times in a row (2023–2025).": name instead of 'She'
- renamed award "List of most influential women in Catalonia (2025)" to "Most influential women in Catalonia": list title, not an award

### Alexia Putellas (Q4721366), 3 facts
- dropped fact "Alexia Putellas is widely regarded as one of the greatest female footballers of all time.": subjective praise
- reworded fact to "Putellas is Barcelona's all-time top goalscorer.": running total with no date removed
- dropped fact "Putellas suffered an ACL injury in July 2022 while training with the Spain national team.": duplicates another item (2022 injury event)
- added fact "On 1 July 2022, Putellas became the first player to reach 100 caps with the Spain national team.": verbatim article sentence
- renamed award "List of most influential women in Catalonia (2025)" to "Most influential women in Catalonia": list title, not an award

### Alisson Becker (Q18237361), 3 facts
- reworded fact to "Liverpool signed Alisson in July 2018 for £66.8 million, the most expensive goalkeeper transfer at that time.": 'in history' overstated; quote says 'at that time'
- added fact "In 2019, Alisson was named The Best FIFA Goalkeeper and received the inaugural Yashin Trophy.": verbatim article sentence
- changed event "Alisson scored a dramatic late header to secure a 2–1 victory against West Bromwich Albion." (text=Alisson scored a late winner in a 2–1 victory against West Bromwich Albion.): removed 'dramatic'

### Andrés Iniesta (Q43729), 3 facts
- dropped fact "Andrés Iniesta is widely regarded as one of the greatest midfielders of all time.": subjective praise
- added fact "Iniesta won 33 trophies with Barcelona, including nine La Liga titles and four Champions League titles.": verbatim article sentence
- added fact "Iniesta scored the winning goal against the Netherlands in the 2010 FIFA World Cup final.": verbatim article sentence

### Asisat Oshoala (Q17747951), 3 facts
- dropped fact "Asisat Oshoala is a Nigerian professional footballer who plays as a striker for Al Hilal and the Nigeria national team.": present-tense club/role claim, no date
- reworded fact to "During her time at Barcelona, Oshoala scored 117 goals in 162 appearances, becoming the club's fourth-highest goalscorer.": ranking stated as of her time there, not 'is'
- dropped fact "Oshoala is the first African female footballer to reach one million Instagram followers.": trivial
- changed event "Oshoala became the first African player to compete in England's Women's Super League by joining Liverpool." (kind=milestone, text=Oshoala joined Liverpool, becoming the first African player to compete in England's Women's Super League.): kind and wording
- dropped event "Oshoala joined Bay FC and scored the only goal in her debut match against Angel City.": 2024-02-01 is the announcement date, not the debut
- set links.facebook (was asisat.oshoala.2025) to null: unsure: year-suffixed handle
- dropped award "gold medal (2019)": vague label
- dropped award "gold medal (2021)": vague label
- dropped award "gold medal (2022)": vague label
- dropped award "gold medal (2023)": vague label
- dropped award "gold medal (2020)": vague label
- dropped award "gold medal (2015)": vague label
- dropped award "gold medal (2017)": vague label
- dropped award "gold medal (2018)": vague label
- dropped award "gold medal (2025)": vague label
- dropped award "title of honor (2023)": vague label
- dropped award "title of honor (2022)": vague label
- dropped award "title of honor (2024)": vague label

### Birgit Prinz (Q109868), 3 facts
- dropped fact "She currently works as a sport psychologist for TSG 1899 Hoffenheim's men's and women's teams.": present-tense club/role claim, no date ("currently works")
- dropped award "Female football player of the year (2001)": vague label

### Bukayo Saka (Q59306386), 3 facts
- dropped fact "Bukayo Saka was born on 5 September 2001 in Ealing, London, to Yoruba Nigerian parents.": trivial (birth data)
- dropped fact "Saka is a practising Christian who reads the Bible every night.": trivial; religion
- dropped fact "Saka launched his own range of peri-peri sauce named 'PERi-PERi Saka' at Nando's in March 2024.": trivial
- added fact "Saka was named Arsenal's Player of the Season following both the 2020–21 and 2021–22 seasons.": verbatim article sentence
- added fact "Saka was named PFA Young Player of the Year for the 2022–23 season.": verbatim article sentence
- added fact "Saka is the second youngest player, after Nicolas Anelka, to score 10 Premier League goals for Arsenal.": verbatim article sentence

### Caroline Graham Hansen (Q5045087), 3 facts
- dropped fact "She is widely regarded as one of the best wingers in the world.": subjective praise
- dropped event "Caroline Graham Hansen signed with FC Barcelona, becoming the first Norwegian to join the club.": duplicates another item (first Norwegian fact)
- added fact "In 2021, Hansen started the first competitive match ever played by a women's team at the Camp Nou.": verbatim article sentence
- dropped event "Hansen assisted the first-ever goal scored by a woman at the Camp Nou stadium.": duplicates the Camp Nou fact

### Christian Pulisic (Q22279773), 3 facts
- dropped fact "Christian Pulisic is the all-time American top goalscorer and assist provider in the European top five leagues and the UEFA Champions League.": present-tense ranking among active players, no date
- reworded fact to "Pulisic shares with Landon Donovan the record of four U.S. Player of the Year awards.": wording
- added fact "Pulisic became the first American to play in a UEFA Champions League final.": verbatim article sentence

### Christine Sinclair (Q262802), 3 facts
- changed event "Sinclair made her senior international debut at the Algarve Cup at age 16." (text=Sinclair made her senior international debut at the 2000 Algarve Cup at age 16.): wording
- set links.facebook (was Christine-Sinclair-111138372313188) to null: unsure: auto-generated page id

### Cristiano Ronaldo (Q11571), 3 facts
- reworded fact to "Ronaldo has made the most professional career appearances of any outfield player.": running total with no date removed (980 goals)
- changed event "Ronaldo transferred to Real Madrid for a world-record fee at the time." (kind=record): called it a 'then' fee in the past; kind set to record
- changed event "Ronaldo led Portugal to victory at UEFA Euro 2016, their first major trophy." (date=2016): quote gives only the year

### Didier Drogba (Q48892), 4 facts
- changed event "Drogba announced that his final game for Chelsea would be the last as a Chelsea player." (kind=other, text=Drogba announced that Chelsea's final game of the season against Sunderland would be his last as a Chelsea player.): leaving Chelsea is not retirement
- set links.facebook (was didier.drogba.71216141) to null: unsure: numeric auto-style handle
- dropped award "title of honor (2006)": vague label
- dropped award "title of honor (2009)": vague label
- dropped award "gold medal (2012)": vague label
- dropped award "gold medal (2004)": vague label
- dropped award "gold medal (2005)": vague label
- dropped award "gold medal (2009)": vague label
- dropped award "gold medal (2014)": vague label
- dropped award "gold medal (2006)": vague label
- dropped award "gold medal (2008)": vague label
- dropped award "gold medal (2011)": vague label

### Diego Maradona (Q17515), 3 facts
- dropped fact "Diego Maradona was an Argentine professional football player and manager widely regarded as one of the greatest players of all time.": subjective praise
- changed event "Maradona transferred to Barcelona for a then-world record fee of £5 million." (kind=record): kind fits

### Erling Haaland (Q28967995), 3 facts
- dropped fact "Erling Haaland is a Norwegian professional footballer who plays as a striker for Manchester City and the Norway national team.": present-tense club/role claim, no date
- reworded fact to "Haaland is Norway's all-time top goalscorer.": running total with no date removed
- dropped event "Haaland scored a record nine goals in a single match at the 2019 FIFA U-20 World Cup.": date 2019-07-20 not in quote; duplicates the U-20 fact
- dropped award "FIFPRO": vague label

### Florian Wirtz (Q94699949), 3 facts
- dropped event "Wirtz joined Liverpool on a long-term contract for a reported fee of up to £107 million.": duplicates another item the Liverpool transfer fact

### Franz Beckenbauer (Q4457), 3 facts
- changed event "Beckenbauer retired from international football at the age of 31 following his move to the New York Cosmos." (kind=retirement): kind set to retirement
- dropped event "Franz Beckenbauer died at the age of 78 due to natural causes.": death is not a retirement; death_date already holds it

### George Weah (Q173139), 3 facts
- dropped event "Weah signed for French club Monaco, marking his move to European football.": plain transfer/signing, already in teams
- dropped event "Weah won the Ballon d'Or, FIFA World Player of the Year, and Onze d'Or.": award-only event
- dropped event "Weah joined Chelsea on loan from AC Milan.": plain transfer/signing, already in teams (loan)
- added fact "Weah is the first African former professional footballer to become a head of state.": verbatim article sentence
- added fact "Weah was named FIFA World Player of the Year and won the Ballon d'Or in 1995, the first player to win these awards while representing an African country internationally.": verbatim article sentence
- added fact "Weah served as the 25th president of Liberia from 2018 to 2024.": verbatim article sentence

### Gianluigi Buffon (Q68060), 4 facts
- dropped fact "Gianluigi Buffon is widely regarded as one of the greatest goalkeepers of all time.": subjective praise
- changed event "Buffon joined Juventus for a world-record fee for a goalkeeper at the time." (kind=record): kind set to record
- dropped event "Buffon signed with Paris Saint-Germain at the age of 40.": plain transfer/signing, already in teams

### Harry Kane (Q969725), 3 facts
- reworded fact to "Kane is the highest-scoring English player in the UEFA Champions League.": wording; running total with no date removed
- reworded fact to "Kane is England's most-capped male player.": running total with no date removed

### Homare Sawa (Q230865), 3 facts
- reworded fact to "Sawa made her club debut in 1991 at the age of 12.": wording

### Jamal Musiala (Q96072055), 3 facts
- dropped fact "Musiala is regarded as one of the best attacking midfielders in the world, known for his dribbling and acceleration.": subjective praise
- dropped fact "He has won six Bundesliga titles with Bayern Munich and made over 230 appearances for the club.": running total with no date removed
- added fact "In September 2020, Musiala became Bayern Munich's youngest Bundesliga goalscorer, aged 17 years and 205 days.": verbatim article sentence
- added fact "Musiala scored his first career hat-trick in October 2024, in a 4–0 DFB-Pokal win over Mainz.": verbatim article sentence

### Johan Cruyff (Q17163), 3 facts
- changed event "Cruyff transferred to FC Barcelona for a world record fee of 6 million guilders." (kind=record): kind set to record
- changed event "Cruyff retired from international football after a kidnapping attempt." (kind=other, text=Cruyff refused to play in the 1978 FIFA World Cup after a kidnapping attempt targeting him and his family.): 1978 is the World Cup year, not a stated retirement date

### Jude Bellingham (Q66241169), 3 facts
- dropped fact "Jude Bellingham is an English professional footballer who plays as an attacking midfielder for Real Madrid and the England national team.": present-tense club/role claim, no date
- reworded fact to "Bellingham signed for Real Madrid in 2023 for €103 million.": 'base' fee not in quote

### Kevin De Bruyne (Q357984), 4 facts
- reworded fact to "De Bruyne won the UEFA Champions League and six Premier League titles with Manchester City.": "has won" made past
- dropped event "Manchester City announced the arrival of De Bruyne on a six-year contract for a reported club-record fee.": duplicates another item the signing fact (and gives a different fee)
- dropped event "Serie A club Napoli announced the signing of De Bruyne on a free transfer.": plain transfer/signing, already in teams
- added fact "De Bruyne won the inaugural Premier League Playmaker of the Season award.": verbatim article sentence
- added fact "De Bruyne became the first player to reach 20 assists in a single season in two of Europe's top five leagues.": verbatim article sentence

### Khadija Shaw (Q57915853), 3 facts
- reworded fact to "Shaw is the all-time top goalscorer for both Manchester City and the Jamaica women's national team.": wording
- dropped fact "Shaw was awarded the CONCACAF Player of the Year in 2022.": duplicates another item (2023 event)
- dropped fact "Shaw is the captain of the Jamaica women's national team.": present-tense club/role claim, no date (captaincy)
- added fact "In March 2023, Shaw became Manchester City's highest-scoring women's player in a single season.": verbatim article sentence
- added fact "Shaw was named SEC Offensive Player of the Year as a senior at Tennessee in 2018.": verbatim article sentence

### Kylian Mbappé (Q21621995), 3 facts
- reworded fact to "Mbappé is the all-time top goalscorer for both Paris Saint-Germain and the France national team.": running total with no date removed
- reworded fact to "Mbappé is the highest goalscorer in FIFA World Cup history.": running total with no date removed
- dropped award "Best Young Player Award (2018-07-15)": vague label

### Lamine Yamal (Q113704154), 4 facts
- dropped fact "Lamine Yamal is a Spanish professional footballer who plays as a right winger for Barcelona and the Spain national team.": present-tense club/role claim, no date
- dropped fact "He is a left-footed forward known for his dribbling, passing, and accurate crosses with the outside of his foot.": subjective praise/style description
- added fact "In 2023, Yamal became the youngest player to represent Spain's senior team, at age 16.": verbatim article sentence
- added fact "In 2024, Yamal became the youngest player to score in the UEFA European Championship.": verbatim article sentence

### Lauren James (Q42416276), 3 facts
- no changes beyond review status

### Lautaro Martínez (Q21484126), 3 facts
- dropped fact "Lautaro Martínez is the captain of Inter Milan and plays as a striker for the Argentina national team.": present-tense club/role claim, no date
- dropped fact "Martínez is widely regarded as one of the best strikers in the world due to his work rate, clinical finishing, and tactical ability.": subjective praise
- dropped fact "He is Inter Milan's third highest all-time top goalscorer.": "currently ranks"
- dropped event "Martínez joined Inter Milan for a reported fee of €22.7 million.": plain transfer/signing, already in teams
- added fact "Martínez was Serie A's top scorer in the 2023–24 and 2025–26 seasons.": verbatim article sentence
- added fact "Martínez won the Golden Boot as top scorer of the 2024 Copa América and scored the winner in the final.": verbatim article sentence

### Lena Oberdorf (Q56928666), 3 facts
- dropped fact "Lena Oberdorf is a German professional footballer who plays as a midfielder for Bayern Munich.": present-tense club/role claim, no date
- changed event "Oberdorf made her U-15 national team debut at the age of twelve." (text=Oberdorf made her national team debut at the age of twelve.): U-15 is not in the quote
- dropped event "Bayern Munich announced the signing of Oberdorf, who was set to join in the summer of 2024.": plain transfer/signing, already in teams
- added fact "Oberdorf became the youngest German World Cup player at age 17 years, five months and 20 days.": verbatim article sentence

### Lionel Messi (Q615), 3 facts
- dropped fact "Lionel Messi is an Argentine professional footballer who captains Inter Miami.": present-tense club/role claim, no date
- dropped fact "Messi scored a record 91 goals in all competitions during the calendar year 2012.": duplicates another item (2012 record event)
- reworded fact to "Messi is the all-time leading goalscorer for the Argentina national team.": running total with no date removed
- changed event "Messi led Argentina to victory at the 2022 World Cup, scoring twice in the final against France." (date=2022): quote gives only the year
- changed event "Messi surpassed Ferenc Puskás for the most career assists of all time with 405 assists." (date=2025): October 2025 belongs to the contract, not the assist
- added fact "Messi was the first player in history to win the European Golden Shoe three times.": verbatim article sentence
- set links.x (was fundacionmessi) to null: foundation account (Fundación Messi)
- dropped award "Globe Soccer Awards (2015)": vague label
- dropped award "FIFA U-20 World Cup awards (2005)": vague label
- dropped award "LFP Awards (2009)": vague label
- dropped award "World Soccer Award (2009)": vague label
- dropped award "UEFA Club Football Awards (2009)": vague label
- dropped award "UEFA Club Football Awards (2020)": vague label
- dropped award "UEFA Club Football Awards (2015)": vague label
- dropped award "FIFPRO (2006)": vague label

### Lucy Bronze (Q6698219), 3 facts
- reworded fact to "Bronze won five Champions League titles, three with Lyon and two with Barcelona.": "has won" made past
- reworded fact to "Bronze scored the winning goal from outside the penalty area against Norway at the 2015 World Cup.": removed 'iconic'
- dropped event "Bronze joined the Sunderland senior team upon turning 16.": plain transfer/signing, already in teams
- changed event "She became the first British player to win an NCAA Cup while playing for North Carolina." (date=2009-12): quote gives December 2009
- changed event "Bronze won the inaugural Globe Soccer Award for the Women's Best Player." (kind=milestone, text=Bronze won the inaugural Globe Soccer Award for the Women's Best Player.): kept only the award not already in the facts
- dropped event "Bronze signed a two-year contract with Chelsea.": plain transfer/signing, already in teams

### Marta (Q228616), 4 facts
- dropped fact "Marta is regarded by many as the greatest female footballer of all time.": subjective praise
- dropped event "Marta won both the Golden Ball and the Golden Boot awards at the Women's World Cup.": award-only event
- dropped event "Marta became the first player, male or female, to score at five FIFA World Cup tournaments.": duplicates another item (five World Cups fact; no date in quote)

### Mary Earps (Q24150891), 3 facts
- dropped fact "Mary Earps is an English professional footballer who plays as a goalkeeper for London City Lionesses.": present-tense club/role claim, no date

### Mia Hamm (Q222086), 3 facts
- dropped fact "Mia Hamm is widely considered one of the best and most influential female soccer players of all time.": subjective praise
- dropped fact "Hamm scored her 100th international goal on September 18, 1998, in a friendly match against Russia.": year 1998 is not in the quote
- dropped fact "Hamm is a co-owner of the professional soccer clubs Los Angeles FC and Angel City FC.": present-tense ownership, no date
- added fact "Hamm was the first woman inducted into the World Football Hall of Fame.": verbatim article sentence
- added fact "Hamm scored her 158th international goal, setting the record for most international goals scored by a player of any gender at the time.": verbatim article sentence
- set links.official_site (was http://www.miafoundation.org/) to null: foundation website (miafoundation.org)

### Mohamed Salah (Q1354960), 3 facts
- reworded fact to "Salah set a record of 32 goals in a 38-game Premier League season.": quote says he 'set' it, not that he still holds it
- dropped fact "Mohamed Salah is widely regarded as one of the greatest African players of all time.": subjective praise
- dropped fact "Salah became Liverpool's all-time top goalscorer in the Premier League in 2023.": duplicates another item (2023 event)
- changed event "Salah became Liverpool's all-time top goalscorer in the Premier League." (kind=record): kind set to record
- added fact "Salah won the PFA Players' Player of the Year award for a record third time.": verbatim article sentence
- dropped award "title of honor (2018)": vague label
- dropped award "gold medal (2012)": vague label
- dropped award "gold medal (2013)": vague label
- dropped award "gold medal (2018)": vague label
- dropped award "gold medal (2019)": vague label
- dropped award "gold medal (2021)": vague label
- dropped award "gold medal (2023)": vague label
- dropped award "gold medal (2024)": vague label
- dropped award "silver medal (2017)": vague label
- dropped award "silver medal (2022)": vague label
- dropped award "title of honor (2017)": vague label
- dropped award "title of honor (2022)": vague label
- dropped award "title of honor (2025)": vague label
- dropped award "title of honor (2024)": vague label

### Mohammed Kudus (Q56877051), 3 facts
- dropped fact "Mohammed Kudus was born on 2 August 2000.": trivial (birth date)
- dropped fact "He is a Muslim who hails from Nima in Accra, Ghana.": trivial; religion
- added fact "Kudus scored the decisive goal against Comoros in October 2025 that sealed Ghana's place at the 2026 FIFA World Cup.": verbatim article sentence

### Paolo Maldini (Q483027), 3 facts
- dropped event "Maldini became the first defender to win World Soccer magazine's World Player of the Year Award.": date 1994-06-17 not in quote; duplicates the fact
- dropped fact "Maldini made his 1,000th professional career appearance on 16 February 2008 against Parma.": duplicates another item (2008 event)

### Pedri (Q66606355), 3 facts
- dropped fact "Pedri is a Spanish professional footballer who plays as a midfielder for Barcelona and the Spain national team.": present-tense club/role claim, no date
- added fact "Pedri was named Young Player of the Tournament at Euro 2020.": verbatim article sentence

### Pelé (Q12897), 4 facts
- dropped award "National Order of Merit (1991)": vague label

### Rodri (Q20994118), 3 facts
- dropped fact "Rodri is a Spanish professional footballer who captains the Spain national team and plays as a defensive midfielder for Barcelona.": present-tense club/role claim, no date
- added fact "Rodri scored the only goal in the 2023 UEFA Champions League final against Inter Milan.": verbatim article sentence

### Ronaldinho (Q39444), 3 facts
- changed event "Ronaldinho returned to professional football, signing as a player and minority shareholder for Ravenna." (text=Ronaldinho returned to professional football, signing as a player and minority shareholder for the Italian club Ravenna.): wording

### Ronaldo (Q529207), 3 facts
- dropped fact "Ronaldo is widely regarded as one of the greatest players of all time.": subjective praise
- reworded fact to "Ronaldo scored 62 goals in 98 matches for Brazil.": ranking without date removed
- added fact "Ronaldo received the 1997 Ballon d'Or at age 21.": verbatim article sentence

### Salma Paralluelo (Q61762234), 3 facts
- dropped fact "Paralluelo announced an indefinite break from football in October 2024 due to physical and mental fatigue.": duplicates another item (2024 break event)
- added fact "Paralluelo won the 2018 UEFA Under-17 Championship and the 2018 FIFA U-17 World Cup.": verbatim article sentence

### Sam Kerr (Q919634), 3 facts
- reworded fact to "Kerr is the all-time leading Australian international scorer.": running total with no date removed
- added fact "In 2019, Kerr became the first player to be named NWSL Most Valuable Player twice.": verbatim article sentence

### Son Heung-min (Q439722), 3 facts
- dropped fact "Son Heung-min is widely regarded as the greatest Asian player of all time.": subjective praise
- added fact "In the 2021–22 season, Son jointly won the Premier League Golden Boot with 23 goals, becoming the first Asian player to win it.": verbatim article sentence

### Sophia Wilson (Q29074804), 4 facts
- dropped fact "Sophia Wilson was born on August 10, 2000, and is an American professional soccer player who plays as a forward.": present-tense club/role claim, no date; birth date already on card
- dropped event "Wilson scored three goals at the 2024 Paris Olympics, contributing to the USWNT's gold medal victory.": duplicates another item (Paris 2024 fact)

### Sunil Chhetri (Q561004), 3 facts
- reworded fact to "In 2021, Chhetri became the first footballer to receive the Khel Ratna Award, India's highest sporting honour.": fuller quote recorded
- dropped fact "He speaks five languages fluently: English, Hindi, Nepali, Bengali, and Kannada.": trivial
- added fact "In December 2024, Chhetri became the oldest player to score an Indian Super League hat-trick.": verbatim article sentence
- changed event "Chhetri signed for Kansas City Wizards, becoming the first Indian to play in Major League Soccer." (kind=milestone, text=Chhetri signed for Kansas City Wizards, becoming the first Indian to play in MLS.): a signing, not a debut
- changed event "Chhetri played his last match for India against Kuwait, announcing his retirement from international football." (date=2024-06): quote gives only the month

### Takefusa Kubo (Q27067753), 3 facts
- dropped fact "Kubo is a left-footed player who is commonly deployed as a right winger.": trivial/present-tense position
- dropped fact "Kubo speaks Spanish fluently and is proficient in conversational English.": trivial
- dropped event "Kubo joined Real Sociedad on a permanent deal.": plain transfer/signing, already in teams; kept as a fact
- added fact "In the 2012–13 season, Kubo was top goalscorer in his league with 74 goals in 30 games.": verbatim article sentence
- added fact "In July 2022, Kubo became the first Japanese player to sign with Real Sociedad.": verbatim article sentence
- added fact "Kubo became the youngest Japanese player to play a match in Europe's top four leagues, at 18 years, 2 months and 28 days.": verbatim article sentence

### Thibaut Courtois (Q73360), 3 facts
- dropped fact "Thibaut Courtois is a Belgian professional footballer who plays as a goalkeeper for Real Madrid and the Belgium national team.": present-tense club/role claim, no date
- dropped fact "Courtois is regarded as one of the greatest goalkeepers of all time.": subjective praise
- dropped fact "Courtois has earned over 110 caps for the Belgium national team.": running total with no date removed (caps)
- reworded fact to "In 2018, Courtois became the most expensive goalkeeper signed by a La Liga club.": dated; present-tense record
- dropped event "Real Madrid announced the signing of Courtois from Chelsea.": plain transfer/signing, already in teams
- added fact "Courtois won the Ricardo Zamora Trophy in the 2013–14 season for conceding the fewest goals.": verbatim article sentence

### Thierry Henry (Q45901), 3 facts
- dropped fact "Thierry Henry is widely regarded as one of the greatest players in Premier League history.": subjective praise
- reworded fact to "Henry is Arsenal's all-time leading scorer with 228 goals.": tense matched to quote
- dropped event "Henry transferred from Juventus to Arsenal for an estimated fee of £11 million.": plain transfer/signing, already in teams
- dropped event "Henry was transferred to Barcelona for €24 million.": plain transfer/signing, already in teams

### Trinity Rodman (Q97760769), 3 facts
- dropped fact "Trinity Rodman is an American professional soccer player who plays as a forward for the Washington Spirit and the United States national team.": present-tense club/role claim, no date
- added fact "At age 18, Rodman became the youngest player drafted in NWSL history, going second overall to the Washington Spirit in 2021.": verbatim article sentence
- added fact "Rodman scored three goals at the 2024 Paris Olympics, where the United States won gold.": verbatim article sentence

### Victor Osimhen (Q25253293), 3 facts
- dropped fact "Victor Osimhen is a Nigerian professional footballer who plays as a striker for Galatasaray and serves as the vice-captain of the Nigeria national team.": present-tense club/role claim, no date
- dropped fact "He is the second all-time highest goalscorer for the Nigeria national team.": "currently"
- reworded fact to "Osimhen finished a season as Serie A's top scorer with 26 goals, a record high for an African player.": wording
- dropped event "Napoli announced the signing of Osimhen for a club-record fee of €70 million potentially rising to €80 million.": plain transfer/signing, already in teams
- added fact "Osimhen was named African Footballer of the Year at the 2023 CAF Awards, the first Nigerian to receive the honour since Nwankwo Kanu in 1999.": verbatim article sentence
- dropped award "gold medal (2022)": vague label
- dropped award "gold medal (2019)": vague label
- dropped award "gold medal (2024)": vague label
- dropped award "gold medal (2015)": vague label
- dropped award "silver medal (2023)": vague label
- dropped award "bronze medal (2019)": vague label
- dropped award "bronze medal (2025)": vague label
- dropped award "title of honor": vague label
- dropped award "title of honor (2015)": vague label
- dropped award "title of honor (2023)": vague label
- dropped award "title of honor (2022)": vague label
- dropped award "title of honor (2024)": vague label

### Vinícius Júnior (Q28973866), 3 facts
- reworded fact to "Vinícius Júnior was named The Best FIFA Men's Player in 2024.": name instead of 'He'
- set links.facebook (was viniiciusjunior11) to null: unsure: irregular handle

### Virgil van Dijk (Q133903), 3 facts
- dropped fact "Virgil van Dijk is a Dutch professional footballer who plays as a centre-back and captains both Liverpool and the Netherlands national team.": present-tense club/role claim, no date
- dropped fact "He is widely regarded as one of the best defenders of his generation and one of the greatest defenders in Premier League history.": subjective praise
- added fact "Liverpool signed Van Dijk in January 2018 for £75 million, a then-world-record transfer fee for a defender.": verbatim article sentence
- changed event "Van Dijk captained the Netherlands for the 72nd time, surpassing Frank de Boer's previous record." (kind=record): kind set to record

### Xavi Hernández (Q17500), 3 facts
- dropped fact "Xavi Hernández is widely regarded as one of the greatest midfielders of all time.": subjective praise
- set links.facebook (was Xaviiherrnandez6) to null: unsure: irregular handle, could be a fan page

### Zinedine Zidane (Q1835), 4 facts
- reworded fact to "Zidane scored a left-foot volleyed winner in the 2002 Champions League final.": opponent and 'famous' are not in the quote
