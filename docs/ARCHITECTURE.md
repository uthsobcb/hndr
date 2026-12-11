# Architecture

Single Gradle module, organised by package. MVVM: Compose screens observe `StateFlow`s from Hilt
ViewModels (`collectAsStateWithLifecycle`), and ViewModels call repositories. Room is the source of
truth for everything the user owns.

```
dev.uthsob.hndr
├── app/di, app/navigation   Hilt module, NavHost + bottom bar (type-safe @Serializable routes)
├── core/database            Room entities, DAOs, database (schema exported to app/schemas)
├── core/network             SSRF-guarded OkHttp for third-party hosts, connectivity monitor
├── core/designsystem        Theme, colors, typography, shared components, haptics
├── core/common              Formatting, URL helpers, safe HTML → native text blocks, intents
├── data/remote              Retrofit HN API + DTOs
├── data/mapper              DTO → entity mapping (drops deleted/dead/non-story items)
├── data/metadata            Open Graph parser, reader-mode article extractor
├── data/repository          StoryRepository, LibraryRepository, SettingsRepository, backup codec
├── domain/model             Enums, settings, pure deck logic (unseen ids, daily deck, day bucketing)
└── feature/*                One package per screen: VM + Compose UI
```

### Decisions

- **No use-case layer or repository interfaces.** Each repository has one implementation; tests use
  real repositories over an in-memory Room database and a fake `HnApi`, which tests more real code
  than mocks would.
- **Entities double as UI models** (`StoryEntity`, `LibraryItem`). A parallel domain model would only
  copy fields.
- **One polymorphic `HnItemDto`.** The HN API returns a single item shape for story/comment/job/poll,
  distinguished by `type`; separate DTO classes would need a custom polymorphic decoder for no gain.
- **Settings are one JSON value in DataStore** (`Settings` data class). Unknown or invalid values
  fall back to defaults.
- **WorkManager is not used.** Nothing needs to run in the background, so the app does no polling.

## Discovery pipeline

1. `feedIds(feed)` fetches the id list (network first, then the cached list in `feed_cache`).
2. `unseenIds` drops saved and swiped ids (all swiped ids when *Hide dismissed* is on) and keeps
   feed order.
3. The first 5 stories load right away, then batches of 10 whenever fewer than 6 cards remain.
   `loadStories` reuses cached rows fetched in the last 10 minutes and caps concurrent item
   requests at 8 with a shared semaphore. It retries I/O errors twice with backoff and falls back
   to a stale cached row when offline.
4. Open Graph metadata is fetched lazily for the top three cards only, cached in
   `article_metadata`, and never blocks a card.

### Swipe system (`feature/discover/SwipeCard.kt`)

Built on `detectDragGestures` with an `Animatable<Offset>` and a `VelocityTracker`.

- Rotation is proportional to horizontal offset. Downward drags are damped (there's no "down" action).
- On release, the card completes a swipe if it passed `width × threshold` (Settings › Swipe
  sensitivity), or was flicked past 1100 dp/s after already moving 8% of the width in that direction.
  Otherwise it springs back carrying the release velocity.
- The swipe direction is horizontal when |x| ≥ 0.8·|y|, so diagonal drags resolve predictably.
- `SwipeCardState.exiting` locks a card the moment its exit starts: gestures, buttons and
  accessibility actions can't fire twice, and the ViewModel also de-duplicates by story id.
- The action buttons and TalkBack custom actions call `CardStackState.swipe()`, which drives the
  same animation as a gesture.
- Undo puts the card back on top and animates it in from the side it left.

### Swipe persistence and undo

`recordSwipe` runs in one transaction: upsert the story, then insert a `swipe_history` row
recording whether the story was already saved, then insert the bookmark if this is a save.
`undoLastSwipe` deletes the latest history row and removes the bookmark only if that swipe
created it. Writes and undo share a mutex in the ViewModel, so an undo can't overtake an
in-flight save. If a write fails, the card goes back into the deck and the user sees a message.

## Database (v1)

| Table | Key | Notes |
|---|---|---|
| `stories` | id | Cached HN stories. `kids` stored as CSV |
| `saved_stories` | storyId → stories (cascade) | read / archived / last opened |
| `swipe_history` | auto id | Index on storyId and timestamp. No FK, so history survives a cache clear |
| `collections` | auto id | Unique name index |
| `collection_stories` | (collectionId, storyId) | FKs to collections and saved_stories, both cascade |
| `article_metadata` | storyId | Failures cached for 24 h |
| `reading_history` | auto id | `completed` is set only when reader mode reaches the end |
| `daily_decks` | ISO local date | Records "continue past today's deck" |
| `feed_cache` | feed | Last id list for offline use |

Deleting a collection removes its memberships only. Removing a bookmark also removes its
memberships. Destructive migration fallback is off: add a `Migration` to
`HackerDeckDatabase.MIGRATIONS` and a step to `MigrationTest` when the schema changes.

### Daily deck

Daily progress is counted from `swipe_history` between local midnights (`dayBounds`, so 23- and
25-hour DST days are handled). The date is re-read on resume and after every swipe.

## Comments

`CommentTree` is an immutable value object. Each parent loads its children one page at a time
(20 top-level comments, 10 replies) through the same bounded item loader. Top-level pages load as
they scroll into view; replies load on tap. A page stops at the first failed item, so HN ordering
is kept and a retry resumes exactly there. Deleted or dead comments are shown only when they have
replies. Comments stay in a 600-item in-memory LRU cache and are not persisted.

## Untrusted content

All HN and article HTML goes through jsoup's `Safelist` and is rendered as native `Text` blocks,
with no WebView anywhere in the app. Only http(s) links become clickable, and they open in Custom
Tabs. Fetches to third-party hosts (metadata, reader mode, images via Coil) use a separate OkHttp
client:

- no cookie jar and short timeouts;
- a DNS resolver plus a network interceptor that reject loopback, private, link-local, CGNAT, ULA
  and multicast addresses on every connection, including each redirect hop;
- a size cap of 512 KB for metadata and 2 MB for reader mode;
- no retry after 401, 403, 429 or 451 responses.
