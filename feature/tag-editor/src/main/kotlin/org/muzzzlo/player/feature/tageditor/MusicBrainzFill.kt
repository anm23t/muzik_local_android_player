package org.muzzzlo.player.feature.tageditor

import org.muzzzlo.player.core.model.MbCandidate

/**
 * The draft with the fields of a MusicBrainz candidate (task 2.8.8): title, artists one by one, album, album
 * artists, year, track and disc with their totals, genres. A field MusicBrainz says nothing about keeps what the
 * draft had; the cover and the lyrics are never touched here. Nothing is written until "Save".
 */
fun TagDraft.filledFrom(candidate: MbCandidate): TagDraft {
    val recording = candidate.recording
    val release = candidate.release
    return copy(
        title = recording.title.ifBlank { title },
        artists = recording.artists.ifEmpty { artists },
        album = release?.title?.takeIf { it.isNotBlank() } ?: album,
        albumArtists = release?.albumArtists?.takeIf { it.isNotEmpty() } ?: albumArtists,
        year = candidate.year?.toString() ?: year,
        trackNumber = release?.trackNumber?.toString() ?: trackNumber,
        trackTotal = release?.trackTotal?.toString() ?: trackTotal,
        discNumber = release?.discNumber?.toString() ?: discNumber,
        discTotal = release?.discTotal?.toString() ?: discTotal,
        genres = recording.genres.ifEmpty { genres },
    )
}
