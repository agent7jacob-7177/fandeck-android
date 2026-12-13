# MLS 2026 machine check

699 athletes checked, 123 with a review flag, 1463 facts and 1738 events kept, 1202 items dropped by the check.

Every item kept passed: the quote is verbatim in the Wikipedia article, the local model said the quote alone supports the claim, and the rules of `tools/content/check_extra.py`. Everything is `reviewed: false`, `review.status: checked`.

Spot check: read every athlete with a review flag, plus the sample in `spot_check_sample` of the JSON (70 athletes, spread over the teams). The JSON has each kept item with its quote and each dropped item with the reason.

## Flag counts

| flag | kind | athletes |
|---|---|---|
| no_facts | review | 5 |
| record_claim | review | 118 |
| club_not_in_teams | info | 21 |
| fewer_than_3_facts | info | 465 |
| name_differs | info | 29 |
| no_club_stats | info | 492 |
| no_national_spell | info | 699 |
| no_photo | info | 193 |
| no_teams | info | 15 |
| position_differs_from_list | info | 93 |
| position_from_list | info | 14 |

## Flagged athletes

- Atlanta United FC #35 Ajani Fortune (Q97290586): record_claim
- Atlanta United FC #48 Cooper Sanchez (Q136276689): record_claim
- Austin FC #9 Brandon Vazquez (Q29588810): record_claim
- Austin FC #21 Christian Ramirez (Q30090030): record_claim
- Austin FC #77 Przemysław Płacheta (Q36222010): record_claim
- CF Montréal #2 Jalen Neal (Q97291640): record_claim
- CF Montréal #4 Brayan Vera (Q60661691): no_facts
- CF Montréal #7 Daniel Pereira (Q105008179): record_claim
- CF Montréal #10 Alexis Sánchez (Q180553): record_claim
- CF Montréal #14 Daniel Armando Ríos (Q22162748): record_claim
- CF Montréal #17 Dante Sealy (Q62597327): record_claim
- CF Montréal #22 Victor Loturi (Q63991883): record_claim
- Charlotte FC #27 Nimfasha Berchimas (Q123422206): record_claim
- Chicago Fire FC #9 Robert Lewandowski (Q151269): record_claim
- Chicago Fire FC #11 Philip Zinckernagel (Q27663383): record_claim
- Chicago Fire FC #17 Robin Lod (Q3939276): record_claim
- Chicago Fire FC #25 Jeffrey Gal (Q106221571): no_facts
- Chicago Fire FC #37 Robert Turdean (Q135769827): record_claim
- Colorado Rapids #7 Morgan Whittaker (Q66448895): record_claim
- Columbus Crew #24 Evan Bush (Q5415333): record_claim
- Columbus Crew #41 Stanislav Lapkes (Q133445032): record_claim
- Columbus Crew #77 Josef Martínez (Q2072675): record_claim
- D.C. United #25 Jackson Hopkins (Q107741741): record_claim
- D.C. United #48 Gavin Turner (Q134738033): record_claim
- FC Cincinnati #4 Nick Hagglund (Q16224951): record_claim
- FC Cincinnati #9 Kévin Denkey (Q57078974): record_claim
- FC Cincinnati #10 Evander (Q30091456): record_claim
- FC Cincinnati #13 Evan Louro (Q28528653): record_claim
- FC Cincinnati #88 Andrei Chirilă (Q138684800): record_claim
- FC Dallas #None Da’vian Kimbrough (Q121328070): record_claim
- FC Dallas #3 Osaze Urhoghide (Q81040518): record_claim
- FC Dallas #23 Logan Farrington (Q124636006): record_claim
- FC Dallas #32 Nolan Norris (Q118955204): record_claim
- Houston Dynamo FC #1 Jimmy Maurer (Q615700): record_claim
- Houston Dynamo FC #17 Nick Markanich (Q111022839): record_claim
- Inter Miami CF #9 Luis Suárez (Q26517): record_claim
- Inter Miami CF #59 Preston Plambeck (Q139564818): record_claim
- LA Galaxy #1 Novak Mićović (Q110879228): no_facts
- LA Galaxy #5 Jakob Glesnes (Q17093565): record_claim
- LA Galaxy #11 Hirving Lozano (Q17633812): record_claim
- LA Galaxy #18 Marco Reus (Q152377): record_claim
- LA Galaxy #21 Robert Taylor (Q16990830): record_claim
- LA Galaxy #99 João Klauss (Q51754954): record_claim
- Los Angeles FC #1 Hugo Lloris (Q1907): record_claim
- Los Angeles FC #19 Tyler Boyd (Q7859955): record_claim
- Los Angeles FC #91 Nkosi Tafari (Q86305759): record_claim
- Los Angeles FC #99 Denis Bouanga (Q21620919): record_claim
- Minnesota United FC #6 Peter Stroud (Q116141751): record_claim
- Nashville SC #7 Cristian Espinoza (Q17628109): record_claim
- Nashville SC #10 Hany Mukhtar (Q101748): record_claim
- Nashville SC #41 Warren Madrigal (Q99314924): no_facts
- New England Revolution #7 Griffin Yow (Q62027916): record_claim
- New England Revolution #9 Leonardo Campana (Q30899761): record_claim
- New England Revolution #10 Carles Gil (Q5041170): record_claim
- New England Revolution #16 Dániel Gazdag (Q18206107): record_claim
- New England Revolution #21 Brooklyn Raines (Q110335905): record_claim
- New England Revolution #25 Peyton Miller (Q124373261): record_claim
- New England Revolution #41 Luca Langoni (Q113256510): record_claim
- New England Revolution #77 Diego Fagúndez (Q129672): record_claim
- New England Revolution #88 Andrew Farrell (Q4756935): record_claim
- New England Revolution #99 Dor Turgeman (Q112865876): record_claim
- New York City FC #8 Andrés Perea (Q39082796): record_claim
- New York City FC #30 Tomas Romero (Q29315167): record_claim
- New York City FC #87 Arnau Farnós (Q139253961): record_claim
- New York Red Bulls #1 AJ Marcucci (Q106841640): record_claim
- New York Red Bulls #3 Jahkeele Marshall-Rutty (Q65951205): record_claim
- New York Red Bulls #10 Emil Forsberg (Q5371234): record_claim
- New York Red Bulls #16 Julian Hall (Q119120265): record_claim
- New York Red Bulls #26 Tim Parker (Q19901593): record_claim
- New York Red Bulls #70 Andy Rojas (Q122140286): record_claim
- New York Red Bulls #91 Mijahir Jiménez (Q134272286): record_claim
- Orlando City SC #6 Robin Jansson (Q52152389): record_claim
- Orlando City SC #7 Antoine Griezmann (Q455462): record_claim
- Orlando City SC #9 Daryl Dike (Q79052065): record_claim
- Orlando City SC #14 Tyrese Spicer (Q123923745): record_claim
- Orlando City SC #65 Gustavo Caraballo (Q132859938): record_claim
- Philadelphia Union #6 Cavan Sullivan (Q124960371): record_claim
- Philadelphia Union #10 Milan Iloski (Q86419395): record_claim
- Philadelphia Union #18 Andre Blake (Q15924494): record_claim
- Philadelphia Union #23 Ezekiel Alladoh (Q131747488): record_claim
- Philadelphia Union #31 George Marks (Q97670778): record_claim
- Portland Timbers #12 Ronald Hernández (Q30117744): record_claim
- Portland Timbers #18 Zac McGraw (Q106683220): record_claim
- Portland Timbers #21 Diego Chará (Q2467202): record_claim
- Portland Timbers #26 Hunter Sulte (Q87501363): record_claim
- Portland Timbers #30 José Caicedo (Q74453414): no_facts
- Portland Timbers #73 Eric Izoita (Q138607953): record_claim
- Real Salt Lake #10 Diego Luna (Q106774522): record_claim
- Real Salt Lake #12 Saba Lobzhanidze (Q29575639): record_claim
- Real Salt Lake #15 Justen Glad (Q19818481): record_claim
- Real Salt Lake #31 Mason Stajduhar (Q41795363): record_claim
- San Diego FC #7 Marcus Ingvartsen (Q16514253): record_claim
- San Diego FC #18 Duran Ferree (Q124339517): record_claim
- San Jose Earthquakes #2 Jamar Ricketts (Q124652187): record_claim
- San Jose Earthquakes #4 David Romney (Q20641403): record_claim
- San Jose Earthquakes #10 Niko Tsakiris (Q111321052): record_claim
- San Jose Earthquakes #11 Timo Werner (Q3529022): record_claim
- San Jose Earthquakes #21 Noel Buck (Q106464476): record_claim
- Seattle Sounders FC #10 Pedro de la Vega (Q57022136): record_claim
- Seattle Sounders FC #13 Jordan Morris (Q18558957): record_claim
- Seattle Sounders FC #14 Paul Rothrock (Q32922266): record_claim
- Seattle Sounders FC #17 Paul Arriola (Q16148267): record_claim
- Seattle Sounders FC #24 Stefan Frei (Q442874): record_claim
- Seattle Sounders FC #27 Jesús Ferreira (Q30120712): record_claim
- Seattle Sounders FC #28 Yéimar Gómez (Q16648772): record_claim
- Seattle Sounders FC #50 Max Anchor (Q112117703): record_claim
- Sporting Kansas City #11 André Luiz (Q110882527): record_claim
- Sporting Kansas City #29 Seymour Reid (Q133467779): record_claim
- Sporting Kansas City #93 Magomed-Shapi Suleymanov (Q30149925): record_claim
- St. Louis City SC #1 Roman Bürki (Q524870): record_claim
- St. Louis City SC #9 Rafael Navarro (Q94733205): record_claim
- St. Louis City SC #11 Simon Becher (Q113465720): record_claim
- St. Louis City SC #12 Célio Pompeu (Q113625548): record_claim
- St. Louis City SC #22 Kyle Hiebert (Q113416429): record_claim
- Toronto FC #1 Luka Gavran (Q111536435): record_claim
- Toronto FC #9 Josh Sargent (Q30032829): record_claim
- Toronto FC #10 Djordje Mihailovic (Q28800388): record_claim
- Toronto FC #25 Walker Zimmerman (Q13569294): record_claim
- Toronto FC #76 Lazar Stefanovic (Q120201702): record_claim
- Toronto FC #98 Stefan Kapor (Q136464746): record_claim
- Vancouver Whitecaps FC #13 Thomas Müller (Q43666): record_claim
- Vancouver Whitecaps FC #22 Kwasi Poku (Q108773728): record_claim
- Vancouver Whitecaps FC #33 Tristan Blackmon (Q50332783): record_claim
