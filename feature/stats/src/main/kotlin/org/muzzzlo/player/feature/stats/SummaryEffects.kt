package org.muzzzlo.player.feature.stats

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

private const val SEED = 2512
private const val GRAIN_POINTS = 700
private const val GRAIN_STROKE = 1.5f

/** A sine moved to 0..1. */
private const val HALF = 0.5f
private const val TWO_PI = (2 * PI).toFloat()

/** How each effect looks; the final slide has its own, more visible set (task 2.6.6). */
private class EffectLook(
    val count: Int,
    val riseSec: Float,
    val driftSec: Float,
    val maxAlpha: Float,
    val minRadius: Float,
    val radiusSpread: Float,
    val grainAlpha: Float,
)

/** Dim specks of dust drifting slowly sideways and up on every ordinary slide. */
private val DustLook =
    EffectLook(
        count = 26,
        riseSec = 90f,
        driftSec = 60f,
        maxAlpha = 0.28f,
        minRadius = 0.003f,
        radiusSpread = 0.007f,
        grainAlpha = 0.04f,
    )

/** Larger, brighter glints rising faster on the final slide. */
private val GlintLook =
    EffectLook(
        count = 30,
        riseSec = 30f,
        driftSec = 0f,
        maxAlpha = 0.8f,
        minRadius = 0.008f,
        radiusSpread = 0.024f,
        grainAlpha = 0.07f,
    )

private const val TWINKLE_MIN_SEC = 3f
private const val TWINKLE_SPREAD_SEC = 4f

/** The band of light that passes over the final slide: once every [SWEEP_EVERY_SEC], [SWEEP_SEC] long. */
private const val SWEEP_EVERY_SEC = 7f
private const val SWEEP_SEC = 2.5f
private const val SWEEP_ALPHA = 0.14f
private const val SWEEP_WIDTH = 0.35f

/** One glint: where it starts in shares of the slide, how big it is and how fast it twinkles. */
private class Glint(
    val x: Float,
    val y: Float,
    val radius: Float,
    val twinkleSec: Float,
    val phase: Float,
)

/**
 * The effect of a slide (task 2.6.6, assistant's decision): every slide has dim drifting dust over a still fine
 * grain; the final slide has its own, more visible one, large glints that rise and twinkle and a band of light that
 * passes over it every few seconds. Radial and linear gradients and points on a canvas, the same on every Android
 * version without AGSL. Positions are fixed by a seed, the motion is a pure function of [timeSec]; it covers the
 * whole screen behind the slides, so nothing cuts it, and the shared picture takes it with the background.
 */
@Composable
internal fun SlideEffect(
    final: Boolean,
    timeSec: () -> Float,
    modifier: Modifier = Modifier,
) {
    val look = if (final) GlintLook else DustLook
    val glints = remember(look) { glints(look) }
    val grain = remember { grain() }
    Canvas(modifier) {
        val time = timeSec()
        drawPoints(
            points = grain.map { Offset(it.x * size.width, it.y * size.height) },
            pointMode = PointMode.Points,
            color = MuzzzloColors.TextPrimary.copy(alpha = look.grainAlpha),
            strokeWidth = GRAIN_STROKE,
        )
        drawGlints(glints, look, time)
        if (final) drawSweep(time)
    }
}

private fun DrawScope.drawGlints(
    glints: List<Glint>,
    look: EffectLook,
    time: Float,
) {
    val longer = max(size.width, size.height)
    for (glint in glints) {
        val y = wrap(glint.y - time / look.riseSec)
        val x = if (look.driftSec > 0f) wrap(glint.x + time / look.driftSec) else glint.x
        val alpha = look.maxAlpha * (HALF + HALF * sin(TWO_PI * time / glint.twinkleSec + glint.phase))
        val centre = Offset(x * size.width, y * size.height)
        val radius = glint.radius * longer
        drawCircle(
            brush =
                Brush.radialGradient(
                    listOf(MuzzzloColors.TextPrimary.copy(alpha = alpha), Color.Transparent),
                    centre,
                    radius,
                ),
            radius = radius,
            center = centre,
        )
    }
}

/** A soft diagonal band of light crossing the slide from left to right, then a pause. */
private fun DrawScope.drawSweep(time: Float) {
    val phase = time % SWEEP_EVERY_SEC
    if (phase > SWEEP_SEC) return
    val progress = phase / SWEEP_SEC
    val span = size.width + size.height
    val centre = -size.height + progress * (span + size.height)
    val half = SWEEP_WIDTH * size.width
    val light = MuzzzloColors.TextPrimary.copy(alpha = SWEEP_ALPHA * sin(PI.toFloat() * progress))
    drawRect(
        brush =
            Brush.linearGradient(
                colors = listOf(Color.Transparent, light, Color.Transparent),
                start = Offset(centre - half, 0f),
                end = Offset(centre + half, size.height * HALF),
            ),
    )
}

/** [value] moved into 0..1, for positions that leave one edge and come back at the other. */
private fun wrap(value: Float): Float = (value % 1f + 1f) % 1f

private fun glints(look: EffectLook): List<Glint> {
    val random = Random(SEED + look.count)
    return List(look.count) {
        Glint(
            x = random.nextFloat(),
            y = random.nextFloat(),
            radius = look.minRadius + random.nextFloat() * look.radiusSpread,
            twinkleSec = TWINKLE_MIN_SEC + random.nextFloat() * TWINKLE_SPREAD_SEC,
            phase = random.nextFloat() * TWO_PI,
        )
    }
}

private fun grain(): List<Offset> {
    val random = Random(SEED + 1)
    return List(GRAIN_POINTS) { Offset(random.nextFloat(), random.nextFloat()) }
}
