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

## MusicBrainz for one track (2.8.8)

- `/ws/2/recording?query=recording:"…" AND artist:"…"&fmt=json&limit=10`: only the title and the first artist go
  out (a track with guests is still found by its main artist), quotes and backslashes escaped.
- `MusicBrainzJson` reads the answer: artists from `artist-credit` one by one as credited (decision 3, no split of a
  string), the place on the release (`media[0]`: disc position, track number, track count; `medium-count` when the
  answer has it), the year of the release, else of the first release; up to three tags with the most votes as genres,
  each word capitalised (assistant's decision).
- `MbMatching`: one row per recording and release, recordings within ±3 s of the track first, then the others, then
  those without a length; at most 20 rows.
- The chosen row fills the draft as an unsaved change (`filledFrom`): a field MusicBrainz says nothing about keeps
  the draft, the lyrics and the cover are not touched. "Undo MusicBrainz" brings back the draft from before the first
  row was taken. With "Cover from Cover Art Archive" on, `front-1200` of the release is shown and taken into the
  editor by "Use this cover". The file is written only by "Save", through the safe operation.

- MusicBrainz often answers "busy" (503): such a JSON request is sent once more at the pace of the service (found
  on the phone, task 2.8.12). Two busy answers in a row are shown as a failure.

## MusicBrainz for an album (2.8.9)

- The pencil menu of an album card has "Tags from MusicBrainz", which opens its own screen (`tagEditorAlbumMb/{id}`
  in `feature:tag-editor`); the consent is asked there, so `feature:library` does not know about the network. "No"
  closes the screen.
- `/ws/2/release?query=release:"…" AND artist:"…"`: the album and its artist (the album artist tag, else the first
  artist most files share). The number of tracks is not a filter of the query, it orders the list: releases with as
  many tracks as the album has files come first, so a partial album still finds its release.
- The chosen release is read with `/ws/2/release/{id}?inc=recordings+artist-credits`. `AlbumMatching` pairs files by
  disc and track number (no disc number counts as disc 1); a pair by number is dropped only when both the length
  (±3 s) and the title differ. The files left over pair by the same title (letters and digits, any case, Cyrillic
  too) when the length fits. Files not on the release and tracks of the release not in the library are listed apart.
- The review is the confirmation: a row "was → will be" per file with a switch (a file that would not change starts
  off). `AlbumTagEdits.editFor` gives a file the title and artists of its track, album, album artists and year of the
  release, track and disc with their totals; genres and lyrics stay. One cover of the release for all checked files
  is optional.
- "Apply" writes through `AlbumWriter`, the write loop of the album editor moved into its own class (one permission
  request, one file at a time through the safe operation, the files written before a failure restored, the cover
  too).

## Lyrics from lrclib.net (2.8.10)

- With artist, album and length known the app asks `/api/get` for the exact recording; when that has nothing, it asks
  `/api/search` by title and first artist and takes only recordings within ±3 s (`LyricsChoice.best`): synchronised
  lyrics before plain before "instrumental", then the closest length. `LrclibJson` reads both answers.
- Lyrics are written into the lyrics tag through the safe operation; no `.lrc` file is created. What the player shows
  afterwards follows decision 016, so a `.ttml` file next to the track still wins.
- Tag editor: "Find lyrics online" under the lyrics field; "Use" in the preview fills the field as an unsaved change,
  and only "Save" writes the file, as with MusicBrainz.
- Player: the lyrics button now also works for a track without lyrics and opens an empty state with "Find lyrics
  online"; changing the track still shows the cover. The button opens the screen `lyricsFind/{id}`, whose "Save"
  writes at once: the preview is the confirmation.
- Picked tracks: `lyricsBatch/{ids}`. First every track without lyrics is searched, then one permission is asked for
  exactly the files to write, and they are written one at a time. There is no preview, so only the ±3 s rule decides.
  A file that fails does not undo the others. "Stop" during the search still writes what was found; during the write
  it ends it. Three failed requests in a row end the search. The screen waits for "Start" unless the confirmation
  before writing is switched off in the settings (agent's decision).
- The selection bar has room for three buttons, so "Rename files" and "Find lyrics" moved behind "More" (agent's
  decision).

## lrc.red (2.8.11): not used

Checked 2026-12-11. [lrc.red/api](https://lrc.red/api) is free on two conditions: a `User-Agent` naming the app with
a link **and an email address**, and a link back to lrc.red wherever its data is shown; requests are rate limited, no
key is needed. No terms of use and no licence of the lyrics were found. Its TTML has the structure of the files of
Apple Music with the namespace renamed (our reading of the format, not a statement of the site), which suggests the
service may have no rights to the lyrics. The owner decided not to connect it.
