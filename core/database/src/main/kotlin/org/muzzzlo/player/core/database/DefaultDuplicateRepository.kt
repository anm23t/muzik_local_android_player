package org.muzzzlo.player.core.database

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.database.dao.DuplicateCandidateRow
import org.muzzzlo.player.core.database.dao.DuplicateDao
import org.muzzzlo.player.core.database.dao.DuplicateMarksRow
import org.muzzzlo.player.core.database.entity.DismissedDuplicateEntity
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.DuplicateGroup
import org.muzzzlo.player.core.model.DuplicateMarks
import org.muzzzlo.player.core.model.DuplicateRepository
import org.muzzzlo.player.core.model.DuplicateTrack
import org.muzzzlo.player.core.model.Duplicates
import java.time.Clock
import javax.inject.Inject

/** [DuplicateRepository] on the library database (task 2.7.10); the rule itself is [Duplicates]. */
internal class DefaultDuplicateRepository
    @Inject
    constructor(
        private val dao: DuplicateDao,
        private val dispatchers: DispatcherProvider,
        private val clock: Clock,
    ) : DuplicateRepository {
        override fun observeGroups(): Flow<List<DuplicateGroup>> =
            combine(dao.observeCandidates(), dao.observeCandidateArtists(), dao.observeDismissed()) {
                    candidates,
                    artists,
                    dismissed,
                ->
                val byTrack = artists.groupBy { it.trackId }
                val tracks =
                    candidates.map { row ->
                        val own = byTrack[row.id].orEmpty()
                        row.toTrack(own.map { it.name }, own.map { it.artistId }.toSet())
                    }
                Duplicates.groups(tracks, dismissed.toSet())
            }.flowOn(dispatchers.default)

        override suspend fun dismiss(group: DuplicateGroup) =
            withContext(dispatchers.io) { dao.dismiss(DismissedDuplicateEntity(group.key, clock.millis())) }

        override suspend fun moveData(
            fromTrackId: Long,
            toTrackId: Long,
        ) = withContext(dispatchers.io) {
            val removed = dao.marks(fromTrackId) ?: return@withContext
            val keep = dao.marks(toTrackId) ?: return@withContext
            val merged = Duplicates.mergedMarks(keep.toModel(), removed.toModel())
            dao.moveData(
                fromTrackId,
                toTrackId,
                DuplicateMarksRow(merged.ratingTenths, merged.favorite, merged.favoritedAtMs),
            )
        }
    }

private fun DuplicateCandidateRow.toTrack(
    artists: List<String>,
    artistIds: Set<Long>,
) = DuplicateTrack(
    trackId = id,
    title = title,
    titleKey = titleKey,
    artists = artists,
    artistIds = artistIds,
    durationMs = durationMs,
    album = albumTitle,
    format = format,
    bitrate = bitrate,
    fileSize = fileSize,
    folder = relativePath,
    plays = plays,
    uri = uri,
)

private fun DuplicateMarksRow.toModel() = DuplicateMarks(ratingTenths, isFavorite, favoritedAt)
