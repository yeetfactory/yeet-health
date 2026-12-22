package top.yeetfactory.health.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import top.yeetfactory.health.core.Beat
import top.yeetfactory.health.core.Day
import top.yeetfactory.health.core.DeviceKind
import top.yeetfactory.health.core.GeoPoint
import top.yeetfactory.health.core.Night
import top.yeetfactory.health.core.SLOTS
import top.yeetfactory.health.core.Source
import top.yeetfactory.health.core.Stage
import top.yeetfactory.health.core.StageSpan
import top.yeetfactory.health.core.Weight
import top.yeetfactory.health.core.Workout
import top.yeetfactory.health.core.WorkoutKind
import java.nio.ByteBuffer
import java.time.LocalDate

/** Lists of numbers, packed small: a year of days is under half a megabyte. */
internal object Pack {
    fun shorts(values: IntArray): ByteArray =
        ByteBuffer.allocate(values.size * 2).apply { values.forEach { putShort(it.coerceIn(0, 32_767).toShort()) } }.array()

    fun shorts(bytes: ByteArray): IntArray =
        ByteBuffer.wrap(bytes).let { from ->
            IntArray(SLOTS) {
                if (from.remaining() >=
                    2
                ) {
                    from.getShort().toInt()
                } else {
                    0
                }
            }
        }

    fun spans(spans: List<StageSpan>): ByteArray =
        ByteBuffer
            .allocate(spans.size * 17)
            .apply {
                spans.forEach {
                    put(it.stage.ordinal.toByte())
                    putLong(it.start)
                    putLong(it.end)
                }
            }.array()

    fun spans(bytes: ByteArray): List<StageSpan> =
        ByteBuffer.wrap(bytes).let { from ->
            List(bytes.size / 17) { StageSpan(Stage.entries[from.get().toInt()], from.getLong(), from.getLong()) }
        }

    fun beats(beats: List<Beat>): ByteArray =
        ByteBuffer
            .allocate(beats.size * 10)
            .apply {
                beats.forEach {
                    putLong(it.time)
                    putShort(it.bpm.toShort())
                }
            }.array()

    fun beats(bytes: ByteArray): List<Beat> =
        ByteBuffer.wrap(bytes).let { from ->
            List(bytes.size / 10) {
                Beat(from.getLong(), from.getShort().toInt())
            }
        }

    fun route(route: List<GeoPoint>): ByteArray =
        ByteBuffer
            .allocate(route.size * 24)
            .apply {
                route.forEach {
                    putLong(it.time)
                    putDouble(it.lat)
                    putDouble(it.lng)
                }
            }.array()

    fun route(bytes: ByteArray): List<GeoPoint> =
        ByteBuffer.wrap(bytes).let { from -> List(bytes.size / 24) { GeoPoint(from.getLong(), from.getDouble(), from.getDouble()) } }
}

@Entity(tableName = "day")
class DayRow(
    @PrimaryKey val date: Long,
    val heart: ByteArray,
    val steps: ByteArray,
    val distance: Double?,
    val energy: Double?,
    val resting: Int?,
    val hrv: Double?,
    val breathing: Double?,
    val skin: Double?,
    val lowest: Int?,
    val highest: Int?,
) {
    fun toDay() =
        Day(
            LocalDate.ofEpochDay(date),
            Pack.shorts(heart),
            Pack.shorts(steps),
            distance,
            energy,
            resting,
            hrv,
            breathing,
            skin,
            lowest,
            highest,
        )

    companion object {
        fun of(day: Day) =
            with(day) {
                DayRow(
                    date.toEpochDay(),
                    Pack.shorts(heart),
                    Pack.shorts(steps),
                    distance,
                    energy,
                    resting,
                    hrv,
                    breathing,
                    skin,
                    lowest,
                    highest,
                )
            }
    }
}

@Entity(tableName = "night")
class NightRow(
    /** Its id in Health Connect. */
    @PrimaryKey val id: String,
    val day: Long,
    val start: Long,
    val end: Long,
    val spans: ByteArray,
    val source: String,
) {
    fun toNight() = Night(LocalDate.ofEpochDay(day), start, end, Pack.spans(spans), source)

    companion object {
        fun of(
            id: String,
            night: Night,
        ) = with(night) { NightRow(id, day.toEpochDay(), start, end, Pack.spans(spans), source) }
    }
}

