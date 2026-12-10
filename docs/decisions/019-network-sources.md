# 019. Network: one client, switches, consent

Status: accepted (owner, 2026-12-11), task 2.8.7. Used by 2.8.8–2.8.11.

## Problem

Until 2.8 the only request of the app was the opt-in check for updates. MusicBrainz tags (2.8.8, 2.8.9) and lyrics
from lrclib.net (2.8.10) add more. `CLAUDE.md` forbids network requests without an explicit "on" setting; the app
works offline by default.

## Decision

- Module `core:network` (depends on `core:model` only): `HttpsClient` on `HttpURLConnection` through the interface
  `HttpTransport` (a fake in tests). Only `https` addresses; timeouts 10 s; every request has a size limit (JSON
  1 MB or less, a picture 5 MB); the result is `Ok`, `NotFound`, `RateLimited` (429, 503), `TooLarge` or `Failed`.
  No new dependency.
- JSON is read by the parser of `core:model` (`Json`), as the answer of GitHub already is, not by `org.json`: the
  parsers stay plain Kotlin and run in JVM tests without Android stubs.
- `RateLimiter` keeps the pace of each service with an injected clock: MusicBrainz and the Cover Art Archive one
  request a second (the rule of MusicBrainz), lrclib.net two. Services do not wait for each other.
- `User-Agent`: `WUZZZIK/<version> ( https://github.com/anm23t/wuzzzik_muzik_player )`, as MusicBrainz asks. WUZZZIK
  is the name of the app and of its GitHub project. No data of the user or the device in any request.
- `GithubReleaseSource` moved from `feature:settings` into `core:network` and goes through the client; the check for
  updates works as before (once a day after the user agreed).
- Switches: `OnlineSource` (MUSICBRAINZ, LRCLIB) and `OnlineSourceSwitches` in `core:model`, kept in the DataStore
  file of the settings (`online_musicbrainz`, `online_lrclib`) by `DataStoreOnlineSourceSwitches`. All are off after
  installation. Like the consent to the check for updates, they belong to the device and are not in the backup.
- Settings: the group "Updates" became "Network" with "Check for updates", "Tags from MusicBrainz" (the switch also
  covers covers from the Cover Art Archive) and "Lyrics from lrclib.net". Under each switch a line says what goes
  out: artist, title, album, length (for an album: album, album artist, number of tracks). Files, ratings and
  statistics never do.
- Consent: `ConsentGate` in `core:model`. A network button whose service is off opens the window "Turn on …?"
  (`NetworkConsentDialog` in `core:designsystem`, without a mockup, agent's version) with the same line; "Turn on"
  switches the service on and goes on with the button, closing the window means "no" and nothing is sent. The texts
  of the window are shared strings of the design system, because the settings, the tag editor and the player use
  them.
- Requests only on an action of the user; no background requests for the new services.
