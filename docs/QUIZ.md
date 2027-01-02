# Daily quiz (contract)

What the question files hold, how a round is made, and what the quiz may show. The script (step 2 of `docs/QUIZ_PLAN.md`) and the app code (step 5) are both built from this file. Change this file first, in its own pull request, before changing either.

Player data in the examples was read from the published packs on 2027-01-01 (soccer 21, cricket 5, basketball 5, baseball 3, American football 5). "The card" always means the athlete as the app shows it on that phone: the installed featured pack, for soccer with `stats.json` merged in.

## 1. Files

| Path | Written by | Read by |
|---|---|---|
| `content/quiz/<sport>.json` | the script of step 2 | its check, the reviewer |
| `app/src/main/assets/content/quiz/<sport>.json` | copied from `content/quiz/`, byte for byte, **in step 5** | the app, both platforms, through the bundled `ContentSource` as `quiz/<sport>.json` |

- `<sport>` is `soccer`, `cricket`, `basketball`, `baseball` or `american_football`. There is no tennis file.
- Never under `content/v1/`: every merge publishes that directory. The app never downloads a quiz file and never looks for one in its downloaded content.
- The copy waits for step 5 so that the release before the quiz does not carry files it cannot use. CI compares the two copies (`cmp`), as it does for `index.json`.
- The script's own reviewed lists (award groups, sides, years of clubs, dropped ids) are kept in `content/quiz/lists/`. The app never reads them: what it needs is in the quiz file.
- UTF-8, snake_case keys. Ids are QIDs. Unknown keys are ignored. A file that is missing or does not parse means: no questions for that sport, and no error on screen. A single question that does not parse, or has an unknown `type`, is dropped alone.

```json
{
  "schema_version": 1,
  "sport": "basketball",
  "pack_version": 5,
  "made_on": "2027-01-01",
  "clubs": [
    {"club": "Q7707830", "senior": false},
    {"club": "Q180950", "names": [{"name": "Seattle SuperSonics", "until": 2007}]},
    {"club": "Q506754", "guest": false}
  ],
  "questions": []
}
```

| Field | Type | Required | Meaning |
|---|---|---|---|
| `schema_version` | integer | yes | `1`. The app ignores a file with another number |
| `sport` | sport id | yes | Equal to the file name |
| `pack_version` | integer | yes | The featured pack the questions were made from. For the check script; the app does not compare it |
| `made_on` | date | yes | The day the script ran |
| `clubs` | array of Club | yes, may be empty | Only clubs that need a correction. The reviewed list, used by the script **and** the app |
| `questions` | array of Question | yes | In the order they are first asked (section 4.3) |

**Club**

| Field | Type | Required | Meaning |
|---|---|---|---|
| `club` | QID | yes | A `team_id` of the packs. One entry per id |
| `senior` | boolean | no, `true` | `false`: youth, reserve, college, school or minor-league team |
| `same_as` | QID | no | This id is the same club as that one. Example: Oakland Athletics `Q131926583` is the same club as Athletics `Q504339` |
| `names` | array | no | The name as it was then: `name` is used for a spell that starts in `until` or earlier. Ordered by `until`. The last entry may leave `until` out. Without a match the card's own `team_name` is used |
| `guest` | boolean | no, `true` | `false`: being there in the same years does not mean playing together. Examples: Marylebone Cricket Club `Q585149` (Tendulkar, 1989 to 2014), Harlem Globetrotters `Q506754` (Chamberlain) |

### 1.1 Question

Every question has:

| Field | Type | Required | Meaning |
|---|---|---|---|
| `id` | string | yes | Stable, unique over all files, made from the content (below) |
| `type` | string | yes | `club_blank`, `award_year_blank` or `guest` |
| `player` | QID | yes | Whose question it is: the player with the blank, or for a guest the pin he or she is linked to. In the featured pack of `sport` |
| `answer` | object | yes | The one right answer |
| `wrong` | array of 2 | yes | The two wrong choices, same shape as `answer` |
| `reveal` | object or `null` | yes | One more line after the answer: `text` (1 to 110 characters, one sentence, no pronoun needed) and `source_url` (https, and listed in the `sources` of the player or the guest). `null` when there is nothing checked to add |

Ids: `<sport>-<player>-club-<year>-<club>`, `<sport>-<player>-award-<group>-<year>`, `<sport>-<player>-guest-<guest>-<club>`.
The id stays when the wrong choices or the reveal change. Another right answer is another id. An id is never used again for something else: the history on phones is kept by id.

### 1.2 `club_blank`

Asks which club the player joined in a year.

