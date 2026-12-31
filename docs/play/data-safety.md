# Data safety audit and Play Console answers (task 912)

Audited from the code at origin/main 59e4344 (2026-12-11). Line numbers refer to that commit. Paths: `S/` = `shared/src/commonMain/kotlin/com/code7/fandeck/`.

## Headline

The app matches "no accounts, no analytics, no ads". Things that are worth knowing and that go beyond "nothing leaves the device":

1. **A typed search term leaves the device.** Live search sends it to `www.wikidata.org` (`S/data/wikidata/WikidataApi.kt:32`, called from `S/data/athlete/AthleteRepository.kt:68`). Search of the built-in set stays on device (`searchFeatured`).
2. **Pinned athletes with alerts on are looked up daily** on Wikidata by ID (`app/.../work/PinnedStatsWorker.kt`, `PinnedStatsSchedule.kt:66`), so Wikimedia can see which athlete IDs a given IP asks for.
3. **Every request carries a User-Agent** `FanDeck/<version> (https://github.com/agent7jacob-7177/fandeck-android)` (`S/data/wikidata/WikimediaClient.kt:20`). No device ID, no advertising ID, no per-install ID.
4. **Merged manifest has more permissions than the app manifest**, added by WorkManager: WAKE_LOCK, RECEIVE_BOOT_COMPLETED, FOREGROUND_SERVICE (see table).
5. **Unused network code**: YouTube feed and Bluesky feed clients exist and are instantiated lazily (`S/AppContainer.kt:130,132`) but nothing calls them (`grep` finds no other use). No request to `youtube.com` or `bsky.app` is made today. If a screen starts using them, this document and the privacy policy must change.
6. `android:allowBackup="true"` (`app/src/main/AndroidManifest.xml:10`): pins, interests and cache are eligible for Android's own device backup. That is the OS feature, not data sent to the developer.
7. **Attribution gap (not a privacy issue):** the app shows photo author and licence on the card (`S/ui/card/BigCard.kt:299-356`). I found no screen that shows Wikidata/Wikipedia attribution or an open-source licences page, and no UI use of the Wikipedia intro text (`grep` for `.intro` in `ui/` and `domain/` finds nothing). So Wikipedia text (CC BY-SA) is stored in packs but, as far as the code shows, not displayed. If it is ever displayed, add attribution. UNVERIFIED: confirm by running the app.

## 1. Network hosts

| Host | What is requested | What is sent | When | Code |
|---|---|---|---|---|
| `www.wikidata.org` | Athlete search; entity data; labels | Typed search term (limit 20); athlete QIDs; language `en`. | Live search (user types); opening an athlete not in a pack; daily pinned-alert check | `S/data/wikidata/WikidataApi.kt:32`, `S/data/athlete/AthleteRepository.kt:68,86` |
| `en.wikipedia.org` | Page summary REST | Article title of the athlete | Opening a live (non-pack) athlete | `S/data/wikidata/WikipediaApi.kt:23` |
| `commons.wikimedia.org` | Photo file metadata (author, licence) | File name | Opening a live athlete | `S/data/wikidata/CommonsApi.kt:22` |
| `upload.wikimedia.org`, `thumb.wikimedia.org` | Photo image files | Image URL from the pack/API | Showing a card photo; cached on disk | `S/data/image/PhotoImageLoader.kt` (hosts in `content/` and `app/src/main/assets/content/` JSON) |
| `agent7jacob-7177.github.io` | Content index and packs (`/fandeck-android/content/v1/`) | Nothing but the request itself (no query) | Once a day when online (`ContentUpdateWorker`, `PeriodicWorkRequestBuilder` at `app/.../work/ContentUpdateWorker.kt:47`) | `S/data/content/ContentUpdater.kt:35` |
| `www.youtube.com` | Channel feed | Channel ID | **Never called** | `S/data/feed/YouTubeFeed.kt:199` |
| `public.api.bsky.app` | Author feed | Handle | **Never called** | `S/data/feed/BlueskyFeed.kt:80` |

All URLs are `https://`. No cleartext hosts in main code. Implicitly every host also sees the phone's IP address and the User-Agent above.

Links opened in the system browser, only when the user taps them: the photo's Commons file page and the licence text (e.g. creativecommons.org) (`S/ui/card/BigCard.kt:333,353,365`). No WebView in the code (`grep`), so no in-app browsing. No share intent (`SHARE_ENABLED = false`, `S/ui/card/CardOverlayViewModel.kt:179`).

## 2. Permissions (merged release manifest, `:app:processReleaseMainManifest`)

