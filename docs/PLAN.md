# FanDeck (sports star / fan app): plan

Tracked in the agent task table, project `sports-fan`. Approved by Jacob on 2026-12-01: build the first version, then iterate.

- Name: FanDeck. Application ID `com.code7.fandeck` (permanent). Repo: `agent7jacob-7177/fandeck-android`.
Research behind it: `01_Research_Reports/Sports_Fan_App_Data_Sources.md` in the agent-notes repo.

## 1. Goal
An app where a fan can look up a sports person and see who they are, which teams they played for and when, facts about them, their videos and social accounts, a timeline of their career, and a shareable sports card.

## 2. What each requirement can use

| # | Requirement | Source | Running cost | Limits |
|---|---|---|---|---|
| 1 | List all sports persons | Wikidata search, about 1.46 million people with a sport | $0 | Needs a connection for anyone outside the featured set |
| 2 | Teams they were associated with | Wikidata team memberships with dates | $0 | Some dates are year-only or missing |
| 3 | Facts | Wikidata fields plus Wikipedia intro text | $0 | Must show attribution; quality varies outside the featured set |
| 4a | Video feeds | The athlete's official YouTube channel feed | $0 | Only for athletes with their own channel; others get a "search on YouTube" link |
| 4b | Social feeds | Links to official X, Instagram, Facebook profiles; Bluesky posts in-app where they exist | $0 | No true in-app X or Instagram feed (see section 3) |
| 5 | Career timeline | Built from team dates, awards, debut and birth dates | $0 | As complete as Wikidata is for that athlete |
| 6 | Sports card | Drawn in the app from the data, shareable as an image | $0 | Photo and logo use is a decision (section 9) |

## 3. What cannot be done as asked
- **A real social feed inside the app.** X charges $0.005 for every post read, with no free tier: 20 posts for one athlete costs $0.10 per refresh. Instagram has no way to list someone's posts at all. The free version is profile links that open the official account, plus Bluesky where the athlete uses it.
- **Video for every athlete.** YouTube allows 100 searches a day per app in total, so the app cannot search for videos per user. Athletes with an official channel get a feed; the rest get a link out.
- **Deep statistics** (season by season, match by match). Wikidata has career totals for football and little else. Real stats need a paid data provider.

## 4. Proposed approach
- **Two layers of content.**
  - *Featured athletes*: a reviewed set (proposed 300 for the first version) built by a pipeline, bundled with the app, usable offline, with checked facts, checked social handles and a full timeline.
  - *Everyone else*: live lookup from Wikidata and Wikipedia when the user searches, shown with a label that the data is unreviewed.
- **No server.** The app talks to Wikidata, Wikipedia and YouTube feeds directly; the featured pack is published through GitHub Pages. Running cost $0.
- **No runtime AI.** Facts come from sources, never generated on the phone.
- **Android first**, written with libraries that also run on iPhone (Ktor, kotlinx-serialization, Room, Coil 3), so a later iPhone version is a port and not a rewrite.
- **Free app, no ads, no purchases** in the first version. This keeps the legal position on athlete names and photos as safe as it can be.

### Sports (decided by Jacob, 2026-12-01)
Soccer first, then cricket, baseball, basketball and American football.

| Order | Sport | People on Wikidata (2026-12-01) | Featured pack |
|---|---|---|---|
| 1 | Soccer | 399,480 | First version, about 300 |
| 2 | Cricket | 41,482 | Added after release |
| 3 | Baseball | 43,530 | Added after release |
| 4 | Basketball | 264,691 | Added after release |
| 5 | American football | 50,120 | Added after release |

- The first version ships with the soccer featured pack. Live search finds athletes of every sport from day one.
- Each later sport is a content pack, not an app rebuild: the app downloads new packs from GitHub Pages without a store update.
- Everything that differs by sport (positions, which career numbers to show, card layout labels) lives in one per-sport config file from the start, so adding a sport means adding a config and a pack.
- Career totals on Wikidata are good for soccer (appearances, goals) and thin for the other four. Their cards and profiles will show teams, years, awards and facts, with few numbers, unless a paid stats source is added.

### Screens (first version)
1. Home: featured athletes, by sport.
2. Search: any athlete by name.
3. Athlete profile: photo, key facts, teams.
4. Career timeline.
5. Videos.
6. Social links.
7. Sports card, with share.
8. Favourites.
9. Settings and attribution.

## 5. Phases

| Phase | Content | Ends with |
|---|---|---|
| 0 Setup | Repo, CI, app skeleton, contract docs for the data format and architecture | Empty app builds in CI |
| 1 Data | Wikidata/Wikipedia client, athlete model, timeline builder, live search | Search and a plain profile work on real data |
| 2 Featured pack | Soccer: athlete list, fetch, draft facts, fact-check, review, publish | Reviewed soccer pack, approved by Jacob |
| 3 Screens | The nine screens, card design, share | Full walk-through on phone and tablet |
| 4 Testing | Emulator matrix, accessibility, offline, bad-data cases | Green matrix, crash-free cold start |
| 5 Release | Play listing, privacy policy, closed test, production | Live on Play |
| 6 More sports | One pack each, in order: cricket, baseball, basketball, American football. Per-sport config, list, pipeline run, review | Each pack approved by Jacob and published |
| 7 iPhone (optional) | Port to shared code, TestFlight, App Store | Starts only after phase 5 and Jacob's go-ahead; can run before or after phase 6 |

