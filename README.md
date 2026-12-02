# FanDeck

Look up a sports star and see who they are, the teams they played for, a timeline of their career, their videos and social accounts, and a shareable sports card.

Android app in Kotlin and Jetpack Compose. Application ID `com.code7.fandeck`.

## Status
Phase 0 (setup). See [docs/PLAN.md](docs/PLAN.md) for the phases and decisions.

## Content and licences
- Athlete data comes from Wikidata (CC0) and Wikipedia (CC BY-SA 4.0), with attribution in the app.
- Photos come from Wikimedia Commons under each image's own licence, with the credit shown.
- No team or league logos.
- Code is MIT licensed.

## Build
```
./gradlew assembleDebug lintDebug ktlintCheck detekt testDebugUnitTest
```
Needs JDK 21 and the Android SDK (`sdk.dir` in `local.properties`).