@Entity(tableName = "workout")
class WorkoutRow(
    @PrimaryKey val id: String,
    val start: Long,
    val end: Long,
    val kind: String,
    val title: String?,
    val source: String,
    val distance: Double?,
    val energy: Double?,
    val beats: ByteArray,
    val route: ByteArray,
    /** When Health Connect last changed it, so an unchanged workout isn't read again. */
    val modified: Long,
) {
    fun toWorkout() =
        Workout(
            id = id,
            start = start,
            end = end,
            kind = WorkoutKind.entries.firstOrNull { it.name == kind } ?: WorkoutKind.OTHER,
            title = title,
            source = source,
            distance = distance,
            energy = energy,
            beats = Pack.beats(beats),
            route = Pack.route(route),
        )

    companion object {
        fun of(
            workout: Workout,
            modified: Long = 0,
        ) = with(
            workout,
        ) { WorkoutRow(id, start, end, kind.name, title, source, distance, energy, Pack.beats(beats), Pack.route(route), modified) }
    }
}

@Entity(tableName = "weight")
data class WeightRow(
    @PrimaryKey val time: Long,
    val kg: Double,
) {
    fun toWeight() = Weight(time, kg)
}

@Entity(tableName = "source", primaryKeys = ["app", "model"])
data class SourceRow(
    val app: String,
    val model: String,
    val kind: String?,
    val lastSeen: Long,
) {
    fun toSource() = Source(app, model, DeviceKind.entries.firstOrNull { it.name == kind }, lastSeen)

    companion object {
        fun of(source: Source) = with(source) { SourceRow(app, model, kind?.name, lastSeen) }
    }
}

/** What was read for a stretch of days. It replaces everything stored for them. */
class Batch(
    val from: LocalDate,
    val to: LocalDate,
    val days: List<DayRow>,
    val nights: List<NightRow>,
    val workouts: List<WorkoutRow>,
    /** Every workout still in Health Connect for these days, including the ones that didn't need reading again. */
    val workoutIds: Set<String>,
    val weights: List<WeightRow>,
    val startSecond: Long,
    val endSecond: Long,
)

@Dao
interface HealthDao {
    @Query("SELECT * FROM day WHERE date >= :since ORDER BY date")
    fun days(since: Long): Flow<List<DayRow>>

    @Query("SELECT * FROM night WHERE day >= :since ORDER BY start")
    fun nights(since: Long): Flow<List<NightRow>>

    @Query("SELECT * FROM workout WHERE start >= :since ORDER BY start DESC")
    fun workouts(since: Long): Flow<List<WorkoutRow>>

    @Query("SELECT * FROM weight ORDER BY time")
    fun weights(): Flow<List<WeightRow>>

    @Query("SELECT * FROM source ORDER BY lastSeen DESC")
    fun sources(): Flow<List<SourceRow>>

    @Query("SELECT id || ':' || modified FROM workout WHERE start >= :since")
    suspend fun workoutVersions(since: Long): List<String>

    @Upsert suspend fun putDays(rows: List<DayRow>)

    @Upsert suspend fun putNights(rows: List<NightRow>)

    @Upsert suspend fun putWorkouts(rows: List<WorkoutRow>)

    @Upsert suspend fun putWeights(rows: List<WeightRow>)

    @Upsert suspend fun putSources(rows: List<SourceRow>)

    @Query("DELETE FROM night WHERE day BETWEEN :from AND :to")
    suspend fun clearNights(
        from: Long,
        to: Long,
    )

    @Query("SELECT id FROM workout WHERE start BETWEEN :from AND :to")
    suspend fun workoutIds(
        from: Long,
        to: Long,
    ): List<String>

    @Query("DELETE FROM workout WHERE id = :id")
    suspend fun deleteWorkout(id: String)

    @Query("DELETE FROM weight WHERE time BETWEEN :from AND :to")
    suspend fun clearWeights(
        from: Long,
        to: Long,
    )

    @Transaction
    suspend fun replace(batch: Batch) {
        putDays(batch.days)
        clearNights(batch.from.toEpochDay(), batch.to.toEpochDay())
        putNights(batch.nights)
        workoutIds(batch.startSecond, batch.endSecond).filter { it !in batch.workoutIds }.forEach { deleteWorkout(it) }
        putWorkouts(batch.workouts)
        clearWeights(batch.startSecond, batch.endSecond)
        putWeights(batch.weights)
    }
}

@Database(
    entities = [DayRow::class, NightRow::class, WorkoutRow::class, WeightRow::class, SourceRow::class],
    version = 2,
    exportSchema = true,
)
abstract class HealthDatabase : RoomDatabase() {
    abstract fun dao(): HealthDao

    companion object {
        /** Version 1 let people type in nights and weights. Everything comes from Health Connect now. */
        private val onlyFromHealthConnect =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("DELETE FROM night WHERE id LIKE 'own:%'")
                    db.execSQL("DELETE FROM weight WHERE own = 1")
                    db.execSQL("ALTER TABLE weight DROP COLUMN own")
                }
            }

        fun create(context: Context): HealthDatabase =
            Room
                .databaseBuilder(context, HealthDatabase::class.java, "health.db")
                .addMigrations(onlyFromHealthConnect)
                .build()
    }
}