Each phase closes with a summary to Jacob and waits for his go-ahead.

## 6. Who does the work (cost order)
- **Local agents (free), most tasks**: agent7, agent07's local worker, agent007. Small tasks with separate files: API client pieces, models, tests, screens with a clear spec, docs.
- **Claude Code Sonnet or Haiku on agent7**: medium tasks, orchestrated by agent07.
- **Claude Code Opus on agent07**: complex screens (timeline, card rendering) and anything a local agent failed.
- **Claude Code Sonnet**: curating the featured athlete list, gated by a checker script. Local models are not used for lists.
- **agent07 main**: decomposition, review, merging, the contract docs.
- **GitHub Actions**: CI and the emulator matrix, free on a public repo.

Expected spend: subscription usage only. No paid API, no paid data.

## 7. Admin activities (Jacob)
1. Answer the decisions in section 9.
2. Approve the app name and the permanent application ID before any code.
3. Approve the featured athlete list and a sample of profiles (phase 2).
4. Play Console: new app entry, data safety form, content rating, closed-test testers (phase 5).
5. Review the card design before it is built (phase 3).
6. Approve each later sport's athlete list (phase 6).
7. Later, only if phase 7 happens: Apple Developer Program, $99 a year.

## 8. Risks
- **Athlete names and photos on a card.** Licensed trading cards and sports games pay for exactly this. A free app that states facts is on safer ground, and I am not a lawyer. Mitigations: no selling, trading or collecting of cards; no team or league logos; photos only from Wikimedia Commons with the credit shown; an option to ship cards without photos.
- **Store review.** Apps that only repackage web content get rejected as low value. The offline featured set, timeline, card and favourites are the native features to point reviewers at.
- **Data errors.** Wikidata has wrong or stale entries (Messi's X handle there is his foundation's). The featured set is checked; live results carry an "unreviewed" label and a "report a problem" link to the source.
- **Source terms change.** X, YouTube and TheSportsDB all changed terms in 2026. Each source sits behind its own module so one can be dropped without touching the rest.
- **Wikimedia limits.** 200 requests a minute per phone is ample, but the app must send a proper User-Agent and cache.

## 9. Decisions (Jacob, 2026-12-01)
1. Sports: soccer first, then cricket, baseball, basketball, American football.
2. Content: reviewed featured set of about 300 plus live lookup for everyone else.
3. Social feeds: free links to official profiles, plus Bluesky posts in the app. No paid X feed.
4. Sports card: Wikimedia Commons photo with the credit shown, no team or league logos.
5. Name: FanDeck, `com.code7.fandeck`. A search on 2026-12-01 found no app of that name; "Sports Star" was dropped because of The Hindu's Sportstar app, "Starline" because of the StarLine car-alarm app.

Also fixed: public repo, MIT code licence, Android phone and tablet, English only, free with no ads.

## 10. Working order
Phases 0 to 4 run without a stop between them, with short progress updates. Work stops for Jacob at: the featured athlete list and sample profiles (phase 2), the card design (phase 3), and before phase 5 (release). Each phase's tasks are created when the phase before it closes.

## 11. Table redesign (Jacob, 2026-12-02)
Design: [docs/design/table/](design/table/) (`main.html` is the visual spec: open it in a browser, `main.html?only=N` shows screen N; `board.jpg` and `flow.mp4` are renders of it). Build tasks: [docs/design/table/BUILD_TASKS.md](design/table/BUILD_TASKS.md).

Home becomes a table of featured cards on felt (dark) or linen (light), in the app's existing palette (`ui/theme/Theme.kt`). The mockups use real data only: the five recorded fixture athletes plus Haaland, Kane, Kerr, Saka, Putellas, Salah, Son and Mbappé, mapped with `tools/content/wikidata_map.py` on 2026-12-02. The bundled pack in `app/src/main/assets/content/` was still empty. Photos are the Commons photos the mapper accepted, shown with their credit. Sunil Chhetri has no licensed photo, so his card shows initials.

### Jacob's inputs and how the design meets them

