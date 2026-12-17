# Fan Deck notifications, Android end to end (task 925, redo via task 1624)

- App commit: `ffe8a67` (origin/main). No app code changed; no debug hook was used.
- Emulator: AVD `tu_api35`, API 35, google_apis x86_64, 1080x2400, headless. Date: 2026-12-17 (device clock was moved forward for the daily-job tests and restored; final `adb shell date` equalled host time, `auto_time` = 1).
- What triggers a notification today: `PinnedStatsCheck.check` compares a pin's stored snapshot (`favorites.snapshot`) with Wikidata data fetched now. First check of a pin (snapshot null) only saves it (baseline). A non-empty `StatsDiff` posts one notification per athlete (`PinnedNotifier.post`, channel `pinned_cards`, tag = athlete id, id 1) and sets the card badge; the snapshot is then overwritten with live data.
- Runs: unique periodic `pinned-stats` (1 day, network CONNECTED, while any pin has alerts on) and one-off `pinned-stats-baseline` (APPEND_OR_REPLACE) when a pin with alerts on and no snapshot appears; one-off runs check every watched pin. Permission (API 33+) is asked when the alert switch in the pin sheet is turned on. Without the permission `post` returns early, the badge is still set.
- Tap / "Open card" start `MainActivity` with `ATHLETE_ID` (onCreate cold, onNewIntent warm); "Unpin" goes to `UnpinReceiver`.

How a real difference was made: `sqlite3` as root on `/data/data/com.code7.fandeck/databases/fandeck.db` (uid of db, -wal, -shm stayed `u0_a218`), e.g. Hakimi PSG `"appearances":133,"goals":19` -> `"goals":16` (stored 16, live 19, so "+3"); Alisson Liverpool `"appearances":261` -> `258`. Re-edited before every delivery test. Forcing: trigger (a) = pin a second athlete with alerts on (one-off baseline run checks all pins); trigger (b) = clock +25 h (`adb shell settings put global auto_time 0; adb shell date MMDDhhmmYYYY.ss`) then `adb shell cmd jobscheduler run -f -n androidx.work.systemjobscheduler com.code7.fandeck <id>` (id re-read each time; the forced run also runs the pending ContentUpdateWorker, which retries). Screenshots under `docs/review/notifications/android/`.