```json
{
  "id": "basketball-Q36159-club-2010-Q169138",
  "type": "club_blank",
  "player": "Q36159",
  "year": 2010,
  "answer": {"club": "Q169138", "name": "Miami Heat"},
  "wrong": [
    {"club": "Q131371", "name": "Boston Celtics"},
    {"club": "Q159729", "name": "San Antonio Spurs"}
  ],
  "reveal": {
    "text": "LeBron James won NBA titles with Miami in 2012 and 2013.",
    "source_url": "https://en.wikipedia.org/wiki/LeBron_James"
  }
}
```

`year` is the year of the blank row. `club` is the id after `same_as`; `name` is the name as it was in `year`.

Prompt, built by the app from the card's `name`:

| Sport | Prompt | Why |
|---|---|---|
| soccer | Which first team did {name} join in {year}? | The packs give the first-team year. Messi's Barcelona spell starts in 2004, but he was in the club's youth teams before |
| cricket, baseball | Which team did {name} start playing for in {year}? | Baseball spells often start at the debut: Judge, Yankees, 2016-08-13 |
| basketball, American football | Which team did {name} join in {year}? | Spells start with the draft or the trade: Embiid, 76ers, 2014 |

### 1.3 `award_year_blank`

Asks for the year of an award. The blank is the year, not the award.

```json
{
  "id": "soccer-Q615-award-ballon_dor-2015",
  "type": "award_year_blank",
  "player": "Q615",
  "award": {
    "group": "ballon_dor",
    "title": "Ballon d'Or",
    "names": ["Ballon d'Or", "FIFA Ballon d'Or"]
  },
  "answer": {"year": 2015},
  "wrong": [{"year": 2007}, {"year": 2017}],
  "reveal": null
}
```

`group` is a slug (`a-z`, `0-9`, `_`), `title` is the text shown, `names` are all names in the packs that count as this award, written exactly as there.

Prompt: "In which of these years did {name} win this award: {title}?" It is true for a player who won it once and for one who won it eight times.

### 1.4 `guest`

Shows a hidden player's clubs and asks who it is.

```json
{
  "id": "soccer-Q28967995-guest-Q66241169-Q41420",
  "type": "guest",
  "player": "Q28967995",
  "club": {"club": "Q41420", "name": "Borussia Dortmund"},
  "shared": {"from": 2020, "to": 2022},
  "answer": {"player": "Q66241169", "name": "Jude Bellingham"},
  "wrong": [
    {"player": "Q22279773", "name": "Christian Pulisic"},
    {"player": "Q28973866", "name": "Vinícius Júnior"}
  ],
  "reveal": null
}
```

`shared` is the result of rule 2.5 for these two players at this club; `to` is `null` while both are still there.

Prompt: "Who is this guest?" and under it "This player was with {pin} at {club}." It does not say that the guest is not pinned: a wrong choice may be, and that would rule it out.
After the answer the app writes "{guest} and {pin} were together at {club} from {from} to {to}." (or "since {from}"), then `reveal` if there is one.

### 1.5 The phone checks again

Before a question is chosen for a round, and again right before it is shown, the app compares it with its own cards. It is shown only if all of these hold. Otherwise it is passed over without a word.

| Type | Values in the file | What the card must say |
|---|---|---|
| all | `player` | In the installed featured pack of `sport` |
| `club_blank` | `year`, `answer.club`, `wrong[].club` | `moves` (2.1) has at least two rows, exactly one of them in `year`, and it is at `answer.club`. That club is in no other row. Neither wrong club is anywhere in `teams`, dated or not |
| `award_year_blank` | `award.names`, `answer.year`, `wrong[].year` | Exactly one award with one of `names` in the answer's year. None with one of `names` in a wrong year. None with one of `names` without a year |
| `guest` | `player`, `answer.player`, `club.club`, `shared` | The guest is in the same featured pack and is not pinned. Rule 2.5 worked out on the two cards gives exactly `shared` at that club |
| blanks | `answer` | The answer's text is not in the photo credit (section 5) |

Examples: LeBron's card before the July 2026 trade has no row for 2026, so `basketball-Q36159-club-2026-Q138089` is not shown on a phone with that older pack. If Haaland's Dortmund spell were corrected to end in 2023, `shared` would be 2020 to 2023 and the question above would disappear.

### 1.6 The closest number has no entry

The app takes the number from the user's own card. **Which one:** the first number on the card, in the card's own order, that is in this table and is at least 20.

| Sport | Numbers that may be used | Never used |
|---|---|---|
| Soccer | goals, then appearances (`careerTotals`) | the league, cup and country parts |
| Cricket | runs, wickets, matches, hundreds | averages |
| Basketball | games | points, rebounds and assists per game |
| Baseball | home runs, strikeouts, RBI | averages, ERA, won-lost |
| American football | passing, rushing or receiving yards and touchdowns, receptions, carries, sacks, tackles, interceptions, forced fumbles, games | passer rating |

For the five sports other than soccer, the card's order is `hero`, then `tiles` of its profile. Award counts are never used: the quiz does not ask "how many".

