package org.muzzzlo.player.core.network.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.delay
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.MusicBrainzReleases
import org.muzzzlo.player.core.model.MusicBrainzSource
import org.muzzzlo.player.core.model.OnlineLyricsSource
import org.muzzzlo.player.core.model.ReleaseSource
import org.muzzzlo.player.core.network.GithubReleaseSource
import org.muzzzlo.player.core.network.HttpsClient
import org.muzzzlo.player.core.network.LrclibClient
import org.muzzzlo.player.core.network.MusicBrainzClient
import org.muzzzlo.player.core.network.RateLimiter
import org.muzzzlo.player.core.network.UrlConnectionTransport
import org.muzzzlo.player.core.network.UserAgent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class NetworkModule {
    @Binds
    abstract fun releaseSource(impl: GithubReleaseSource): ReleaseSource

    @Binds
    abstract fun musicBrainz(impl: MusicBrainzClient): MusicBrainzSource

    @Binds
    abstract fun musicBrainzReleases(impl: MusicBrainzClient): MusicBrainzReleases

    @Binds
    abstract fun lyrics(impl: LrclibClient): OnlineLyricsSource

    companion object {
        /** One client for the whole app, so the pace of a service holds across screens. */
        @Provides
        @Singleton
        fun client(
            @ApplicationContext context: Context,
            dispatchers: DispatcherProvider,
        ): HttpsClient =
            HttpsClient(
                transport = UrlConnectionTransport(),
                userAgent = UserAgent.of(versionName(context)),
                limiter = RateLimiter(RateLimiter.SERVICE_INTERVALS, System::currentTimeMillis) { delay(it) },
                dispatchers = dispatchers,
            )

        private fun versionName(context: Context): String =
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
}
