# Play Store listing (task 912)

Character counts computed with Python `len()` (Play counts UTF-16 units; all text here is ASCII).

## App name (7/30)
FanDeck

## Short description (66/80)
Look up sports stars and see their career as a card, even offline.

## Full description (2776/4000)
```
FanDeck turns sports stars into cards. Search for an athlete and pick up their card to see who they are, the teams they played for, and a timeline of their career.

What you can do
- Browse a table of cards and deal again for a new hand. Tap a card to pick it up, hold a card to pin it so it stays on the table.
- Open a card for the athlete's photo, country, positions, birth details, height, teams with years and (where the source has them) appearances and goals, and awards.
- Tap a year on the career timeline to turn the card to that year.
- Search by name. Cards from the built-in set are found without a connection. Search results for other athletes are looked up live and are marked as unreviewed.
- Choose a deck to deal from, such as the featured cards or one team.
- Pin a card and, if you want, turn on an alert. FanDeck checks once a day on your phone and notifies you when the source data shows new teams, stats or awards. Alerts are off unless you turn them on.
- Dealt for you: FanDeck learns which sports, teams, countries and positions you open and pin, on your phone only. You can see why cards were dealt and reset it.
- Light and dark themes.

Works offline
A set of reviewed soccer cards is built into the app, with photos you have already seen saved on your phone. Offline, those cards and your pinned cards still work, and the table tells you that you are offline. Looking up other athletes, fetching new photos, and content updates need a connection. FanDeck downloads updated card packs in the background about once a day when you are online.

No account, no ads, no tracking
There is no sign-in and there are no ads. FanDeck has no analytics or crash-reporting service. Your pins and settings stay on your phone; to check for news, the app looks up athletes with alerts on at Wikidata. When you search for an athlete who is not in the built-in set, the name you typed is sent to Wikidata to find them; see the privacy policy for details.

Where the information comes from
Facts come from Wikidata (CC0). Photos come from Wikimedia Commons, each under its own licence (for example CC BY or CC BY-SA); every photo shows its author and licence on the card, and the author and licence link to the photo page and licence text. Cards from the featured set went through a review before publishing; live results are marked unreviewed. Either can be wrong or out of date because the source data can be.

Not affiliated
FanDeck is an independent fan app. It is not affiliated with, endorsed or sponsored by FIFA, UEFA, the Premier League, LaLiga, the Bundesliga, MLS or any club or player. Names are used only to describe the content. FanDeck shows no team or league logos. Some photos taken at matches may show kit badges.

Questions: support@agent7jacob.com
```

## Category
**Sports** (Apps > Sports). Why: the app is about sports people (athlete profiles and career timelines). It is a reference tool, not a news app or a game, and has no live scores, betting or fantasy features, so "Sports" fits best. Alternative if Play review pushes back: "Books & Reference".

## Tags (suggestion; Play lets you pick from its own list, check the Console for exact names)
- Sports
- Soccer / Football
- Reference
- Trivia and facts

Note: UNVERIFIED which of these exact tag strings exist in the Console tag picker today.

## Contact details
- Email: support@agent7jacob.com
- Website: https://agent7jacob.com
- Privacy policy URL: https://agent7jacob.com/privacy/fandeck (content: `docs/play/privacy-policy.md`; UNVERIFIED that the page is live, publish before submission)

## Graphics
- Icon: `icon-512.png`
- Feature graphic: `feature-graphic.png`

## Wording decisions to know about
- The description names no club or player. Since task 918 the closing not-affiliated sentence names FIFA, UEFA, the Premier League, LaLiga, the Bundesliga and MLS, only to disclaim affiliation (the same sentence is in the app's About & credits screen). "World Cup 2026" is the title of a downloadable pack in the app (`content/v1/index.json`) and is a FIFA mark; see the IP risk section of `data-safety.md` before using such names in listing text or screenshots.
- It claims offline use only for the built-in set, saved pins and saved photos, which is what the code does (`app/src/main/assets/content/soccer/pack.json`, 60 athletes; Coil disk cache).
- The "Share card" button exists in code but is hidden (`SHARE_ENABLED = false`), so the listing does not mention sharing.
- Videos and social accounts are not in the app UI today (the YouTube and Bluesky code is not wired to any screen), so the listing does not mention them, although the repo README does.
