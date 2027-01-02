# Play your cards: build plan

Status: waiting for approval. Design: `docs/design/quiz/play-your-cards.html` and `board-3-play-your-cards.jpg`. Decided on 2027-01-01: build this version; stars and foil wait until after the test.

## What the user gets
Three short questions a day on the real cards, offline, without an account. The first answered question counts as played.

1. **Fill the blank** on a pinned player's card: a club move or an award year. Three choices. The answer appears in its place on the career timeline.
2. **Closest number**: guess a career number on a slider, then see how far off it was.
3. **Guest**: guess a player who was at the same club, at the same time, as one of the pins. Then pin him or her, or go on.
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

These are candidates before checking; some will be dropped. So:
- Only the 360 featured stars have questions in this version. Other pins do not start a round.
- **Tennis** has no clubs. Task 3 adds checked questions (Grand Slam years, first titles). A tennis round has no guest; it asks a second blank or number.
- A player without a guest gets a second blank or number too.
- No eligible pin: the button offers a star of a followed sport, marked "Not pinned yet".

## Question rules
- **Questions are made before release, not on the phone.** A script builds one question file per sport from the packs; a check script and a second agent test them. The phone only chooses and shows. The closest number is the exception: it uses the number on the user's own card, so card and quiz always agree.
- One right answer. A blank is used only if that year has one senior club move or one win of that award. Youth, reserve and college teams are left out.
- Wrong choices come from the same sport, and the player never had them. A wrong club is one the player never played for.
- Awards stored under two names (Ballon d'Or and FIFA Ballon d'Or) are grouped by a reviewed list. Version 1 never asks "how many".
- No money, family, religion, injury or negative question. No invented facts.
- The reveal adds one checked line from the same card, or nothing.
- Numbers keep their coverage and date ("club and country, 29 December 2026"). A round's numbers are fixed when it starts.
- A missed question comes back after at least three days. A right one is not asked again until all others of that player were used.
- A day is the phone's own date. Moving the clock back never removes or repeats a round.

## How it fits the app
- **Content:** `content/v1/quiz/<sport>.json`, listed in `index.json` under a new optional key. Released versions ignore unknown keys; the released app's own code must prove that before anything is published. Soccer is bundled, the others download with their sport.
- **Shared code** (`shared/`, Android and iOS): `domain/quiz/` picks the round (pure, tested), `ui/quiz/` draws it on the lifted card. History is stored on the device in the app's database (version 5 to 6, with a migration).
- **The table:** a play badge on today's leading pin and one note, "Play your cards". Both go away for the day after the round. Dragging, tapping and pinning stay as they are.
- **Feel:** only the sounds and vibrations already approved. No new ones.
- **Access:** the slider also has minus and plus buttons; every step works with a screen reader, text size 2, reduced motion, tablet, and the Z Flip cover screen.
- **Privacy:** answers stay on the device and are not sent anywhere. The store privacy answers are checked, and are expected to stay the same.
- **Switch:** Settings gets "Daily quiz", on by default.

## Tasks

| # | Task | Size | Needs | Suggested model |
|---|---|---|---|---|
| 1 | File format, round rules and test examples (`docs/QUIZ.md`) | S | approval | Opus |
| 2 | Script that builds and checks the question files, with the award groups | M | 1 | Sonnet |
| 3 | More tennis questions, each with a source | S | 2 | Gemini |
| 4 | Second agent checks a sample per sport and every flagged question | S | 2, 3 | GPT |
| 5 | **Owner:** look at 30 sample questions | XS | 4 | |
| 6 | Shared code: read the files, choose the round, freeze numbers | M | 1 | Sonnet |
| 7 | Database: history, tomorrow's card, migration | S | 1 | Sonnet |
| 8 | Fill the blank on the lifted card, with the reveal | M | 6, 7 | Opus |
| 9 | Closest number | S | 8 | Sonnet |
| 10 | Guest card with "Pin" | S | 9 | Sonnet |
| 11 | Play badge, note, tomorrow's card, Settings switch | M | 10 | Opus |
| 12 | Compare with the mockups; tablet, foldables, large text, dark | S | 11 | Sonnet |
| 13 | Publish the question files after the released app passes with them | S | 5, 6 | Sonnet |
| 14 | Full regression on Android, with new quiz flows and the update from the store version | M | 12, 13 | Sonnet |
| 15 | Full regression on iPhone and iPad | M | 12, 13 | Sonnet |
| 16 | Test builds for the owner | S | 14, 15 | Opus |
| 17 | **Owner:** try it and say yes or no to the release | XS | 16 | |
| 18 | Store texts and release | S | 17 | Opus |
| 19 | **Owner:** name about eight people who already use the app | XS | 17 | |
| 20 | One week after release: collect their answers, recommend the next step | S | 18, 19 | Opus |

Tasks 8 to 11 change the same screens, so they run one after another. Content (2 to 5) and code (6, 7) run side by side. Every pull request is reviewed by another agent.

**Order of releases:** signature moments and faster alerts go out first. Quiz code is merged to main only after that release is cut, so it cannot slip into it.

## The test
About eight people who already use the app, no reminders. After seven days each is asked: on which days did you play, what made you come back, was anything wrong or too easy?
- **Go on** (stars, foil, friend challenge): at least four played on two later days and name the quiz as a reason.
- **Otherwise:** fix the main complaint or stop. Questions that repeat: add linked players first.

This is a small check, not proof. The pass mark is our own.

## Risks
| Risk | What we do |
|---|---|
| A wrong "right answer" | Check script, second agent, 30 samples; a question can be withdrawn with a content update, without an app release |
| A new file breaks installed apps | Prove it with the released app's code before publishing (task 13) |
| The quiz gets in the way of the table | One badge and one note, gone after the round, and a switch |
| Repeats for users with one or two pins | Guests and numbers mix in; the test asks about it |

## Costs
No new service, no server, no paid data. Work runs on the existing subscriptions.