| Permission | Source | Why |
|---|---|---|
| INTERNET | app manifest:4 | Live search, photos, daily content updates |
| ACCESS_NETWORK_STATE | app manifest:5, shared manifest | Shows the "Offline" state (`S/data/net/Online.kt`) and WorkManager network constraint |
| POST_NOTIFICATIONS | app manifest:6 | Pinned-card alerts; requested at runtime only when the user steps a pin to "alerts on" (`S/ui/pin/PinStepper.kt`, asked by `PinHost`) |
| WAKE_LOCK | WorkManager (library) | Keeps the device awake while a background job runs |
| RECEIVE_BOOT_COMPLETED | WorkManager (library) | Reschedules the daily jobs after reboot |
| FOREGROUND_SERVICE | WorkManager (library) | Declared by `SystemForegroundService`; no `foregroundServiceType` in the merged manifest, and the app code starts no foreground service. UNVERIFIED: Play may ask about it; check in Console pre-launch report |
| com.code7.fandeck.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION | AndroidX core (internal, signature) | Internal to the app |

No location, contacts, camera, microphone, storage, advertising ID, or phone-state permission.

## 3. What is stored on the device

| Store | Contents | Code |
|---|---|---|
| Room DB `favorites` | Pinned athletes: id, name, sport, time added, alerts on/off, last stats snapshot, table slot, badge | `S/data/user/FanDeckDatabase.kt:19` |
| Room DB `athlete_cache` | JSON of athletes fetched live, with fetch time (fresh for 7 days) | `FanDeckDatabase.kt:126`, `AthleteRepository.kt` |
| Room DB `interests` | Learned weights per sport, team, country, position from opened/pinned cards ("Nothing leaves the phone", string `interest_sheet_subtitle`) | `S/data/user/InterestDao.kt:31` |
| DataStore preferences | Theme mode, deck choice, "Dealt for you" hidden flag, set of already-seen card IDs | `S/data/settings/SettingsRepository.kt:33-36` |
| Content packs | Downloaded index/packs (installed copy) and the 60-athlete bundled pack | `S/data/content/ContentRepository.kt`, `app/src/main/assets/content/` |
| Photo disk cache | Up to 64 MB of photo thumbnails in `cache/photo_cache` | `S/data/image/PhotoImageLoader.kt:29` |

None of it is sent to the developer. The only user-derived data that leaves the device is in section 1 (search text, athlete IDs, IP address).

## 4. Accounts, analytics, ads, SDKs

- Accounts or sign-in: none (no code, no strings).
- Analytics or crash reporting (Firebase, Crashlytics, Sentry, etc.): none in `app/build.gradle.kts`, `shared/build.gradle.kts`, or source (`grep`).
- Ads or ad SDKs: none. Google Play services: none.
- Third-party libraries (all local code, no data collection): Ktor/OkHttp (HTTP), Coil (images), Room, DataStore, WorkManager, Compose.
- Purchases/subscriptions: none.

## 5. Third-party content, licences, IP

| Item | Licence | Where |
|---|---|---|
| Athlete facts (Wikidata) | CC0 | `README.md`, `docs/DATA_FORMAT.md` |
| Wikipedia intro text, stored in packs | CC BY-SA 4.0 (`licence` field per pack) | `content/v1/soccer/wc2026.json`, `app/src/main/assets/content/soccer/pack.json`. Not displayed per code (see headline 7) |
| Photos from Wikimedia Commons | Per file. Rule: only public domain, CC0, CC BY, CC BY-SA kept, else no photo (`docs/DATA_FORMAT.md:200`). Bundled pack: CC BY-SA 4.0 x33, CC BY 4.0 x8, CC BY 2.0 x7, public domain x6, CC BY-SA 2.0 x3, CC BY-SA 3.0 x3. World Cup pack: 1083 of 1248 have a photo, mostly CC BY-SA 4.0 | Card shows author + licence + links |
| Code | MIT (`LICENSE`) | |
| `content/` directory | No separate licence file. Packs declare CC BY-SA 4.0. UNVERIFIED: no explicit licence statement for `content/` as a whole; derived from CC0 + CC BY-SA sources | |
| Lato font | SIL OFL (`docs/licenses/OFL-Lato.txt`) | In-app and feature graphic |

**Trademark / impersonation / IP risk (flag for Jacob):**
- The app shows real people's names and photos and club/national-team names as plain text (e.g. "Carolina Courage", `teams[].team_name`). It draws no team or league logos (`docs/PLAN.md:99,140`). Some Commons photos may show kit badges (`docs/PLAN.md:140`).
- The deck/pack title "World Cup 2026" appears in the app (`content/v1/index.json`, extra pack title) and league pack work names the Premier League, La Liga, Bundesliga, MLS, UEFA Champions League (`docs/LEAGUE_PACKS.md`). These are third-party trademarks. Using them in the app title, icon, or listing could trigger Play's Impersonation or IP policy. The listing therefore avoids them and carries a non-affiliation disclaimer. Names of people are used to identify them only; right-of-publicity exposure for living athletes is noted in `docs/PLAN.md:99` ("I am not a lawyer"). UNVERIFIED: no legal review.
- The icon is a generic card with a generic head-and-shoulders figure and a star; no crest or ball (`design/logo/README.md`).
- Do not use team crests, league names or official tournament imagery in screenshots.

