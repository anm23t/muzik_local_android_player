package org.muzzzlo.player.feature.tageditor

import android.os.SystemClock
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class TagEditorModule {
    @Binds
    abstract fun pictureReader(impl: ContentPictureReader): PictureReader

    @Binds
    abstract fun pictureBytes(impl: ContentPictureReader): PictureBytes

    @Binds
    abstract fun writePermissions(impl: SystemWritePermissions): WritePermissions

    companion object {
        /** The monotonic clock of the sync screen: the time since the boot, sleep included. */
        @Provides
        fun syncClock(): SyncClock = SyncClock(SystemClock::elapsedRealtime)
    }
}
