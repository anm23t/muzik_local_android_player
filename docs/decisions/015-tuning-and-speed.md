# 015. Tuning and playback speed: Sonic in the Media3 chain

Status: accepted (owner, 2026-12-06), tasks 2.7.1 and 2.7.2

## Problem

Since 0.5 "playback speed and pitch" was deliberately left out (decision 009, `ROADMAP.md`, "Dropped deliberately").
On 2026-12-06 the owner brought back two of them:

- **Tuning**: shift the pitch of every track from the usual A4 = 440 Hz to another reference (432 Hz is the common
  wish), with the tempo unchanged. A slider from 415 to 466 Hz (a semitone down and up).
- **Speed**: a slider from 0.5× to 2.0× that keeps the pitch, plus two presets that change speed and pitch together,
  like a record played faster or slower: **Nightcore** (1.25×) and **Slowed** (0.80×).

A-B repeat stays dropped (no use in ordinary listening), and so do separate roles. Reverb for "slowed + reverb" is
postponed to "Later".

Playback runs on two ExoPlayer decks for crossfade (decision 011); both must sound the same, also during a fade.

## Options

| | `SonicAudioProcessor` in our `TrimChain` | Resampling only | Platform `AudioTrack.setPlaybackParams` |
|---|---|---|---|
| Pitch without tempo (tuning, speed slider) | Yes, time stretching | No: pitch and tempo always move together | Depends on the device |
| Pitch with tempo (presets) | Yes: speed and pitch set to the same factor | Yes | Depends on the device |
| Position, duration | `DefaultAudioSink` maps playout time to media time through the chain | Own mapping | Platform |
| Decks | `setPlaybackParameters` on each deck | Own processor per deck | Two audio tracks to keep in step |
| Dependency | None: part of `media3-exoplayer`, already in the APK | None | None |
| Tests | JVM unit tests of the rules; the processor is Media3's | JVM | Needs a device |

Chosen: **Sonic in `TrimChain`**. It is the only option that covers both the tuning and the presets on every phone,
and it adds nothing to the APK.

## How it works

- **Rules** (`core:model`, pure Kotlin): `SoundSettings` holds the tuning in whole hertz (440 by default), the speed in
  hundredths (100 by default, steps of 5) and the preset (`None`, `Nightcore`, `Slowed`). Hundredths keep the stored
  value exact, as the rating does in tenths (decision 008). The rules give the speed and the pitch factor:
  - tuning factor `t = tuningHz / 440`;
  - without a preset: speed `s` from the slider, pitch `t`;
  - with a preset: speed `p` of the preset, pitch `p × t`.
  The slider snaps to 1.0× and the tuning slider to 432 and 440 Hz. Choosing a preset sets its speed; moving the speed
  slider after that drops the preset and returns the pitch to `t`. "Reset" returns 440 Hz, 1.0× and no preset.
- **Settings**: `SoundSettings` in `AppSettings` (DataStore, backup). Kept between starts. Backups without it read as
  the defaults.
- **Playback** (`core:playback`): `TrimChain` gets a `SonicAudioProcessor` after trimming, ReplayGain and the
  equalizer, as in Media3's own default chain where Sonic is last. `applyPlaybackParameters` now returns what Sonic
  applied instead of `DEFAULT`, and `getMediaDuration` asks Sonic. The frames dropped by trimming are counted before
  Sonic, so their conversion to output time is covered by tests. `PlaybackService` collects the settings and calls
  `setPlaybackParameters` on `CrossfadePlayer`, which passes them to both decks and reports them in its state, so the
  progress on the lock screen and in the notification follows the speed. External controllers do not get the
  command to change the speed: the app's setting is the one source.
- **Time**:
  - statistics count **track time**: the played time of a listen is the real time multiplied by the speed, segment by
    segment when the speed changes during a listen (`ListenSession`). A 4-minute track at 2× counts as 4 minutes,
    and the threshold for a listen works as at 1×. The listen event does not store the speed (no schema change).
  - the sleep timer counts **real time** (it already runs on the monotonic clock).
  - crossfade lasts the same **real time** at any speed: its overlap in track time is the setting multiplied by the
    speed.
  - the progress bar, the waveform and synced lyrics stay in track time; nothing changes for them.
- **Screen** (`feature:player`, no mockup): one round button "Sound" (Lucide `audio-lines`) left of the lyrics
  button, lit with the accent when anything differs from the defaults. It opens a sheet with two sections: tuning
  (value "A4 = 432 Hz", slider, reset) and speed (value "1.25×", slider, chips Nightcore and Slowed, reset).

## Consequences

- Time stretching at the ends of the ranges (0.5×, 2.0×, a semitone of tuning) can sound slightly grainy; this is the
  price of keeping the tempo. The presets and small tuning shifts sound clean.
- The tuning shifts every track by the same factor: a track already recorded at 432 Hz goes to about 424 Hz.
  Detecting the tuning of each track by sound is not planned.
- Sonic costs some CPU per deck while the speed or the pitch differs from 1; at 1× and 440 Hz it is inactive.
- With the playback parameters supported by the chain, speed controls from other apps would work technically; they
  are not exposed (see "Playback").
