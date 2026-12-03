# Table redesign: build tasks (task 339)

The visual spec is `main.html` in this folder. Open it in a browser, or use `main.html?only=N` for screen N (0-based). Its CSS gives the layout, sizes, colours and animation timings. Every colour is one of the app's `Theme.kt` colours or one of the table tokens defined in T1; screens add no new hex colours. Decisions: PLAN.md section 11.

Every task is one PR, follows the rules in `docs/APP_ARCHITECTURE.md` (owned files only, strings in `res/values/strings_<feature>.xml`, screenshot tests in `<Feature>ScreenshotTest.kt`, 48dp touch targets, no sport-specific code), and is done only when the CI gate passes:

```
./gradlew assembleDebug lintDebug ktlintCheck detekt testDebugUnitTest koverVerifyApp verifyRoborazziDebug
```

Size: **S** local agent, **M** Sonnet, **L** Opus.

| # | Title | Size | Depends on |
|---|---|---|---|
| T1 | Table tokens, motion helpers, card font | S | – |
| T2 | Dependencies: WorkManager | S | – |
| T3 | Room v2: pins and interests | M | – |
| T4 | Table layout engine | S | – |
| T5 | Career rail rows and year face model | S | – |
| T6 | Interest model | S | T3 |
| T7 | Dealer | S | T4, T6 |
| T8 | `TableCard` composable | M | T1 |
| T9 | Big card: front, year face, flip | M | T1, T5, T8 |
| T10 | Career rail composable | M | T1, T5 |
| T11 | Table screen (Home) | L | T7, T8 |
| T12 | Card overlay: lift, rail, turn, drop back | L | T9, T10, T11 |
| T13 | Search results as cards | S | T8 |
| T14 | Pin sheet and notification permission | M | T3, T12 |
| T15 | Pinned stats worker and notification | L | T2, T3 |
| T16 | "Why these cards?" sheet and Settings reset | S | T6, T11 |
| T17 | Navigation wiring | S | T11, T12, T13 |
| T18 | Accessibility and goldens pass | M | T17 |

T1–T5 can start in parallel.

---

