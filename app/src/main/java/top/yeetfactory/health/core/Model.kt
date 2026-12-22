package top.yeetfactory.health.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Five-minute slots. Fine enough to show a run, coarse enough to keep years of days on the phone. */
const val SLOTS = 288
const val SLOT_MINUTES = 5

enum class Stage { AWAKE, REM, LIGHT, DEEP }

/** Times are epoch seconds. */
data class StageSpan(
    val stage: Stage,
    val start: Long,
    val end: Long,
) {
    val minutes: Int get() = ((end - start) / 60).toInt()
}

/** One sleep, filed under the day it ended on. */
data class Night(
    val day: LocalDate,
    val start: Long,
    val end: Long,
    val spans: List<StageSpan>,
    val source: String = "",
) {
    /** Some apps only write when a sleep began and ended. */
    val hasStages: Boolean get() = spans.any { it.stage != Stage.AWAKE }

    val asleepMinutes: Int
        get() = if (hasStages) spans.filter { it.stage != Stage.AWAKE }.sumOf { it.minutes } else ((end - start) / 60).toInt()

    fun minutes(stage: Stage): Int = spans.filter { it.stage == stage }.sumOf { it.minutes }

    fun stageAt(time: Long): Stage? = spans.firstOrNull { time >= it.start && time < it.end }?.stage

    fun covers(time: Long): Boolean = time in start..<end
}

/** Everything known about one calendar day. A missing value is null, never zero. */
data class Day(
    val date: LocalDate,
    /** Average beats a minute in each five-minute slot, 0 where nothing was recorded. */
    val heart: IntArray = IntArray(SLOTS),
    /** Steps taken in each five-minute slot. */
    val steps: IntArray = IntArray(SLOTS),
    val distance: Double? = null,
    val energy: Double? = null,
    val resting: Int? = null,
    val hrv: Double? = null,
    val breathing: Double? = null,
    val skin: Double? = null,
    val lowest: Int? = null,
    val highest: Int? = null,
) {
    val totalSteps: Int get() = steps.sum()
    val hasHeart: Boolean get() = heart.any { it > 0 }
    val wornMinutes: Int get() = heart.count { it > 0 } * SLOT_MINUTES
    val isEmpty: Boolean get() = !hasHeart && totalSteps == 0 && resting == null && hrv == null

    /** Steps so far at the end of each slot. */
    fun climb(): IntArray {
        var sum = 0
        return IntArray(SLOTS) { slot ->
            sum += steps[slot]
            sum
        }
    }

    override fun equals(other: Any?): Boolean =
        this === other ||
            (
                other is Day && date == other.date && heart.contentEquals(other.heart) && steps.contentEquals(other.steps) &&
                    rest == other.rest
            )

    private val rest get() = listOf(distance, energy, resting, hrv, breathing, skin, lowest, highest)

    override fun hashCode(): Int = date.hashCode() * 31 + heart.contentHashCode()
}

data class GeoPoint(
    val time: Long,
    val lat: Double,
    val lng: Double,
)

/** A heart rate at a moment, in epoch seconds. */
data class Beat(
    val time: Long,
    val bpm: Int,
)

data class Workout(
    val id: String,
    val start: Long,
    val end: Long,
    val kind: WorkoutKind,
    val title: String? = null,
    val source: String = "",
    val distance: Double? = null,
    val energy: Double? = null,
    val beats: List<Beat> = emptyList(),
    val route: List<GeoPoint> = emptyList(),
) {
    val minutes: Int get() = ((end - start) / 60).toInt()
    val average: Int? get() =
        beats
            .takeIf { it.isNotEmpty() }
            ?.map { it.bpm }
            ?.average()
            ?.toInt()
    val highest: Int? get() = beats.maxOfOrNull { it.bpm }

    fun day(zone: ZoneId): LocalDate = Instant.ofEpochSecond(start).atZone(zone).toLocalDate()
}

enum class WorkoutKind(
    val label: String,
    /** Whether pace says more than speed or time alone. */
    val paced: Boolean = false,
    /** Whether getting somewhere is the point. Badminton covers ground too, but nobody counts it in kilometres. */
    val travels: Boolean = paced,
) {
    RUN("Run", true),
    WALK("Walk", true),
    HIKE("Hike", true),
    RIDE("Ride", travels = true),
    SWIM("Swim", travels = true),
    STRENGTH("Strength"),
    YOGA("Yoga"),
    CARDIO("Cardio"),
    SPORT("Sport"),
    OTHER("Workout"),
}

data class Weight(
    val time: Long,
    val kg: Double,
)

enum class DeviceKind(
    val label: String,
    val example: String,
    val gives: String,
) {
    BAND("Band", "Like Fitbit Air", "Heart, sleep, workouts, steps"),
    WATCH("Watch", "Like Pixel Watch", "Heart, sleep, workouts, steps"),
    PHONE("Phone", "Nothing on your wrist", "Steps and workouts"),
}

/** Something that writes to Health Connect. */
data class Source(
    val app: String,
    val model: String,
    val kind: DeviceKind?,
    val lastSeen: Long,
)

/** What the band last said, for "4 min ago". */
data class LastBeat(
    val time: Long,
    val bpm: Int,
)

fun slotOf(time: LocalDateTime): Int = (time.hour * 60 + time.minute) / SLOT_MINUTES

fun Long.at(zone: ZoneId): LocalDateTime = Instant.ofEpochSecond(this).atZone(zone).toLocalDateTime()

/** Minutes from midnight at the start of [day], so 11 pm the evening before is -60. */
fun Long.minutesFrom(
    day: LocalDate,
    zone: ZoneId,
): Int {
    val local = at(zone)
    return ((local.toLocalDate().toEpochDay() - day.toEpochDay()) * 1440 + local.hour * 60 + local.minute).toInt()
}
