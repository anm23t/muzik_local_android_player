# 016. Which lyrics a track shows: the most detailed

Status: accepted (owner, 2026-12-08), task 2.7.15. Replaces the order of task 2.7.3.

## Problem

A track can carry lyrics in three places: the lyrics tag of the file, a `.ttml` file and a `.lrc` file of the same
name next to it. Since 2.0.7 the tag always won, and the files were read only when the tag was empty (2.7.3 added
`.ttml` before `.lrc`).

A tester had LRC in the tag and a richer TTML file (word times, several voices) in the folder. The player and the
"Sync lyrics" screen both read lyrics through `chooseLyrics`, so both took the LRC, and the TTML was never shown or
synchronised.

## Options

| | Tag always first (before) | Files first | Most detailed wins |
|---|---|---|---|
| Tester's track | LRC from the tag | TTML from the file | TTML from the file |
| Plain text in the tag, LRC file | Plain text | LRC | LRC |
| Rich LRC in the tag, plain `.lrc` file | Tag | Poorer file | Tag |
| Files read per track | Only when the tag is empty | Always | Always, unless the tag is TTML |

## Decision

The most detailed lyrics win (`LyricsDetail`, from most to least):

1. TTML;
2. LRC with word times (any line or backing vocal has them);
3. LRC by lines;
4. plain text.

With equal detail the tag comes first, then the `.ttml` file, then the `.lrc` file. Nothing beats TTML, so once TTML
is found no further file is read. A file that does not parse counts as missing, as before.

The player and "Sync lyrics" keep reading through the same `chooseLyrics`, so they always agree, and the sync screen
writes back to where the chosen lyrics came from (`LyricsTarget.of`).

## Consequences

- One or two small files are read per track even when the tag has lyrics. The lyrics are read only while the big
  player shows them, so the cost is small.
- A track whose tag and files disagree shows the richer text; to make the tag win, remove or empty the file.
