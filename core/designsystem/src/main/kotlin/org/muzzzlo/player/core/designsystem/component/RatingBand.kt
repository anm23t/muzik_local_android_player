package org.muzzzlo.player.core.designsystem.component

/**
 * The colour group of an album rating (task 2.7.13, owner's decision 2026-12-08). Each group covers whole tenths,
 * so every rating 0.0-10.0 falls into exactly one of them.
 */
enum class RatingBand {
    /** 10.0. */
    PERFECT,

    /** 7.0-9.9. */
    HIGH,

    /** 5.0-6.9. */
    MIDDLE,

    /** 2.0-4.9. */
    LOW,

    /** 0.0-1.9. */
    BOTTOM,
    ;

    companion object {
        private const val PERFECT_FROM = 100
        private const val HIGH_FROM = 70
        private const val MIDDLE_FROM = 50
        private const val LOW_FROM = 20

        /** The group of a rating in tenths; values outside 0..100 are cut to the ends of the scale. */
        fun of(ratingTenths: Int): RatingBand =
            when {
                ratingTenths >= PERFECT_FROM -> PERFECT
                ratingTenths >= HIGH_FROM -> HIGH
                ratingTenths >= MIDDLE_FROM -> MIDDLE
                ratingTenths >= LOW_FROM -> LOW
                else -> BOTTOM
            }
    }
}
