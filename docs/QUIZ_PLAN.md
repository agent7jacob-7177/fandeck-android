# Play your cards: build plan

Status: approved on 2027-01-01. Design: `docs/design/quiz/play-your-cards.html` and `board-3-play-your-cards.jpg`. Decided on 2027-01-01: build this version; stars and foil wait until after the test.

## What the user gets
Three short questions a day on the real cards, offline, without an account. The first answered question counts as played.

1. **Fill the blank** on a pinned player's card: a club move or an award year. Three choices. The answer appears in its place on the career timeline.
2. **Closest number**: guess a career number on a slider, then see how far off it was.
3. **Guest**: guess a former teammate of one of the pins. Then pin him or her, or go on.
4. **Pick tomorrow's card**: the user taps the pin that leads the next round.

Not in this version: stars, foil, week row, reminders, questions in alerts, friend challenges, sharing.

## What the content allows (counted on the published packs, 2027-01-01)

| Sport (60 stars each) | Players with a club blank | With an award-year blank | With a guest | Fewer than 3 questions |
|---|---|---|---|---|
| Soccer | 54 | 48 | 47 | 1 |
| Cricket | 60 | 28 | 56 | 0 |
| Basketball | 55 | 60 | 54 | 0 |
| Baseball | 46 | 56 | 47 | 0 |
| American football | 42 | 58 | 40 | 0 |
| Tennis | 0 | 29 | 0 | 25 |

These are candidates from a quick count; the rules below will drop some. So in this version:
- Only the featured stars of five sports have questions. **Tennis comes later**, if the test goes well: it has no clubs and too few questions.
- Other pins stay as they are and do not start a round. A player without a guest gets a second blank or number.
- No pin with questions: the button offers a star of a followed sport, marked "Not pinned yet". Someone who follows only tennis sees no quiz.

## Question rules
- **Questions are made and checked before release and ship inside the app.** A script builds them from the packs, a check script tests them, a second agent reads a sample. Nothing is published separately, so installed apps cannot break.
- **The phone checks again:** a question is shown only if its answer still agrees with the card on that phone. After a transfer or a corrected card, an outdated question disappears without an app release.
- The closest number uses the number on the user's own card, fixed when the round starts, with its coverage and date.
- One right answer. A blank is used only if that year has one senior club move or one win of that award. Spells at the same club that follow each other count as one; a return to an old club is its own move. Youth, reserve and college teams are left out by a reviewed list, because the data marks some of them as clubs.
- **Club names as they were then.** Durant's 2007 move is stored as Oklahoma City Thunder but was Seattle: such cases are corrected by hand or dropped. Clubs are compared by id, not by name.
- **Awards under several names are one award.** Examples: Ballon d'Or and FIFA Ballon d'Or; Major League Baseball MVP and American League MVP. Otherwise a right answer could be offered as a wrong choice. This version never asks "how many".
- **A guest really was a teammate:** same club id, more than a shared changeover year, same men's or women's side. Zidane left Juventus in 2001 and Buffon came in 2001: not teammates. A player out on loan counts only for the club he played at: Courtois belonged to Chelsea from 2011 but played for Atlético Madrid until 2014.
- Wrong choices come from the same sport, and the player never had them.
- No money, family, religion, injury or negative question. No invented facts. The reveal adds one checked line, or nothing.
- A missed question comes back after at least three days. A right one is not repeated until the player's others were used.
- A day is the phone's own date. Moving the clock back never removes or repeats a round.

