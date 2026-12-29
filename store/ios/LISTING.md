# App Store listing draft: FanDeck (iOS)

> **1.1.0 text (task 2079): approved by Jacob 2026-12-24.** Released 2026-12-26 (build 10) on Jacob's word (task 2356).

Status: **Approved by Jacob as drafted (task 1001, note N118, 2026-12-13), with the conservative App Privacy answer.** App Store version: **1.1.0**, released 2026-12-26; before it 1.0.0 and 1.0.1. Android has its own version numbers.
Task #762 (sports-fan phase "7 iOS App Store"). Bundle ID `com.code7.fandeck`, app record "FanDeck" (SKU `fandeck-ios`). Character counts computed with
Python `len()`; every text field below is ASCII, so Apple's counts match.
Source copy: `docs/play/listing.md` (Play listing), adapted for iOS (no Android-only features, "iPhone and iPad").
Shared iOS guide: agent-notes `02_Technical_Guides/iOS_Build_and_Release.md`.

## Text fields

### Name (7/30)
```
FanDeck
```

### Subtitle (28/30)
```
Sports stars as career cards
```

### Promotional text (140/170, can be changed without a new build)
```
Now with six sports: soccer, cricket, basketball, tennis, baseball and American football. See a star's career as a card. No account, no ads.
```

