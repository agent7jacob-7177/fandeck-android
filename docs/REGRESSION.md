# FanDeck regression suite

Critical user journeys to check on Android and iOS. Written for release 1.1 (six sports, the one-button pin).

- **Smoke** (R1, R2, R3, R4, R5, R17): run on every build, on one Android phone and one iPhone.
- **Full** (all of R1-R19): run before a release, on the four devices below. R6-R10 and R13-R16 are Maestro flows tagged `full` (not `smoke`): R8, R13, R14 and R15 need the network, because the star and World Cup 2026 packs are downloaded, not bundled.

Smoke uses bundled data only, so a network fault at Wikimedia or GitHub Pages can't fail a build. To keep it so, the smoke flows switch the five new sports off in the first-start picker (`common/launch-clean.yaml`), which leaves the bundled soccer deck.

## Devices

| Slot | Android | iOS |
|---|---|---|
| Phone | API 35 emulator, about 411 x 891 dp | iPhone 18 Pro simulator (the one CI uses) |
| Tablet | Tablet emulator, smallest width 600 dp or more | iPad simulator |

The app's minimum versions are Android API 26 and iOS 18.0. Run smoke on API 26 too before a release.

## Data

| Data | Where it comes from | Offline |
|---|---|---|
| Featured pack (60 soccer athletes, reviewed) and the index | Bundled in the app | Yes, from first launch |
| Star packs of cricket, basketball, tennis, baseball and American football (60 each, `sport_packs`) | Downloaded when the sport is followed: at first start (after the picker), or when it is switched on in Settings. Flows wait for the sport's chip, which appears with its pack | Only after they have been downloaded |
| World Cup 2026 pack (1248 athletes) | Downloaded from GitHub Pages by the daily content update | Only after it has been downloaded |
| Athletes outside the packs | Wikidata, Wikipedia and Commons, live | Only from the cache of cards opened earlier |
| Athlete photos | Wikimedia Commons | Only if cached; otherwise initials |

"Clean install" below means the app's data is cleared. "Offline" means airplane mode.

## Test names

The "Covered by" lines name test classes. They are in `app/src/test/java/com/code7/fandeck/` (Robolectric UI, ViewModel and Roborazzi screenshot tests) and `shared/src/androidHostTest/kotlin/com/code7/fandeck/` (data and domain tests). All of these run on the JVM with Android code, so they cover the shared logic and layout but **not iOS behaviour**. Baseline images are in `app/src/test/screenshots/`.

What runs on a real device or simulator today:

- Android: `app/src/androidTest/.../SmokeTest.kt` (the table appears), on API 26, 30 and 35 (`instrumented.yml`).
- iOS: `shared/src/iosTest/.../IosPlatformTest.kt` (database, settings, bundled content, date format, bold text), and `scripts/ios-screenshots.sh` (opens table, card, empty search and a search on an iPhone, and fails on a crash). It does not tap anything, and it does not run on iPad.
- iPhone Duo: `scripts/ios-duo-screenshots.sh` opens table, card and search closed, unfolds and folds again, and fails on a crash or a display that stays black. It runs on pushes to main; look at its pictures for controls under the clock.

## Running the regression flows

