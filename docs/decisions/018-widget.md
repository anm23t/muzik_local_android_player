# 018. Home screen widget on RemoteViews

Status: accepted (owner, 2026-12-11), task 2.8.6.

## Problem

A widget on the home screen with the playing track and the playback buttons, without a new dependency, updated
without timers, working when the app process was killed.

## Options

| | `RemoteViews` and `AppWidgetProvider` | Jetpack Glance |
|---|---|---|
| New dependency | no | yes (Glance, its Compose runtime, WorkManager glue) |
| Layouts by size | `RemoteViews(Map<SizeF, RemoteViews>)` on 12+, options on 8–11 | same underneath |
| Code | XML layouts and one builder | Compose-like, but its own components |

Glance would not make this widget notably simpler, so it is not taken.

## Decision

- Pure rules in `core:model` (`NowPlayingWidget.kt`): `WidgetState`, `WidgetStates.of` (no track gives "Nothing
  playing", the accent of the cover only with the dynamic accent on, otherwise the default red), the progress in
  thousandths, `WidgetLayouts.forHeight` (from 100 dp the large layout, from 220 dp the tall one). The interface `NowPlayingWidget` is bound in
  `app`, so `core:playback` does not know `RemoteViews`.
- `PlaybackService` runs `WidgetDriver`: it redraws on a new track, play and pause, a seek, a timeline change and a
  change of the dynamic accent setting; the cover (`largeTrackCover`) and the accent are looked up once per track.
  No timer: the progress bar stands still between such events. When the service stops, the last track stays on the
  widget, paused.
- `app/widget`: `WidgetViews` builds the layouts (`widget_compact` 4×1, `widget_large` 4×2, `widget_tall` three cells
  and taller, where the cover stands above the texts and grows with the widget; added after 2.8), colors from
  the tokens (`MuzzzloColors`, `DefaultAccent`); colors needed in XML are copies in `values/widget.xml`. The cover is
  cut to 512 px. Before Android 12 the progress bar cannot be colored from code and stays the default red.
- Buttons send `ACTION_MEDIA_BUTTON` to the service, as the buttons of the Media3 notification. A tap on the cover
  or the title opens the app with the big player (`MainActivity.EXTRA_OPEN_PLAYER`); without a track a tap opens the
  app.
- A play command with an empty player (the process was killed) resumes the saved queue through
  `MediaSession.Callback.onPlaybackResumption` (`ResumedQueue`, shared with the restore of the app). It also serves a
  headset and, later, Android Auto (2.8.13).
- The last state lives in memory only: after a restart of the phone the widget says "Nothing playing" until
  something plays.