| Player | Number | Why this one |
|---|---|---|
| Haaland | 387 goals | first number |
| Courtois | 824 appearances | 0 goals is under 20 |
| LeBron James | 1,622 games | the card leads with averages |
| Kohli | 28,867 runs | sum of Test, ODI and T20I, as on the card |
| Ohtani | 310 home runs | MLB only, as on the card |
| T. J. Watt | 128.5 sacks | half numbers are allowed |
| Patrick Surtain II | 328 tackles | 12 interceptions is under 20 |

All 300 featured players of the five sports have such a number today.

**Slider.** From 0 to `top`. `top` is the smallest of 100, 200, 500, 1,000, 2,000, 5,000, 10,000, 20,000, 50,000 and 100,000 for which the number is at most 90% of it. The step is `top` / 100; minus and plus move one step. It starts in the middle. A number over 90,000 is not asked.

| Number | `top` | Step | Start |
|---|---|---|---|
| Haaland, 387 | 500 | 5 | 250 |
| LeBron James, 1,622 | 2,000 | 20 | 1,000 |
| Messi, 937 | 2,000 (937 is more than 900) | 20 | 1,000 |
| Brady, 89,214 passing yards | 100,000 | 1,000 | 50,000 |

Prompt: "How many {label} does {name} have?", and the card's coverage text under the number's label, before the answer too.

**Afterwards** the app shows, with nothing left out: the number as the card writes it; the guess; the distance, `|guess - number|`, not rounded ("87 away", "28.5 away"; 0 is "Exactly right"); what the number covers and its date, in the card's own words ("As of 29 Dec 2026 · Wikipedia", "NBA regular season, through 2025–26", "League and country only · cup games not counted").
For soccer goals, when the card has appearances of the same coverage, one line more: "{appearances} appearances, {goals / appearances} goals a game", rounded half up to two decimals (Haaland: 465 appearances, 0.83).
The heading has the "right" colour when the distance is at most 10% of `top`, otherwise the other one. That is colour only: a number is never right or missed in the history.

## 2. Question rules

The script applies all of them. The app applies 2.1, 2.3 and 2.5 too, with the same result; section 7 tests both.

### 2.1 Moves: the career list

`moves(athlete)` is the list of first-team moves. Both the blank and the career list on the quiz card come from it.

1. Take the `teams` entries with `kind` `club` and a `start`. Leave out a club with `senior: false`, and a name that `isSeniorTeam` (`SeniorTeams.kt`, `is_senior_team`) refuses.
2. Replace the id by `same_as`. Sort by `start`; entries with the same `start` keep the card's order.
3. An entry at the same club as the one before it is joined to it, unless another club's entry starts in the same year as the later one. The row keeps the first start and takes the later end.
4. Each row is: year of the start, club id, name as it was then (1, `names`, looked up by the id before `same_as`), year of the end or open.

A spell without a `start` is not in the list. Its club still counts as one the player had (2.4).

| Rule | Example |
|---|---|
| Spells that follow each other are one | Salah was on loan at Roma from 2015-08-06 and signed in 2016: one row, 2015 to 2017. Mbappé at Paris Saint-Germain: loan in 2017, signed in 2018, one row from 2017 |
| A return is its own move | LeBron James: Cleveland 2003, Miami 2010, Cleveland 2014, Lakers 2018, Philadelphia 2026: five rows |
| Same year, two clubs: not joined | Verlander has Houston and the Mets in 2023. Houston 2022 and Houston 2023 stay two rows |
| Youth and college are left out | Yamal: Juvenil A (2014) by the list, Barcelona Atlètic (2023) by the name rule. One row is left, FC Barcelona 2023. Durant: Texas Longhorns (2006) by the list |

### 2.2 Club blank

- **One move in the year.** Courtois has two rows in 2011 (Atlético Madrid on loan, and Chelsea), so 2011 is never asked. 2018 (Real Madrid) may be.
- **At least two rows.** Yamal has one row, so he has no club blank: the list would show nothing but the blank.
- **The club is in no other row.** The answer must not stand in the career list. LeBron James 2014 (Cleveland) is not asked, because Cleveland also stands at 2003. 2010, 2018 and 2026 may be.
- **The name as it was then, or no question.** Durant 2007 is stored as Oklahoma City Thunder; with the `names` entry the row and the answer are "Seattle SuperSonics". Kohli 2008 is stored as Royal Challengers Bengaluru and was Royal Challengers Bangalore until 2023. The script's list names a source for each. A renamed club without a checked name is dropped.
- **Clubs are compared by id after `same_as`, never by name.** VfL Wolfsburg is two ids, the men's club (`Q101859`, De Bruyne) and the women's (`Q285131`, Oberdorf). They are two clubs.
- **Senior career only.** Only a senior spell whose club and start year match the source's senior career may be asked (no youth or reserve spell, and no national team).

