package top.yeetfactory.health.core

import kotlin.math.roundToInt

/** The middle half of what a person normally has. Everything in the app is compared with this, never with other people. */
data class Range(
    val low: Double,
    val middle: Double,
    val high: Double,
) {
    operator fun contains(value: Double): Boolean = value in low..high

    companion object {
        /** Fewer days than this say too little about anyone. */
        const val ENOUGH = 5

        fun of(
            values: List<Double>,
            lower: Double = 0.2,
            upper: Double = 0.8,
        ): Range? {
            if (values.size < ENOUGH) return null
            val sorted = values.sorted()
            return Range(sorted.at(lower), sorted.at(0.5), sorted.at(upper))
        }
    }
}

/** A value between two sorted neighbours. */
internal fun List<Double>.at(share: Double): Double {
    val place = share * (size - 1)
    val below = place.toInt()
    val above = minOf(below + 1, size - 1)
    return this[below] + (this[above] - this[below]) * (place - below)
}

fun median(values: List<Double>): Double? = if (values.isEmpty()) null else values.sorted().at(0.5)

/** The usual shape of a day: one [Range] for each slot, null where there's too little to go on. */
class UsualDay(
    val slots: List<Range?>,
) {
    fun middle(slot: Int): Int? = slots.getOrNull(slot)?.middle?.roundToInt()

    val isKnown: Boolean get() = slots.any { it != null }

    companion object {
        fun heart(days: List<Day>): UsualDay = of(days.filter { it.hasHeart }) { day, slot -> day.heart[slot].takeIf { it > 0 } }

        /** Steps so far through the day. Days when nobody moved at all are days the phone and band were both away. */
        fun steps(days: List<Day>): UsualDay {
            val climbs = days.filter { it.totalSteps > 0 }.associate { it.date to it.climb() }
            return of(days.filter { it.date in climbs }) { day, slot -> climbs.getValue(day.date)[slot] }
        }

        private fun of(
            days: List<Day>,
            value: (Day, Int) -> Int?,
        ): UsualDay {
            val raw = List(SLOTS) { slot -> Range.of(days.mapNotNull { value(it, slot)?.toDouble() }, 0.25, 0.75) }
            return UsualDay(raw.indices.map { smooth(raw, it) })
        }

        /** Averages each slot with its neighbours, because thirty days leave single slots spiky. */
        private fun smooth(
            raw: List<Range?>,
            slot: Int,
        ): Range? {
            if (raw[slot] == null) return null
            val near = (slot - 2..slot + 2).mapNotNull { raw.getOrNull(it) }
            return Range(near.map { it.low }.average(), near.map { it.middle }.average(), near.map { it.high }.average())
        }
    }
}
