# App architecture (contract)

Package root: `com.code7.fandeck` (source in `app/src/main/java/com/code7/fandeck/`). Data shapes are in [DATA_FORMAT.md](DATA_FORMAT.md); models mirror it exactly.

This file covers wiring, the data layer and the rules every task follows. The screen-by-screen contract is added here when the screens phase starts.

## Rules for every task
- A task owns the files named in its brief and touches no others. If it needs something else, it finishes as blocked and says what.
- Only the dependencies task edits `gradle/libs.versions.toml` and `app/build.gradle.kts`.
- Only the navigation task edits `ui/navigation/FanDeckNavHost.kt`.
- Each feature keeps its strings in its own file, `res/values/strings_<feature>.xml`. Nothing is appended to `strings.xml`. No hard-coded UI text.
- Each feature keeps its screenshot tests in its own file, `<Feature>ScreenshotTest.kt`.
- Every icon button has a `contentDescription` and a touch target of at least 48dp.
- No sport-specific code. Anything that differs by sport comes from `SportConfig` (the `sports` list in `index.json`).
- No URL, e-mail address or contact detail that the brief did not supply.
- Tests never use the network. HTTP is tested with Ktor's `MockEngine` and recorded fixture files under `shared/src/androidHostTest/resources/fixtures/`.
- Acceptance gate, same as CI: the Gradle command in `.github/workflows/ci.yml`, run from the repo root.

## Wiring
- `FanDeckApp : Application` creates one `AppContainer` (manual DI, no Hilt). Activities and ViewModels reach it through `(application as FanDeckApp).container`.
- ViewModels are created by factories in `ui/AppViewModelFactory.kt` that take what they need from the container. A ViewModel never builds its own repository.
- Repositories expose `Flow` or `StateFlow` and take their IO dispatcher as a constructor parameter (tests pass a `StandardTestDispatcher`).
- `AppContainer` exposes a `ready: StateFlow<Boolean>` that turns true once the bundled index and packs are loaded. Screens show a loading state until then.

## Data layer