## 6. Play Console Data safety form, question by question

Definitions fetched from https://support.google.com/googleplay/android-developer/answer/10787469 (summary returned by the fetch tool, wording not guaranteed verbatim; re-check the page before submitting):
- "Collect" means transmitting data from your app off a user's device.
- "Sharing" refers to transferring user data collected from your app to a third party.
- Not disclosed: data "only processed locally on the user's device and not sent off device".
- Not "sharing": transfer to a service provider processing on the developer's behalf; transfer "based on a specific user-initiated action" the user reasonably expects; fully anonymised data.
- Ephemeral processing (in memory only) need not be disclosed.
- The page does not exempt encryption in transit; it advises encrypting.

### Assessment of the third-party API calls
Section 1 traffic is a transfer off the device, so by the definition above it is **collection** for any user-derived data in it. The search term is user-typed text ("In-app search history"). The athlete IDs requested when the user opens a card or pins one with alerts are user interactions ("App interactions"). The IP address is carried by every request; Play's data types list has no IP-address entry, and IPs are normally handled by the receiving servers, not by the app. UNVERIFIED: whether Play reviewers expect IP to be declared; some developers declare "Device or other IDs"; the app itself reads no IDs.

Sharing: Wikimedia is a third party the developer does not control, not a service provider acting for the developer. The transfers are triggered by a specific user action (typing a search, opening a card) that the user expects to send a lookup. The recommended reading is that this meets the user-initiated exemption, so **Collected: yes; Shared: no**. The pinned-alert daily check is scheduled by the user's choice to turn alerts on but runs without a fresh tap, so this reading is weaker for it. UNVERIFIED: Google's exact reading; the conservative alternative is to tick "Shared" for those two types with purpose "App functionality". Jacob should pick one; the privacy policy is written to be true either way (it says Wikimedia receives the data).

### Form answers

| Question | Answer | Basis |
|---|---|---|
| Does your app collect or share any of the required user data types? | **Yes** | Search text and athlete IDs go to Wikimedia (section 1). Unchanged by the new website download. Because of the search text and athlete IDs sent to Wikidata |
| Is all of the user data collected by your app encrypted in transit? | **Yes** | All hosts are `https://`. New website download: https only |
| Which of the following methods of account creation does your app support? | **My app does not allow users to create an account** | No accounts |
| Do you provide a way for users to request that their data is deleted? | **No** (nothing is stored by the developer; local data is deleted by clearing app storage or uninstalling; the "Reset interests" button clears learned interests). UNVERIFIED: Play may expect a deletion route when data is "collected"; the policy gives an email contact for any request | No developer-held data |
| Location (approximate, precise) | Not collected | No location permission or code. New website download: The IP address is not used to work out a place |
| Personal info (name, email, user IDs, address, phone, race, political, sexual orientation, other) | Not collected | No accounts or forms |
| Financial info | Not collected | No payments |
| Health and fitness | Not collected | None |
| Messages (emails, SMS, other) | Not collected | None |
| Photos and videos | Not collected | App only downloads photos; it reads none from the device |
| Audio files | Not collected | None |
| Files and docs | Not collected | None |
| Calendar | Not collected | None |
| Contacts | Not collected | None |
| **App activity > In-app search history** | **Collected: Yes. Shared: No.** Processed ephemerally: No (Wikimedia may log it). Required or optional: **optional** (built-in set search sends nothing). Purposes: **App functionality** | Typed term to `www.wikidata.org`. New website download: Not part of the new request |
| **App activity > App interactions** | **Collected: Yes. Shared: No.** Optional (opening a built-in card or deciding not to pin sends nothing). Purposes: **App functionality** | Athlete IDs (pinned-alert check, live cards). New website download: The new request does not name an athlete. The daily awards check still sends pinned IDs to Wikidata |
| App activity > Other user-generated content, other actions | Not collected | None |
| Web browsing > Web browsing history | Not collected | No WebView; links open the system browser |
| App info and performance (crash logs, diagnostics, other) | Not collected | No crash/analytics SDK |
| Device or other IDs | Not collected | App reads no IDs (see IP note above). New website download: The request has none |
| Data used for advertising or marketing? | No | No ads |
| Data used for analytics, personalisation, fraud prevention? | None. Learned interests ("Dealt for you") are personalisation but stay on the device, so are not disclosed | |

New website download (one file with soccer player numbers): no answer changes. Google's rule: IP addresses are declared by how they are used, for example when they give a location (Play Console help, answer 10787469, read 2026-12-26). We do not use them.

Other declarations to make in the Console:
- Ads: **No ads**.
- Target audience: not designed for children (see `privacy-policy.md`). Choose 13+ or 18+ age groups; do not opt into Designed for Families.
- Government apps, financial features, health: No.
- Data safety "Security practices": data encrypted in transit; independent security review: no.