### 2.3 Award year

- **Only awards of a reviewed list**, sport awards that are won. Not on it: selections (All-Star, Pro Bowl, All-NBA), college and school awards, state honours, fun prizes. LeBron James has a "Golden Raspberry Award for Worst Actor" (2021): never asked.
- **Several names, one award.** Messi won "Ballon d'Or" in 2009, 2019, 2021 and 2023 and "FIFA Ballon d'Or" in 2010, 2011, 2012 and 2015. It is one group with eight years. Kept apart, 2012 could be offered as a wrong year. In baseball, Ohtani has "Major League Baseball Most Valuable Player" (2021, 2023, 2024, 2025) and Judge "American League Most Valuable Player" (2022, 2024, 2025): one group, with the National League's.
- **One win in that year.** Yamal was La Liga Player of the Month in 2025-11 and 2025-12: 2025 is not asked.
- **No win without a year.** Haaland has "Golden Boy" with 2020 and once without a year: that group is not asked for him.

### 2.4 Wrong choices

- **Always from the same sport and the same men's or women's side, and never true of the player.** A wrong club is nowhere in the player's `teams`, of any kind, dated or not. For LeBron James 2010, Cleveland, the Lakers and Philadelphia are not possible.
- **A wrong club existed under that name in that year.** Shown by the packs (players of that side had spells there that began in or before the year and ended in or after it) or by a year in the script's reviewed list. Boston and San Antonio pass for 2010: O'Neal joined Boston that year, Duncan played for San Antonio from 1997 to 2016.
- **A wrong year is at least two years away from every win of the group**, not before the player's first row and not after the last full year before `made_on`. Awards count years differently: Mahomes has the title of the 2019 season as "Super Bowl champion" 2020, and "NFL Most Valuable Player" 2018 for the 2018 season. So for his titles (2020, 2023, 2024) 2019, 2021, 2022 and 2025 are not offered, 2017 and 2018 may be. Fewer than two such years: no question (Yamal, Kopa Trophy 2024, 2025 and 2026).
- **A wrong guest was never at the shared club in a year the pin was there**, and played for a first team in the shared years. Pulisic was at Dortmund from 2016 to 2019, Haaland from 2020 to 2022: allowed.
- The script spreads the right year evenly over first, middle and last, because years are shown in order (4.4).

### 2.5 Guest: really a teammate

`together(a, b)` works on years. For each of the two:

1. Take the entries of 2.1, steps 1 and 2, before joining. An entry is the span from its start year to its end year; an open end is later than every year.
2. Take the span of every `loan` entry out of the entries at all **other** clubs: the player counts only for the club he or she played at.
3. Join spans at the same club that touch. Drop spans with no length (start and end in the same year).

They were together at a club when both have a span there, the club has no `guest: false`, and the later start is **before** the earlier end. `from` is the later start, `to` the earlier end (`null` when both are open).

| Rule | Example | Result |
|---|---|---|
| Teammates | Haaland at Dortmund 2020 to 2022, Bellingham 2020 to 2023 | 2020 to 2022 |
| Only a changeover year | Zidane at Juventus 1996 to 2001, Buffon from 2001 | not together |
| Out on loan | Courtois belonged to Chelsea from 2011 and was on loan at Atlético Madrid until 2014: his Chelsea span is 2014 to 2018. De Bruyne's is 2013 to 2014 (loan at Bremen 2012 to 2013) | not together at Chelsea; together at Genk, 2009 to 2011 |
| After the loan | Courtois and Salah (Chelsea 2014 to 2015) | 2014 to 2015 |
| Both still there | Mahomes (Kansas City since 2017) and Kelce (since 2013) | 2017, `to` `null` |

- **Same men's or women's side.** An id does not settle it. "Royal Challengers Bengaluru" has two ids because they are two teams: `Q1156897` (men: Kohli) and `Q116811580` (women: Mandhana). They must not be joined with `same_as`. And `Q1156897` also carries a woman's 2025 spell, Wyatt-Hodge, under the name "Royal Challengers Bangalore". Manchester Super Giants has one id, `Q85783571`, for both sides (Buttler and Mandhana). So the script keeps a reviewed side for every player and makes no question across sides. The phone does not need it.
- Both are in the featured pack of the sport. One question per pair and club: Durant and Harden have two, Oklahoma City 2009 to 2012 and Brooklyn 2021 to 2022.

### 2.6 All questions

