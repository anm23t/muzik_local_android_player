package org.muzzzlo.player.core.model

/**
 * A length shown in whole hours and minutes, such as the total length of an album (task 2.7.13).
 *
 * @property hours whole hours, 0 or more.
 * @property minutes the minutes after the hours, 0..59.
 */
data class HoursMinutes(val hours: Long, val minutes: Long) {
    companion object {
        private const val MS_PER_MINUTE = 60_000L
        private const val MINUTES_PER_HOUR = 60L

        /**
         * [totalMs] rounded to the nearest minute, half up, and split into hours and minutes. Anything shorter than
         * a minute but longer than nothing counts as one minute, so a short album never reads "0 min". Null when
         * [totalMs] is 0 or less (no lengths known).
         */
        fun of(totalMs: Long): HoursMinutes? {
            if (totalMs <= 0) return null
            val totalMinutes = ((totalMs + MS_PER_MINUTE / 2) / MS_PER_MINUTE).coerceAtLeast(1)
            return HoursMinutes(totalMinutes / MINUTES_PER_HOUR, totalMinutes % MINUTES_PER_HOUR)
        }
    }
}