The smoke journeys (R1-R5 and R17) and the full-run journeys R6-R10 and R13-R16 are [Maestro](https://maestro.mobile.dev) 2.13 flows in `.maestro/`, one set of YAML for Android and iOS. Install Maestro once with `curl -fsSL https://get.maestro.mobile.dev | bash`. The flows clear the app's data.

Android (a booted emulator or device):

```
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/*.apk
maestro test --include-tags smoke .maestro/    # R1-R5 and R17, bundled data only
maestro test --include-tags full .maestro/     # R6-R10 and R13-R16; R8 and R13-R15 need the network
```

The tablet is the AVD `tu_tablet35` (2560 x 1600). Reset any leftover `adb shell wm size` / `wm density` override before a run: a landscape phone size left on it makes the window 337 dp high, and the keyboard then covers the results.

iOS (a Mac with a booted iPhone simulator):

```
cd iosApp && xcodegen && xcodebuild -project iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination "platform=iOS Simulator,name=iPhone 18 Pro" -derivedDataPath ../build/dd CODE_SIGNING_ALLOWED=NO build && cd ..
xcrun simctl install booted build/dd/Build/Products/Debug-iphonesimulator/iosApp.app
maestro test .maestro/
```

What the flows do not check:

- iOS runs online (a flow cannot switch the simulator's network off), so R1 and R4's offline messages are only checked on Android.
- R5: the dropped card is only checked to be in reach; what a deal does with it is R17. The "Pinned · alerts on/off" line is checked only under the open card's button: it shows for 2 s, which is shorter than a Maestro hold. Holding a search result, the "blocked in system settings" path and the 20-pin limit are by hand ("Don't allow" is R9).
- R6: that no athlete repeats until the whole deck was shown is checked only for the first card of the first two deals (the rule itself is in `DealerTest`).
- R8: that a team's deck holds that team only, and the "Unreviewed" tags, are not checked (`DecksTest`, `TableDeckViewModelTest`).
- R6-R10 have run on an Android phone and tablet, and on the iOS 27.3 simulators iPhone 18 Pro and iPad Pro 13-inch (M5), twice in a row on each; R17 the same on those two simulators. On iOS, R8 restarts online (so it shows that the deck choice survives a restart, not that it works offline), and R10 goes to the background by opening iOS Settings. R10's iOS step and R17's drags into the corner were changed for this; both then passed twice in a row on an API 35 phone and tablet emulator as well (2026-12-28).
- R13-R16 do not check the one-time notice for an existing user (it needs an upgrade, see R12), the values on the cards (they change daily; only the labels), photos, sounds or vibration (R16 checks the switches only), or league packs.
- R14: the search filter is checked with the term "ar" (it is in star players' names of all six sports); a change of the packs may need another term.
- Layout points: blur, clipping, keyboard cover, card counts above ten.
- The first-deal toast ("Dealt n cards at random") is checked only in R1 and only on Android: Maestro needs about 9 s for one look at the iOS screen, and the toast shows for 4 s. The same goes for the messages in R5 (the "Unpinned" snackbar with Undo, the line under the pin button). On iOS check them by eye or from a screen recording.

Test ids are `Modifier.testTag` names in kebab case, prefixed by screen (`table-card-0`, `card-pin-button`). Compose exposes them as the accessibility identifier on iOS, and `MainActivity` turns them into resource ids on Android. Match visible text where it is stable.

## Journeys

### R1. First launch, offline (smoke)

**Data:** bundled only.

1. Clean install, go offline, open the app.
2. The sports picker "Which sports do you follow?" shows first, all six sports on ("Start with 6 sports"). Tap Start.
3. Wait for the deal to land.

**Expected**
- The picker works offline. With only the bundled pack, every card is a soccer card.
- No crash. The table deals reviewed cards from the featured pack: 10 on a small phone, more where the window has room.
- A "Dealt n cards at random" toast shows for about 4 s. No "Dealt for you" banner and no "Wildcard" tags.
- Cards without a cached photo show initials. An "Offline" chip sits beside the deck.
- No card lies under the top bar, the deck or the toast.

**Platform:** the same on both. On iOS also check that nothing is under the notch or the home indicator.
**Tablet/iPad:** at least 16 cards, card width capped, using the window in portrait and landscape.
**Covered by:** `TableViewModelTest`, `TableScreenTest`, `TableGeometryTest`, `ContentRepositoryTest`, `TableScreenshotTest`, `OfflineScreenshotTest`, `SmokeTest` (Android), `ios-screenshots.sh` (`table`).

### R2. Pick up a card, walk the career, put it back (smoke)

**Data:** bundled only. Use Lionel Messi (`Q615`) or Cristiano Ronaldo (`Q11571`) if dealt, otherwise any card.

1. Tap a card.
2. Scroll the career rail and tap a year.
3. Tap "Back to today".
4. Close with the close button. Repeat, closing by tapping the dimmed table, and on Android with the system back.

**Expected**
- The card lifts, the table dims and blurs, and the career rail appears beside the card.
- The year face shows the club for that year with whole-spell numbers and that year's awards.
- The front shows goals, then appearances, over all competitions with a bar and League, Cups and Country under each (Ronaldo). A player without a cup total (Pelé) shows league and country and the line "cup games not counted".
- Closing drops the card back to its place with a short glow. The table is not re-dealt.
- A photo, when shown, has its credit.

**Platform:** back: Android button or gesture; iOS edge swipe. Blur needs Android 12 (API 31) or later; older Android only dims.
**Tablet/iPad:** card and rail stay together in the middle, not stretched.
**Covered by:** `CardOverlayTest`, `CardOverlayViewModelTest`, `BigCardScreenshotTest`, `CareerRailScreenshotTest`, `CardOverlayScreenshotTest`, `TimelineBuilderTest`, `RailRowsTest`, `YearFaceClubTest`, `ios-screenshots.sh` (`card`).

### R3. Search and open a result (smoke)

**Data:** featured part: bundled. Live part: network (not part of smoke).

1. Tap search at the top right and type `messi`.
2. Tap the featured result, then close the card.
3. (Full run) Search an athlete outside the packs, for example `LeBron James`, open the result and close it.

**Expected**
- Search opens over the blurred table. Results appear shortly after typing stops, featured matches first as cards.
- Live results are listed under "Live results" and tagged "Unreviewed".
- Closing a card opened from search closes search and lands the card on the table.
- Clearing the term shows the hint again. The back arrow closes search.

**Platform:** check that the keyboard does not hide results or controls on either. Android back closes the card first, then search.
**Tablet/iPad:** search content is at most 640 dp wide and centred.
**Covered by:** `NavHostTest`, `SearchViewModelTest`, `SearchScreenTest`, `SearchScreenshotTest`, `AthleteRepositoryTest`, `WikidataApiTest`, `ios-screenshots.sh` (`search`, `search-empty`).

### R4. Search and open cards offline (smoke)

**Data:** bundled. The full run also needs one athlete outside the packs, opened and pinned earlier while online.

1. Go offline. Search `ronaldo` and open the featured result.
2. Search a name that is in no pack.
3. (Full run) Restart the app and open that pinned athlete's card on the table.

**Expected**
- Featured matches still appear, with "Live results need a connection", and the card opens with stats and career.
- With no local match: "Search failed. Check your connection and try again." and a Retry button that stays above the keyboard, also in landscape.
- The pinned athlete is on the table and opens from the cache. Offline search does not list them (it matches packs only); that is expected.
- No crash and no endless spinner.

**Platform:** the same on both. The iOS simulator uses the Mac's network, so turn the Mac's network off or use a device.
**Tablet/iPad:** nothing extra.
**Covered by:** `SearchViewModelTest`, `SearchExtraPackTest`, `AthleteRepositoryTest`, `OnlineTest`.

### R5. Pin a card in three states, keep it, unpin it (smoke)

**Data:** bundled only (soccer only: the flow switches the other sports off in the picker).

1. Hold a table card (600 ms, the ring stays). The system asks to send notifications: tap "Allow". The card is pinned with alerts.
2. Hold again: pinned without alerts. Hold again: unpinned, with an "Unpinned" snackbar and "Undo". Tap Undo: the pin is back as it was (alerts off).
3. Hold twice more (off, then alerts). No second permission question.
4. Tap the deck. Force-stop the app and open it again.
5. Drag the pinned card elsewhere, tap it. On the open card step the pin button: alerts on, alerts off (a line "Pinned · alerts off" shows for 2 s), off (snackbar, Undo, back to alerts off), off again. Close the card.

**Expected**
- The pin control steps OFF, ALERTS, QUIET, OFF. The table card's spoken name says "pinned, alerts on", "pinned" or neither; the open card's button says "Not pinned. Pin with alerts", "Pinned, alerts on. Turn alerts off" or "Pinned, alerts off. Unpin".
- The permission is asked once, at the first step to ALERTS.
- After the new deal and after the restart the pinned card is on the table with its alerts state.
- Unpinning shows "Unpinned" with Undo; Undo restores the pin and its state.

**Also check by hand:** holding a search result; the snackbar "Settings" after refusing the permission (the refusal itself is R9); notifications blocked in system settings; the 21st pin is refused ("You can pin up to 20 cards"); the dropped card's position after the deal and restart.
**Platform:** the permission dialog is Android 13+ and iOS. The flow taps the button "Allow" on both. On older Android (the API 26 smoke run) there is no dialog: run R5 and R17 with `maestro test -e PERMISSION_PROMPT=none`.
**Tablet/iPad:** nothing extra. Rotate after dropping a card: it stays on the same part of the table, fully visible.
**Covered by:** `PinStepperTest`, `PinHostTest`, `PinButtonScreenshotTest`, `CardOverlayTest`, `TableSpotTest`, `UserRepositoryTest`, `TableViewModelTest`.

### R6. Deal again and move cards

**Data:** bundled only.

1. Note the cards, then tap the deck several times.
2. Drag an unpinned card, including past the table edge, then deal again.

**Expected**
- Each deal flies in from the deck. Unseen athletes come first; none repeats until the whole deck has been shown (pinned cards excepted).
- A dragged card stays where it is dropped, stays inside the table, is on top, and is not picked up by the drag. It does not keep that place at the next deal.
- With reduce motion on, cards appear without flights.

**Platform:** the same on both. Cards drift slightly when the device tilts (motion sensor, device only).
**Tablet/iPad:** cards fill the window without large empty bands, and none is clipped.
**Covered by:** `DealerTest`, `TableLayoutTest`, `TableGeometryTest`, `TableScreenTest`, `TableDragScreenshotTest`, `TableTiltTest`. Flow: `.maestro/r6-deal-and-move.yaml`.
**Still by hand:** flight animation smoothness, reduce motion (R11), tilt drift on a physical device, and checking tablet card spacing for large empty bands or clipping.

### R7. Interests: personalised deal, explanation, reset

**Data:** bundled only.

1. Clean install. Open three cards of one position or team, keeping each up for more than 5 s. Pin one.
2. Deal again.
3. Open "Why these?", then hide the banner and bring it back from the overflow menu.
4. Choose "Reset interests" and deal again.

**Expected**
- The deal shows the "Dealt for you" banner, mostly matching cards and two tagged "Wildcard".
- The sheet lists what was learned. The hide choice survives a restart.
- After reset: no banner, no wildcard tags, a random deal. Pins stay.

**Platform:** the same on both.
**Tablet/iPad:** banner and sheet are centred; the banner covers no card.
**Covered by:** `InterestSheetTest`, `InterestScoreTest`, `InterestRepositoryTest`, `DealerTest`, `InterestSheetScreenshotTest`. Flow: `.maestro/r7-interests.yaml`.
**Still by hand:** checking that most dealt cards match the learned position or team, and on tablet that the banner and sheet are centred without covering any card.

### R8. Download a pack and play its deck

**Data:** network once, then offline.

1. Clean install, online. Wait for the content update. Android: WorkManager runs it soon after the first start. iOS: the sports picker's Start runs it on a clean install; later updates wait for a background refresh that the system schedules (see Notes).
2. Overflow > "Choose deck" > World Cup 2026 > one team > "Deal".
3. Restart offline.
4. Choose "Featured" again.

**Expected**
- "Choose deck" appears only once an extra pack is installed.
- The deck deals that team only; unreviewed athletes carry the "Unreviewed" tag. A note beside the deck names the deck.
- The choice and the cards survive an offline restart. An athlete in both packs appears once, as the reviewed card.
- A failed or partial download leaves the previous content working.

**Platform:** the first download differs, see step 1.
**Tablet/iPad:** the deck sheet is centred in both orientations.
**Covered by:** `ContentUpdaterTest`, `ExtraPacksTest`, `LeaguePacksTest`, `DecksTest`, `DeckSheetTest`, `TableDeckViewModelTest`, `DeckScreenshotTest`. Flow: `.maestro/r8-download-pack.yaml`. No test runs the scheduled update itself.
**Still by hand:** failed or partial download leaving previous content working, duplicate athlete deduplication across packs, and iOS background-refresh first download.

### R9. Pinned-card alerts and notification actions

**Data:** network. A real change on Wikidata can't be forced, so the posting step relies on the tests below unless a test build or an injected snapshot is used.

1. Hold a card, turn on "Tell me when the stats change", answer the permission prompt, and pin.
2. Repeat with a clean install and deny the permission.
3. Turn notifications off in system settings and tap the pin button (it saves "alerts off" and a snackbar offers "Settings").
4. When an alert arrives: tap it; on another, use "Unpin". Try both with the app closed.

**Expected**
- Allowed: the pin saves with alerts on. The first check only records a baseline and posts nothing.
- Denied: the card is still pinned with alerts off, and the sheet or a message says why.
- Blocked in settings: the sheet says so and "Open notification settings" works.
- Tapping an alert opens the app with that card lifted. "Open card" does the same; "Unpin" removes the pin and does not open the app.

**Platform:** Android asks for the permission on API 33 and later only, and has a "Pinned cards" channel. iOS asks the first time, and the system chooses when the background check runs. No alert sounds from 22:00 to 08:00 (R18).
**Tablet/iPad:** nothing extra.
**Covered by:** `PinHostTest`, `PinnedStatsWorkerTest`, `PinnedStatsScheduleTest`, `StatsDiffTest`, `MainActivityTest`, `NavHostTest` (linked card). Flow: `.maestro/r9-pin-permission-denied.yaml` (the permission-denied path; allow is covered by R5). Nothing covers the iOS notification code.
**Still by hand:** turning notifications off in system settings ("Settings" snackbar / "Open notification settings"), a real Wikidata change alert (covered on Android debug builds by R18 `scripts/r18-stats-alert.sh`), tapping the alert or "Unpin" from the shade with the app closed, 22:00-08:00 quiet hours, and iOS notifications.

### R10. Rotation, window size and tablet layout

**Data:** bundled only.

1. On the table, rotate. Repeat with a card lifted on a year face, with search open and with the "Unpinned" snackbar showing.
2. Background the app and return.
3. iPad: run in Split View or Stage Manager and resize. Android: use split screen.

**Expected**
- The same deal, card, year, search term and sheet survive. Nothing is cut off or off screen.
- After a resize the cards stay on the table; a new card count applies from the next deal.

**Platform:** iPad supports all four orientations; iPhone has no upside-down.
**Tablet/iPad:** this journey matters most here. Also run it on a phone in landscape.
**Covered by:** `TabletScreenshotTest`, `TableScreenshotTest` (tablet cases), `TableGeometryTest`, `TableSpotTest`. Flow: `.maestro/r10-rotation-and-background.yaml`. No test resizes a running app.
**Still by hand:** rotating with the "Unpinned" snackbar showing, Android split screen and iPad Split View / Stage Manager resizing (and verifying the new card count applies on the next deal), and checking by eye that nothing is cut off or off screen.

### R11. Accessibility and appearance

**Data:** bundled only.

1. Set the largest font size. Check table, lifted card, search and sheets.
2. With TalkBack or VoiceOver: deal again, pick up a card, change year, close, pin.
3. Turn on reduce motion (iOS) or remove animations (Android) and repeat R2.
4. Switch the system between light and dark.

**Expected**
- Android: text stays readable and controls reachable. iOS: table cards do not scale with Dynamic Type, by design; check that sheets and search stay usable.
- Every control has a spoken name and a 48 dp (iOS: 44 pt or more) target; the table behind a lifted card or sheet is not read. Pinning is available as an action.
- Reduced motion fades the card instead of flying it.
- The theme follows the system. There is no in-app theme setting.

**Platform:** screen reader behaviour must be checked on iOS by hand; the semantics tests are Android only.
**Tablet/iPad:** nothing extra.
**Covered by:** `CardOverlayA11yScreenshotTest`, `TableA11yScreenshotTest`, `SearchA11yScreenshotTest`, `SheetsA11yScreenshotTest`, `LargeTextScreenshotTest`, `ContrastTest`, `MotionTest`. No Maestro flow (system-level accessibility and theme settings).
**Still by hand:** all four steps on a device (largest font size, TalkBack / VoiceOver navigation, reduce motion / remove animations, and light / dark theme switching).

### R12. Upgrade keeps the user's data

**Data:** the previous release build, then the new build installed over it.

1. On the old build: pin two cards, move one, teach some interests, hide the banner, choose a deck.
2. Install the new build over it (do not uninstall) and open it.

**Expected**
- No crash. Pins, positions, interests, the banner choice and the deck are as before.
- "Positions" means a moved pin's spot as a share of the table, and for a pin never moved its grid place, not screen pixels. While the "Dealt for you" banner shows, the table is shorter, so the cards lie lower and closer; hiding it puts a moved pin back. Each deal also jitters and tilts a never-moved pin within its place. A plain restart does the same, so compare with the banner hidden.
- A newer bundled pack replaces an older downloaded one; a newer downloaded one is kept.

**Platform:** Android: `adb install -r`. iOS: `xcrun simctl install` over the existing app, or a TestFlight update.
**Tablet/iPad:** nothing extra.
**Covered by:** `MigrationTest` (database 1 to 3), `SettingsRepositoryTest`, `ContentRepositoryTest`. No Maestro flow (a store or `adb install -r` / `xcrun simctl install` upgrade over an earlier build cannot be run from a single-APK flow).
**Still by hand:** all steps on a device or simulator using the previous release build followed by the new build.

### R13. Sports picker and Settings (full)

**Data:** network (the star packs).

1. Clean install. The picker shows six tiles, all on. Switch cricket off ("Start with 5 sports"), tap Start.
2. Wait for the other star packs: chips appear for them. Deal several times.
3. Restart. Open the overflow menu > "Sports" (Settings). Switch cricket on, go back.

**Expected**
- Cricket has no chip and no card, in any deal. The picker does not come back after a restart.
- After switching it on, its pack downloads, a Cricket chip appears, and that chip deals cricket cards.

**Platform:** the same on both. **Tablet/iPad:** the tiles fit the window; the picker scrolls on a small window.
**Covered by:** `SportsViewModelTest`, `SettingsRepositoryTest`, `SportPickerScreenshotTest`. Flow: `.maestro/r13-sports-picker.yaml`.

### R14. Sport filter (full)

**Data:** network (the star packs).

1. Clean install, accept all sports, wait for the five packs.
2. Tap each chip in turn: Soccer, Cricket, Basketball, Tennis, Baseball, Football. Tap All.
3. Choose Tennis, restart, deal again.
4. Search `ar`. Tap each chip of the search.
5. Overflow > "Choose deck".

**Expected**
- Each chip deals only that sport's cards. The choice survives a restart and a new deal.
- Search shows the same chips and filters the results by sport.
- The deck list has a group per sport; the Cricket group opens to "Cricket stars", which deals cricket only.

**Platform:** on a phone the chip row scrolls sideways; the flow scrolls it. **Tablet/iPad:** all chips show.
**Covered by:** `TableViewModelTest`, `SearchViewModelTest`, `DeckSheetTest`, `DecksTest`. Flow: `.maestro/r14-sport-filter.yaml`.

### R15. One card per sport (full)

**Data:** network (packs and live search).

1. Search and open: Lionel Messi (soccer), Virat Kohli (cricket), LeBron James (basketball), Novak Djokovic (tennis), Aaron Judge (baseball), Patrick Mahomes (American football).
2. On each: the sport badge, two large numbers' labels, the career rail, a year, "Back to today", close.

**Expected** (labels per `docs/MULTI_SPORT.md` 3.2; the values change daily and are not checked)
- Soccer "Goals in..." and "Appearances in..."; cricket Runs, Matches; basketball Points per game, Rebounds; tennis Grand Slam titles, Singles titles; baseball Home runs, RBI; football Passing yards, Passing touchdowns.
- The badge names the sport.

**Platform:** the same on both. **Tablet/iPad:** the keyboard goes away by itself when a card is lifted from search; the flow fails if it stays over the numbers.
**Covered by:** `BigCardScreenshotTest`, `SportCardStatsTest`. Flow: `.maestro/r15-one-card-per-sport.yaml`.

### R16. Settings: Sounds and Vibration (full)

**Data:** bundled only.

1. Overflow > "Sports" (Settings). Scroll to "Feel".
2. Both switches are on. Switch Sounds off, restart, look again. Switch Sounds on and Vibration off, restart, look again.

**Expected**
- Both on by default; each keeps its own setting through a restart.

**Platform:** the flow reads the switch state (`checked`); not tried on iOS. Whether a sound plays or the phone vibrates is by hand.
**Tablet/iPad:** nothing extra.
**Covered by:** `SettingsRepositoryTest`, `SportsViewModelTest`. Flow: `.maestro/r16-settings.yaml`.

### R17. Moved pins make room for new cards (smoke)

**Data:** bundled only (soccer only).

1. Note how many cards a deal has. Pin four of them (the permission is asked once).
2. Drag all four into the bottom left corner, on top of each other.
3. Deal again. Tap the top card of the pile, then close it.
4. Search a player who is not on the table, open the card and close it. Do it for a second player.
5. Restart the app and deal again.
6. Unpin the top card of the pile and close it. Tap it again, also after opening search and coming back.
7. Deal again.
8. (Android) Rotate with moved pins and rotate back.

**Expected**
- After the pins are moved a deal has more cards than before, so more unpinned ones than the old limit less the pins.
- No new card buries a moved pin: at least half of what shows of it from under other pins stays in view.
- The top pinned card is still in the corner and opens. After the restart the pins are there and the deal still has more cards.
- Each searched card lands on the table, the same size as the others, and the app does not crash (task 2783).
- The unpinned card stays where it lies until the next deal, then it is gone from the corner.
- Rotating loses no card and deals none.

**Platform:** the same on both. The flow hides the "Dealt for you" banner first: with it the table holds fewer cards (16 instead of 20 on the API 35 phone), which would blur the count.
**Tablet/iPad:** nothing extra.
**Covered by:** `TableMovedPinsViewModelTest`, `TableMovedPinsScreenTest`, `TableMovedPinsRotationTest`, `TableMovedPinsScreenshotTest`, `TablePlacesTest`, `TablePinsInSightTest`, `TablePutDownScreenTest`, `TablePutDownCoveredPinTest`, `TableRandomActionsTest`, `FreePlacesTest`, `PinsInSightTest`. Flow: `.maestro/r17-moved-pins.yaml`; Android rotation: `scripts/moved-pins-rotate.sh`, run after the flow. It compares by card: a card that was wholly covered before may show afterwards, and one that showed under 15 % may be covered (reported). `--compare BEFORE.xml AFTER.xml` checks two saved dumps.

### R18. Near-real-time alerts for soccer pack players (full)

**Data:** a test `stats.json` built from the bundled soccer pack; offline. Debug build only (see below).

Android, on one booted emulator or device with the debug APK installed:

```
scripts/r18-stats-alert.sh
```

It runs these steps, which can also be done by hand:

1. Airplane mode on. `maestro test .maestro/r18/pin.yaml`: clean install state, soccer only, hold a table card, allow notifications.
2. `adb shell dumpsys jobscheduler` lists a job of the app.
3. `python3 scripts/r18_stats_file.py 1 stats.cache` (the pack's numbers as a newer file), then put it in place with the app stopped:
   `adb shell am force-stop com.code7.fandeck; adb push stats.cache /data/local/tmp/fandeck-stats; adb shell run-as com.code7.fandeck mkdir -p files/content; adb shell run-as com.code7.fandeck cp /data/local/tmp/fandeck-stats files/content/stats.cache`
4. Open the app and wait 15 s: it saves the pin's numbers and says nothing.
5. The same with step `2` of the builder (one more goal and appearance for every player), then `maestro test .maestro/r18/alert.yaml`.

**Expected**
- The pinned card's badge says "+1 goals".
- Between 08:00 and 22:00 on the device the notification "<name> has new numbers" is in the shade. By night there is none; it comes at 08:00 (Android may delay it a little while the phone sleeps).
- One notification per player, also when more changed in one night.

**Release builds** hold no test code and have no way in: step 3 needs `adb shell run-as`, which Android refuses for an app that is not debuggable. The script stops at once on a release build.

**By hand, when the change touches it:** with a phone left in the night, the 08:00 notification; a time zone change in the night; unpinning in the night (no alert).
**Platform:** iOS has no flow: a test file cannot be put into an installed app from Maestro, and iOS chooses when the background refresh runs, so an alert can take a day. On a device with a real change, check the notification after a background refresh, the 08:00 one, and that it goes when the card is unpinned in the night.
**Tablet/iPad:** nothing extra.
**Covered by:** `StatsCheckWorkerTest`, `StatsCheckScheduleTest`, `PinAlertsTest`, `StatsChangeMergeTest`, `MigrationTest`. Nothing covers the iOS code. Flows: `.maestro/r18/`.

### R19. Foldables: fold and unfold under the running app (full)

**Data:** bundled soccer only (the script switches the other five sports off and turns airplane mode on).

Android, on a foldable AVD with `hw.sensor.hinge=yes` (a book-style one, for example Pixel 9 Pro Fold), with `python3`:

```
scripts/fold-walk.sh <avd> [output folder]
```

It builds the debug APK (or takes `APK=`), starts the emulator without a window, passes the first-start sport picker, and stops the emulator at the end. A fold is `adb emu sensor set hinge-angle0 <0|90|180>`, read back from `cmd device_state`, the display that is on and `wm size`. `STEPS="2 4"` runs only those steps. It exits non-zero if any check fails. Run it under an emulator lease; a full run takes about 10 minutes.

Steps 1 to 3 use the AVD's own cover and also a flip phone's cover (`wm size 948x1048`, `wm density 320`: 474x524 dp).

1. **Table:** inner, cover, inner: the same cards on each, none cut off by the screen edge or less than a quarter showing; back on the inner screen every card is where it was.
2. **Open card with a year selected:** the same card and year after folding and after unfolding.
3. **Moved pins:** four cards pinned by a hold and dragged by hand, folded in the same deal: every card on the cover, at least a quarter of each showing, the four still pinned; back on the inner screen every card is exactly where it was, with no shift.
4. **Search** (flip cover only): a typed term and the keyboard open; the term and the first result are whole above the keyboard, after folding and unfolding, twice; a result opens on the cover and on the inner screen.
5. **Half-folded** (90 degrees), from open and from shut: the same cards in the same places, the deck, search and menu there, a card opens.
6. **Five quick fold and unfold changes:** the same process, the same cards in the same places (no new deal).

No crash of the app in the whole walk.

The launcher's taskbar draws the inner screen's navigation bar, and after unfolding from the flip phone's cover it sometimes keeps the cover's lower bar (24 dp for 32 dp). The app then lays the table out for a taller window, rightly. The script waits after taking the override off, checks the bar before each dump of the inner screen, and restarts the launcher (printed) if it is stale (task 2943).

iPhone Duo: `scripts/ios-duo-screenshots.sh` (runs on pushes to main) takes table, open card and search, closed, open and closed again, and fails on a crash or a display that stays black. The pictures are judged by eye.

**Expected:** all of the above. Not checked by the script: the pick-up sound, touches near the cover cameras, a real device, TalkBack.

**Tablet/iPad:** nothing extra.

**Covered by:** `TableSmallWindowTest`, `TableFoldPinsTest` (moved pins on a tall cover) and the foldable screenshot tests (JVM), `scripts/fold-walk.sh` (Android). No Maestro flow covers foldables.

## Smoke checklist

| Id | Journey | Automated on every build today | Still by hand |
|---|---|---|---|
| R1 | First launch, offline | Android: table appears (not forced offline). iOS: table screenshot | Offline, card count, layout |
| R2 | Pick up, career, put back | JVM tests. iOS: lifted card screenshot | Taps on a device |
| R3 | Search and open | JVM tests. iOS: search screenshot | Taps on a device |
| R4 | Offline search and cards | JVM tests | All on a device |
| R5 | Pin (three states), keep, unpin | JVM tests | Maestro on Android; iOS by the reviewer |
| R6-R10 | Deal/move, interests, pack download, permission denied, rotation/background | JVM tests | Full run, Maestro (`full` tag; R8 needs network) + manual checks noted per journey |
| R11-R12 | Accessibility/appearance, store/build upgrade | JVM tests (a11y, screenshots, migrations) | All by hand on device/simulator |
| R17 | Moved pins | JVM tests | Maestro on Android, plus the rotation script; iOS by the reviewer |
| R13-R16 | Picker, filter, one card per sport, Settings | JVM tests | Full run, Maestro (`full` tag, network) |
| R18 | Near-real-time alerts | JVM tests | Full run, `scripts/r18-stats-alert.sh` on Android; iOS by the reviewer |
| R19 | Foldables | JVM tests (small window) | Full run, `scripts/fold-walk.sh` on a foldable AVD; iOS Duo by the reviewer, from the pictures |

Any crash in a smoke journey blocks the build.

The JVM tests and screenshot check run in CI (`ci.yml`) with:

```
./gradlew testDebugUnitTest :shared:testAndroidHostTest verifyRoborazziDebug
```

## Notes and gaps

- **iOS first pack download (R8).** On a new install the sports picker's Start downloads the packs on both platforms (`SportsViewModel.confirmPicked`); R8 found World Cup 2026 right after it on an iPhone and an iPad simulator. Later updates differ: Android schedules them at start, iOS only submits a background refresh with an earliest start a day later.
- **League and Champions League packs** (`docs/LEAGUE_PACKS.md`) are supported by the app but are not in the published index yet. When they are, add them to R8.
- **Not in the app, so no journey:** videos, social links, share (hidden by a flag), a favourites screen, a settings screen. PLAN.md still lists some of them.
- **The Maestro flows are not part of CI yet.** They are run by hand (see above); CI's only device test checks that the table appears.
- **New cards can cover up to half of a moved pin's showing part** (task 2565; a pin with less than a quarter showing from under its own pile is not protected). More can still happen on the first deal that brings the "Dealt for you" banner or the sport chips onto the table, on the first deal after the window or text size changed and the app restarted, when a card is put down from the overlay onto a full table, and after the table is rotated or resized until the next deal. Drag the covering card away to reach the pin.
- **The deck and the screen reader** (task 2558): Compose leaves out of the accessibility tree what another node covers, so nothing with semantics may lie over `table-deck`. The full-table card list once did: TalkBack could not reach the deck on API 26 or, with three-button navigation, on API 35, and R1, R5 and R17 failed on API 26. `TableScreenTest` checks it.
