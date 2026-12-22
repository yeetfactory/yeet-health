package top.yeetfactory.health.core

enum class Zone(
    val label: String,
    /** The share of the highest heart rate where the zone begins. */
    val from: Double,
) {
    REST("Rest", 0.0),
    LIGHT("Light", 0.5),
    STEADY("Steady", 0.64),
    HARD("Hard", 0.76),
    PEAK("Peak", 0.9),
    ;

    companion object {
        /** The four zones worth training in, hardest first. */
        val training = listOf(PEAK, HARD, STEADY, LIGHT)
    }
}

/** Heart rate zones around a person's highest heart rate. */
data class Zones(
    val highest: Int,
) {
    fun of(bpm: Int): Zone = Zone.entries.last { bpm >= start(it) }

    fun start(zone: Zone): Int = (highest * zone.from).toInt()

    /** The last heart rate still in [zone]. */
    fun end(zone: Zone): Int = Zone.entries.getOrNull(zone.ordinal + 1)?.let { start(it) - 1 } ?: highest

    /** Seconds in each zone. A gap longer than [gap] means nothing was measured, so it isn't counted. */
    fun seconds(
        beats: List<Beat>,
        gap: Long = 120,
    ): Map<Zone, Long> {
        val total = Zone.entries.associateWith { 0L }.toMutableMap()
        beats.zipWithNext { a, b ->
            val length = b.time - a.time
            if (length in 1..gap) total[of(a.bpm)] = total.getValue(of(a.bpm)) + length
        }
        return total
    }

    companion object {
        /** The usual estimate from age. A higher one seen during a workout wins, because it's real. */
        fun forPerson(
            age: Int?,
            seen: Int?,
        ): Zones = Zones(maxOf(208 - (age ?: 35) * 7 / 10, seen?.takeIf { it <= 215 } ?: 0))
    }
}

/** Minutes that count towards the weekly goal: a heart in at least the steady zone, or without one, brisk steps. */
object Active {
    const val BRISK = 100 * SLOT_MINUTES

    fun minutes(
        day: Day,
        zones: Zones,
    ): Int =
        (0..<SLOTS).count { slot ->
            val bpm = day.heart[slot]
            if (bpm >
                0
            ) {
                bpm >= zones.start(Zone.STEADY) || (day.steps[slot] >= BRISK && bpm >= zones.start(Zone.LIGHT))
            } else {
                day.steps[slot] >=
                    BRISK
            }
        } * SLOT_MINUTES

    /** Minutes with any real movement, for the Steps screen. */
    fun moving(day: Day): Int = day.steps.count { it >= SLOT_MINUTES * 20 } * SLOT_MINUTES
}
