package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class SoundSettingsTest {
    @ParameterizedTest(name = "tuning slider at {0} Hz gives {1} Hz")
    @CsvSource(
        "440.0, 440",
        "440.9, 440",
        "439.1, 440",
        "441.0, 441",
        "438.6, 439",
        "432.4, 432",
        "431.2, 432",
        "433.0, 433",
        "430.9, 431",
        "414.0, 415",
        "470.0, 466",
        "415.0, 415",
        "466.0, 466",
    )
    fun `the tuning slider snaps to 432 and 440 Hz and stays in range`(
        raw: Float,
        expected: Int,
    ) {
        assertEquals(expected, SoundSettings.snapTuning(raw))
    }

    @ParameterizedTest(name = "speed slider at {0} gives {1}")
    @CsvSource(
        "100.0, 100",
        "96.0, 100",
        "104.0, 100",
        "95.9, 95",
        "104.1, 105",
        "122.4, 120",
        "123.0, 125",
        "50.0, 50",
        "40.0, 50",
        "200.0, 200",
        "230.0, 200",
    )
    fun `the speed slider snaps to 1x, keeps the step and stays in range`(
        raw: Float,
        expected: Int,
    ) {
        assertEquals(expected, SoundSettings.snapSpeed(raw))
    }

    @Test
    fun `the defaults play as recorded`() {
        val sound = SoundSettings()

        assertTrue(sound.isDefault)
        assertEquals(1f, sound.speed)
        assertEquals(1f, sound.pitch)
    }

    @Test
    fun `without a preset the tuning moves only the pitch`() {
        val sound = SoundSettings(tuningHz = 432, speedHundredths = 150)

        assertEquals(1.5f, sound.speed)
        assertEquals(432f / 440f, sound.pitch, DELTA)
        assertFalse(sound.isDefault)
    }

    @Test
    fun `a preset sets its speed and shifts the pitch on top of the tuning`() {
        val sound = SoundSettings(tuningHz = 432).withPreset(SoundPreset.NIGHTCORE)

        assertEquals(125, sound.speedHundredths)
        assertEquals(1.25f, sound.speed)
        assertEquals(1.25f * 432f / 440f, sound.pitch, DELTA)
    }

    @Test
    fun `slowed plays slower and lower`() {
        val sound = SoundSettings().withPreset(SoundPreset.SLOWED)

        assertEquals(0.8f, sound.speed)
        assertEquals(0.8f, sound.pitch, DELTA)
    }

    @Test
    fun `moving the speed slider drops the preset and returns the pitch to the tuning`() {
        val sound = SoundSettings(tuningHz = 450).withPreset(SoundPreset.NIGHTCORE).withSpeedSlider(131f)

        assertEquals(SoundPreset.NONE, sound.preset)
        assertEquals(130, sound.speedHundredths)
        assertEquals(450f / 440f, sound.pitch, DELTA)
    }

    @Test
    fun `moving the tuning slider keeps the preset`() {
        val sound = SoundSettings().withPreset(SoundPreset.SLOWED).withTuningSlider(432.2f)

        assertEquals(SoundPreset.SLOWED, sound.preset)
        assertEquals(0.8f * 432f / 440f, sound.pitch, DELTA)
    }

    @Test
    fun `pressing the chosen preset again returns to normal speed and keeps the tuning`() {
        val sound = SoundSettings(tuningHz = 432).withPreset(SoundPreset.NIGHTCORE).withPreset(SoundPreset.NONE)

        assertEquals(SoundSettings(tuningHz = 432), sound)
    }

    @Test
    fun `each reset returns its own part only`() {
        val sound = SoundSettings(tuningHz = 432).withPreset(SoundPreset.SLOWED)

        assertEquals(SoundSettings(tuningHz = 432), sound.resetSpeed())
        assertEquals(SoundSettings().withPreset(SoundPreset.SLOWED), sound.resetTuning())
        assertTrue(sound.resetSpeed().resetTuning().isDefault)
    }

    @Test
    fun `stored values out of range or off the step are brought back`() {
        assertEquals(SoundSettings(415, 50), SoundSettings(300, 10).clamped())
        assertEquals(SoundSettings(466, 200), SoundSettings(999, 999).clamped())
        assertEquals(SoundSettings(440, 125), SoundSettings(440, 123).clamped())
        assertEquals(
            SoundSettings(440, 80, SoundPreset.SLOWED),
            SoundSettings(440, 150, SoundPreset.SLOWED).clamped(),
        )
    }

    private companion object {
        const val DELTA = 1e-5f
    }

    @ParameterizedTest(name = "{0} Hz, preset {1} -> {2} tenths of a semitone")
    @CsvSource(
        "440, NONE, 0",
        "440, NIGHTCORE, 39",
        "440, SLOWED, -39",
        "432, NONE, -3",
        "466, NONE, 10",
        "415, NONE, -10",
        "432, NIGHTCORE, 35",
        "466, SLOWED, -29",
        // A hertz off 440 is under half a tenth.
        "439, NONE, 0",
    )
    fun `the pitch shift counts the preset and the tuning in semitones`(
        tuningHz: Int,
        preset: SoundPreset,
        tenths: Int,
    ) {
        val sound = SoundSettings(tuningHz = tuningHz).withPreset(preset)

        assertEquals(tenths, sound.pitchSemitoneTenths)
    }
}