| # | Input | Design (screen in `main.html`) | New or existing |
|---|---|---|---|
| 1 | First page draws on cards lying on a table | Home is a felt table under a soft overhead light, with tilted cards and real shadows (1, 2) | New, replaces the "Coming soon" Home |
| 2 | Preload a set of cards lying randomly | 10 cards (phone) dealt from a deck to jittered slots with a random tilt; the deck at the bottom deals again (1, 2) | New |
| 3 | Search at top right | 48dp search button in the top bar; results arrive as cards, and the live Wikidata row stays below them, labelled unreviewed (3) | Existing search (debounce, featured first) with new result cards |
| 4 | A card opened from search falls back onto the table when closed | Close turns the card back, shrinks it, drops it into a free slot with a small overshoot and a glow (7) | New |
| 5 | The selected card comes closer and maximises | Lift: the card straightens, grows to full size and its shadow spreads; the table dims and blurs (4) | New |
| 6 | Cards load randomly at first | First launch (no interests yet) picks at random (1) | New |
| 7 | Learn interests and use them to pick the table | On-device weights for sport, team, country and position from opens, pins and dwell time. Each deal is mostly matched cards plus 2 marked Wildcard; a "Why these?" sheet shows the weights, with Reset there and in Settings (10, 11) | New |
| 8 | Show a timeline of career items at the side when a card is selected | A career rail beside the maximised card: one row per year from `TimelineBuilder`, with team joins, loan tags and awards grouped per year as a star count (5) | New UI over existing `TimelineBuilder` |
| 9 | Timeline items can be selected to show details | Tapping a year highlights the row and turns the card to that year (6) | New |
| 10 | The card itself shows details, with a photo and stats from that time | Year face: the club spell that contains the year (whole-spell apps and goals), the national team, and the awards dated that year. The front keeps the one licensed photo; the year face has no photo (6) | New |
| 11 | A pinned card gets update notifications when stats change | Hold to pin, with a sheet that offers alerts (off by default) and the Android 13 permission prompt. A daily check sends a notification and puts a badge on the card (8, 9) | New; pins build on the existing `favorites` table |

### Data limits the design keeps to
- **Stats "from that time"** are per club spell (`TeamSpell.stats`: Wikidata `P54` with `P1350`/`P1351`), not per season. The year face says "league, whole spell". Only soccer has stat keys. Cricket, baseball, basketball and American football year faces show the team, the years and the awards, with no numbers.
- **One photo per athlete** (`P18`, licensed per DATA_FORMAT section 5). There are no era photos, and the year face is typographic. Some photos show kit crests; the app never draws a team or league logo itself.
- **There is no league field.** Jacob's example "more Premier League forwards" can't be built from the data model. The deal uses sport, team, country and position, so the hint reads "Forwards · England · Tottenham Hotspur F.C.". Adding leagues would mean changing DATA_FORMAT.md (league of each team item) and isn't proposed.
- **Interests stay on the device**: a Room table of weights, with no server, no account and no runtime AI. Reset is in the sheet and in Settings.
- **Pinned updates**: one WorkManager job a day, with a network constraint. It sends one batched `wbgetentities` call (50 ids or fewer) for all pinned athletes, maps them with `AthleteMapper`, compares teams, apps, goals and awards with the saved snapshot, and notifies on any change. Alerts are opt-in per pin and need `POST_NOTIFICATIONS` on Android 13+. It runs through `WikimediaClient` (User-Agent, 3 requests in flight at most).
- **Award labels come from Wikidata as they are.** Some are vague ("gold medal", "title of honor" on Salah). The rail only counts them; the year face lists them. See decision 7.

### Open decisions (recommendation first)
1. **Theme.** *Recommend: follow the system setting, using dark felt and daylight linen (screen 12), with the existing theme setting as the override.* The alternative is dark-only, which keeps the "card room" mood but ignores the setting that already exists.
2. **Cards per deal.** *Recommend 10 on phones and 16 on tablets, with 2 wildcards per deal (20%) and no slider.* Pinned cards count toward the 10. (Since task 2518, a pin moved aside takes no place: new cards fill the room it leaves. See APP_ARCHITECTURE.md, "Moved pins".)
3. **Which athletes a deal can draw.** *Recommend reviewed pack athletes only.* Live (unreviewed) athletes can be opened, put on the table and pinned, but are never dealt.
4. **Pins and favourites.** *Recommend that pins replace the planned Favourites screen (PLAN screen 8).* The `favorites` table gains `notify` and a stats snapshot in one Room migration. Cap pins at 20 so the daily check stays one request.
5. **Notification default.** *Recommend off, with opt-in per pin* (screen 8). Pinning works without the permission.
6. **The rail's year grouping.** *Recommend one row per year* (screen 5). Messi has 58 awards, and one row per award would bury the club moves.
7. **Vague award labels.** *Recommend adding a pack-review rule that drops or renames vague award labels*, kept in `review.flags`. Live athletes show them as they are.
8. **Card font.** *Recommend bundling Lato (OFL) in Black and Regular, subset to Latin*, as used in the mockups. Its APK size isn't measured yet, and the foundation task measures it. The alternative is the system font with no new asset.
9. **Share.** *Recommend that the share button on the maximised card exports the face being shown (today or a year) as an image*, which covers PLAN screen 7.
