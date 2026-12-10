# Features

## Implemented

- **Discover**: six feeds (Top, Latest, Best, Ask, Show, Jobs); native swipe card stack with spring
  and velocity physics, rotation, SAVE/SKIP/DETAILS stamps, configurable threshold, haptics,
  snap-back and duplicate protection; Skip/Undo/Save buttons and TalkBack actions; undo with
  database reversal; batched prefetch; skeleton loading; offline and cached-feed banner; error
  state with retry; "You're all caught up" with four next steps.
- **Daily Deck**: 15, 30, 50 or unlimited stories a day; progress in the header; completion summary
  with an option to keep going; local-timezone and DST-safe day boundaries.
- **Story details**: title, author (with profile sheet), date, domain, points, comments,
  thumbnail and description when available, sanitized HN text (paragraphs, links, italics, code
  blocks, quotes), save, share, add to collection, mark read, open on HN, Custom Tabs.
- **Comments**: native threads with capped indentation and thread lines; paged and lazily loaded
  replies; collapse and expand; retry for failed loads; deleted and flagged comments; user
  profiles; copy link, share, open on HN.
- **Reader mode**: heuristic article extraction, sanitized native rendering, font size, light, dark
  and sepia themes, selectable text, working links, progress bar, completion tracking, fallback to
  the original site.
- **Library**: All, Unread, Read, Archived and Collections views; local search over title, domain
  and author; five sort orders; compact and comfortable layouts; multi-select (mark read, archive,
  add to collection, remove); works offline.
- **Collections**: create, rename and delete; many-to-many; counts; deleting a collection keeps
  its stories.
- **Dismissed review**: restore stories to the deck pool, or save them.
- **Activity**: totals, read share of saved stories, 7-day stacked chart with a text legend,
  per-day breakdown, top saved domains, recently viewed.
- **Settings**: theme, reader appearance and size, default feed, deck size, swipe sensitivity,
  previews, thumbnails, hide dismissed, haptics, reduced motion, onboarding replay; JSON and link
  export, JSON import, clearing dismissed stories, history and cache, full reset (all with
  confirmation); About with licenses, attribution, privacy and disclaimer.
- **Onboarding**: three pages, including interactive tutorial cards that are labelled as samples;
  skippable and replayable.
- **Platform**: light and dark themes, edge-to-edge, splash screen, adaptive and monochrome icon,
  predictive back, max content widths for large screens.

## Tests (50, run on the JVM with Robolectric)

- **Unit**: DTO mapping, feed order and filtering, daily deck rules, DST and midnight bucketing,
  backup validation, metadata parsing, article extraction, private-address guard, comment tree
  paging, failures and collapse, safe HTML parsing.
- **Database and repository**: atomic save and dismiss, undo (including the case where the story
  was already saved), duplicate prevention, deleted items, offline fallback, upsert not deleting
  bookmarks, search with wildcard escaping, filters and sorts, collection relationships, import
  merge, cache clearing, schema v1 validation.
- **Compose UI** (real Discover screen and ViewModel over in-memory Room): swipe right saves, swipe
  left dismisses, swipe up opens details without dismissing, a short drag snaps back, buttons match
  gestures, undo restores the right card, switching feeds respects history, saved data persists,
  empty and error states with retry, comment collapse and expand, theme switching.

## Deferred and limitations

- **Never run on a device.** No emulator or device was available, so the UI has only been checked
  through Robolectric semantics tests. Performance (startup, swipe frame times) hasn't been measured.
  Next steps are a Macrobenchmark module and a baseline profile.
- **No instrumented tests.** Robolectric covers the same flows without a device.
- **Inter isn't bundled.** The app uses the system sans-serif.
- **Reader mode is text only** (images are dropped) and uses a heuristic. It fails cleanly to the
  original site.
- **Articles aren't saved offline.** Only story data and previews are.
- **No robots.txt check** for preview fetches. They are single page loads on the user's behalf, and
  401, 403, 429 and 451 responses are respected. Previews can be turned off.
- **No plain-HTTP previews**, because cleartext traffic is disabled.
- **No two-pane tablet layout.** Content is width-capped and centred.
- **Release signing uses the debug key.** Configure a real keystore before publishing.
- **No comment scores.** The official API doesn't expose them.
