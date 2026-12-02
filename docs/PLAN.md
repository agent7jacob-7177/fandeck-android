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
  - *Featured athletes*: a reviewed set (proposed 300 for the first version) built by a pipeline, bundled with the app, usable offline, with checked facts, checked social handles and a full timeline. Same model as Word of the World.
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