### Keywords (94/100, comma-separated, no spaces after commas)
```
soccer,football,cricket,basketball,tennis,baseball,athlete,player,stats,trivia,timeline,awards
```
No league, club or player names in the keywords (trademarks and people's names; guideline 2.3.7). The description names leagues only in the not-affiliated sentence, as the Play listing does.

### Description (2992/4000)
```
FanDeck turns sports stars into cards. Search for an athlete and pick up their card to see who they are, their numbers, and a timeline of their career.

SIX SPORTS
Soccer, cricket, basketball, tennis, baseball and American football. Choose the sports you follow, and show all of them or just one on the table.

WHAT YOU CAN DO
- Browse a table of cards and deal again for a new hand. Tap a card to pick it up, hold a card to pin it so it stays on the table.
- Open a card for the athlete's photo, country, positions, birth details, height, teams with years and awards, and the numbers that matter in their sport where the source has them.
- Tap a year on the career timeline to turn the card to that year.
- Search by name. Cards from the built-in set are found without a connection. Results for other athletes are looked up live and marked as unreviewed.
- Choose a deck to deal from, such as the featured cards or one team.
- Pin a card with one tap, with or without alerts. With alerts, FanDeck checks from time to time on your device and notifies you when the source data shows new teams, stats or awards. Tap the alert to see the change marked on the card. Notifications are only sent if you allow them.
- Dealt for you: FanDeck learns which sports, teams, countries and positions you open and pin, on your device only. You can see why cards were dealt and reset it.
- Soft sounds and light vibration as you handle the cards. Switch them off in Settings.
- Light and dark themes, on iPhone and iPad.

WORKS OFFLINE
A set of reviewed soccer cards is built into the app. The cards of the other sports are downloaded, and photos you have already seen are saved on your device. Offline, those cards and your pinned cards still work, and the table tells you that you are offline. Looking up other athletes, fetching new photos and content updates need a connection.

NO ACCOUNT, NO ADS, NO TRACKING
There is no sign-in and there are no ads. FanDeck has no analytics or crash-reporting service. Your pins and settings stay on your phone; to check for news, the app looks up athletes with alerts on at Wikidata. When you search for an athlete who is not in the built-in set, the name you typed is sent to Wikidata to find them; see the privacy policy for details.

WHERE THE INFORMATION COMES FROM
Facts come from Wikidata (CC0). Photos come from Wikimedia Commons, each under its own licence (for example CC BY or CC BY-SA); every photo shows its author and licence on the card. Featured cards went through a review before publishing; live results are marked unreviewed. Either can be wrong or out of date because the source data can be.

NOT AFFILIATED
FanDeck is an independent fan app. It is not affiliated with, endorsed or sponsored by FIFA, UEFA, the Premier League, LaLiga, the Bundesliga, MLS or any club or player. Names are used only to describe the content. FanDeck shows no team or league logos. Some photos taken at matches may show kit badges.

Questions: support@agent7jacob.com
```

### What's New in 1.1.0
```
FanDeck now covers six sports.

- New: cricket, basketball, tennis, baseball and American football, next to soccer.
- Choose the sports you follow, and filter the table and search by sport.
- Pin a card with one tap: with alerts, without alerts, or not pinned.
- Tap an alert to open the card with the change marked.
- Soft sounds and light vibration. Switch them off in Settings.
- Corrected career numbers for many soccer players.
```

## URLs

| Field | Value | Checked 2026-12-12 |
|---|---|---|
| Support URL (required) | https://github.com/agent7jacob-7177/fandeck-android/issues | Public issue tracker; works today |
| Marketing URL (optional) | https://github.com/agent7jacob-7177/fandeck-android | |
| Privacy Policy URL (required) | https://agent7jacob.com/privacy/fandeck | HTTP 200 |

Notes:
- `https://agent7jacob.com/support` is the "coming soon" placeholder, so the issue tracker is used instead. The app's About screen already links the privacy policy and `mailto:support@agent7jacob.com` (`shared/src/commonMain/kotlin/com/code7/fandeck/ui/about/AboutLinks.kt`).
- The published policy mentions only Android; add an iOS paragraph (device/iCloud backup, notification permission for pin alerts, background refresh scheduled by iOS).

## Category
- Primary: **Sports**. Secondary: **Reference**.
- As in the Play listing: athlete profiles and career timelines; no scores, betting or fantasy.

## Copyright and contact
- Copyright: `2026 Jacob Benny John`
- App Review contact: Jacob (name, phone, email entered by him in App Store Connect; not stored here).
- Sign-in required for review: **No** (no accounts).

## Age rating questionnaire (App Store Connect, 2025 questionnaire)
Question wording UNVERIFIED against the live form. Basis: `docs/play/content-rating.md`.

| Section / item | Answer | Why |
|---|---|---|
| In-app controls: parental controls / age assurance | No / No | None |
| Capabilities: unrestricted web access | No | No in-app browser; photo-page and licence links open outside the app |
| Capabilities: user-generated content | No | No posting or sharing; the share button is hidden (`SHARE_ENABLED = false`) |
| Capabilities: messaging and chat, advertising | No / No | |
| Profanity or crude humour | None | Names, teams, numbers |
| Alcohol, tobacco, drugs; horror/fear; mature themes; medical or wellness | None | |
| Sexual content or nudity | None | Commons portraits; live search can return any athlete Wikidata lists (see the Play content-rating caveat) |
| Violence | None | |
| Gambling, simulated gambling, contests, loot boxes | **None** | "Deal" and cards are a browsing metaphor: no stakes, odds, purchases or random rewards. Mention this in the review notes so a reviewer does not read the card table as simulated gambling |

Expected result: **4+**. UNVERIFIED until the form computes it.

## App Privacy ("nutrition label")
Derived from `docs/play/data-safety.md` (section 6: Search history and App interactions collected, not shared) and
`iosApp/iosApp/PrivacyInfo.xcprivacy`.

| Question | Answer |
|---|---|
| Do you or your third-party partners collect data from this app? | **Yes** (conservative, matches Play) |
| Search History | Collected. Linked to the user: **No**. Tracking: **No**. Purpose: **App Functionality** (typed names sent to Wikidata for live search) |
| Usage Data > Product Interaction | Collected. Linked: **No**. Tracking: **No**. Purpose: **App Functionality** (athlete IDs looked up for live cards and the pinned-alert check) |
| Everything else (contact info, location, identifiers, diagnostics, purchases, user content, ...) | Not collected |
| Tracking | No |

Chosen (N118). `PrivacyInfo.xcprivacy` declares `NSPrivacyCollectedDataTypeSearchHistory` and
`NSPrivacyCollectedDataTypeProductInteraction` (linked false, tracking false, purpose App Functionality) to match. Alternative: "Data Not Collected" (Wikimedia answers each request in
real time and the developer receives nothing); weaker, and it would contradict the Play Data safety answers.
Tilt on the card table uses Core Motion device motion, which needs no permission and sends nothing.

## Screenshot plan
Screens the CI job captures (`scripts/ios-screenshots.sh`, launch argument `-screen`): `ios-table.png`,
`ios-card.png` (built-in athlete `Q11571`), `ios-search-empty.png`, `ios-search.png` (live search "Ronaldo").

Order for the listing:
1. `table`: the card table. Caption idea: "Sports stars, dealt as cards".
2. `card`: a picked-up card with the career timeline. "Every club, every year".
3. `search`: "Find any athlete".
4. A pinned card with the alert switch (needs a new `-screen` route or a manual capture). "Pin a star, get alerts".
5. `search-empty` (optional).

Names and photos of real players appear in every shot. That is fine for a reference app, but keep club and
league logos out of view (the app shows none; kit badges in Commons photos can appear: pick a card whose photo has
none for shot 2) and keep the "World Cup" pack name out of captions (FIFA mark; see `docs/play/data-safety.md` IP
section).

### Required sizes (App Store Connect screenshot specifications, fetched 2026-12-12)
| Set | Simulator | Pixels | Status |
|---|---|---|---|
| iPhone with Dynamic Island, medium (listed as the required iPhone size) | iPhone 18 Pro (what `ios.yml` uses) | 1206 x 2622 | CI artifact `ios-screenshots` on every iOS run |
| iPhone 6.9" (Dynamic Island, large; the brief's "6.9 inch required") | iPhone 18 Pro Max | 1320 x 2868 | **Not produced yet**: one manual run with `SIMULATOR: iPhone 18 Pro Max` (workflow_dispatch on a branch, or `mac-build`) |
| iPad 13" (required: the app is universal, `TARGETED_DEVICE_FAMILY "1,2"`) | iPad Pro 13-inch (M5) | 2064 x 2752 | `docs/screenshots/ipad/ipad-13.png` (one screen, task 847; note N91 asks for the iPad set from the CI iPad run, which does not exist yet: `ios.yml` only runs iPhone 18 Pro) |

Upload both iPhone sets so the listing is complete under either reading of Apple's rules.

**Alpha channel:** every PNG from `xcrun simctl io screenshot` in `docs/screenshots/` is RGBA, and App Store
Connect refuses screenshots with an alpha channel. Flatten before upload, e.g. on a Mac:
`for f in *.png; do sips -s format jpeg -s formatOptions 95 "$f" --out "${f%.png}.jpg"; done`
(or Python Pillow `Image.open(f).convert("RGB").save(...)`).
Status bar is already 9:41 / full battery (the script overrides it).

## App Review notes (draft for the submission row #763)
```
FanDeck is a sports reference app: athlete profiles and career timelines shown as cards. Facts come from Wikidata
(CC0) and photos from Wikimedia Commons with author and licence on each card. A reviewed set of cards is built in and
works offline; other athletes are looked up live and marked unreviewed. "Deal" only picks which cards to show:
there is no betting, chance-based reward, purchase or ad. Optional pin alerts are local notifications after an
on-device check. No account and no analytics. The app is not affiliated with any league, club or player and shows
no team or league logos.
```
Guidelines to watch: 5.2.1/5.2.2 (third-party names and photos: licences shown, not-affiliated notice in About),
4.2 (native features), and the "simulated gambling" reading of the card table.

## Open items before entering this in App Store Connect
1. ~~Jacob approves or edits the text above.~~ Approved as drafted (N118).
2. ~~Decide App Privacy.~~ Conservative answer chosen; `PrivacyInfo.xcprivacy` updated to match (task 762).
3. ~~Add the iOS paragraph to the published privacy policy.~~ Done in task 1004.
4. ~~Produce the 6.9" iPhone set and the iPad 13" set, flattened to RGB.~~ Done in task 1005: `ios.yml` artifacts
   `appstore-iphone-6.3in-1206x2622`, `appstore-iphone-6.9in-1320x2868`, `appstore-ipad-13in-2064x2752`
   (push to main / Run workflow). Shot 4 (pinned card with alert) has no `-screen` route yet; the listing ships with shots 1-3 (+5).