## How it fits the app
- **Its own quiz card, not the live one.** The live card would give answers away: its front shows the current club, and the timeline texts name clubs. The quiz card looks the same (photo, name, frame) with a still career list and one blank. It has no year taps, no signature sound and no "new" marks, and it does not clear alert badges or change what is dealt.
- The answer is not in the screen reader text before the user has answered.
- **Shared code** (`shared/`, Android and iOS): `domain/quiz/` picks the round (pure, tested), `ui/quiz/` draws it. History and tomorrow's card are kept with the app's settings on the device, so the pins database is not touched.
- **The table:** a play badge on today's leading pin and one note, "Play your cards". Both go away for the day after the round. Dragging, tapping and pinning stay as they are.
- **Feel:** only the sounds and vibrations already approved. `docs/CARD_FEEL.md` is updated, because it limits screen changes.
- **Access:** minus and plus buttons beside the slider; screen reader, text size 2, reduced motion, tablet, and the Z Flip cover screen.
- **Privacy:** answers stay on the device. The store privacy answers are checked, and are expected to stay the same.
- **Switch:** Settings gets "Daily quiz", on by default.

## Tasks

| # | Task | Size | Needs | Suggested model |
|---|---|---|---|---|
| 1 | Contract `docs/QUIZ.md`: question format, round rules, test examples; `CARD_FEEL.md` update | S | approval | Opus |
| 2 | Script that builds and checks the questions, with the award, club-name and team lists; a check that reports outdated questions without blocking the daily numbers | M | 1 | Sonnet |
| 3 | Second agent reads a sample per sport and every flagged question | S | 2 | GPT |
| 4 | **Owner:** look at 30 sample questions | XS | 3 | |
| 5 | Shared code: read the questions, choose the round, fix the numbers, drop outdated ones, keep the history | M | 1, earlier release | Sonnet |
| 6 | The quiz card: still career list with a blank, nothing given away | M | 5 | Opus |
| 7 | Answer buttons and the reveal | S | 6 | Sonnet |
| 8 | Closest number, and the guest card with "Pin" | M | 7 | Sonnet |
| 9 | Play badge, note, tomorrow's card, Settings switch | M | 8 | Opus |
| 10 | Compare with the mockups; tablet, foldables, large text, dark | S | 9 | Sonnet |
| 11 | Full regression on Android, with new quiz flows and the update from the store version | M | 4, 10 | Sonnet |
| 12 | Full regression on iPhone and iPad | M | 4, 10 | Sonnet |
| 13 | Test builds | S | 11, 12 | Opus |
| 14 | **Owner:** try it and say yes or no to the release | XS | 13 | |
| 15 | Store texts and release | S | 14 | Opus |
| 16 | **Owner:** name about eight people who already use the app | XS | 14 | |
| 17 | One week after release: collect their answers, recommend the next step | S | 15, 16 | Opus |

Tasks 6 to 9 change the same screens, so they run one after another. Content (2 to 4) and code (5) run side by side. Every pull request is reviewed by another agent.

**Order of releases:** signature moments and faster alerts go out first. Quiz code is merged to main only after that release is cut, so it cannot slip into it.

## The test
About eight people who already use the app, no reminders. After seven days each is asked: on which days did you play, what made you come back, was anything wrong or too easy?
- **Go on** (stars, foil, friend challenge): at least four played on two later days and name the quiz as a reason.
- **Otherwise:** fix the main complaint or stop. Questions that repeat: add linked players first.

This is a small check, not proof. The pass mark is our own.

## Risks
| Risk | What we do |
|---|---|
| A wrong "right answer" | Reviewed lists, check script, second agent, 30 samples. A question that disagrees with a corrected card disappears; any other mistake needs an app update |
| The card gives the answer away | A separate quiz card, and a test that looks for the answer on it |
| The quiz gets in the way of the table | One badge and one note, gone after the round, and a switch |
| Repeats for users with one or two pins | Guests and numbers mix in; the test asks about it |

## Costs
No new service, no server, no paid data. Work runs on the existing subscriptions.

## Reviews of this plan
The first version was reviewed on 2027-01-01 by Claude Sonnet and Gemini (against the code) and GPT (question rules). All three: "approve with changes". Taken over: a separate quiz card, questions inside the app instead of a new published file, history without a database change, stricter name, award, loan and teammate rules, tennis later, smaller screen tasks. Not taken over: dropping "tomorrow's card", which Claude and Gemini suggested. It is small, and it is the one reason to come back that this version has.
