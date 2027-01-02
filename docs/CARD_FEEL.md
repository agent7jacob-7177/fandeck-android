# Card feel: sounds, vibration, one-button pin, alerts that land on the card

Approved on 2026-12-23 for release 1.1. Demo: `docs/design/card-feel/demo.html` (level "Deeper").
Applies to all six sports, on Android and iOS. Code lives in `shared/` unless a platform API needs otherwise.

## 1. Feedback (sound and vibration)

One interface in commonMain, `com.code7.fandeck.ui.feedback.CardFeedback`, with `fun play(event: FeedbackEvent)`,
provided by a CompositionLocal whose default does nothing (tests, previews). ViewModels never play feedback; screens do.

| `FeedbackEvent` | Sound file | Vibration (light = a tick, soft = a soft thud) | When |
|---|---|---|---|
| `PICK_UP` | pick.wav | light | a card is lifted, or a drag of a table card starts |
| `PUT_DOWN` | down.wav | soft | a lifted card lands on the table, or a dragged card is dropped |
| `TURN` | flip.wav | light | the card turns to a year's face or back to today |
| `YEAR_TICK` | year.wav | light | the timeline passes a year row while the user scrolls it |
| `DEAL` | deal.wav | three light ticks | the deck deals; once per deal, not per card |
| `SELECT` | quiet.wav | light | a sport chip, a deck or a switch is chosen |
| `PIN_ALERTS` | pin.wav | soft | pinned with alerts |
| `PIN_QUIET` | quiet.wav | light | pinned without alerts |
| `UNPIN` | unpin.wav | light | unpinned, and Undo |
| `ALERT_LANDED` | alert.wav | two light ticks | a card opened from an alert shows its highlight |

Rules:
- The daily quiz uses these same events and no others (section 6).
- The files are in `shared/src/commonMain/composeResources/files/sounds/` and are played at their own level: they are quiet on purpose. No other sounds than these and the signature sounds of section 5, no change of pitch.
- Settings has two switches, "Sounds" and "Vibration", both on by default, stored in `SettingsRepository`.
- Only what the user does makes feedback. The automatic first deal after a start is silent.
- Rate limits: `YEAR_TICK` at most every 60 ms; the same event not twice within 40 ms. A missing or late sound is dropped, never queued.
- Sound is silent when the phone is on silent or vibrate, never stops or lowers other audio and never takes audio focus. Android: `SoundPool`, usage `USAGE_ASSISTANCE_SONIFICATION`, and nothing unless the ringer mode is normal. iOS: ambient audio session, which follows the silent switch and mixes.
- Vibration uses the system's effects (`View.performHapticFeedback`, `UIImpactFeedbackGenerator`), follows the system's touch-feedback setting, and needs no `VIBRATE` permission. iPads have none: nothing happens.
- Players load off the main thread, are released with the app, and a failure is silent to the user.
- No feedback when a screen reader's own gesture only moves focus.

## 2. One pin control, no sheet

States: `OFF` -> `ALERTS` -> `QUIET` -> `OFF`. Every pin control steps to the next: the button on the open card, holding a card on the table
(600 ms, the ring stays), holding a search result, and their accessibility actions.

- `ALERTS`: gold filled pin with a small red bell. `QUIET`: gold filled pin. `OFF`: outline pin. The pin head on a table card shows the same bell for `ALERTS`.
- The state is not shown by colour alone, and each state fits its 48 dp target and font scale 2.
- The button's description says the state and what the next tap does: "Not pinned. Pin with alerts", "Pinned, alerts on. Turn alerts off", "Pinned, alerts off. Unpin".
- A short line under or beside the button names the new state for about 2 s ("Pinned · alerts on"). No sheet, no dialog of ours.
- Permission: going to `ALERTS` without the notification permission asks the system once. The pin is saved as `QUIET` until it is granted. Refused or blocked in the system settings: it stays `QUIET`, and a snackbar says so with "Settings". The next tap then unpins.
- `OFF` shows a snackbar "Unpinned" with "Undo", which restores the pin with its slot, spot, snapshot, badge, recorded changes and state.
- Fast taps are applied in order; the state shown is always the saved one or one step ahead of it, never skipped.
- A full table (20 pins) shows the existing full message and stays `OFF`.
- Existing pins keep their alert setting. `Pin.notify` stays the stored field.
- `PinSheet` and its strings are removed when nothing uses them.

## 3. Alerts

- Only a pinned card that is on the table sends alerts. A pinned card of a sport that is switched off is not dealt and sends none; its pin and state are kept and return with the sport.
- The daily check stores the announced changes with the pin (`recorded_changes`, JSON, a new column and migration) with the time they were found. A later alert before the card is opened adds to them; the same number keeps its oldest old value and its newest new value.
- The alert carries the athlete id and the sport. Both are checked on arrival (the Android activity is exported): the id by the existing pattern, the sport against the known sports. An alert from 1.0 has no sport and still opens.
- Tapping the alert, or its Open action, opens the app on the table with that card lifted, on its front, from a cold start and while the app runs, with another card open too (that one is put down first). Not on a separate profile screen. A card that is not on the table is lifted as a searched one is.
- With recorded changes the open card marks each: a changed number has a gold outline, a soft glow (three pulses, or none with reduced motion) and "+1" when it rose; a new team or award marks its timeline row, and the timeline scrolls to the first one. A line names them for screen readers: "New: 54 hundreds, up 1".
- The marks show when the card is opened any way, not only from the alert, and are cleared when it closes. A number is marked only when the card already has the new value: alerts read live data, and a downloaded pack may be older. A change the card does not show is written in a gold line under it, in place of the hint ("New: 69 goals, up 1 (Inter Miami CF)").
- `ALERT_LANDED` plays once when the marks appear after an alert was tapped.

