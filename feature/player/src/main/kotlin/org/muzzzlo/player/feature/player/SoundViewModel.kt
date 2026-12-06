package org.muzzzlo.player.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.SoundPreset
import org.muzzzlo.player.core.model.SoundSettings
import javax.inject.Inject

/** What the sound dialog reports back; every change applies at once. */
internal class SoundActions(
    val onTuning: (Float) -> Unit,
    val onSpeed: (Float) -> Unit,
    val onPreset: (SoundPreset) -> Unit,
    val onResetTuning: () -> Unit,
    val onResetSpeed: () -> Unit,
)

/**
 * The tuning and speed controls of the big player (task 2.7.2, decision 015): the "Sound" button and its dialog.
 * Every change is stored at once, the playback service plays it while the slider still moves. The rules are
 * [SoundSettings]; a slider move that ends on the same snapped value stores nothing.
 */
@HiltViewModel
class SoundViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val sound = MutableStateFlow(SoundSettings())

        /** The settings as shown: changes appear here before the store has written them. */
        val state: StateFlow<SoundSettings> = sound.asStateFlow()

        init {
            viewModelScope.launch { settings.settings.collect { sound.value = it.sound } }
        }

        /** The tuning slider moved to [rawHz]. */
        fun onTuningMoved(rawHz: Float) = change { it.withTuningSlider(rawHz) }

        /** The speed slider moved to [rawHundredths]; the preset is dropped. */
        fun onSpeedMoved(rawHundredths: Float) = change { it.withSpeedSlider(rawHundredths) }

        /** A preset chip was pressed: the chosen preset again turns it off. */
        fun onPresetPressed(preset: SoundPreset) =
            change { it.withPreset(if (it.preset == preset) SoundPreset.NONE else preset) }

        fun onResetTuning() = change(SoundSettings::resetTuning)

        fun onResetSpeed() = change(SoundSettings::resetSpeed)

        private fun change(rule: (SoundSettings) -> SoundSettings) {
            val next = rule(sound.value)
            if (next == sound.value) return
            sound.value = next
            viewModelScope.launch { settings.setSound(next) }
        }
    }
