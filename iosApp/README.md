# iosApp

The iOS shell around `:shared` (ADR 0002 in the Tech Updates repo): a UIKit app whose root view controller
hosts `MainViewController()` full-screen and has the status bar style the shared code asks for. Bundle id `com.code7.fandeck`, display name FanDeck, iOS 18.0.

`project.yml` is the source of truth; `iosApp.xcodeproj` is generated and not committed.

```sh
cd iosApp && xcodegen
xcodebuild -project iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination "platform=iOS Simulator,name=iPhone 18 Pro" -derivedDataPath ../build/dd \
  CODE_SIGNING_ALLOWED=NO build
cd .. && scripts/ios-screenshots.sh   # install, open every main screen, screenshot, crash check
```

- The "Compile Kotlin framework" build phase runs `./gradlew :shared:embedAndSignAppleFrameworkForXcode`
  (needs a JDK on the PATH or in `JAVA_HOME`).
- The bundled packs are Android's `app/src/main/assets/content`, copied into the app as a `content`
  folder (`BundleContentSource`).
- The app delegate calls `IosApp.registerBackgroundTasks()` (the daily `com.code7.fandeck.refresh`
  BGAppRefreshTask: pack updates and pinned-card alerts) and `IosApp.start()`.
- Launch with `-screen <name>` (`table`, `card/<Q-id>`, `search`, `search/<term>`) to open a screen
  directly (`StartScreen` in `:shared`).
- The app icon and launch image come from the Android launcher artwork: `python3 scripts/ios-icons.py`.
- Signed Release builds go to TestFlight through `.github/workflows/ios-release.yml` (tag `ios-vX.Y.Z`);
  the secrets and steps are in `docs/IOS_RELEASE.md`.
