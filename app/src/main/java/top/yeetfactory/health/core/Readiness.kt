package top.yeetfactory.health.core

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * How ready someone is for a hard day. Health Connect has no such score, so the app works out its own, from the
 * person's own usual numbers only. A normal morning is [START], and each reason moves it up or down.
 */
data class Readiness(
    val score: Int,
    val reasons: List<Reason>,
) {
    data class Reason(
        val kind: Kind,
        val points: Int,
        /** What was measured and what's usual, in the measure's own unit. */
        val value: Double,
        val usual: Double,
    )

    enum class Kind { HRV, RESTING, SLEEP, LOAD }

    val level: Level
        get() =
            when {
                score >= 80 -> Level.READY
                score >= 65 -> Level.NORMAL
                else -> Level.EASY
            }

    enum class Level { READY, NORMAL, EASY }

    companion object {
        const val START = 75

        /**
         * Null until there's a morning to score: HRV or resting heart rate for the day, and enough days before it to
         * know what's usual. [load] is active minutes the day before.
         */
        fun of(
            day: Day,
            before: List<Day>,
            night: Night?,
            sleepGoal: Int,
            load: Int?,
            usualLoad: Double?,
        ): Readiness? {
            val hrv = reason(Kind.HRV, day.hrv, before.mapNotNull { it.hrv }, weight = 7.0, limit = 14)
            val resting =
                reason(Kind.RESTING, day.resting?.toDouble(), before.mapNotNull { it.resting?.toDouble() }, weight = -6.0, limit = 12)
            if (hrv == null && resting == null) return null
            val sleep =
                night?.let {
                    val short = (sleepGoal - it.asleepMinutes) / 60.0
                    val points = if (short > 0) -(short * 7).coerceAtMost(20.0) else (-short * 3).coerceAtMost(4.0)
                    Reason(Kind.SLEEP, points.roundToInt(), it.asleepMinutes.toDouble(), sleepGoal.toDouble())
                }
            val effort =
                if (load == null || usualLoad == null) {
                    null
                } else {
                    val extra = (load - usualLoad) / maxOf(usualLoad, 20.0)
                    Reason(Kind.LOAD, (-extra * 3).coerceIn(-8.0, 2.0).roundToInt(), load.toDouble(), usualLoad)
                }
            val reasons = listOfNotNull(hrv, resting, sleep, effort)
            return Readiness((START + reasons.sumOf { it.points }).coerceIn(1, 100), reasons.sortedByDescending { abs(it.points) })
        }

        private fun reason(
            kind: Kind,
            value: Double?,
            before: List<Double>,
            weight: Double,
            limit: Int,
        ): Reason? {
            val usual = Range.of(before) ?: return null
            if (value == null) return null
            // Half the usual spread is one step. The floor stops a very steady person from being judged on tiny changes.
            val step = maxOf((usual.high - usual.low) / 2, usual.middle * 0.03)
            val points = ((value - usual.middle) / step * weight).roundToInt().coerceIn(-limit, limit)
            return Reason(kind, points, value, usual.middle)
        }
    }
}
