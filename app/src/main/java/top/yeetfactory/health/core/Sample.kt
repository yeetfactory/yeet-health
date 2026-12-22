package top.yeetfactory.health.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * An invented person's days, always the same ones. The welcome screen and widget previews use them before there's any
 * real data, and debug builds can fill the app with them for screenshots.
 */
object Sample {
    class Data(
        val days: List<Day>,
        val nights: List<Night>,
        val workouts: List<Workout>,
        val weights: List<Weight>,
        val sources: List<Source>,
        val last: LastBeat,
    )

    fun health(
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        settings: Settings = Settings(),
        length: Int = 40,
    ): Health {
        val now = today.atTime(17, 40)
        val data = data(now, zone, length)
        return Health(now, zone, settings, data.days, data.nights, data.workouts, data.weights, data.sources, data.last, data.last.time)
    }

    fun data(
        now: LocalDateTime,
        zone: ZoneId,
        length: Int,
    ): Data {
        val random = Random(7)
        val today = now.toLocalDate()
        val plans = (0..length).map { back -> plan(today.minusDays(back.toLong()), back, random) }.associateBy { it.date }
        val nights = plans.values.filter { it.date <= today }.map { night(it, zone, random) }
        val workouts =
            plans.values.mapNotNull { plan -> plan.run?.let { workout(plan.date, it, plan.back, zone, random) } }.filter {
                it.end <=
                    now.atZone(zone).toEpochSecond()
            }
        val days = plans.values.map { plan -> day(plan, plans[plan.date.plusDays(1)], now, random) }
        val weights =
            (0..length step 3).map { back ->
                Weight(
                    today
                        .minusDays(back.toLong())
                        .atTime(7, 20)
                        .atZone(zone)
                        .toEpochSecond(),
                    74.2 + back * 0.03 + sin(back * 0.7) * 0.25,
                )
            }
        val moment = now.minusMinutes(4).atZone(zone).toEpochSecond()
        val sources =
            listOf(
                Source("com.fitbit.FitbitMobile", "Fitbit Air", DeviceKind.BAND, moment),
                Source("android", "Pixel 10a", DeviceKind.PHONE, moment - 600),
                Source("com.strava", "", null, moment - 4000),
            )
        return Data(days, nights, workouts, weights, sources, LastBeat(moment, 78))
    }

