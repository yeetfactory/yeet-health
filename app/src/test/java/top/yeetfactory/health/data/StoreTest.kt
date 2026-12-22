package top.yeetfactory.health.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import top.yeetfactory.health.core.LastBeat
import top.yeetfactory.health.core.NoticeKind
import top.yeetfactory.health.core.Sample
import top.yeetfactory.health.core.ThemeMode
import top.yeetfactory.health.core.night
import top.yeetfactory.health.core.seconds
import top.yeetfactory.health.core.tuesday
import top.yeetfactory.health.core.utc
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.inMemoryDatabaseBuilder(context, HealthDatabase::class.java).build()
    private val dao = database.dao()
    private val sample = Sample.data(tuesday.atTime(17, 40), utc, 10)

    @After fun close() = database.close()

    private fun batch(
        date: LocalDate,
        nights: List<NightRow> = emptyList(),
        workouts: List<WorkoutRow> = emptyList(),
        ids: Set<String> = emptySet(),
        weights: List<WeightRow> = emptyList(),
    ) = Batch(date, date, listOf(DayRow.of(sample.days.first())), nights, workouts, ids, weights, seconds(date, 0), seconds(date, 24) - 1)

    @Test fun `days, nights and workouts come back exactly as they went in`() {
        assertEquals(sample.days, sample.days.map { DayRow.of(it).toDay() })
        assertEquals(sample.nights, sample.nights.map { NightRow.of("a", it).toNight() })
        assertEquals(sample.workouts, sample.workouts.map { WorkoutRow.of(it).toWorkout() })
    }

    @Test fun `reading a day again removes what Health Connect no longer has`() =
        runTest {
            val run = WorkoutRow.of(sample.workouts.first { it.day(utc) == tuesday })
            dao.putNights(listOf(NightRow.of("old", night(tuesday, -60, 420))))
            dao.putWorkouts(listOf(run))
            dao.putWeights(listOf(WeightRow(seconds(tuesday, 7), 74.0)))
            dao.replace(batch(tuesday))
            assertEquals(emptyList<String>(), dao.nights(0).first().map { it.id })
            assertEquals(emptyList<String>(), dao.workouts(0).first().map { it.id })
            assertEquals(emptyList<Double>(), dao.weights().first().map { it.kg })
        }

    @Test fun `updating from version 1 keeps everything that came from Health Connect`() =
        runTest {
            val schema = JSONObject(File("schemas/${HealthDatabase::class.java.name}/1.json").readText()).getJSONObject("database")
            context.openOrCreateDatabase("health.db", Context.MODE_PRIVATE, null).use { old ->
                val tables = schema.getJSONArray("entities")
                for (i in 0 until tables.length()) {
                    val table = tables.getJSONObject(i)
                    old.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName")))
                }
                val setup = schema.getJSONArray("setupQueries")
                for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
                old.execSQL("INSERT INTO weight (time, kg, own) VALUES (1, 74.5, 0), (2, 80.0, 1)")
                for (id in listOf("own:1", "real")) {
                    old.execSQL("INSERT INTO night (id, day, start, `end`, spans, source) VALUES (?, 20000, 1, 2, x'', 'a')", arrayOf(id))
                }
                old.version = 1
            }
            val updated = HealthDatabase.create(context)
            assertEquals(listOf(WeightRow(1, 74.5)), updated.dao().weights().first())
            assertEquals(
                listOf("real"),
                updated
                    .dao()
                    .nights(0)
                    .first()
                    .map { it.id },
            )
            updated.close()
        }

    @Test fun `a workout that didn't change is kept without being read again`() =
        runTest {
            val run = WorkoutRow.of(sample.workouts.first { it.day(utc) == tuesday }, modified = 5)
            dao.putWorkouts(listOf(run))
            assertEquals(listOf("${run.id}:5"), dao.workoutVersions(0))
            dao.replace(batch(tuesday, ids = setOf(run.id)))
            assertEquals(1, dao.workouts(0).first().size)
        }

    @Test fun `settings survive a restart, and an older heartbeat never replaces a newer one`() {
        val store = SettingsStore(context)
        store.change { it.copy(theme = ThemeMode.DARK, stepGoal = 7000, birthYear = 1994, notices = setOf(NoticeKind.WEAR)) }
        store.heard(LastBeat(200, 70))
        store.heard(LastBeat(100, 90))
        val again = SettingsStore(context)
        assertEquals(store.value, again.value)
        assertEquals(LastBeat(200, 70), again.lastBeat.value)
        store.clear()
        assertNull(SettingsStore(context).lastBeat.value)
    }

    @Test fun `changed dates are read in short stretches`() {
        val dates = (0L..20).map { tuesday.minusDays(it) }.toSet() + tuesday.minusDays(40)
        val runs = Repository.runs(dates)
        assertEquals(3, runs.size)
        assertEquals(tuesday.minusDays(40) to tuesday.minusDays(40), runs[0])
        assertEquals(
            dates,
            runs
                .flatMap { (from, to) ->
                    generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toList()
                }.toSet(),
        )
    }

    @Test fun `an export holds every day`() {
        val health = Sample.health(tuesday, utc, length = 10)
        val json = JSONObject(Export.json(health))
        assertEquals(health.days.size, json.getJSONArray("days").length())
        assertEquals(health.workouts.size, json.getJSONArray("workouts").length())
    }
}
