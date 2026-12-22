package top.yeetfactory.health.core

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.sqrt

/** A difference between two kinds of day. [apart] is with minus without. */
data class Difference(
    val apart: Double,
    val with: Double,
    val without: Double,
    val days: Int,
)

/** Patterns in a person's own days. They're things that happened together, never proof that one caused the other. */
object Insights {
    /** Fewer days than this on either side is chance, not a pattern. */
    const val ENOUGH = 5

    /**
     * Compares days where [test] holds with the rest. Null when there are too few of either, or when the difference is
     * small next to how much the days vary anyway.
     */
    fun <T> compare(
        items: List<T>,
        value: (T) -> Double?,
        test: (T) -> Boolean,
    ): Difference? {
        val (with, without) =
            items.filter { value(it) != null }.partition(test).let { (a, b) ->
                a.mapNotNull(value) to b.mapNotNull(value)
            }
        if (with.size < ENOUGH || without.size < ENOUGH) return null
        val apart = with.average() - without.average()
        val noise = sqrt(spread(with) / with.size + spread(without) / without.size)
        return Difference(apart, with.average(), without.average(), with.size).takeIf { abs(apart) > noise * 1.6 }
    }

    private fun spread(values: List<Double>): Double =
        values.average().let { mean ->
            values.sumOf { (it - mean) * (it - mean) } /
                (values.size - 1)
        }

    /** What moves [signal]: each habit, and how much higher or lower the signal was the morning after. */
    fun movers(
        signal: Signal,
        days: Map<LocalDate, Day>,
        nights: Map<LocalDate, Night>,
        hard: Set<LocalDate>,
        goal: Int,
        zone: ZoneId,
    ): List<Pair<Habit, Difference>> {
        val all = days.values.filter { signal.of(it) != null }
        return Habit.entries
            .mapNotNull { habit ->
                val known = if (habit.needsNight) all.filter { it.date in nights } else all
                compare(known, signal::of) { habit.test(it.date, nights, hard, goal, zone) }?.let { habit to it }
            }.sortedByDescending { abs(it.second.apart) }
    }

    enum class Habit(
        val label: String,
        val needsNight: Boolean,
    ) {
        LONG_SLEEP("Reaching your sleep goal", true),
        LATE_BED("Going to bed after midnight", true),
        HARD_DAY("A workout the day before", false),
        ;

        fun test(
            date: LocalDate,
            nights: Map<LocalDate, Night>,
            hard: Set<LocalDate>,
            goal: Int,
            zone: ZoneId,
        ): Boolean =
            when (this) {
                LONG_SLEEP -> nights.getValue(date).asleepMinutes >= goal
                LATE_BED -> nights.getValue(date).start.minutesFrom(date, zone) >= 0
                HARD_DAY -> date.minusDays(1) in hard
            }
    }
}
