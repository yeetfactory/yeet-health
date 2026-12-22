package top.yeetfactory.health.core

import java.time.LocalDate
import java.time.ZoneId

/** Rules about nights. */
object Sleep {
    /** The night is the day's longest sleep. A nap is any other. */
    fun main(nights: List<Night>): Map<LocalDate, Night> =
        nights.groupBy { it.day }.mapValues { (_, all) -> all.maxBy { it.asleepMinutes } }

    /**
     * Two apps can write the same night. Overlapping sleeps are one night, and the one with stages wins, then the
     * longer one.
     */
    fun distinct(nights: List<Night>): List<Night> {
        val best = compareBy<Night>({ it.hasStages }, { it.asleepMinutes })
        val kept = mutableListOf<Night>()
        for (night in nights.sortedWith(best.reversed())) {
            if (kept.none { night.start < it.end && it.start < night.end }) kept += night
        }
        return kept.sortedBy { it.start }
    }

    /** Puts spans in order, joins touching ones of the same stage and cuts any overlap. */
    fun tidy(spans: List<StageSpan>): List<StageSpan> {
        val out = mutableListOf<StageSpan>()
        for (span in spans.filter { it.end > it.start }.sortedBy { it.start }) {
            val last = out.lastOrNull()
            when {
                last == null -> out += span
                span.end <= last.end -> Unit
                last.stage == span.stage && span.start <= last.end + 60 -> out[out.lastIndex] = last.copy(end = span.end)
                else -> out += span.copy(start = maxOf(span.start, last.end))
            }
        }
        return out
    }

    /** The bedtime in the middle of [nights], in minutes from midnight. Evening times are negative. */
    fun usualBedtime(
        nights: List<Night>,
        zone: ZoneId,
    ): Int? =
        nights.takeIf { it.size >= Range.ENOUGH }?.let { all ->
            median(all.map { it.start.minutesFrom(it.day, zone).toDouble() })?.toInt()
        }

    fun usualWake(
        nights: List<Night>,
        zone: ZoneId,
    ): Int? =
        nights.takeIf { it.size >= Range.ENOUGH }?.let { all ->
            median(all.map { it.end.minutesFrom(it.day, zone).toDouble() })?.toInt()
        }

    /** When to be in bed to sleep [goal] minutes before the usual wake time, with time to fall asleep. */
    fun bedBy(
        nights: List<Night>,
        goal: Int,
        zone: ZoneId,
    ): Int? = usualWake(nights, zone)?.let { (it - goal - FALL_ASLEEP) / 5 * 5 }

    private const val FALL_ASLEEP = 15
}