| File | Type | Notes |
|---|---|---|
| `data/model/Models.kt` | `@Serializable` data classes `ContentIndex, SportConfig, StatKey, PackRef, ExtraPackRef, Pack, Athlete, Text, Photo, TeamSpell, Award, Fact, Event, Links, Review` | Snake_case JSON through `@SerialName`. Lists default to empty, optional values to `null` |
| `data/model/PartialDate.kt` | `@JvmInline value class PartialDate(val value: String)` with `year: Int`, `month: Int?`, `day: Int?`, `Comparable` | Parses the three forms; a year-only date sorts before a fuller date in the same year. Serialised as the plain string. `PartialDate.parseOrNull(String)` |
| `data/content/ContentSource.kt` | `fun interface ContentSource { suspend fun read(path: String): String }`; `AssetContentSource(context)`; `FileContentSource(dir)` | Paths are relative to the content root, e.g. `index.json`, `soccer/pack.json` |
| `data/content/ContentRepository.kt` | `class ContentRepository(bundled: ContentSource, cacheDir: File, json: Json, io: CoroutineDispatcher)` | `val index: StateFlow<ContentIndex?>`, `val packs: StateFlow<Map<String, Pack>>` keyed by sport id; `suspend fun load()` (cached file when valid and newer than bundled, else bundled); `suspend fun installIndex(raw: String): Boolean`; `suspend fun installPack(sport: String, raw: String): Boolean` (parse, require a higher `pack_version` and a non-empty list, write the downloaded text atomically, emit); `fun featured(id: String): Athlete?`; `fun sport(id: String): SportConfig?`. `load()` never throws. Extra packs (task 534, DATA_FORMAT section 3): `val extraPacks: StateFlow<Map<String, Pack>>` keyed by `pack_id`, `suspend fun installExtraPack(ref, raw): Boolean` (same rules, stored at `extra/<pack_id>.json`), `fun athletes()` (featured and extra merged by QID, featured wins, `PackMerge`), `fun packAthlete(id)` |
| `data/content/ContentUpdater.kt` | Ktor client | GET the published `index.json`, then each featured pack and each extra pack whose `pack_version` is higher than the installed one; the index goes in last, only when every pack did. Never throws to the UI. (`If-None-Match`/ETags are not implemented.) Run daily by `work/ContentUpdateWorker.kt` (unique periodic work, network required), scheduled from `AppContainer.start()` |
| `data/wikidata/WikimediaClient.kt` | `class WikimediaClient(engine, versionName, io)` with `suspend fun get(url: String, params: Map<String, String> = emptyMap()): Result<String>` | Sets the User-Agent, keeps at most 3 requests in flight, retries once on 429 or 503 after `Retry-After`. Never throws. All HTTP in the app goes through it |
| `data/wikidata/WikidataApi.kt` | `suspend fun search(term: String, limit: Int = 20): Result<List<SearchHit>>`; `suspend fun entities(ids: List<String>, props: String = ...): Result<Map<String, JsonObject>>`; `suspend fun labels(ids: List<String>): Result<Map<String, String>>` | `SearchHit(id, label, description)`. `entities` batches by 50 |
| `data/wikidata/AthleteMapper.kt` | `object AthleteMapper`: `map(entity, labels, sports, intro = null, photo = null): Athlete`; `referencedIds(entity): List<String>`; `photoFromImageInfo(info): Photo?`; `introFromSummary(summary): Text?`; `teamKind(label)` | Pure functions, no IO. Implements section 7 of DATA_FORMAT.md, including rank handling and the team `kind` rule |
| `data/wikidata/WikipediaApi.kt` | `suspend fun summary(title: String): Text?` | English Wikipedia REST summary |
| `data/wikidata/CommonsApi.kt` | `suspend fun photo(fileName: String): Photo?` | `imageinfo` with `extmetadata`; returns `null` unless credit, licence and page URL are present and the licence is allowed |
| `data/athlete/AthleteRepository.kt` | `class AthleteRepository(content: ContentRepository, wikidata: WikidataApi, wikipedia: WikipediaApi, commons: CommonsApi, cache: AthleteCacheDao, json: Json, now: () -> Long, io: CoroutineDispatcher)` | `suspend fun athlete(id: String): Result<Athlete>`: pack first (featured, then extra packs), then a cache entry younger than 7 days, then live. `suspend fun search(term: String): Result<List<SearchHit>>` puts featured matches first and fails when the live search does; `searchFeatured(term)` matches the packs only (ignoring accents), for offline |
| `data/user/` | Room `FanDeckDatabase` (version 3) with `favorites(athlete_id PK, name, sport, added_at, notify, snapshot, slot, badge, spot_x, spot_y)`, `athlete_cache(athlete_id PK, json, fetched_at)` and `interests`; `UserDao`, `AthleteCacheDao`, `UserRepository` | `favorites: Flow<List<Favorite>>`, `toggleFavorite(athlete)`, `pins` (`Pin` with `slot` and `spot`). `spot_x`/`spot_y` (task 555, migration 2→3): where a pinned card was last dropped, its centre as a 0..1 fraction of the table's width and height (`TableSpot`); a pinned card lies there after a restart or a new deal, unpinning forgets it. Schema exported to `app/schemas` |
| `data/settings/SettingsRepository.kt` | DataStore Preferences | `themeMode: Flow<ThemeMode>` (`SYSTEM, LIGHT, DARK`) and its setter |
| `domain/TimelineBuilder.kt` | `object TimelineBuilder { fun build(athlete: Athlete): List<TimelineEntry> }` | Implements section 6 of DATA_FORMAT.md. `TimelineEntry(date, kind, subject, teamKind, loan, eventKind, sourceUrl)` with `TimelineKind { BIRTH, JOINED, LEFT, AWARD, EVENT, DEATH }`; `subject` is the birth place, team name, award name or event text. Sentences are built from string resources in the UI layer, not here |
| `domain/CardStats.kt` | `fun cardStats(athlete: Athlete, sport: SportConfig): List<Pair<StatKey, Int>>` | Sums `card_stat_keys` over `club` spells; leaves out keys with no value anywhere |
| `data/feed/YouTubeFeed.kt` | `suspend fun latest(channelId: String): Result<List<Video>>` | Parses the channel's public feed XML. `Video(id, title, published, thumbnailUrl)` |
| `data/feed/BlueskyFeed.kt` | `suspend fun latest(handle: String): Result<List<Post>>` | Public author feed, no key. Reposts of other accounts are left out. `Post(url, text, createdAt, likeCount)` |
| `data/net/Online.kt` | `fun onlineFlow(context): Flow<Boolean>` | Follows the default network; `TableViewModel.offline` shows the table's offline note |

## Screens (table redesign)
The card table of PLAN.md section 11 (`docs/design/table/`). `ProfileScreen` and `ProfileViewModel` are gone: a card opens over the table instead. Routes: `Route.Home` (the table) and `Route.Profile(id)`, which shows the table with card `id` lifted (links, such as a notification tap). Search is not a route: it opens as an overlay over the blurred table (`TableScreen(search = …)`, task 420), a card opened from it lifts over search, and back or putting that card down closes it. `FanDeckNavHost` creates `TableViewModel` and `CardOverlayViewModel` once for the whole host, outside the destinations, so a card opened from search or a link lies over the same table and lands back on it. Each screen has a ViewModel-backed entry point and a stateless composable that tests drive directly.

