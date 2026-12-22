package top.yeetfactory.health.core

/**
 * Turns heart rate packets into beats at steady moments, so the pulse on screen moves smoothly. A packet arrives about
 * once a second and describes beats that already happened, so what's drawn runs a moment behind the real heart.
 * All times are in seconds.
 */
class Pulse(
    start: Double,
    private val keep: Int = 24,
) {
    data class Moment(
        val time: Double,
        /** Since the beat before. Null when the sensor didn't say, so nothing is made up. */
        val gap: Double?,
    )

    private val waiting = ArrayDeque<Double>()
    private val past = ArrayDeque<Moment>().apply { add(Moment(start, null)) }
    private var steady = 0.8

    val beats: List<Moment> get() = past

    fun hear(
        bpm: Int,
        gaps: List<Double>,
    ) {
        if (bpm > 0) steady = 60.0 / bpm
        waiting += gaps
        // Falling far behind would feel wrong next to a real pulse, so skip ahead.
        while (waiting.size > 4) waiting.removeFirst()
    }

    /** Moves on to [now], and says how many beats passed. */
    fun advance(now: Double): Int {
        var passed = 0
        while (true) {
            val real = waiting.firstOrNull()
            val next = past.last().time + (real ?: steady)
            if (next > now) return passed
            if (real != null) waiting.removeFirst()
            // After a long pause, start again from now rather than racing through missed beats.
            past += Moment(if (now - next > 3) now else next, real)
            if (past.size > keep) past.removeFirst()
            passed++
        }
    }

    companion object {
        /** The height of the drawn pulse, [since] seconds after a beat. Shaped like a heartbeat, but not a medical trace. */
        fun shape(since: Double): Double = bump(since, 0.0, 0.045) + 0.3 * bump(since, 0.17, 0.065) + 0.06 * bump(since, -0.13, 0.04)

        private fun bump(
            x: Double,
            centre: Double,
            width: Double,
        ): Double = kotlin.math.exp(-((x - centre) / width).let { it * it })
    }
}
