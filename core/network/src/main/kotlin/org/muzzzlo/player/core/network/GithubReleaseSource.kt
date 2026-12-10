package org.muzzzlo.player.core.network

import org.muzzzlo.player.core.model.GithubRelease
import org.muzzzlo.player.core.model.ReleaseLookup
import org.muzzzlo.player.core.model.ReleaseSource
import javax.inject.Inject

/**
 * Asks GitHub for the latest release of the project: one HTTPS request for `releases/latest`, which leaves out
 * drafts and pre-releases. It runs only after the user agreed to the check for updates (task 1.1.9); since 2.8.7
 * it goes through [HttpsClient].
 */
internal class GithubReleaseSource
    @Inject
    constructor(
        private val client: HttpsClient,
    ) : ReleaseSource {
        override suspend fun latest(): ReleaseLookup =
            when (
                val result =
                    client.get(
                        LATEST_URL,
                        service = null,
                        MAX_BYTES,
                        accept = "application/vnd.github+json",
                    )
            ) {
                is HttpResult.Ok -> GithubRelease.parse(result.text)?.let(ReleaseLookup::Found) ?: ReleaseLookup.Failed
                HttpResult.NotFound -> ReleaseLookup.NoRelease
                else -> ReleaseLookup.Failed
            }

        private companion object {
            const val LATEST_URL = "${UserAgent.PROJECT_PAGE_API}/releases/latest"
            const val MAX_BYTES = 512 * 1024
        }
    }