## 4. Who may change what

Screens of soccer cards change only as written here. Goldens change only where the pin control, the bell or a mark is visible. No new dependencies.

**Exception: the daily quiz** (`docs/QUIZ.md`, design `docs/design/quiz/play-your-cards.html`). It may add:
- its own screens (`ui/quiz/`), with their own goldens;
- on the table, the play badge on the leading pin and the note "Play your cards". Goldens of the table change only where one of them is visible;
- in Settings, the switch "Daily quiz". Goldens of Settings change only there.

The live card, its front, year faces, timeline, signature and pin control do not change for the quiz, in any sport. With "Daily quiz" off, or with no round to play, the table is pixel for pixel the one without the quiz.

## 5. Signature moments

Approved from the demo video on 2026-12-31. Sources: `docs/design/signature-moments/`. Data: `signature` in `docs/DATA_FORMAT.md`, section 5.
A player known for a shout, a phrase or a gesture has a `signature`. A player without one has exactly today's card.

**Sound**
- Files in `files/sounds/signature/<sound>.wav`: mono, 24 kHz, 16 bit, at most 2.6 s, played at their own level. All are synthesised here. Never a recording, a player's voice, a cloned or an imitated voice; a shout is always a crowd.
- It starts 320 ms after `PICK_UP`, which still plays. One vibration only: the one of `PICK_UP`.
- By itself it plays once per athlete and app process (kept in memory, not stored). Turning the screen does not play it again. Only a card the user opened plays it.
- It never starts by itself when the card was opened from an alert, when the card shows marks (section 3), or while a screen reader is on.
- Tapping the signature line plays it again, always. A tap while it plays starts it over; two never overlap.
- It fades out within 120 ms when the card starts to close or the app leaves the screen.
- The "Sounds" switch, silent mode and the audio rules of section 1 apply. A sound id the app does not have: the line shows without the speaker icon and does nothing on tap.
- Loading is off the main thread. A sound not ready within 350 ms of its start is dropped, and is ready the next time. One that cannot be loaded is tried again when next asked for.
- Android loads all the sounds ahead, one after the other, so that a first opening is heard. It starts once the short sounds are handed over and the first deal has landed (or search shows results), and never with "Sounds" off. The sounds of the search results on screen and of the cards on the table go first; a sound asked for by a lift or a tap does not wait for its turn. They are released with the other sounds.
- iOS loads a sound when its card is first lifted.

**Line and motion** (sizes for the 411 dp wide phone; times from the lift)
- Under the lifted card, 1.42 times its resting size and centred on the screen, the words come in with the sound. While the card slides left (`SLIDE_MILLIS`, `SlideEasing`) they move and shrink to their place under the resting card, centred on it, 13 dp below its edge.
- At rest: a speaker icon with "SIGNATURE" (10.5 sp, black weight, `FoilBright`), the words (32 sp, black weight, `FoilBright`, one line, smaller if they don't fit), the explanation (12.5 sp, regular). The label and explanation fade in at 2.1 s and 2.2 s over 400 ms. The hint "Tap a year..." sits below them.
- `style` picks how the words come in:
  - `shout`: letter by letter, 55 ms apart, from 1.9 times their size, then a wave of 3.5 dp that dies away in 1.5 s; the card trembles by 1 dp.
  - `soft`: letters sink in from 10 dp above over 700 ms, the second word 860 ms later; the card rocks by 2.2 degrees.
  - `stomp`: one word or syllable group on each beat, at 420, 720 and 1020 ms after the sound starts; the card dips by 6 dp on each.
- A replay makes the words swell by 10% once.
- When the sound does not play by itself (second opening, switch off, silent mode), the resting line fades in with the hint, without the entrance and without card movement.
- Reduced motion: the resting line fades in; no entrance, no card movement. The sound still plays.
- A news line (section 3) takes the signature's place. On a year face the line is hidden, and "Back to today" stands where it does today.
- Too little height (cover screens, landscape, font scale 2): first the hint goes, then the explanation, then the whole signature. It never covers the card, the timeline or a button.
- Screen reader: one element that reads the words and the explanation after "Signature", with the click label "Play signature sound" when there is a sound. The entrance is not announced.

## 6. The daily quiz

Rules: `docs/QUIZ.md`. No new sound, vibration or `FeedbackEvent`. Everything in section 1 applies: the switches, silent mode, the rate limits, and that only what the user does makes feedback.

| Moment | Event |
|---|---|
| The badge or the note is tapped and the first card comes up | `PICK_UP` |
| An answer is tapped and the blank is filled, or the guest's card turns over | `TURN` |
| The slider passes a step, by drag or by minus and plus | `YEAR_TICK` |
| The guess is locked in and the number appears | `TURN` |
| "Next card" | `PICK_UP` |
| The guest is pinned, set to quiet, or unpinned | `PIN_ALERTS`, `PIN_QUIET`, `UNPIN` |
| A card is tapped for tomorrow | `SELECT` |
| The quiz closes: "Finish", "Back to my table", the close button, back | `PUT_DOWN` |
| The switch "Daily quiz" in Settings | `SELECT` |

- One event per tap. **A right and a wrong answer feel and sound the same**: the difference is in the text and the colour, never in the colour alone.
- "Finish" that leads to "Who leads tomorrow?" is a next card (`PICK_UP`), not a close.
- Never in the quiz: `DEAL`, `ALERT_LANDED` and the signature sounds (section 5), also not for a player who has a signature.
- The badge and the note appear and go without feedback. So does a question that is left out.
- Moving the slider with a screen reader's own gesture changes the value, so it ticks; moving the focus does not.
- The guest's pin button is the pin control of section 2, with its states, texts, permission question and full-table message.
- Reduced motion: the answer fades in, the guest's card does not turn, and the event still plays.