| Screen | ViewModel | State |
|---|---|---|
| `ui/table/TableScreen.kt` (`TableContent`) | `TableViewModel(content, user, interests, dealer, ready, …, deck, saveDeck)`: deals reviewed pack athletes, pins first, or the chosen extra-pack deck (`domain/table/Decks.kt`, task 534); `dealAgain()`, `putDown(athlete)`, `resetInterests()`, `chooseDeck(choice)`, `decks`; `cardCount` (task 554): the device baseline (10 phone, 16 tablet) until the screen sets what its measured table holds, `TableGeometry.capacity` (cards at least 90dp wide, or larger with large text, at most 24), used from the next deal. This number is the limit of a deal: pins count toward it until one is moved (see "Moved pins" below); `seen: SeenCards` (task 556, `domain/table/SeenCards.kt`, stored per deck in `SettingsRepository.seen`/`setSeen` under `seen/featured`, `seen/<pack_id>` or `seen/<pack_id>/<team>`): `Dealer.deal(…, seen)` picks unseen cards first, wildcards too, and `Dealer.nextSeen` starts a new round, holding only the cards just dealt, once the whole deck has been shown. Pinned cards never count as seen | `TableUiState`: `Loading`, `Empty`, `Dealt(number, seed, cards, notice, …)` |
| `ui/card/CardOverlay.kt` | `CardOverlayViewModel(loadAthlete, sport, user, interests)`, shared by the table and search: `open(id)`, `selectYear`, `backToToday`, `pin`, `unpin`, `close()`, `dropped()` | `CardOverlayUiState`: `Closed`, `Loading`, `Failed`, `Open(athlete, sport, rows, year, pinned, closing)` |
| `ui/search/SearchScreen.kt` (`SearchContent`, drawn over the table) | `SearchViewModel(repository, ready, content)`; 400 ms debounce, newer term cancels older search, `retry()` | `SearchUiState(term, status)`, `status`: `Idle`, `Loading`, `Results(hits, featuredIds, athletes, offline)`, `Empty`, `Error` |

**Moved pins (tasks 2517, 2518).** While a pinned card lies where it was dragged (it has a saved spot), a deal works with grid *places*: the `evenSlots(limit)` cells, which alone set the columns, rows and card size. `placePlan` (`ui/table/TablePlaces.kt`, pure; the overlap rule is `domain/table/FreePlaces.kt`) runs at deal time on the table the screen last measured, with the band for a note only if this deal has one. Before the screen has measured (a restart), a deal with moved pins uses the table and limit of the last start (`SettingsRepository.measuredTable`) if the window's width and text size are unchanged, else a guess from the window. A banner or sport chips that first appear with the deal are not known to it, so that one deal is planned on a taller table than is drawn:

- A place is free when the moved pins, and pins in their kept slots, hide at most 25% of the card there. Tilt and jitter are left out here.
- Every free place takes a new card. There are never fewer new cards than the limit less the pins; short of free places, the least hidden ones are used. So a table can hold more cards than the limit.
- **A pin stays in sight (task 2565), which wins over both rules above.** New cards together cover at most 50% of the part of a moved pin that shows from under the pins drawn over it (a pin showing less than a quarter is skipped). `keepPinsInSight` (`domain/table/PinsInSight.kt`, pure) judges the cards as they will be drawn, turned and jittered: the deal's seed is drawn before the plan, and a pin already on the table keeps its tilt, which the screen reports (`pinTilts`). Places that break this are given up, the one covering most first. It samples points and is 1 point stricter than both limits; where one at a time would cost more than two places, it looks for any two that do. Over 60,000 random deals with 1 to 20 pins, 99.1% lost at most one card, 12 lost 3 or 4, and in one a pin was still 54% covered. The phone's movement drift is left out.
- A given-up place stays empty: a card put down from the overlay does not count it as room.
- A pin never moved keeps its slot. Never-moved pins past the limit are not dealt, as before; a moved pin is always on the table.
- A card carries its `place`, or `offGrid` (where it lies without one, kept if it is unpinned during the deal). Rotating or resizing moves cards, but deals none; the free places are worked out again at the next deal.
- A card put down from the overlay takes a slot clear of moved pins while there is one; on a full grid it takes a dealt card's place. New cards are drawn over pins.

With no moved pin the deal is unchanged: pins take `limit` places first, and `places` is null.

The pin control (`ui/pin/`: `PinButton`, `PinHost` and `PinStepper`, which steps a pin from not pinned to alerts to quiet and back; no sheet), the "Why these cards?" sheet (`ui/table/InterestSheet.kt`) and the deck sheet (`ui/table/DeckSheet.kt`, task 534: Featured or a downloaded pack, all of it or one team; opened from the overflow's "Choose deck" or the deck note beside the deck) wrap a screen as hosts. The deck choice is kept in `SettingsRepository.deck`. A card whose athlete has `reviewed: false` carries the search's "Unreviewed" tag on the table; holding a card on the table or in search steps its pin, as the overlay's pin button does, through the overlay ViewModel's `PinStepper`.

## Test fixtures
- `shared/src/androidHostTest/resources/fixtures/index.json` and `fixtures/soccer/pack.json`: a three-athlete pack.
- `fixtures/wc2026/index.json` and `fixtures/soccer/wc2026.json`: the fixture index with one `extra_packs` entry, and a five-player World Cup 2026 pack (four teams, Messi also in the featured fixture pack).
- `fixtures/wikidata/`: recorded `wbgetentities` and search responses for the mapper and API tests. A brief that needs a new recording names the athlete and the request.
