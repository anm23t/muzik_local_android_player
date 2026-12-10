package org.muzzzlo.player.core.network

/**
 * The `User-Agent` of every request (task 2.8.7): the name of the app, its version and the page of the project, as
 * MusicBrainz asks for. Nothing about the user or the device.
 */
object UserAgent {
    const val PROJECT_PAGE = "https://github.com/anm23t/wuzzzik_muzik_player"

    /** The same project in the GitHub API. */
    const val PROJECT_PAGE_API = "https://api.github.com/repos/anm23t/wuzzzik_muzik_player"

    fun of(versionName: String): String = "WUZZZIK/${versionName.ifBlank { "unknown" }} ( $PROJECT_PAGE )"
}
