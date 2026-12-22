package top.yeetfactory.health.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/** Averages over one week, for Trends. */
data class Week(
    val start: LocalDate,
    val resting: Double?,
    val sleep: Int?,
    val steps: Int?,
    val active: Int,
)

/**
 * Everything the app knows, at one moment, with the questions the screens and widgets ask. It never changes: new data
 * makes a new one, so what's worked out once is kept.
 */
class Health(
    val now: LocalDateTime,
    val zone: ZoneId,
    val settings: Settings,
    allDays: List<Day>,
    allNights: List<Night>,
    allWorkouts: List<Workout>,
    allWeights: List<Weight>,
    val sources: List<Source> = emptyList(),
    val lastBeat: LastBeat? = null,
    /** When the app last read Health Connect. */
    val syncedAt: Long? = null,
) {
    val today: LocalDate = now.toLocalDate()
    val days: Map<LocalDate, Day> = allDays.associateBy { it.date }
    val nights: Map<LocalDate, Night> = Sleep.main(Sleep.distinct(allNights))
    val workouts: List<Workout> = Workouts.distinct(allWorkouts)
    val weights: List<Weight> = allWeights.sortedBy { it.time }
    val zones: Zones = Zones.forPerson(settings.birthYear?.let { today.year - it }, allWorkouts.mapNotNull { it.highest }.maxOrNull())
    val nowSlot: Int = slotOf(now)

    val isEmpty: Boolean get() = days.values.all { it.isEmpty } && nights.isEmpty() && workouts.isEmpty()
    val hasHeart: Boolean by lazy { settings.device != DeviceKind.PHONE || days.values.any { it.hasHeart } }

    fun day(date: LocalDate): Day = days[date] ?: Day(date)

    fun night(date: LocalDate): Night? = nights[date]

    fun workoutsOn(date: LocalDate): List<Workout> = workouts.filter { it.day(zone) == date }

    /** The [count] days before [date], leaving out ones with nothing in them. */
    fun before(
        date: LocalDate,
        count: Int = MONTH,
    ): List<Day> = (1L..count).mapNotNull { days[date.minusDays(it)] }.filterNot { it.isEmpty }

    val usualHeart: UsualDay by lazy { UsualDay.heart(before(today)) }
    val usualSteps: UsualDay by lazy { UsualDay.steps(before(today)) }

    val week: List<LocalDate> = (6L downTo 0).map { today.minusDays(it) }

    // ---- Signals and readiness

    /** Four nights in five land in here, so a value outside it is worth a look. */
    fun range(
        signal: Signal,
        date: LocalDate = today,
    ): Range? = Range.of(before(date).mapNotNull { signal.of(it) }, 0.1, 0.9)

    /** The latest day with a value, no more than two days back. An older one says nothing about now. */
    fun latest(signal: Signal): Day? = (0L..2).map { day(today.minusDays(it)) }.firstOrNull { signal.of(it) != null }

    private val scores = mutableMapOf<LocalDate, Readiness?>()

    fun readiness(date: LocalDate): Readiness? =
        scores.getOrPut(date) {
            val before = before(date)
            Readiness.of(
                day = day(date),
                before = before,
                night = night(date),
                sleepGoal = settings.sleepGoal,
                load = days[date.minusDays(1)]?.let { Active.minutes(it, zones) },
                usualLoad = before.map { Active.minutes(it, zones).toDouble() }.takeIf { it.size >= Range.ENOUGH }?.average(),
            )
        }

    val usualReadiness: Int? by lazy { median((1L..14).mapNotNull { readiness(today.minusDays(it))?.score?.toDouble() })?.roundToInt() }

    // ---- Sleep

    val recentNights: List<Night> by lazy { (0L..<MONTH).mapNotNull { night(today.minusDays(it)) } }
    val usualBedtime: Int? by lazy { Sleep.usualBedtime(recentNights, zone) }
    val bedBy: Int? by lazy { Sleep.bedBy(recentNights, settings.sleepGoal, zone) }

    // ---- Movement

    fun active(date: LocalDate): Int = days[date]?.let { Active.minutes(it, zones) } ?: 0

    /** From Monday, or whichever day starts the week, up to today. */
    fun weekSoFar(firstDay: DayOfWeek): List<LocalDate> {
        val start = today.with(TemporalAdjusters.previousOrSame(firstDay))
        return (0L..6).map { start.plusDays(it) }
    }

    fun activeThisWeek(firstDay: DayOfWeek): Int = weekSoFar(firstDay).sumOf { active(it) }

    /** The slot the step goal was reached in, if it was. */
    fun goalSlot(date: LocalDate): Int? = day(date).climb().indexOfFirst { it >= settings.stepGoal }.takeIf { it >= 0 }

    // ---- Longer views

    /** Up to [count] whole weeks back from today, oldest first, leaving out the empty ones at the start. */
    fun weeks(count: Int = 12): List<Week> =
        (count - 1 downTo 0)
            .map { back ->
                val end = today.minusDays(back * 7L)
                val dates = (6L downTo 0).map { end.minusDays(it) }
                val found = dates.mapNotNull { days[it] }.filterNot { it.isEmpty }
                Week(
                    start = dates.first(),
                    resting = found.mapNotNull { it.resting }.takeIf { it.isNotEmpty() }?.average(),
                    sleep =
                        dates
                            .mapNotNull { nights[it]?.asleepMinutes }
                            .takeIf { it.isNotEmpty() }
                            ?.average()
                            ?.roundToInt(),
                    // Today isn't over, so it would drag its week down.
                    steps =
                        found
                            .filter { it.date != today && it.totalSteps > 0 }
                            .takeIf { it.isNotEmpty() }
                            ?.map { it.totalSteps }
                            ?.average()
                            ?.roundToInt(),
                    active = dates.sumOf { active(it) },
                )
            }.dropWhile { it.resting == null && it.sleep == null && it.steps == null }

    /** Days with a real workout, for finding patterns. */
    val workoutDays: Set<LocalDate> by lazy { workouts.filter { it.minutes >= 20 }.map { it.day(zone) }.toSet() }

    val sleepAfterWorkout: Difference? by lazy {
        Insights.compare(nights.values.toList(), { it.asleepMinutes.toDouble() }) { it.day.minusDays(1) in workoutDays }
    }

    val restingAfterShortNight: Difference? by lazy {
        val known = days.values.filter { it.date in nights }
        Insights.compare(known, { it.resting?.toDouble() }) { nights.getValue(it.date).asleepMinutes < settings.sleepGoal - 75 }
    }

    fun movers(signal: Signal) = Insights.movers(signal, days, nights, workoutDays, settings.sleepGoal, zone)

    // ---- Devices

    val band: Source? by lazy { sources.filter { it.kind == DeviceKind.BAND || it.kind == DeviceKind.WATCH }.maxByOrNull { it.lastSeen } }

    /** Seconds since the band last measured a heartbeat that reached this phone. */
    fun silence(): Long? = lastBeat?.let { now.atZone(zone).toEpochSecond() - it.time }

    companion object {
        const val MONTH = 30
    }
}
