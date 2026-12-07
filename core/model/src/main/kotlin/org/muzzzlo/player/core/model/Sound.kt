package org.muzzzlo.player.core.model

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt

/**
 * A preset that changes speed and pitch together, like a record played faster or slower
 * (docs/decisions/015-tuning-and-speed.md).
 *
 * @property speedHundredths the speed the preset plays at, in hundredths; [NONE] has none of its own.
 */
enum class SoundPreset(val speedHundredths: Int) {
    NONE(SoundSettings.DEFAULT_SPEED),
    NIGHTCORE(SoundSettings.NIGHTCORE_SPEED),
    SLOWED(SoundSettings.SLOWED_SPEED),
}

/**
 * Tuning and playback speed (task 2.7.1, decision 015). Stored as whole numbers so the values stay exact, as the
 * rating does in tenths (decision 008).
 *
 * @property tuningHz the pitch of A4 every track is shifted to, [MIN_TUNING_HZ]..[MAX_TUNING_HZ]; 440 leaves the pitch.
 * @property speedHundredths the speed of the slider, [MIN_SPEED]..[MAX_SPEED] in steps of [SPEED_STEP].
 * @property preset a preset sets speed and pitch together; with one chosen, [speedHundredths] is the preset's speed.
 */
data class SoundSettings(
    val tuningHz: Int = DEFAULT_TUNING_HZ,
    val speedHundredths: Int = DEFAULT_SPEED,
    val preset: SoundPreset = SoundPreset.NONE,
) {
    /** True when playback sounds as recorded: 440 Hz, 1.0×, no preset. */
    val isDefault: Boolean get() = this == SoundSettings()

    /** The tuning factor `t = Hz / 440`. */
    val tuningFactor: Float get() = tuningHz.toFloat() / DEFAULT_TUNING_HZ

    /** The playback speed: the preset's speed with a preset, otherwise the slider's. */
    val speed: Float
        get() = (if (preset == SoundPreset.NONE) speedHundredths else preset.speedHundredths) / HUNDRED

    /** The pitch factor: the tuning alone without a preset, the preset's speed times the tuning with one. */
    val pitch: Float
        get() = if (preset == SoundPreset.NONE) tuningFactor else preset.speedHundredths / HUNDRED * tuningFactor

    /**
     * The pitch shift of [pitch] in tenths of a semitone, `12 · log2(pitch)` rounded to the nearest tenth (task
     * 2.7.16): 39 for Nightcore, -39 for Slowed, -3 for 432 Hz, 0 at 440 Hz without a preset. Counted from the whole
     * numbers, so the default is exactly 0.
     */
    val pitchSemitoneTenths: Int
        get() {
            val presetFactor = if (preset == SoundPreset.NONE) 1.0 else preset.speedHundredths / HUNDRED.toDouble()
            val factor = presetFactor * tuningHz / DEFAULT_TUNING_HZ
            return (SEMITONE_TENTHS_PER_OCTAVE * log2(factor)).roundToInt()
        }

    /** The same settings with every value in its range and the speed on its step. */
    fun clamped(): SoundSettings =
        copy(
            tuningHz = tuningHz.coerceIn(MIN_TUNING_HZ, MAX_TUNING_HZ),
            speedHundredths = if (preset == SoundPreset.NONE) stepSpeed(speedHundredths) else preset.speedHundredths,
        )

    /** The tuning set from the slider at [rawHz]: it snaps to 432 and 440 Hz. The preset stays. */
    fun withTuningSlider(rawHz: Float): SoundSettings = copy(tuningHz = snapTuning(rawHz))

    /** The speed set from the slider at [rawHundredths]: it snaps to 1.0× and drops the preset. */
    fun withSpeedSlider(rawHundredths: Float): SoundSettings =
        copy(speedHundredths = snapSpeed(rawHundredths), preset = SoundPreset.NONE)

    /**
     * [chosen] becomes the preset and sets its speed. Choosing [SoundPreset.NONE] (the chip of the chosen preset
     * pressed again) returns to 1.0× without a preset; the tuning stays.
     */
    fun withPreset(chosen: SoundPreset): SoundSettings = copy(speedHundredths = chosen.speedHundredths, preset = chosen)

    /** The tuning back to 440 Hz; the speed and the preset stay. */
    fun resetTuning(): SoundSettings = copy(tuningHz = DEFAULT_TUNING_HZ)

    /** The speed back to 1.0× without a preset; the tuning stays. */
    fun resetSpeed(): SoundSettings = copy(speedHundredths = DEFAULT_SPEED, preset = SoundPreset.NONE)

    companion object {
        const val DEFAULT_TUNING_HZ = 440
        const val MIN_TUNING_HZ = 415
        const val MAX_TUNING_HZ = 466

        /** The tuning many listeners ask for; the slider snaps to it. */
        const val VERDI_TUNING_HZ = 432

        const val DEFAULT_SPEED = 100
        const val MIN_SPEED = 50
        const val MAX_SPEED = 200
        const val SPEED_STEP = 5
        const val NIGHTCORE_SPEED = 125
        const val SLOWED_SPEED = 80

        /** How close to 432 or 440 Hz the tuning slider jumps there, in hertz (exclusive). */
        const val TUNING_SNAP_HZ = 1f

        /** How close to 1.0× the speed slider jumps there, in hundredths (inclusive). */
        const val SPEED_SNAP = 4f

        private const val HUNDRED = 100f

        /** Twelve semitones to the octave, counted in tenths. */
        private const val SEMITONE_TENTHS_PER_OCTAVE = 120

        /** The tuning slider at [rawHz]: whole hertz in range, snapped to 432 and 440. */
        fun snapTuning(rawHz: Float): Int {
            val anchor = listOf(VERDI_TUNING_HZ, DEFAULT_TUNING_HZ).firstOrNull { abs(rawHz - it) < TUNING_SNAP_HZ }
            return anchor ?: rawHz.roundToInt().coerceIn(MIN_TUNING_HZ, MAX_TUNING_HZ)
        }

        /** The speed slider at [rawHundredths]: in range, on the step, snapped to 1.0×. */
        fun snapSpeed(rawHundredths: Float): Int =
            if (abs(rawHundredths - DEFAULT_SPEED) <= SPEED_SNAP) {
                DEFAULT_SPEED
            } else {
                stepSpeed((rawHundredths / SPEED_STEP).roundToInt() * SPEED_STEP)
            }

        private fun stepSpeed(hundredths: Int): Int {
            val stepped = (hundredths.toFloat() / SPEED_STEP).roundToInt() * SPEED_STEP
            return stepped.coerceIn(MIN_SPEED, MAX_SPEED)
        }
    }
}
