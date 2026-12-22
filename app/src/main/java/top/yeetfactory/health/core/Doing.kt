package top.yeetfactory.health.core

import java.time.LocalDate
import kotlin.math.abs

/** What someone was most likely doing, from what else was recorded at that moment. */
enum class Doing(
    val label: String,
) {
    ASLEEP("Asleep"),
    TRAINING("Training"),
    MOVING("Moving"),
    RESTING("Resting"),
}

val WorkoutKind.doing: String
    get() =
        when (this) {
            WorkoutKind.RUN -> "Running"
            WorkoutKind.WALK -> "Walking"
            WorkoutKind.HIKE -> "Hiking"
            WorkoutKind.RIDE -> "Riding"
            WorkoutKind.SWIM -> "Swimming"
            else -> "Training"
        }

/** One day, looked at slot by slot. */
class DayView(
    private val health: Health,
    val date: LocalDate,
) {
    val day: Day = health.day(date)
    val isToday: Boolean = date == health.today
    private val start = date.atStartOfDay(health.zone).toEpochSecond()

    /** Sleep before midnight belongs to the next morning's night. */
    private val nights = listOfNotNull(health.night(date), health.night(date.plusDays(1)))
    val workouts: List<Workout> = health.workoutsOn(date)

    fun time(slot: Int): Long = start + slot * SLOT_MINUTES * 60L

    fun slot(time: Long): Int = ((time - start) / (SLOT_MINUTES * 60)).toInt().coerceIn(0, SLOTS - 1)

    fun workoutAt(slot: Int): Workout? = workouts.firstOrNull { time(slot) + SLOT_MINUTES * 60 > it.start && time(slot) < it.end }

    val doing: List<Doing> by lazy {
        List(SLOTS) { slot ->
            val middle = time(slot) + SLOT_MINUTES * 30
            when {
                nights.any { it.covers(middle) } -> Doing.ASLEEP
                workoutAt(slot) != null -> Doing.TRAINING
                day.steps[slot] >= SLOT_MINUTES * 30 -> Doing.MOVING
                else -> Doing.RESTING
            }
        }
    }

    fun word(slot: Int): String = if (doing[slot] == Doing.TRAINING) workoutAt(slot)?.kind?.doing ?: "Training" else doing[slot].label

    /** The last slot with a heart rate, or null when the band was off all day. */
    val lastHeart: Int? = day.heart.indexOfLast { it > 0 }.takeIf { it >= 0 }

    fun nearestHeart(slot: Int): Int? = (0..<SLOTS).filter { day.heart[it] > 0 }.minByOrNull { abs(it - slot) }
}

object Compare {
    /** How [bpm] sits next to what's usual at that time of day. */
    fun heart(
        bpm: Int,
        usual: Int?,
    ): String {
        val apart = bpm - (usual ?: return "")
        return when {
            abs(apart) < 4 -> "about usual for this time"
            apart > 0 -> "$apart above your usual at this time"
            else -> "${-apart} below your usual at this time"
        }
    }

    fun score(
        value: Int,
        usual: Int?,
    ): String {
        val apart = value - (usual ?: return "")
        return if (apart == 0) "Your usual" else "${abs(apart)} ${if (apart > 0) "above" else "below"} usual"
    }
}