- **Nothing about money, family, religion or injury, and nothing negative**, also not in a reveal. Bellingham's fact "signed for Real Madrid in 2023 for €103 million" is not used.
- **Nothing invented.** A reveal says only what its source says. LeBron's line above is in his `awards` (NBA champion 2012, 2013) and `teams` (Miami 2010 to 2014).
- **The photo's credit does not give the answer.** Suryakumar Yadav's photo is credited to "Kolkata Knight Riders - Official": his 2014 blank is dropped.
- **A question a reviewer rejects stays out.** The script reads a list of dropped ids with a reason. One reason a script cannot see: the shirt in the photo shows the answer.

## 3. Words used below

- **Day**: the phone's own date as a whole number of days, so that days can be subtracted. The time zone is the phone's.
- **Quiz pin**: a pinned player of a followed sport that has a quiz file, who is in the installed featured pack.
- **Can lead**: a quiz pin with at least one blank or guest that can be asked on that day.
- **Leader order**: who led longest ago comes first, never counts as longest; then the older pin (`addedAt`); then the id.

## 4. The round

### 4.1 When there is a round

- At most one round per day. A new one is offered when the day is **later** than the last day played.
- **Played**: when the first question of the round is answered, a number included. At that moment the day, and the leader's turn, are stored. Opening the quiz and closing it without an answer is not playing.
- **Moving the clock back** never repeats or removes a round: on a day at or before the last day played there is no new round, no badge and no note, and the history stays. An unfinished round is kept until its own day is shown again.
- **Past midnight**: a round that is open is finished under the day it began. The new day then has its own round.
- The badge and the note go when the round is finished, until the next day.

### 4.2 Who leads

1. The card picked for tomorrow (4.6), if it can lead.
2. Otherwise the first in leader order.
3. **No pin can lead** (none pinned, only tennis pins, or all their questions are waiting): a star. The candidates are the featured players of the followed quiz sports with at least one blank or guest that can be asked, sorted by id as text; the star is number (day mod count), from 0. The note marks it "Not pinned yet"; there is no badge. The star fills the whole round as if it were the only pin.
4. **No star either** (only tennis followed, or the pack of the only sport not yet downloaded): no quiz, no badge, no note. With only tennis followed, the switch in Settings is hidden too.

A tennis pin never leads and never has a question, and it does not stop other pins from leading. A pin that is not on the visible table can lead; then only the note shows.

### 4.3 Which question

A question can be asked when the phone check (1.5) passes and:

| Last time | Can be asked again |
|---|---|
| never asked | now |
| missed | three days later or more: missed on 1 February, back from 4 February |
| right | three days later or more, **and** only when every other blank and guest of that player that passes the check has been asked at least once |
| number of this player | seven days later or more, whatever the guess was |

For one player and one kind the first is: missed ones (longest ago first), then never asked (file order), then right ones (longest ago first). The script puts a player's harder questions first, and the club he or she plays for now last.

### 4.4 The three places

| Place | Filled with | If there is none |
|---|---|---|
| 1 | a blank of the leader | a guest of the leader |
| 2 | a number: of the quiz pin whose number was asked longest ago (never first, then the older pin), the leader last | a blank: of the other pins in leader order, then of the leader |
| 3 | a guest: of the leader, then of the other pins in leader order | a second blank: of the leader, then of the other pins; then a number of another player than in place 2 |

- A place that cannot be filled is left out. The round then has two questions or one, and says so ("Card 1 of 2").
- In one round: no question twice, no guest twice, no award group of one player twice.
- **No question gives away a later one.** A question is passed over when its answer already stands in an earlier one of the round: in a career list (so after any blank of a player there is no club blank of that player), or in a reveal line.
- Clubs and names are put in a random order. Years are in ascending order.

### 4.5 Fixed at the start

When the user opens the round, it is stored whole: leader, questions, order of the choices, and for a number the value, label, coverage text and `top`. An update of the pack or of `stats.json` during the round changes none of these numbers.
Blanks and guests are still checked right before they are shown (1.5). One that no longer passes is left out, and the round gets shorter.

**Leaving half way**
- Without an answer: nothing is stored as asked. The same round opens again that day. It is made anew when 4.2 would now choose another leader: the leader was unpinned, or a star was offered and a pin can lead now.
- After one answer or more: the day is played. Badge and note stay that day, the note says how many cards are left, and the round goes on at the first question without an answer, also if a pin was removed since.
- On a later day the rest is dropped. Questions that were not answered do not count as asked.

### 4.6 Tomorrow's card

- After the last question: "Who leads tomorrow?", with every pin that can lead on the next day, in leader order, today's leader last. A guest pinned in this round is among them. With fewer than two such pins the step is left out, and it is left out in a star's round.
- One tap chooses, another tap on another card changes it. Leaving without a tap chooses nothing.
- The choice is for the next round, also if that is days later. It is removed when that round is played.
- **Unpinned, or its sport switched off, before then:** the choice has no effect and the next in leader order leads. Pinned again before the next round is opened, it counts again. Nothing is shown about it.

## 5. What the quiz card shows

