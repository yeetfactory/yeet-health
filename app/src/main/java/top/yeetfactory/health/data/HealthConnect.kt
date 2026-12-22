package top.yeetfactory.health.data

import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.AggregateRecordsGroupedByDurationResponse
import android.health.connect.AggregateRecordsRequest
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.HealthPermissions
import android.health.connect.LocalTimeRangeFilter
import android.health.connect.ReadRecordsRequestUsingFilters
import android.health.connect.TimeInstantRangeFilter
import android.health.connect.changelog.ChangeLogTokenRequest
import android.health.connect.changelog.ChangeLogsRequest
import android.health.connect.datatypes.AggregationType
import android.health.connect.datatypes.Device
import android.health.connect.datatypes.DistanceRecord
import android.health.connect.datatypes.ExerciseSessionRecord
import android.health.connect.datatypes.ExerciseSessionType
import android.health.connect.datatypes.HeartRateRecord
import android.health.connect.datatypes.HeartRateVariabilityRmssdRecord
import android.health.connect.datatypes.InstantRecord
import android.health.connect.datatypes.IntervalRecord
import android.health.connect.datatypes.Record
import android.health.connect.datatypes.RespiratoryRateRecord
import android.health.connect.datatypes.RestingHeartRateRecord
import android.health.connect.datatypes.SkinTemperatureRecord
import android.health.connect.datatypes.SleepSessionRecord
import android.health.connect.datatypes.StepsRecord
import android.health.connect.datatypes.TotalCaloriesBurnedRecord
import android.health.connect.datatypes.WeightRecord
import android.os.OutcomeReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import top.yeetfactory.health.core.Beat
import top.yeetfactory.health.core.DeviceKind
import top.yeetfactory.health.core.GeoPoint
import top.yeetfactory.health.core.LastBeat
import top.yeetfactory.health.core.Night
import top.yeetfactory.health.core.SLOTS
import top.yeetfactory.health.core.SLOT_MINUTES
import top.yeetfactory.health.core.Sleep
import top.yeetfactory.health.core.Source
import top.yeetfactory.health.core.Stage
import top.yeetfactory.health.core.StageSpan
import top.yeetfactory.health.core.Workout
import top.yeetfactory.health.core.WorkoutKind
import top.yeetfactory.health.core.Workouts
import top.yeetfactory.health.core.slotOf
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The groups on the permission screen, and the Health Connect permissions behind each. */
enum class Access(
    val title: String,
    val about: String,
    val permissions: List<String>,
) {
    HEART(
        "Heart",
        "Heart rate, resting rate, HRV",
        listOf(
            HealthPermissions.READ_HEART_RATE,
            HealthPermissions.READ_RESTING_HEART_RATE,
            HealthPermissions.READ_HEART_RATE_VARIABILITY,
        ),
    ),
    SLEEP("Sleep", "Nights and sleep stages", listOf(HealthPermissions.READ_SLEEP)),
    WORKOUTS("Workouts", "Type, route and distance", listOf(HealthPermissions.READ_EXERCISE, HealthPermissions.READ_EXERCISE_ROUTES)),
    STEPS(
        "Steps and energy",
        "Steps, distance, calories",
        listOf(HealthPermissions.READ_STEPS, HealthPermissions.READ_DISTANCE, HealthPermissions.READ_TOTAL_CALORIES_BURNED),
    ),
    BODY(
        "Body",
        "Breathing, skin temperature, weight",
        listOf(HealthPermissions.READ_RESPIRATORY_RATE, HealthPermissions.READ_SKIN_TEMPERATURE, HealthPermissions.READ_WEIGHT),
    ),
}

