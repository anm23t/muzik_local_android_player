package org.muzzzlo.player.core.designsystem.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Default accent: the red of the mockup (DESIGN.md, section 2). */
val DefaultAccent = Color(0xFFCD253E)

/**
 * Fixed colors of the dark-only theme (DESIGN.md, section 2). The accent is not here:
 * it changes with the cover and is read from [MuzzzloTheme.accent].
 */
object MuzzzloColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF0B0B0B)
    val SurfaceElevated = Color(0xFF121212)
    val Outline = Color(0xFF1F1F1F)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFF9CA3AF)

    /** Border of the empty artist photo (mockup node 23:478). */
    val PhotoPlaceholderBorder = TextPrimary.copy(alpha = 0.2f)

    /** Not yet played bars of the waveform (task 1.2.7, no mockup): brighter than [Outline] so the shape shows. */
    val WaveformRest = TextPrimary.copy(alpha = 0.25f)

    /** Darkening at the bottom of a picture cover, so the name over it reads (task 2.7.11, no mockup). */
    val CoverScrim = Color.Black.copy(alpha = 0.75f)

    /** Shadow of dialogs (mockup node 15:111). */
    val DialogShadow = Color.Black.copy(alpha = 0.6f)

    /**
     * Pills of the album rating by its band (task 2.7.13, owner's decision 2026-12-08). Fixed colors: unlike the
     * rest of the red in the interface, they do not follow the accent.
     */
    val RatingPerfect = Color(0xFF16A34A)
    val RatingHigh = Color(0xFF4ADE80)
    val RatingMiddle = Color(0xFFF59E0B)
    val RatingLow = Color(0xFFDC2626)
    val RatingBottom = Color(0xFFFF3B30)
}

/**
 * Accent of the current composition. Provided by [MuzzzloTheme]. It changes on every frame of the color
 * animation, so it is not a static local: only the components that read it are redrawn.
 */
val LocalAccent = compositionLocalOf { AccentColors.from(DefaultAccent) }

/** Above this luminance white on the accent is below 3:1, so content on it turns black. */
private const val LIGHT_ACCENT_LUMINANCE = 0.3f

/** Duration of the accent change when the playing track changes (DESIGN.md, section 4: 300 to 500 ms). */
const val ACCENT_ANIMATION_MS = MuzzzloMotion.ACCENT_MS

/**
 * App theme. Dark only, there is no light variant on purpose (CLAUDE.md, decision 8).
 *
 * @param accent accent color; everything "red" in the interface follows it. A new value fades in over
 *   [ACCENT_ANIMATION_MS] (DESIGN.md, section 4).
 * @param frameStyle framing of the screens ([LocalFrameStyle]).
 * @param typefaces the fonts of the interface (task 2.8.5); the sizes and roles do not depend on them.
 */
@Composable
fun MuzzzloTheme(
    accent: Color = DefaultAccent,
    frameStyle: FrameStyle = FrameStyle.Window,
    typefaces: TypefacePair = TypefacePair.CLASSIC,
    content: @Composable () -> Unit,
) {
    val typography = remember(typefaces) { muzzzloTypography(typefaces) }
    val animated by animateColorAsState(accent, tween(ACCENT_ANIMATION_MS), label = "accent")
    val accentColors = remember(animated) { AccentColors.from(animated) }
    CompositionLocalProvider(LocalAccent provides accentColors, LocalFrameStyle provides frameStyle) {
        MaterialTheme(
            colorScheme = colorSchemeFor(accentColors),
            typography = typography,
            content = content,
        )
    }
}

/** Shortcuts to the theme values, in the style of [MaterialTheme]. */
object MuzzzloTheme {
    val accent: AccentColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAccent.current

    val frameStyle: FrameStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalFrameStyle.current
}

/** Content color on an accent fill: black on a light neutral accent, white otherwise. */
private fun onAccentOf(accent: Color): Color =
    if (accent.luminance() > LIGHT_ACCENT_LUMINANCE) MuzzzloColors.Background else MuzzzloColors.TextPrimary

/** Material 3 scheme for components that are still Material (for example the queue until 1.0.1). */
private fun colorSchemeFor(accent: AccentColors) =
    darkColorScheme(
        primary = accent.accent,
        // A neutral accent of a colorless cover can be almost white (DESIGN.md, section 4).
        onPrimary = onAccentOf(accent.accent),
        primaryContainer = accent.container,
        onPrimaryContainer = MuzzzloColors.TextPrimary,
        // Neutral instead of the Material defaults, for example the inactive slider track.
        secondary = MuzzzloColors.TextSecondary,
        onSecondary = MuzzzloColors.Background,
        secondaryContainer = MuzzzloColors.Outline,
        onSecondaryContainer = MuzzzloColors.TextPrimary,
        tertiary = MuzzzloColors.TextSecondary,
        onTertiary = MuzzzloColors.Background,
        tertiaryContainer = MuzzzloColors.Outline,
        onTertiaryContainer = MuzzzloColors.TextPrimary,
        background = MuzzzloColors.Background,
        onBackground = MuzzzloColors.TextPrimary,
        surface = MuzzzloColors.Background,
        onSurface = MuzzzloColors.TextPrimary,
        surfaceVariant = MuzzzloColors.SurfaceElevated,
        onSurfaceVariant = MuzzzloColors.TextSecondary,
        surfaceContainerLowest = MuzzzloColors.Background,
        surfaceContainerLow = MuzzzloColors.Surface,
        surfaceContainer = MuzzzloColors.SurfaceElevated,
        surfaceContainerHigh = MuzzzloColors.SurfaceElevated,
        surfaceContainerHighest = MuzzzloColors.SurfaceElevated,
        outline = MuzzzloColors.Outline,
        outlineVariant = MuzzzloColors.Outline,
    )