It may show only this. Everything else of the live card is left out.

| | Before the answer | After the answer |
|---|---|---|
| Blank | photo with credit and licence; name; frame and sport colour; the card's large numbers with their labels; "Career" with the rows of 2.1 (year and club) and **one** blank | the same, with the answer in its place, then the reveal line |
| Number | photo with credit and licence; name; frame; the label and the coverage text; "?" | the number, the guess, and the text of 1.6 |
| Guest | the back of a card with "?"; the rows of 2.1 of the guest | photo with credit and licence, name, the years together, the reveal line, the pin button |

With each: "Card 1 of 3", the prompt, the choices or the slider, and the close button.

- **A club blank** is the row itself, with "?" for the club. **An award-year blank** stands above the list, outside the order, as "?" and the award's title: a place between two dated rows would give the year away. After the answer it moves to its place. Other wins of that award are not listed.
- **The front leaves out** a number that this round asks, and its parts: league 221, cups 98 and country 68 add up to Haaland's 387.
- **Never on the quiz card**: the current club ("Now · ..."), the coverage text on a blank, national, youth and reserve teams, award counts, events, the born line, height, position, country, the signature and its sound, change marks, year faces. It does not clear an alert badge, does not count as opening a card, and does not change what is dealt.

**Where the answer must not be before the user has answered** (each is a test):

1. the front of the card, and its large-text form;
2. the career list, including other rows;
3. the photo credit. The credit always stands with its photo, because the licence asks for it: a blank whose answer is in the credit is not asked, and a guest's photo and credit come only with the answer. The credit's links work only after the answer;
4. screen reader text: content descriptions, state descriptions, announcements and headings, and that of the hidden photo. The blank row is read as "2010, blank", the hidden guest as "Guest, not shown yet";
5. the prompt, and the note on the table.

The choices themselves are the one place where the answer stands, with nothing that marks it, for a screen reader either.
The test compares whole names without case and accents. For an award year it looks for the year beside the award's title, not for the bare year, which may stand in the list as the year of a move.

## 6. What is stored

With the app's settings (`SettingsRepository`), not in the pins database. Two keys: `quiz_on` (boolean, default `true`) and `quiz_state` (one JSON string):

```json
{
  "version": 1,
  "last_day": 20850,
  "tomorrow": "Q28967995",
  "led": {"Q36159": 20850},
  "asked": {"basketball-Q36159-club-2010-Q169138": {"day": 20850, "right": true}},
  "numbers": {"Q28967995": 20850},
  "round": {
    "day": 20850,
    "leader": "Q36159",
    "items": [
      {"question": "basketball-Q36159-club-2010-Q169138", "choices": [1, 0, 2], "answered": 0},
      {"number": {"player": "Q28967995", "key": "goals", "value": "387", "label": "Goals", "covers": "As of 29 Dec 2026 · Wikipedia", "top": 500}, "guess": 300},
      {"question": "basketball-Q36159-guest-Q348618-Q162990", "choices": [2, 1, 0]}
    ]
  }
}
```

- `choices` is the order shown; 0 is the right answer, 1 and 2 the wrong ones in file order. `answered` is the choice taken, by the same numbers; missing means not answered.
- Each answer is written when it is given. Ids the file no longer has are kept and ignored. A state that cannot be read counts as empty.
- Nothing is written before the user opens a round or uses the switch: `SettingsRepository.startSports()` takes an empty store for a first start.
- "Daily quiz" off: no badge, no note, no round. The history stays and counts again when it is switched on.

**None of it leaves the phone through FanDeck.** No request, log or crash text contains a question id, an answer, a guess, the leader or the day. The app asks for a photo by its address as for any card, and for the guest's only once the guest is shown.
One thing is outside the app: the phone's own backup (Android and iCloud) copies app settings if the user has it on, as it does for pins today. `docs/play/privacy-policy.md` already says so; `docs/play/data-safety.md` gets a line for the quiz state in step 15.

## 7. Test cases

For step 2 (script) and step 5 (app). S and A say who tests it. Player data as in the packs named at the top; use a recorded copy, not the live pack.

### 7.1 Data rules