/** Everything that touches Health Connect. It only ever reads. */
class HealthConnect(
    private val context: Context,
) {
    /** Null on the rare phone without Health Connect, such as a work profile. */
    private val manager: HealthConnectManager? by lazy { context.getSystemService(HealthConnectManager::class.java) }
    private val executor: Executor = Dispatchers.IO.asExecutor()

    val isAvailable: Boolean get() = manager != null

    fun has(permission: String): Boolean = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun granted(): Set<String> =
        Access.entries
            .flatMap { it.permissions }
            .filter(::has)
            .toSet()

    /** Without this, reads only work while the app is open. */
    val canReadInBackground: Boolean get() = has(HealthPermissions.READ_HEALTH_DATA_IN_BACKGROUND)
    val canReadHistory: Boolean get() = has(HealthPermissions.READ_HEALTH_DATA_HISTORY)

    private suspend fun <T : Any> ask(call: HealthConnectManager.(Executor, OutcomeReceiver<T, HealthConnectException>) -> Unit): T =
        suspendCancellableCoroutine { next ->
            val connect = manager ?: return@suspendCancellableCoroutine next.resumeWithException(IllegalStateException("No Health Connect"))
            connect.call(
                executor,
                object : OutcomeReceiver<T, HealthConnectException> {
                    override fun onResult(result: T) = next.resume(result)

                    override fun onError(error: HealthConnectException) = next.resumeWithException(error)
                },
            )
        }

    private suspend fun <T : Record> read(
        type: Class<T>,
        from: Instant,
        to: Instant,
    ): List<T> {
        val all = mutableListOf<T>()
        var page = -1L
        do {
            val request =
                ReadRecordsRequestUsingFilters
                    .Builder(type)
                    .setTimeRangeFilter(range(from, to))
                    .setPageSize(1000)
                    .apply { if (page == -1L) setAscending(true) else setPageToken(page) }
                    .build()
            val response = ask { executor, receiver -> readRecords(request, executor, receiver) }
            all += response.records
            page = response.nextPageToken
        } while (page != -1L)
        return all
    }

    private suspend fun <T : Record> latest(type: Class<T>): T? {
        val request =
            ReadRecordsRequestUsingFilters
                .Builder(type)
                .setTimeRangeFilter(range(Instant.now().minus(Duration.ofDays(29)), Instant.now().plusSeconds(60)))
                .setAscending(false)
                .setPageSize(1)
                .build()
        return ask { executor, receiver -> readRecords(request, executor, receiver) }.records.firstOrNull()
    }

    private suspend fun <T : Any> total(
        type: AggregationType<T>,
        from: Instant,
        to: Instant,
    ): T? {
        val request = AggregateRecordsRequest.Builder<T>(range(from, to)).addAggregationType(type).build()
        return ask { executor, receiver -> aggregate(request, executor, receiver) }.get(type)
    }

    private fun range(
        from: Instant,
        to: Instant,
    ) = TimeInstantRangeFilter
        .Builder()
        .setStartTime(from)
        .setEndTime(to)
        .build()

    /** The newest heartbeat any device sent here. */
    suspend fun lastBeat(): LastBeat? {
        if (!has(HealthPermissions.READ_HEART_RATE)) return null
        val sample = latest(HeartRateRecord::class.java)?.samples?.maxByOrNull { it.time } ?: return null
        return LastBeat(sample.time.epochSecond, sample.beatsPerMinute.toInt())
    }

    /** Reads whole days, both ends included. Ask for no more than [CHUNK] at once. */
    suspend fun days(
        from: LocalDate,
        to: LocalDate,
        zone: ZoneId,
        knownWorkouts: Set<String>,
    ): Pair<Batch, List<Source>> {
        require(to.toEpochDay() - from.toEpochDay() < CHUNK)
        val start = from.atStartOfDay(zone).toInstant()
        val end = minOf(to.plusDays(1).atStartOfDay(zone).toInstant(), Instant.now().plusSeconds(60))
        val sources = SourceList()
        val dates = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toList()
        val hearts = dates.associateWith { IntArray(SLOTS) }
        val steps = dates.associateWith { IntArray(SLOTS) }
        val low = mutableMapOf<LocalDate, Int>()
        val high = mutableMapOf<LocalDate, Int>()

        if (has(HealthPermissions.READ_HEART_RATE)) {
            for (part in slots(start, end, HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MIN, HeartRateRecord.BPM_MAX)) {
                val average = part.get(HeartRateRecord.BPM_AVG) ?: continue
                val at = part.startTime.atZone(zone).toLocalDateTime()
                val date = at.toLocalDate()
                hearts[date]?.set(slotOf(at), average.toInt())
                part.get(HeartRateRecord.BPM_MIN)?.let { low[date] = minOf(low[date] ?: Int.MAX_VALUE, it.toInt()) }
                part.get(HeartRateRecord.BPM_MAX)?.let { high[date] = maxOf(high[date] ?: 0, it.toInt()) }
            }
            latest(HeartRateRecord::class.java)?.let(sources::add)
        }
        if (has(HealthPermissions.READ_STEPS)) {
            // Health Connect adds up steps itself, so a phone and a band in the same pocket aren't counted twice.
            for (part in slots(start, end, StepsRecord.STEPS_COUNT_TOTAL)) {
                val count = part.get(StepsRecord.STEPS_COUNT_TOTAL) ?: continue
                val at = part.startTime.atZone(zone).toLocalDateTime()
                steps[at.toLocalDate()]?.set(slotOf(at), count.toInt())
            }
            latest(StepsRecord::class.java)?.let(sources::add)
        }
        val distance =
            if (has(
                    HealthPermissions.READ_DISTANCE,
                )
            ) {
                daily(from, to, DistanceRecord.DISTANCE_TOTAL) { it.inMeters }
            } else {
                emptyMap()
            }
        val energy =
            if (has(HealthPermissions.READ_TOTAL_CALORIES_BURNED)) {
                daily(from, to, TotalCaloriesBurnedRecord.ENERGY_TOTAL) { it.inCalories / 1000 }
            } else {
                emptyMap()
            }

        // A night that ends on the first day began the evening before.
        val sleeps =
            if (has(HealthPermissions.READ_SLEEP)) {
                read(SleepSessionRecord::class.java, start.minus(Duration.ofHours(18)), end)
                    .filter { it.endTime.atZone(zone).toLocalDate() in from..to }
                    .onEach(sources::add)
                    .map { it to night(it, zone) }
            } else {
                emptyList()
            }

        /** A reading taken before midnight belongs to the morning it led to. */
        fun dayOf(time: Instant): LocalDate =
            sleeps.firstOrNull { (_, night) -> night.covers(time.epochSecond) }?.second?.day ?: time.atZone(zone).toLocalDate()

        suspend fun <T : Record> averages(
            permission: String,
            type: Class<T>,
            value: (T) -> Double?,
        ): Map<LocalDate, Double> {
            if (!has(permission)) return emptyMap()
            return read(type, start.minus(Duration.ofHours(6)), end)
                .onEach(sources::add)
                .mapNotNull { record -> value(record)?.let { dayOf(record.end()) to it } }
                .groupBy({ it.first }, { it.second })
                .mapValues { it.value.average() }
        }
        val resting =
            averages(HealthPermissions.READ_RESTING_HEART_RATE, RestingHeartRateRecord::class.java) { it.beatsPerMinute.toDouble() }
        val hrv =
            averages(
                HealthPermissions.READ_HEART_RATE_VARIABILITY,
                HeartRateVariabilityRmssdRecord::class.java,
            ) { it.heartRateVariabilityMillis }
        val breathing = averages(HealthPermissions.READ_RESPIRATORY_RATE, RespiratoryRateRecord::class.java) { it.rate }
        val skin =
            averages(HealthPermissions.READ_SKIN_TEMPERATURE, SkinTemperatureRecord::class.java) { record ->
                record.deltas
                    .takeIf { it.isNotEmpty() }
                    ?.map { it.delta.inCelsius }
                    ?.average()
            }

        val sessions =
            if (has(HealthPermissions.READ_EXERCISE)) {
                read(ExerciseSessionRecord::class.java, start, end).filter { it.startTime >= start }.onEach(sources::add)
            } else {
                emptyList()
            }
        val changed = sessions.filter { "${it.metadata.id}:${it.metadata.lastModifiedTime.toEpochMilli()}" !in knownWorkouts }
        val weights =
            if (has(HealthPermissions.READ_WEIGHT)) {
                read(WeightRecord::class.java, start, end).onEach(sources::add).map {
                    WeightRow(
                        it.time.epochSecond,
                        it.weight.inGrams / 1000,
                    )
                }
            } else {
                emptyList()
            }

        val batch =
            Batch(
                from = from,
                to = to,
                days =
                    dates.map { date ->
                        DayRow(
                            date = date.toEpochDay(),
                            heart = Pack.shorts(hearts.getValue(date)),
                            steps = Pack.shorts(steps.getValue(date)),
                            distance = distance[date],
                            energy = energy[date],
                            resting = resting[date]?.toInt(),
                            hrv = hrv[date],
                            breathing = breathing[date],
                            skin = skin[date],
                            lowest = low[date],
                            highest = high[date],
                        )
                    },
                nights = sleeps.map { (record, night) -> NightRow.of(record.metadata.id, night) },
                workouts = changed.map { WorkoutRow.of(workout(it), it.metadata.lastModifiedTime.toEpochMilli()) },
                workoutIds = sessions.map { it.metadata.id }.toSet(),
                weights = weights,
                startSecond = start.epochSecond,
                endSecond = end.epochSecond - 1,
            )
        return batch to sources.all()
    }

    /** Android refuses an answer over about 500 KB, and two weeks of heart rate is more than that. So it's asked in parts. */
    private suspend fun slots(
        from: Instant,
        to: Instant,
        vararg types: AggregationType<Long>,
    ): List<AggregateRecordsGroupedByDurationResponse<Long>> =
        generateSequence(from) { it.plus(PART) }.takeWhile { it < to }.toList().flatMap { start ->
            val request =
                AggregateRecordsRequest
                    .Builder<Long>(range(start, minOf(start.plus(PART), to)))
                    .apply { types.forEach { addAggregationType(it) } }
                    .build()
            ask<List<AggregateRecordsGroupedByDurationResponse<Long>>> { executor, receiver ->
                aggregateGroupByDuration(request, Duration.ofMinutes(SLOT_MINUTES.toLong()), executor, receiver)
            }
        }

    private suspend fun <T : Any> daily(
        from: LocalDate,
        to: LocalDate,
        type: AggregationType<T>,
        value: (T) -> Double,
    ): Map<LocalDate, Double> {
        val range =
            LocalTimeRangeFilter
                .Builder()
                .setStartTime(from.atStartOfDay())
                .setEndTime(minOf(to.plusDays(1).atStartOfDay(), LocalDateTime.now().plusMinutes(1)))
                .build()
        val request = AggregateRecordsRequest.Builder<T>(range).addAggregationType(type).build()
        val parts = ask { executor, receiver -> aggregateGroupByPeriod(request, Period.ofDays(1), executor, receiver) }
        return parts.mapNotNull { part -> part.get(type)?.let { part.startTime.toLocalDate() to value(it) } }.toMap()
    }

    private fun night(
        record: SleepSessionRecord,
        zone: ZoneId,
    ): Night {
        val spans =
            record.stages.mapNotNull { stage ->
                val kind =
                    when (stage.type) {
                        SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_DEEP -> Stage.DEEP

                        SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_REM -> Stage.REM

                        SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_LIGHT,
                        SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING,
                        -> Stage.LIGHT

                        SleepSessionRecord.StageType.STAGE_TYPE_AWAKE,
                        SleepSessionRecord.StageType.STAGE_TYPE_AWAKE_IN_BED,
                        SleepSessionRecord.StageType.STAGE_TYPE_AWAKE_OUT_OF_BED,
                        -> Stage.AWAKE

                        else -> null
                    }
                kind?.let { StageSpan(it, stage.startTime.epochSecond, stage.endTime.epochSecond) }
            }
        return Night(
            day = record.endTime.atZone(zone).toLocalDate(),
            start = record.startTime.epochSecond,
            end = record.endTime.epochSecond,
            spans = Sleep.tidy(spans),
            source = record.metadata.dataOrigin.packageName,
        )
    }

    private suspend fun workout(record: ExerciseSessionRecord): Workout {
        val (from, to) = record.startTime to record.endTime
        val beats =
            if (has(HealthPermissions.READ_HEART_RATE) && to > from) {
                val step = maxOf(5, Duration.between(from, to).seconds / 240)
                val request = AggregateRecordsRequest.Builder<Long>(range(from, to)).addAggregationType(HeartRateRecord.BPM_AVG).build()
                ask { executor, receiver -> aggregateGroupByDuration(request, Duration.ofSeconds(step), executor, receiver) }
                    .mapNotNull { part -> part.get(HeartRateRecord.BPM_AVG)?.let { Beat(part.startTime.epochSecond, it.toInt()) } }
            } else {
                emptyList()
            }
        return Workout(
            id = record.metadata.id,
            start = from.epochSecond,
            end = to.epochSecond,
            kind = kind(record.exerciseType),
            title = record.title?.toString()?.takeIf { it.isNotBlank() },
            source = record.metadata.dataOrigin.packageName,
            distance =
                if (has(
                        HealthPermissions.READ_DISTANCE,
                    )
                ) {
                    total(DistanceRecord.DISTANCE_TOTAL, from, to)?.inMeters?.takeIf { it > 0 }
                } else {
                    null
                },
            energy =
                if (has(HealthPermissions.READ_TOTAL_CALORIES_BURNED)) {
                    total(TotalCaloriesBurnedRecord.ENERGY_TOTAL, from, to)?.inCalories?.div(1000)?.takeIf { it > 0 }
                } else {
                    null
                },
            beats = beats,
            route =
                Workouts.thin(
                    record.route
                        ?.routeLocations
                        .orEmpty()
                        .map { GeoPoint(it.time.epochSecond, it.latitude, it.longitude) },
                    1500,
                ),
        )
    }

    private fun kind(type: Int): WorkoutKind =
        when (type) {
            ExerciseSessionType.EXERCISE_SESSION_TYPE_RUNNING,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_RUNNING_TREADMILL,
            -> WorkoutKind.RUN

            ExerciseSessionType.EXERCISE_SESSION_TYPE_WALKING -> WorkoutKind.WALK

            ExerciseSessionType.EXERCISE_SESSION_TYPE_HIKING -> WorkoutKind.HIKE

            ExerciseSessionType.EXERCISE_SESSION_TYPE_BIKING,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_BIKING_STATIONARY,
            -> WorkoutKind.RIDE

            ExerciseSessionType.EXERCISE_SESSION_TYPE_SWIMMING_POOL,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_SWIMMING_OPEN_WATER,
            -> WorkoutKind.SWIM

            ExerciseSessionType.EXERCISE_SESSION_TYPE_STRENGTH_TRAINING,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_WEIGHTLIFTING,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_CALISTHENICS,
            -> WorkoutKind.STRENGTH

            ExerciseSessionType.EXERCISE_SESSION_TYPE_YOGA,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_PILATES,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_STRETCHING,
            -> WorkoutKind.YOGA

            ExerciseSessionType.EXERCISE_SESSION_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_ELLIPTICAL,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_ROWING_MACHINE,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_STAIR_CLIMBING,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_STAIR_CLIMBING_MACHINE,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_BOOT_CAMP,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_DANCING,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_EXERCISE_CLASS,
            -> WorkoutKind.CARDIO

            ExerciseSessionType.EXERCISE_SESSION_TYPE_BADMINTON,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_BASKETBALL,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_CRICKET,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_SOCCER,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_TENNIS,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_TABLE_TENNIS,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_SQUASH,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_VOLLEYBALL,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_MARTIAL_ARTS,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_BOXING,
            ExerciseSessionType.EXERCISE_SESSION_TYPE_ROCK_CLIMBING,
            -> WorkoutKind.SPORT

            else -> WorkoutKind.OTHER
        }

    /** Marks this moment, so later calls to [changedSince] can say what's new. */
    suspend fun changesToken(): String {
        val request = ChangeLogTokenRequest.Builder().apply { types().forEach { addRecordType(it) } }.build()
        return ask { executor, receiver -> getChangeLogToken(request, executor, receiver) }.token
    }

    /** The days with new or changed data, or null when there's so much that reading everything again is quicker. */
    suspend fun changedSince(
        token: String,
        zone: ZoneId,
    ): Changes? {
        val dates = mutableSetOf<LocalDate>()
        var next = token
        var deleted = false
        repeat(MAX_CHANGE_PAGES) {
            val request = ChangeLogsRequest.Builder(next).setPageSize(1000).build()
            val response = ask { executor, receiver -> getChangeLogs(request, executor, receiver) }
            response.upsertedRecords.forEach { dates += it.end().atZone(zone).toLocalDate() }
            deleted = deleted || response.deletedLogs.isNotEmpty()
            next = response.nextChangesToken
            if (!response.hasMorePages()) return Changes(dates, deleted, next)
        }
        return null
    }

    data class Changes(
        val dates: Set<LocalDate>,
        /** Something was removed. Health Connect doesn't say which day it was on. */
        val deleted: Boolean,
        val token: String,
    )

    private fun types(): List<Class<out Record>> =
        listOf(
            HealthPermissions.READ_HEART_RATE to HeartRateRecord::class.java,
            HealthPermissions.READ_RESTING_HEART_RATE to RestingHeartRateRecord::class.java,
            HealthPermissions.READ_HEART_RATE_VARIABILITY to HeartRateVariabilityRmssdRecord::class.java,
            HealthPermissions.READ_RESPIRATORY_RATE to RespiratoryRateRecord::class.java,
            HealthPermissions.READ_SKIN_TEMPERATURE to SkinTemperatureRecord::class.java,
            HealthPermissions.READ_SLEEP to SleepSessionRecord::class.java,
            HealthPermissions.READ_EXERCISE to ExerciseSessionRecord::class.java,
            HealthPermissions.READ_STEPS to StepsRecord::class.java,
            HealthPermissions.READ_DISTANCE to DistanceRecord::class.java,
            HealthPermissions.READ_TOTAL_CALORIES_BURNED to TotalCaloriesBurnedRecord::class.java,
            HealthPermissions.READ_WEIGHT to WeightRecord::class.java,
        ).filter { has(it.first) }.map { it.second }

    private fun Record.end(): Instant =
        when (this) {
            is IntervalRecord -> endTime
            is InstantRecord -> time
            else -> metadata.lastModifiedTime
        }

    /** Remembers the newest record from each app and device. */
    private inner class SourceList {
        private val found = mutableMapOf<Pair<String, String>, Source>()

        fun add(record: Record) {
            val app = record.metadata.dataOrigin.packageName
            val device = record.metadata.device
            val model = device.model.orEmpty()
            val seen = record.end().epochSecond
            if (seen <= (found[app to model]?.lastSeen ?: 0)) return
            found[app to model] = Source(app, model, kindOf(device.type), seen)
        }

        fun all(): List<Source> = found.values.toList()
    }

    private fun kindOf(type: Int): DeviceKind? =
        when (type) {
            Device.DEVICE_TYPE_FITNESS_BAND, Device.DEVICE_TYPE_RING, Device.DEVICE_TYPE_CHEST_STRAP -> DeviceKind.BAND
            Device.DEVICE_TYPE_WATCH -> DeviceKind.WATCH
            Device.DEVICE_TYPE_PHONE -> DeviceKind.PHONE
            else -> null
        }

    companion object {
        /** Days read and saved in one go, so a long first read can stop halfway and keep what it has. */
        const val CHUNK = 14
        private val PART = Duration.ofDays(3)
        private const val MAX_CHANGE_PAGES = 30
        const val GOOGLE_HEALTH = "com.fitbit.FitbitMobile"
    }
}