### T1 Table tokens, motion helpers, card font (S)
- **Scope:** Add the table tokens from `main.html` `:root` and `.felt`/`.lamp`: felt gradient stops (`#14634A`, `#0C4532`, `#082A1F`, edge `#101411`), the linen gradient (`#FFFFFF`, `#F6FAF6`, `#E6EEE7`, `#DCE5DD`), card foil (`#FFDCBA`, `#FFB86A`, `#E7A25A`), card stock (`#FFFFFF`, `#F6FAF6`, `#ECF1EC`), wildcard tag (`#4A2800` on `#FFDCBA`), and card shadow specs for dark and light. Add `rememberReduceMotion()` (true when the animator duration scale is 0 or the system's remove-animations setting is on) and `Modifier.tableShadow(elevation)`. Wire up Lato Black and Regular, subset to Latin, if decision 8 is accepted: put the OFL text in `docs/licenses/` and report the APK size change.
- **Files:** `ui/theme/TableTokens.kt`, `ui/theme/Motion.kt`, `res/font/` (if Lato), `docs/licenses/OFL-Lato.txt`.
- **Done when:** Tokens are referenced from a preview, unit test for `rememberReduceMotion` logic, gate green.

### T2 Dependencies: WorkManager (S)
- **Scope:** Add `libs.androidx.work.runtime.ktx` (already in `libs.versions.toml`) and `androidx.work:work-testing` to `app/build.gradle.kts`. This is the only task that edits Gradle files.
- **Files:** `gradle/libs.versions.toml`, `app/build.gradle.kts`.
- **Done when:** Gate green.

### T3 Room v2: pins and interests (M)
- **Scope:** One migration from version 1 to 2. `favorites` gains `notify INTEGER NOT NULL DEFAULT 0`, `snapshot TEXT` (JSON of teams with stats and awards), `slot INTEGER` (table position), `badge TEXT`. New table `interests(key TEXT, kind TEXT, weight REAL, updated_at INTEGER, PRIMARY KEY(key, kind))`, where `kind` is one of `sport`, `team`, `country` or `position`. Export the schema to `app/schemas`. Extend `UserRepository` with `pins: Flow<List<Pin>>`, `pin(athlete, notify)`, `unpin(id)`, `setSlot(id, slot)`, `setBadge(id, text?)`. Keep `toggleFavorite` behaviour.
- **Files:** `data/user/FanDeckDatabase.kt`, `data/user/UserRepository.kt`, `data/user/InterestDao.kt`, `app/schemas/`, tests.
- **Done when:** A `MigrationTestHelper` test migrates from 1 to 2 with a row kept, the DAO tests pass, and the gate is green.

### T4 Table layout engine (S)
- **Scope:** A pure function `layoutTable(count, width, height, seed, pinnedSlots): List<CardPlacement(x, y, rotation, z)>`. Use a 3-column grid of slots with ±12dp jitter and ±8° tilt, which reproduces the `SLOTS` list in `build.py`. The top bar and the deck strip (bottom 66dp) stay clear. Pinned cards keep their slot. Overlap between cards stays under 14% of card height so names stay readable. Tablet: 4 columns.
- **Files:** `domain/table/TableLayout.kt`, `domain/table/TableLayoutTest.kt`.
- **Done when:** Tests check that the layout is deterministic per seed, that slots are clear of the bars, that pinned slots are kept, and that overlap stays under the bound.

### T5 Career rail rows and year face model (S)
- **Scope:** `railRows(entries: List<TimelineEntry>): List<RailRow>` makes one row per year. Its label is, in order: the birth place; the first senior team joined (with a `+n` count of other joins and a loan flag); the award name when there is one award; "n awards"; or "Left X". It also carries the award count. `yearFace(athlete, sport, year): YearFace` returns the club spell that contains the year (most appearances if there are several), the national spell that contains it, the awards dated that year, and the age turned that year. Stats keys come from `team_stat_keys` and are empty for sports without stats.
- **Files:** `domain/RailRows.kt`, `domain/YearFace.kt`, tests built on the fixtures. Messi 2009 must give FC Barcelona 2004–2021 with 520 apps and 474 goals, Argentina 2005–2026 with 208 apps and 126 goals, and 10 awards.
- **Done when:** Tests pass for Messi (soccer), LeBron (no stat keys) and Chhetri (no photo).

### T6 Interest model (S)
- **Scope:** `InterestRepository(dao, now, io)` with `record(athlete, signal)`, where the signals are open +1, pin +3, and dwell over 5 s +0.5. It adds weight to the athlete's sport, teams (senior spells), countries and positions. Weights halve every 30 days. It also has `weights: Flow<List<Interest>>`, `reset()`, and a pure `score(athlete, weights)`.
- **Files:** `data/user/InterestRepository.kt`, `domain/InterestScore.kt`, tests.
- **Done when:** Tests cover decay, reset, and the scoring order.

### T7 Dealer (S)
- **Scope:** `deal(pool, pins, weights, count, wildcards = 2, random): List<DealtCard(athlete, wildcard)>`. Pinned cards come first. With no weights, the deal is random. Otherwise it takes the top-scoring athletes with a random pick among close scores, plus `wildcards` cards at random from the rest, marked as wildcards. `pool` is the reviewed pack athletes only (decision 3).
- **Files:** `domain/table/Dealer.kt`, test.
- **Done when:** Tests cover cold start, the pins always being dealt, the wildcard count, and no duplicates.

### T8 `TableCard` composable (M)
- **Scope:** The card face from `main.html` `.card`/`.front`/`.mono`/`.back`: foil edge, card stock, photo (Coil, top-weighted crop) or an initials monogram, name in 2 lines at most, and "first position · first country". Optional parts: pin head, wildcard tag, badge. It scales from one size parameter (`em` in the CSS). The back face is for the deal flip. Its content description reads "Name, position, country[, pinned][, wildcard]".
- **Files:** `ui/table/TableCard.kt`, `ui/table/TableCardScreenshotTest.kt`, `res/values/strings_table.xml`.
- **Done when:** Goldens in light and dark for photo, no photo, pinned, wildcard and badge.

### T9 Big card: front, year face, flip (M)
- **Scope:** The front face, as in `.bf` (206×292dp at rest; the lift scales it to 1.45): photo with credit line and licence, sport tag, positions and country, born date and place, height, club-career totals from `cardStats`, and the current club with its start date. The year face, as in `.yf`, is built from `YearFace`. Flip is a `graphicsLayer` `rotationY` of 1 s, and with reduce motion it is a crossfade.
- **Files:** `ui/card/BigCard.kt`, `ui/card/YearFace.kt`, screenshot test.
- **Done when:** Goldens for Messi front and Messi 2009 in light and dark, and LeBron with no stats.

### T10 Career rail composable (M)
- **Scope:** `.rail` in `main.html`: a vertical line with an amber-to-green gradient, rows of year (mono), dot (team), star (award) and label (2 lines), a loan tag, and a star count. The selected row is an amber pill. The rail scrolls and its bottom fades out. Rows animate in with a 70 ms stagger, which reduce motion turns off.
- **Files:** `ui/card/CareerRail.kt`, screenshot test.
- **Done when:** Goldens with no row selected and with 2009 selected.

### T11 Table screen (Home) (L)
- **Scope:** Replace `HomeScreen` with `TableScreen` and `TableViewModel(content, user, interests, dealer)`. It draws the felt or linen surface with the lamp vignette, the top bar with the logo and the search button, and the deck. The deal animation flies each card from the deck with a 0.3 s stagger and flips it on landing. Tapping the deck deals again, and pinned cards stay. The first-launch toast and the tip follow screens 1–2. For TalkBack, the cards are exposed as a list in deal order, with a "Deal again" action. With reduce motion, the cards appear in place.
- **Files:** `ui/table/TableScreen.kt`, `ui/table/TableViewModel.kt`, `ui/AppViewModelFactory.kt` (add a factory), tests, goldens. The old `ui/home/` files are deleted in this PR.
- **Done when:** ViewModel tests (cold deal, re-deal keeps pins), goldens in light and dark, gate green.

### T12 Card overlay: lift, rail, turn, drop back (L)
- **Scope:** Screens 4–7. A shared-bounds lift from the table or a search card into the maximised card, with the table blurred (`Modifier.blur`, API 31+; scrim only below) and dimmed. The card then slides left and the rail appears. Tapping a rail year turns the card, and "Back to today" turns it back. Close drops the card into a free slot (`TableLayout`, persisted with `setSlot`) with an overshoot and a glow. Interest signals are recorded for opens and for dwell time. Top bar: close, pin, share (share is out of scope; the button is hidden behind a flag).
- **Files:** `ui/card/CardOverlay.kt`, `ui/card/CardOverlayViewModel.kt`, tests.
- **Done when:** UI tests for open, select year and close, with the close placing the card on the table. Goldens for screens 5 and 6.

### T13 Search results as cards (S)
- **Scope:** `SearchScreen` shows featured hits as `TableCard`s (screen 3), and the live list row stays as it is. `SearchViewModel` is unchanged.
- **Files:** `ui/search/SearchScreen.kt`, its screenshot test.
- **Done when:** Search goldens updated in light and dark.

### T14 Pin sheet and notification permission (M)
- **Scope:** Holding a card for 600 ms fills a ring and opens the sheet in screen 8: a mini card, the "Tell me when the stats change" switch (off by default), and Pin. Turning the switch on requests `POST_NOTIFICATIONS` on API 33+. If the user denies it, the pin is saved with `notify=false` and a snackbar explains why. The same pin button sits on the overlay top bar.
- **Files:** `ui/table/PinSheet.kt`, `AndroidManifest.xml` (permission), strings, tests.
- **Done when:** Tests for both permission outcomes, goldens for the sheet.

### T15 Pinned stats worker and notification (L)
- **Scope:** `PinnedStatsWorker` (`CoroutineWorker`) runs once a day as a unique periodic job with `NetworkType.CONNECTED`. It is enqueued when the first `notify` pin exists and cancelled when none are left. It makes one `WikidataApi.entities` call for the pinned ids plus labels, then calls `AthleteMapper.map`. It compares teams, the stats of each spell and the awards with `snapshot`, and on a change it posts one notification per athlete on the "Pinned cards" channel, with the text from screen 9 and Open card / Unpin actions. It then sets `badge` and saves the new snapshot. The first run only saves the snapshot.
- **Files:** `work/PinnedStatsWorker.kt`, `work/StatsDiff.kt` (pure), `AppContainer.kt` (scheduling hook), tests with `MockEngine` fixtures and `work-testing`.
- **Done when:** `StatsDiff` tests cover a team added, apps and goals changed, an award added, and no change. A worker test runs on a recorded fixture and posts exactly one notification.

### T16 "Why these cards?" sheet and Settings reset (S)
- **Scope:** Screen 11: the "Dealt for you" banner with its chips (the top 3 weights) and "+2 wildcards", and the sheet with weight bars, the deal mix, Reset interests and Done. A "Reset interests" row also goes into Settings, or into the overflow if Settings isn't built yet.
- **Files:** `ui/table/InterestSheet.kt`, strings, tests.
- **Done when:** Reset clears the weights and the next deal is random. Goldens.

### T17 Navigation wiring (S)
- **Scope:** `Route.Home` opens `TableScreen`, and the search result card opens the overlay on the table. `Route.Profile(id)` stays for deep links and opens the table with that card lifted. This task is the only one that edits `FanDeckNavHost.kt`.
- **Files:** `ui/navigation/FanDeckNavHost.kt`, `ui/navigation/Route.kt`.
- **Done when:** A nav test goes search → open → close → card on the table.

### T18 Accessibility and goldens pass (M)
- **Scope:** TalkBack walk of every new screen, font scale 2, light and dark goldens for each screen, contrast of every text token against its surface (4.5:1, including the amber text on the felt and the chips on linen), reduce motion on, and 48dp targets.
- **Files:** Tests only, plus small fixes in the files above (coordinate with their owners).
- **Done when:** The checklist is in the PR with a side-by-side render of the goldens against `main.html`, and the gate is green.