| # | S/A | Input | Expected |
|---|---|---|---|
| D1 | S A | `moves` LeBron James | 2003 Cleveland, 2010 Miami, 2014 Cleveland, 2018 Lakers, 2026 Philadelphia |
| D2 | S A | `moves` Salah | 2010 Al Mokawloon, 2012 Basel, 2014 Chelsea, 2015 Fiorentina, 2015 Roma (to 2017), 2017 Liverpool, 2026 Trabzonspor |
| D3 | S A | `moves` Mbappé | 2015 Monaco, 2017 Paris (to 2024), 2024 Real Madrid |
| D4 | S A | `moves` Verlander, `Q16823097` (college) `senior: false` | 2005 Detroit, 2017 Houston (to 2022), 2023 Houston, 2023 Mets, 2025 San Francisco, 2026 Detroit |
| D5 | S A | `moves` Yamal, `Q13562063` `senior: false` | 2023 FC Barcelona only |
| D6 | S A | `moves` Durant, with the `clubs` of section 1 | first row 2007 "Seattle SuperSonics", then 2016, 2019, 2023, 2025 |
| D7 | S | club blanks LeBron James | 2010, 2018, 2026 |
| D8 | S | club blanks Courtois | 2009, 2018 |
| D9 | S | club blanks Verlander | 2025 only (2023 has two clubs, Detroit and Houston are in two rows) |
| D10 | S | club blanks Yamal | none |
| D11 | S | wrong years for Messi, `ballon_dor` | only from 2004 to 2007, 2017, 2025, 2026 |
| D12 | S | wrong years for Judge, MVP group | only from 2016 to 2020 |
| D13 | S | Yamal, La Liga Player of the Month, 2025 | no question |
| D14 | S | Haaland, Golden Boy, 2020 | no question |
| D15 | S | LeBron James 2010 with the Lakers as a wrong choice | refused |
| D16 | S | Suryakumar Yadav, club blank 2014 | no question (photo credit) |
| D17 | S A | `together` Haaland, Bellingham | Dortmund, 2020 to 2022 |
| D18 | S A | `together` Zidane, Buffon | nothing |
| D19 | S A | `together` Courtois, De Bruyne | Genk, 2009 to 2011; not Chelsea |
| D20 | S A | `together` Courtois, Salah | Chelsea, 2014 to 2015 |
| D21 | S A | `together` Mahomes, Kelce | Kansas City, 2017, `to` `null` |
| D22 | S A | `together` Kohli, Mandhana | nothing (two ids) |
| D23 | S | guest question Buttler and Mandhana, or Kohli and Wyatt-Hodge | never made (side) |
| D24 | S A | `together` Durant, Harden | Oklahoma City 2009 to 2012, Brooklyn 2021 to 2022 |

### 7.2 The phone check

| # | S/A | Input | Expected |
|---|---|---|---|
| C1 | A | the LeBron question of 1.2, pack as published | shown |
| C2 | A | the same, card without the Miami spell | passed over |
| C3 | A | the same, card with a second club move in 2010 | passed over |
| C4 | A | the same, card with a new spell at Boston (`Q131371`) from 2027 | passed over: a wrong choice became true |
| C5 | A | the same, card with a return to Miami in 2027 | passed over: the answer stands in another row |
| C6 | A | the same, card with a move to another club in 2027 | shown, the new club is in the list |
| C7 | A | the Messi question of 1.3, card with "Ballon d'Or" 2017 added | passed over |
| C8 | A | the same, card with the name "FIFA Ballon d'Or" changed to "Ballon d'Or" for 2015 | shown |
| C9 | A | the guest question of 1.4, Bellingham pinned | passed over |
| C10 | A | the same, Haaland's Dortmund spell ends in 2023 | passed over |
| C11 | A | Mahomes and Kelce, `to` `null`, Kelce's spell now ends in 2026 | passed over |
| C12 | A | a question with `type` `"stars"` | dropped alone, the others are used |
| C13 | A | a quiz file that is not valid JSON | no questions for that sport, no error shown |

### 7.3 Numbers

| # | S/A | Input | Expected |
|---|---|---|---|
| N1 | A | Haaland, guess 300 | 387 goals, `top` 500, step 5, "87 away", not the "right" colour, "465 appearances, 0.83 goals a game", "As of 29 Dec 2026 · Wikipedia" |
| N2 | A | Haaland, guess 340 | "47 away", "right" colour (at most 50) |
| N3 | A | LeBron James | 1,622 games, `top` 2,000, step 20, "NBA regular season, through 2025–26" |
| N4 | A | Courtois | 824 appearances, `top` 1,000, step 10 |
| N5 | A | T. J. Watt, guess 100 | 128.5 sacks, `top` 200, step 2, "28.5 away" |
| N6 | A | Messi | 937 goals, `top` 2,000 |
| N7 | A | Patrick Surtain II | 328 tackles, `top` 500 |
| N8 | A | a card whose only numbers are averages | no number question |
| N9 | A | the round is opened at 387, then the card becomes 388 | 387 and its date are shown; 388 from the next round on |

### 7.4 Rounds

The quiz files hold only these questions, in this order. Pins in the order given, the first is the oldest. Everything is answered right unless the case says otherwise.

