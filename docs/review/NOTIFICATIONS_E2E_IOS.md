# Fan Deck notifications end to end on iOS (simulator)

- App commit: `ffe8a67` (origin/main at the time, branch `task-925-ios-notifications`), Debug build, built on the Mac with the Gradle Kotlin framework.
- Xcode 27.3 (27C47). Simulator: throwaway `fd925`, iPhone 18 Pro, iOS 27.3 (24C64). Date: 2026-12-17.
- Tester: task 1625 (tracked row #925). The Android half is a separate run (`NOTIFICATIONS_E2E_ANDROID.md`).

**What triggers an alert on iOS today.** There is no server push (no APNs). Fan Deck posts a LOCAL notification from `PinnedStatsCheck`
(shared with Android), and on iOS that check only runs inside the BGAppRefreshTask `com.code7.fandeck.refresh`
(`IosBackgroundRefresh.run`: content update, then the check). The task is requested at every app start
(`IosApp.startBackgroundWork` -> `scheduleIfNeeded`, `earliestBeginDate` = now + 24 h; iOS picks the real time).
A pin with alerts on gets a notification only when its snapshot exists and differs from live Wikidata data; its first check only saves the snapshot.
The baseline lives in `favorites.snapshot` (Room, `fandeck.db`). The permission is asked when the pin sheet's alert switch is turned on while the status is notDetermined (`PinAlerts.ios.kt`).
Tap / "Open card" set `IosApp.pendingLink` (a `CardLink`: athlete id and sport; card opens); "Unpin" unpins; only ids matching `Q[0-9]+` and known sports are used (`IosNotifications.kt`).

## Results

Labels: **app** = posted by Fan Deck's own code; **simctl push** = `xcrun simctl push` with a payload shaped like what `IosPinNotifier` posts
(exercises the app's delegate and category, not its own posting code). Test pin: Andrés Iniesta `Q43729`, alerts on.
Payload used: title `Andrés Iniesta has new numbers` (`pins_title_numbers`), body `FC Barcelona: 33 appearances (+3)` (hand-written one change line), `category`/`thread-id` `pinned_cards`, `athlete_id` `Q43729`.

| # | check | how | result | evidence |
|---|-------|-----|--------|----------|
| 1 | Permission prompt shown | long-press a card, turn the pin sheet's alert switch on (Maestro `pin-alerts-switch`) | PASS | "FanDeck" Would Like to Send You Notifications, Don't Allow / Allow: `01-permission-prompt.png`. App log: `Requested authorization [didGrant ...]` |
| 2 | Don't Allow path | tap Don't Allow | PASS | switch stays off, sheet shows "Notifications are off for FanDeck in system settings, so alerts can't be sent.": `02-dont-allow-blocked.png` |
| 3 | Allow path | `simctl uninstall` + install (answer reset), switch on, Allow, Pin to table | PASS | switch on after Allow: `04-allow-switch-on.png`. DB after pinning: `Q43729\|Andrés Iniesta\|notify=1\|snapshot=NULL` |
| 4 | Blocked notice + settings link | after Don't Allow: tap the switch (blocked), tap "Open notification settings" | PASS | link opens the Settings app: `03-settings-opened.png` (on the simulator it lands on the top level of Settings, not the app's own page; not checked on a device) |
| 5 | BG refresh registered and scheduled | app log at each launch | NOT TESTED | the app calls `submitTaskRequest` at every launch (`BackgroundTasks: submitTaskRequest: <BGAppRefreshTaskRequest: com.code7.fandeck.refresh, earliestBeginDate: ...+24 h>`), but the simulator does not keep it: `_simulateLaunchForTaskWithIdentifier` answers `No task request with identifier com.code7.fandeck.refresh has been scheduled`. The code passes `error = null`, so the failure is invisible in the app. Handler registration could not be observed |
| 6 | BG refresh run on the simulator | lldb attach (worked despite Developer mode being disabled) + `[[BGTaskScheduler sharedScheduler] _simulateLaunchForTaskWithIdentifier:...]` + `process continue` (`lldb-bgtask.cmds`) | NOT TESTED | as in 5: the simulated launch is refused, the task never ran. Extra attempts to submit a request from lldb crashed the expression (`EXC_BAD_ACCESS`), stopped there (step budget). Needs a device |
| 7 | First run saves the baseline only | needs row 6 | NOT TESTED | needs a device. What is observable: right after pinning with alerts on, `snapshot` is NULL (no baseline), see row 17 |
| 8 | Alert posted by the app on a change (title/text, badge) | needs row 6 | NOT TESTED | needs a device. Title and line texts come from `IosPinNotifier`, not exercised here |
| 9 | Delivery, app open | **simctl push** while Fan Deck is in the foreground | PASS | banner shown (`willPresent`), `05-foreground-banner.png` |
| 10 | Delivery, app in background | **simctl push** after Home | PASS | banner `06-background-banner.png`; entry in the notification list `07-notification-center.png` (swipe down from the top-left; 6 stacked entries because each simctl push has its own request id, the app uses the athlete id so it keeps one per athlete) |
| 11 | Delivery, app killed | `simctl terminate`, then **simctl push** | PASS | banner `09-killed-banner.png` |
| 12 | Tap -> right card (warm) | app alive in background, **simctl push**, tap the banner (throwaway XCUITest on SpringBoard) | PASS | `08-warm-tap-card.png` opens on ANDRÉS INIESTA; app state foreground, XCUI tree has "Photo of Andrés Iniesta" |
| 13 | Tap -> right card (cold) | app terminated, **simctl push**, tap the banner | PASS | `10-cold-tap-card.png` (card of Andrés Iniesta; the app was launched by the tap) |
| 14 | "Open card" action | long-press the banner or the list entry, tap Open card | NOT TESTED | the actions never showed in the automation: long-press/drag on the banner hit the home screen (the banner had gone: XCUITest was too slow), and in the notification list the long look shows only a system "Open" label that SpringBoard's XCUI tree gave no "Open card" button for. 4 variants tried. Needs a device (or a manual tap). Same code path as the default tap (`respond`, `ACTION_OPEN`) |
| 15 | "Unpin" action | same | NOT TESTED | same reason; pin and DB row untouched (`Q43729`, notify=1 at the end) |
| 16 | Invalid id ignored | **simctl push** with `"athlete_id":"abc"`, tap the banner | PASS | app comes to the foreground on the table, no card overlay (`11-invalid-id-no-card.png`; the XCUI tree has no card elements). Same payload with a valid id opens the card |
| 17 | iOS-vs-Android trigger gap | code + DB | PASS after task 1639 | see below |

Counts of the run: PASS 10, FAIL 1 (row 17, fixed and re-run on 2026-12-23, see below), NOT TESTED 6 (rows 5, 6, 7, 8, 14, 15).

## FAIL

**Row 17: no baseline, so no alert, until the second BG refresh.**
Step: pin Andrés Iniesta with alerts on. Evidence: `favorites.snapshot` stays NULL (length 0) after pinning and for the rest of the session; the app launched several times and ran no check.
Android takes the baseline with a one-off job right after the pin gets alerts (`PinnedStatsSchedule.enqueueBaseline`, `BASELINE_WORK_NAME`), so its first alert can come within a day.
iOS runs `PinnedStatsCheck` only in the BG task (`IosBackgroundRefresh.run`): the first run (24 h+ away, at the system's discretion) only saves the snapshot (`PinnedStatsCheck.check`: `old == null` -> `setSnapshot`), the first possible alert is the second run, 2 or more days after pinning, and only if a change falls in that window.
Suspected code path for the follow-up row: `IosApp.startBackgroundWork` / `IosBackgroundRefresh` (no foreground or at-pin check); fix idea: run `PinnedStatsCheck` once when a pin gets alerts or when the app starts and a notify pin has no snapshot.
Also worth a follow-up: `IosBackgroundRefresh.scheduleNext` ignores the `submitTaskRequest` error (`error = null`), so a refused request is silent.

**Fix (task 1639), checked on the iPhone 18 Pro simulator (iOS 27.2) on 2026-12-23.** The text above describes the tested commit.
While the app runs, `PinnedBaseline` (started by `IosApp.startBackgroundWork`) now runs `PinnedStatsCheck` when a pin with alerts on, of a
followed sport, has no snapshot and the device is online: 3 tries 30 s apart, then again on reconnect or for another such pin.
The background refresh and the baseline share `IosPinnedStats.check`, one at a time. `scheduleNext` now logs a refused request with NSLog.
Checked: pinned Messi (`Q615`) with alerts on and allowed notifications; `favorites.snapshot` was filled (11,009 characters) by the time the flow ended, without a BG refresh.
Then his saved Argentina goals were set one lower and a second player was pinned with the app open: the baseline check posted the app's own alert
for Messi (request id `Q615`, `willPresent` in the log), which also covers row 8's posting code. The BG refresh itself still needs a device (rows 5-7).

## Needs a device (TestFlight build on a real iPhone)

- BG refresh timing: whether iOS ever launches `com.code7.fandeck.refresh`, how often, and with what delay after the 24 h `earliestBeginDate` (rows 5-8).
- The app's own posted alert: title/text from `IosPinNotifier`, the card's badge, one alert per athlete replacing the previous (request id = athlete id), the first run saving the baseline only.
- Real delivery (lock screen, sound, Focus modes), the "Open card" and "Unpin" long-press actions on a banner or lock-screen entry, and where "Open notification settings" lands on a device.

## How the taps were done

Maestro sees the banner (`extendedWaitUntil` on its title works) but its text tap fails: the banner is gone by the second query, and a tap on the lock-screen list entry only expanded the stack.
So the taps were done with a throwaway XCUITest on SpringBoard (`BannerTapUITests.swift`, driven by `runtest.sh`; it lives only in the Mac copy of the project, added to a copied `project.yml`, never in `iosApp/` here). The test waits for a file written after the push, then taps the banner position.
One earlier run was discarded: its first version matched the home-screen "FanDeck" icon instead of the banner. `lldb-bgtask.cmds` is the lldb script of row 6.