| # | check | how | result | evidence |
|---|---|---|---|---|
| 1 | permission prompt shown | fresh install, long-press card 0 (`swipe x y x y 1500`), tap `pin-alerts-switch` | PASS | `com.google.android.permissioncontroller` nodes, "Allow FanDeck to send you notifications?"; `notifications/android/03-permission-dialog.png`, `02-pin-sheet.png` |
| 2 | Don't allow path | tap "Don't allow", then `pin-confirm-button` | PASS | switch off, snackbar "Alerts stay off because FanDeck may not send notifications...", `04-denied-sheet.png`; db `Q26932598\|Achraf Hakimi\|0\|1` (notify 0, snapshot null); `granted=false` |
| 3 | Allow path | long-press again, switch on, tap `com.android.permissioncontroller:id/permission_allow_button`, confirm | PASS | `06-allow-switch-on.png`; db notify = 1; `dumpsys package`: `POST_NOTIFICATIONS: granted=true`; jobscheduler lists two WorkManager jobs |
| 4 | taken back -> blocked notice | `pm revoke ... POST_NOTIFICATIONS`, relaunch, long-press pinned card | PASS | text "FanDeck may no longer send notifications, so alerts are off until you allow them in system settings." + "Open notification settings"; `19-blocked-notice.png` (db notify stays 1) |
| 5 | taken back -> no notification, badge set | snapshot edited (Alisson apps 261->258), clock +25 h, forced job, permission still revoked | PASS | worker SUCCESS; 0 `pkg=com.code7.fandeck` notification records; db badge `+3 apps`; `20-revoked-badge.png`; then `pm grant` |
| 6 | channel present | `dumpsys notification --noredact` (`cmd notification list_channels` does not exist on API 35) | PASS | `NotificationChannel{mId='pinned_cards', mName=Pinned cards, mImportance=3 ...}`. Created lazily at first post (absent before) |
| 7 | daily job scheduled (constraints) | `dumpsys jobscheduler` after Allow | PASS | `Required constraints: TIMING_DELAY CONNECTIVITY`, network INTERNET+VALIDATED, `Minimum latency: +23h59m...` for the periodic job; the second job is the one-off baseline (minutes) |
| 8 | baseline run posts nothing | pin A (Hakimi) with alerts on, wait 15 s | PASS | snapshot null -> 1064 bytes, 0 notification records, badge empty |
| 9 | delivery foreground | A on screen, snapshot edited, trigger (a): pin Alisson with alerts on (baseline run checks A too) | PASS | record `id=1 tag=Q26932598 channel=pinned_cards`, title "Achraf Hakimi has new numbers", text "Paris Saint-Germain FC: 133 apps, 19 goals (+3)", actions "Open card", "Unpin"; badge "+3 goals" on card `08-foreground-before.png` (the notification appeared within seconds). Heads-up not screenshotted (verified through dumpsys) |
| 10 | delivery background | Home, edit, clock +25 h, force periodic job | PASS | logcat `Starting work for ...PinnedStatsWorker` / `SUCCESS`; `when=1797639231955` new record; `12-background-shade.png` (shows title, text, Open card, Unpin) |
| 11 | delivery killed (real daily job) | Home, `am kill`, `pidof` empty, edit, clock +25 h, force job | PASS | `pid=` empty before the run, new pid 7912 after; `when=1797729234532` newer than before; `13-killed-shade.png` |
| 12 | force-stop (informational) | `am force-stop`, count jobs | INFO | jobs 2 -> 0 after force-stop, back to 2 (periodic +23h59m, baseline +4h59m) after next launch; no check runs while force-stopped (Android behaviour) |
| 13 | title/text correct | compare with edit | PASS | "+3" matches goals 16->19 and apps 258->261; badge `+3 goals` / `+3 apps` |
| 14 | tap -> right card (warm) | Home (process alive), shade, tap text | PASS | `11-tap-warm.png`: ACHRAF HAKIMI card (notification autocancelled) |
| 15 | tap -> right card (cold) | `am kill`, `pidof` empty, shade, tap | PASS | `14-tap-cold.png` ACHRAF HAKIMI; new pid 8057. Also with two notifications: cold tap on Alisson -> `22-two-tap-alisson.png` |
| 16 | Open card action | kill app, tap "Open card" on the expanded notification | PASS | `15-shade-actions.png`, `16-open-card-action.png` ACHRAF HAKIMI card |
| 17 | Unpin action | tap "Unpin" in the shade | PASS | notification record gone (0 `tag=Q26932598`), db keeps only `Q18237361\|Alisson Becker`; `17-after-unpin.png` (card of A now shows the grey unpinned pin), `18-table-after-unpin.png` (only Alisson "pinned") |
| 18 | no change -> no notification | trigger again with no edit (+25 h, forced) | PASS | worker SUCCESS, record `when=1797909242991` unchanged, no new record |
| 19 | two athletes in one run | both snapshots edited, clock +25 h, forced | PASS | two records (tags Q18237361 and Q26932598), titles "Alisson Becker has new numbers" / "Achraf Hakimi has new numbers"; `21-two-notifications.png`, `21b-group-expanded.png`; tap Alisson (cold) -> `22-two-tap-alisson.png`, tap Hakimi (warm) -> `23-two-tap-achraf.png` |

Triggers used: (a) for row 9, (b) real daily job for rows 5, 10, 11, 18, 19 (and the Open card / Unpin runs).

## Notes and FAIL list

No FAIL. Observations for follow-up (not failures of the brief):

1. Two notifications of this app are auto-grouped by Android (`ranker_group`, collapsed "2" row). The first tap I made on the collapsed group did not open a card (the collapsed text rows expand the group); a card opened only after expanding the group and tapping the athlete's row. System behaviour, but there is no summary notification or group of the app's own (`PinnedNotifier.post`, no `setGroup`).
2. Permission revoked while `favorites.notify = 1` keeps notify 1 in the db; the sheet shows alerts off + blocked notice. Checks keep running and badges still set (row 5).
3. Opening a card clears its badge (db badge blank after a tap).
4. The first-attempt pitfall is real: stored snapshot must be BELOW live data (live Wikidata shows Hakimi PSG 19 goals, Alisson Liverpool 261 apps at test time).

## Needs a device

- Doze / App Standby / battery-saver timing of the real 24 h job on a Pixel (here the job was forced via `cmd jobscheduler run -f` and the clock moved; WorkManager's own flex window and OEM battery restrictions untested).
- Notification appearance (heads-up, lock screen, sound) and POST_NOTIFICATIONS on a manufacturer ROM; per-app "notifications off" in system settings (revoke via `pm revoke` was used; the settings toggle path itself was not driven).
- Swiping the app out of Recents was not exercised (`am kill` only).