| Short | Question |
|---|---|
| L1, L2 | LeBron James, club 2010 (Miami); club 2018 (Lakers) |
| L3 | LeBron James, NBA Most Valuable Player 2009 |
| LG | LeBron James, guest Kyrie Irving (Cleveland, 2014 to 2017) |
| H1, HG | Haaland, club 2022 (Manchester City); guest Jude Bellingham |
| M1, MG | Mahomes, Super Bowl champion 2020; guest Travis Kelce |
| nL, nH, nM | the number of LeBron James, Haaland, Mahomes |

| # | S/A | Input | Expected |
|---|---|---|---|
| R1 | A | pins LeBron, Haaland, Mahomes; 1 February 2027, nothing stored | LeBron leads: L1, nH, LG |
| R2 | A | the day after R1 | Haaland leads: H1, nL, HG |
| R3 | A | the day after R2 | Mahomes leads: M1, nM, MG |
| R4 | A | the day after R3 | LeBron leads: L2, L3. All three numbers are younger than seven days; LG was right and had to wait |
| R5 | A | R1, Mahomes picked for tomorrow, next day | Mahomes leads: M1, nL, MG |
| R6 | A | R5, but Mahomes is unpinned before the next day | Haaland leads, as in R2 |
| R7 | A | R6, and Mahomes is pinned again before the round is opened | Mahomes leads |
| R8 | A | one pin, LeBron; 1 February | L1, nL, LG. The front at L1 does not show 1,622 games |
| R9 | A | R8, then 2 February | L2, L3: two cards |
| R10 | A | R9, then 3 February | LeBron cannot lead: a star, "Not pinned yet" |
| R11 | A | R8 with L1 right, then 4 February | L2, L3 |
| R12 | A | R8 with L1 missed, then 4 February | L1, L3. L2 stands in L1's list |
| R13 | A | R8 with L1 missed, then 3 February | L2, L3: L1 waits until the 4th |
| R14 | A | no pins, all sports followed | a star by 4.2; the same one all day; no badge |
| R15 | A | pin Alcaraz only, soccer followed | a star |
| R16 | A | pins Alcaraz, LeBron | LeBron leads: L1, nL, LG |
| R17 | A | only tennis followed | no badge, no note, no switch |
| R18 | A | pins Haaland, Bellingham | HG is passed over; Haaland leads |
| R19 | A | R1 played on 1 February, clock set to 31 January, then to 1 February | no round, no badge; history unchanged |
| R20 | A | R1 opened and closed without an answer | not played; the same round with the same order opens again |
| R20a | A | no pins, a star's round opened and closed without an answer, then LeBron James is pinned | a new round, LeBron leads |
| R21 | A | R1, L1 answered, closed, opened again that day | goes on with nH; the note says two cards are left |
| R22 | A | R1, L1 answered, closed, then 2 February | a new round, Haaland leads; nH and LG do not count as asked |
| R23 | A | R1, L1 answered, closed, LeBron unpinned, opened again that day | goes on with nH, then LG |
| R24 | A | R1 opened at 23:58, finished at 00:05 | stored as 1 February; a new round is offered on 2 February |
| R25 | A | pins Haaland and LeBron, after the round | both offered for tomorrow if they can lead, Haaland (today's leader) last |
| R26 | A | one pin, after the round, guest not pinned | no "Who leads tomorrow?" |
| R27 | A | "Daily quiz" off for a week, then on | no badge in between; history as before |

### 7.5 Nothing given away

| # | S/A | Input | Expected |
|---|---|---|---|
| G1 | A | all text and all screen reader text of each question before the answer, without the choices | the answer is not in it |
| G2 | A | the Messi question of 1.3 before the answer | the blank stands above the list, not between two rows |
| G3 | A | the guest question before the answer | no photo, credit, name, position or country of the guest |
| G4 | A | Haaland's number before the answer | none of 387, 221, 98, 68, 465 |
| G5 | S | any question | the answer is not in the photo credit of `player` |
| G6 | A | an alert badge on a pin, its quiz card opened and closed | the badge is still there |

## 8. Where this is stricter than the plan, or says more

1. **A move to a club that stands in another row is not asked** (2.2). The plan counts a return as its own move, but also keeps the answer off the career list. Both hold only this way.
2. **Comparing clubs by id is not enough for guests** (2.5). One cricket id holds men and women, so the script also needs the side.
3. **The award-year blank stands above the list** until it is answered (5). In its place it would give the answer away.
4. **Right answers and numbers wait too** (4.3), three and seven days. The plan sets a wait only for missed ones; with one pin the same number would come every day.
5. **Left half way, the round can be finished that day** (4.5). The plan says only that the first answer counts as played.
6. **Backups** (6): "answers stay on the device" is true for what FanDeck sends, not for the phone's own backup.
7. **Open: a clock set far ahead.** Someone who plays with the clock a year ahead and sets it right again has no round for a year: that follows from "moving the clock back never repeats a round". Smallest change, if wanted: when the day is more than one day before the last day played, offer a round on the next change of the date.
