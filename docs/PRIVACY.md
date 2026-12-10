# Privacy

HackerDeck has no accounts, ads, analytics SDKs, tracking identifiers or server of its own.
It requests only `INTERNET`, `ACCESS_NETWORK_STATE` and `VIBRATE`.

## Stored on the device

These stay in the app's private storage and are excluded from Android cloud backup
(`allowBackup=false`): saved stories, read and archive state, collections, swipe history, reading
history, daily deck state, cached feeds, cached stories, cached previews and settings.
Settings › Data and privacy can export, import or clear them.

## Sent over the network

| Destination | When | What they see |
|---|---|---|
| `hacker-news.firebaseio.com` (HTTPS) | Loading feeds, stories, comments, profiles | Your IP address and which items you load |
| Linked article sites | With *Article previews* on: one page fetch per card shown, plus its image and icon | Your IP address, a generic user agent, that the page was requested |
| Your browser (Custom Tabs) | Opening an article or HN link | Whatever that browser normally shares |

No cookies or credentials are sent with preview requests. Those requests are refused for non-web
URLs, private or local network addresses and plain HTTP. HackerDeck doesn't make you anonymous: the
services above see ordinary network information, as with any browser visit.

## Imports

Backup files are size-limited (20 MB) and schema-checked. Invalid URLs are dropped and over-long
fields are truncated. A failed import leaves existing data untouched.
