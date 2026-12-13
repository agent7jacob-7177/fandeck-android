# FanDeck privacy policy

Effective date: 2026-12-12

FanDeck is a free app for Android and for iPhone and iPad (App Store, bundle ID `com.code7.fandeck`), made by Jacob Benny John (agent7jacob) ("we", "us"). This policy covers both; the iPhone and iPad section below has the iOS details. Last updated 2026-12-12. Contact: support@agent7jacob.com. Website: https://agent7jacob.com

## The short version
FanDeck has no accounts, no ads, and no analytics or crash-reporting tools. We run no server that receives your data. A few requests go from your phone to Wikimedia and GitHub to fetch sports information. Those are described below.

## What stays on your phone
- Cards you pin, with your alert choice and the last stats we saw for them.
- What FanDeck has learned about the sports, teams, countries and positions you open and pin ("Dealt for you"). You can see it in the app and reset it.
- Your settings (theme, chosen deck, which cards you have already been dealt).
- Downloaded card packs, athlete details fetched earlier, and photos you have viewed (cached, up to 64 MB).

We do not receive any of this. Clearing the app's storage or uninstalling the app removes it. Android's own device backup may copy this data to your Google account if you have backup turned on; that is a feature of your phone, not something we receive.

## What leaves your phone
| Who | What they receive | When |
|---|---|---|
| Wikidata (www.wikidata.org, Wikimedia Foundation) | The name you type when you search for an athlete who is not in the built-in set; the IDs of athletes whose cards you open or whose alerts you turned on | When you use live search or open such a card; once a day for pinned cards with alerts on |
| English Wikipedia (en.wikipedia.org) and Wikimedia Commons (commons.wikimedia.org, upload.wikimedia.org, thumb.wikimedia.org) | The article title and photo file name or address of the athlete you open | When you open an athlete that is not in a downloaded pack, and when a photo is shown |
| GitHub Pages (agent7jacob-7177.github.io, run by GitHub) | Nothing beyond the request itself | Once a day when you are online, to download updated card packs |

Every request also reveals your phone's IP address to the server, as any internet request does, and carries the label `FanDeck/<version>` with the app's public repository address. There is no device ID, advertising ID or account number in it. These services are operated by others and may keep logs under their own policies:
- Wikimedia Foundation: https://foundation.wikimedia.org/wiki/Policy:Privacy_policy
- GitHub: https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement

Searching the built-in set of cards does not send anything. When you are offline, nothing is sent.

If you tap a photo credit or licence link, your own web browser opens that page (Wikimedia Commons or the licence text). That page is then governed by its own privacy policy.

We do not sell data, share it for advertising, or combine it with other data, because we do not receive it.

## Permissions
- Internet and network state: to fetch the information above and to tell you when you are offline.
- Notifications: only if you turn on an alert for a pinned card.
- Background work (wake lock, run at start-up, foreground service entries): added by Android's WorkManager library so the daily pack update and alert check can run. FanDeck does not start a visible foreground service.

## Where the information comes from
Facts come from Wikidata (CC0). Photos come from Wikimedia Commons, each with its own licence and author, shown on the card. FanDeck is not affiliated with or endorsed by any athlete, team, league or tournament.

## iPhone and iPad
The iOS version (App Store bundle ID `com.code7.fandeck`) works the same way as the Android version and handles your data the same way. Everything above applies to it, with these iOS details:
- Same services. It sends the same requests to Wikidata, Wikipedia, Wikimedia Commons and GitHub Pages as described in the table above, and nothing to us.
- Background work. The daily pack update and the alert check for pinned cards run when iOS lets the app refresh in the background; iOS decides when. You can turn off Background App Refresh for the app in iOS Settings.
- Notifications. Alerts for pinned cards are local notifications created on your device. iOS asks your permission the first time you turn an alert on. The app does not register for push notifications, so no device token is created or sent anywhere.
- Permissions. Notifications are the only permission the iOS app asks for, and only when you turn on an alert.
- No tracking. The app does not use Apple's advertising identifier, does not link anything about you with other companies' data, and does not track you as Apple defines it, so it never shows the "Allow to track" prompt. Its privacy manifest (`PrivacyInfo.xcprivacy`, part of the app) declares that the app does not track and contacts no tracking domains; the only system interfaces it lists are on-device ones that Apple asks apps to declare (reading the app's own settings, file dates inside the app's storage, and the time since the device started, used to measure time inside the app).
- Backups. The app keeps its data in its private storage on your device. If you use iCloud Backup or back up your device to a computer, iOS may include that data in the backup. That is handled by Apple under your Apple Account, and we cannot see it.
- Apple. The App Store and TestFlight are run by Apple, and Apple's privacy policy applies to downloading and updating the app: https://www.apple.com/legal/privacy/. If you turn on "Share With App Developers" in your device's privacy settings, Apple may pass us crash reports and usage statistics; that is Apple's feature, controlled by you, and not code in the app.
- Deleting data. Deleting the app from your iPhone or iPad removes everything it stored on the device.

## Children
FanDeck is not directed to children under 13 and does not knowingly collect personal information from anyone. It has no accounts or messaging.

## Your choices and requests
You can use FanDeck without sending anything by staying offline or by only using the built-in cards. To delete data on your phone, clear the app's storage or uninstall. We hold none of your data, so we have nothing to delete on our side. For questions or requests, email support@agent7jacob.com.

## Changes
If this policy changes we will update this page and its effective date. Changes that add new data collection will be made before the app version that needs them is released.