    private val runDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY)

    private class Plan(
        val date: LocalDate,
        val back: Int,
        /** Minutes from midnight. */
        val bed: Int,
        val wake: Int,
        /** When the run starts, in hours, on days with one. */
        val run: Double?,
        val resting: Int,
        val hrv: Double,
        val weekend: Boolean,
    )

    private fun plan(
        date: LocalDate,
        back: Int,
        random: Random,
    ): Plan {
        val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
        val runs = back == 0 || (back > 1 && date.dayOfWeek in runDays && random.nextDouble() > 0.15)
        val late = back > 0 && !weekend && random.nextDouble() < 0.18
        val bed =
            if (back ==
                0
            ) {
                -62
            } else if (late) {
                45 + random.nextInt(30)
            } else if (weekend) {
                random.nextInt(50)
            } else {
                -85 + random.nextInt(45)
            }
        val wake =
            if (back == 0) {
                423
            } else if (weekend) {
                480 + random.nextInt(45)
            } else {
                390 + random.nextInt(35)
            }
        val short = wake - bed < 400
        val resting = if (back == 0) 54 else (54.6 + back * 0.06 + random.nextDouble(-1.0, 1.0) + if (short) 3 else 0).roundToInt()
        return Plan(
            date = date,
            back = back,
            bed = bed,
            wake = wake,
            run =
                if (!runs) {
                    null
                } else if (back == 0) {
                    16.1
                } else if (weekend) {
                    9.8 + random.nextDouble()
                } else {
                    17.4 + random.nextDouble()
                },
            resting = resting,
            hrv = if (back == 0) 58.0 else 52 + (57 - resting) * 1.6 + random.nextDouble(-2.5, 2.5),
            weekend = weekend,
        )
    }

    private fun night(
        plan: Plan,
        zone: ZoneId,
        random: Random,
    ): Night {
        val midnight = plan.date.atStartOfDay(zone).toEpochSecond()
        val start = midnight + plan.bed * 60L
        val end = midnight + plan.wake * 60L
        val spans = mutableListOf<StageSpan>()
        var at = start
        var cycle = 0

        fun add(
            stage: Stage,
            minutes: Double,
        ) {
            if (minutes < 2 || at >= end) return
            val until = minOf(end, at + (minutes * 60).toLong())
            spans += StageSpan(stage, at, until)
            at = until
        }
        while (at < end) {
            val length = 86 + random.nextInt(18)
            val deep = (0.4 - cycle * 0.12).coerceAtLeast(0.04) * random.nextDouble(0.8, 1.2)
            val rem = 0.1 + cycle * 0.065
            val light = (1 - deep - rem) / 2
            add(Stage.LIGHT, length * light)
            add(Stage.DEEP, length * deep)
            add(Stage.LIGHT, length * light)
            add(Stage.REM, length * rem)
            add(Stage.AWAKE, 3.0 + random.nextInt(3))
            cycle++
        }
        return Night(plan.date, start, end, Sleep.tidy(spans), "com.fitbit.FitbitMobile")
    }

    private fun bump(
        x: Double,
        centre: Double,
        width: Double,
    ) = exp(-((x - centre) / width).let { it * it })

    private fun day(
        plan: Plan,
        next: Plan?,
        now: LocalDateTime,
        random: Random,
    ): Day {
        val until = if (plan.back == 0) slotOf(now) else SLOTS - 1
        val shift = plan.back * 1.3
        val steps =
            IntArray(SLOTS) { slot ->
                val hour = slot / 12.0
                when {
                    slot > until || hour < plan.wake / 60.0 || hour > 22.6 -> 0
                    plan.run != null && hour in plan.run..plan.run + 0.7 -> 640 + random.nextInt(90)
                    hour in 8.1..8.4 && !plan.weekend -> 420 + random.nextInt(80)
                    hour in 12.4..12.8 -> 180 + random.nextInt(200)
                    random.nextDouble() < 0.4 -> random.nextInt(90)
                    else -> 0
                }
            }
        val bed = next?.let { 24 + it.bed / 60.0 } ?: 25.0
        val heart =
            IntArray(SLOTS) { slot ->
                val hour = slot / 12.0
                val asleep = hour < plan.wake / 60.0 || hour > bed
                var bpm = plan.resting + 1.8 * sin(hour * 3.1 + shift) - 1.2 * sin(hour * 1.2 + shift)
                if (!asleep) bpm += 19 + 4 * sin(hour * 1.7 + shift) + 3 * sin(hour * 4.3 + shift)
                if (!plan.weekend) bpm += 26 * bump(hour, 8.25, 0.3)
                bpm += 18 * bump(hour, 12.6, 0.35)
                if (plan.run != null) bpm += 76 * bump(hour, plan.run + 0.4, 0.36)
                if (slot > until) 0 else (bpm + random.nextDouble(-1.2, 1.2)).roundToInt()
            }
        val total = steps.sum()
        return Day(
            date = plan.date,
            heart = heart,
            steps = steps,
            distance = total * 0.735,
            energy = (1650 + total * 0.058) * if (plan.back == 0) 0.86 else 1.0,
            resting = plan.resting,
            hrv = plan.hrv,
            breathing = if (plan.back == 0) 14.2 else 14.4 + random.nextDouble(-0.45, 0.45),
            skin = if (plan.back == 0) 0.1 else random.nextDouble(-0.35, 0.35),
            lowest = plan.resting - 4,
            highest = heart.max(),
        )
    }

    private fun workout(
        date: LocalDate,
        hour: Double,
        back: Int,
        zone: ZoneId,
        random: Random,
    ): Workout {
        val start = date.atStartOfDay(zone).toEpochSecond() + (hour * 3600).toLong()
        val length = 2520L + if (back == 0) 0 else random.nextInt(-600, 900)
        val beats =
            (0..length step 15).map { second ->
                val warm = 1 - exp(-second / 300.0)
                Beat(start + second, (100 + 48 * warm + 5 * sin(second / 90.0) + if (second > length * 0.85) 8 else 0).roundToInt())
            }
        // A lopsided loop around a lake that doesn't exist.
        val route =
            (0..300).map { i ->
                val share = i / 300.0
                val angle = share * 2 * PI
                val reach = 0.0088 * (1 + 0.28 * sin(angle * 2 + 0.6) + 0.12 * sin(angle * 3))
                GeoPoint(
                    start + (length * (share + 0.02 * sin(angle))).toLong(),
                    41.881 + reach * 0.75 * sin(angle),
                    -87.6 + reach * cos(angle) * 1.5,
                )
            }
        return Workout(
            "sample:$date",
            start,
            start + length,
            WorkoutKind.RUN,
            null,
            "com.fitbit.FitbitMobile\ncom.strava",
            length * 2.82,
            length * 0.198,
            beats,
            route,
        )
    }
}
