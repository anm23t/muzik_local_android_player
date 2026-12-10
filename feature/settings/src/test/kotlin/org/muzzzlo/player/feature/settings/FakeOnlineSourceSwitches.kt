package org.muzzzlo.player.feature.settings

import kotlinx.coroutines.flow.MutableStateFlow
import org.muzzzlo.player.core.model.OnlineSource
import org.muzzzlo.player.core.model.OnlineSourceSwitches

internal class FakeOnlineSourceSwitches : OnlineSourceSwitches {
    override val enabled = MutableStateFlow<Set<OnlineSource>>(emptySet())

    override suspend fun setEnabled(
        source: OnlineSource,
        enabled: Boolean,
    ) {
        this.enabled.value = if (enabled) this.enabled.value + source else this.enabled.value - source
    }
}
