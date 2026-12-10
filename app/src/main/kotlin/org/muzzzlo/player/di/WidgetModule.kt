package org.muzzzlo.player.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.muzzzlo.player.core.model.NowPlayingWidget
import org.muzzzlo.player.widget.AppNowPlayingWidget

@Module
@InstallIn(SingletonComponent::class)
internal abstract class WidgetModule {
    @Binds
    abstract fun widget(impl: AppNowPlayingWidget): NowPlayingWidget
}
