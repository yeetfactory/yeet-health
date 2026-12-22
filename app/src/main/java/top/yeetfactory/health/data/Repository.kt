package top.yeetfactory.health.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.LastBeat
import top.yeetfactory.health.core.Night
import top.yeetfactory.health.core.Settings
import top.yeetfactory.health.core.Source
import top.yeetfactory.health.core.Workout
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class SyncState(
    val running: Boolean = false,
    /** How far back the first read has got, from 0 to 1. */
    val progress: Float = 0f,
    val problem: Problem? = null,
) {
    enum class Problem { NO_ACCESS, FAILED }
}

/** Keeps the phone's own history in step with Health Connect, and turns it into a [Health]. */
class Repository(
    private val dao: HealthDao,
    private val store: SettingsStore,
    private val connect: HealthConnect,
    scope: CoroutineScope,
) {
    private val lock = Mutex()
    private val state = MutableStateFlow(SyncState())
    val sync: StateFlow<SyncState> = state.asStateFlow()

    /** Ticks each minute, so "4 min ago" stays true and a new day starts at midnight. */
    private val clock: Flow<LocalDateTime> =
        flow {
            while (true) {
                emit(LocalDateTime.now())
                delay(60_000L - System.currentTimeMillis() % 60_000L + 50)
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val stored: Flow<Stored> =
        clock.map { it.toLocalDate() }.distinctUntilChanged().flatMapLatest { today ->
            val since = today.minusDays(KEPT)
            combine(
                dao.days(since.toEpochDay()),
                dao.nights(since.toEpochDay()),
                dao.workouts(since.atStartOfDay(ZoneId.systemDefault()).toEpochSecond()),
                dao.weights(),
                dao.sources(),
            ) { days, nights, workouts, weights, sources ->
                Stored(
                    days.map { it.toDay() },
                    nights.map { it.toNight() },
                    workouts.map { it.toWorkout() },
                    weights.map { it.toWeight() },
                    sources.map { it.toSource() },
                )
            }
        }

    private class Stored(
        val days: List<top.yeetfactory.health.core.Day>,
        val nights: List<Night>,
        val workouts: List<Workout>,
        val weights: List<top.yeetfactory.health.core.Weight>,
        val sources: List<Source>,
    )

    private val built: Flow<Health> =
        combine(clock, stored, store.settings, store.lastBeat, store.syncedAt, ::build)

    /** Null only for the moment it takes to open the database. */
    val health: StateFlow<Health?> = built.stateIn(scope, SharingStarted.WhileSubscribed(30_000), null)

    suspend fun now(): Health = built.first()

    private fun build(
        now: LocalDateTime,
        stored: Stored,
        settings: Settings,
        beat: LastBeat?,
        syncedAt: Long?,
    ) = Health(
        now,
        ZoneId.systemDefault(),
        settings,
        stored.days,
        stored.nights,
        stored.workouts,
        stored.weights,
        stored.sources,
        beat,
        syncedAt,
    )

    /**
     * Brings the stored days up to date. The first time, and after a new permission, it reads everything. Later it
     * only reads days that changed, plus today and yesterday.
     */
    suspend fun refresh(): Boolean =
        lock.withLock {
            val granted = connect.granted() + listOfNotNull(HISTORY.takeIf { connect.canReadHistory })
            if (connect.granted().isEmpty()) {
                state.value = SyncState(problem = SyncState.Problem.NO_ACCESS)
                return false
            }
            state.value = SyncState(running = true)
            try {
                connect.lastBeat()?.let(store::heard)
                val zone = ZoneId.systemDefault()
                val today = LocalDate.now(zone)
                val changes = store.changesToken?.takeIf { store.readWith == granted }?.let { changes(it, zone) }
                if (changes == null) {
                    // The mark comes first, so nothing written during the read is missed.
                    val token = connect.changesToken()
                    readAll(today, if (connect.canReadHistory) KEPT else MONTH, zone)
                    store.changesToken = token
                    store.readWith = granted
                } else {
                    val again = if (changes.deleted) (0L..7).map { today.minusDays(it) } else listOf(today, today.minusDays(1))
                    val oldest = today.minusDays(KEPT)
                    read((changes.dates + again).filter { it in oldest..today }.toSortedSet(), zone)
                    store.changesToken = changes.token
                }
                store.syncedNow(Instant.now().epochSecond)
                state.value = SyncState(progress = 1f)
                true
            } catch (stop: CancellationException) {
                state.value = SyncState()
                throw stop
            } catch (problem: Exception) {
                // Health Connect reports a locked phone, a busy service and a withdrawn permission as different exceptions.
                Log.w(TAG, "Reading Health Connect didn't finish", problem)
                state.value =
                    SyncState(problem = if (connect.granted().isEmpty()) SyncState.Problem.NO_ACCESS else SyncState.Problem.FAILED)
                false
            }
        }

    /** An old mark expires after a month. Then everything is read again. */
    private suspend fun changes(
        token: String,
        zone: ZoneId,
    ): HealthConnect.Changes? =
        runCatching {
            connect.changedSince(token, zone)
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()

    private suspend fun readAll(
        today: LocalDate,
        back: Long,
        zone: ZoneId,
    ) {
        val known = dao.workoutVersions(0).toSet()
        // Today and yesterday come first and alone, so there's something to look at within a second or two.
        val chunks = listOf(listOf(0L, 1L)) + (2L..back).chunked(HealthConnect.CHUNK)
        var empty = 0
        for ((i, chunk) in chunks.withIndex()) {
            val (batch, sources) = connect.days(today.minusDays(chunk.last()), today.minusDays(chunk.first()), zone, known)
            dao.replace(batch)
            dao.putSources(sources.map { SourceRow.of(it) })
            state.value = SyncState(running = true, progress = (i + 1f) / chunks.size)
            // Two empty months in a row means the history ends here.
            empty = if (batch.days.all { it.toDay().isEmpty } && batch.nights.isEmpty() && batch.workoutIds.isEmpty()) empty + 1 else 0
            if (empty == 4) return
        }
    }

    private suspend fun read(
        dates: Set<LocalDate>,
        zone: ZoneId,
    ) {
        val known = dao.workoutVersions(0).toSet()
        for ((from, to) in runs(dates)) {
            val (batch, sources) = connect.days(from, to, zone, known)
            dao.replace(batch)
            dao.putSources(sources.map { SourceRow.of(it) })
        }
    }

    companion object {
        private const val TAG = "HealthSync"

        /** Days kept. Health Connect itself is free to forget sooner. */
        const val KEPT = 400L
        private const val MONTH = 29L
        private const val HISTORY = "history"

        /** Joins neighbouring dates into stretches short enough to read at once. */
        internal fun runs(dates: Set<LocalDate>): List<Pair<LocalDate, LocalDate>> {
            val out = mutableListOf<Pair<LocalDate, LocalDate>>()
            for (date in dates.sorted()) {
                val last = out.lastOrNull()
                if (last != null && last.second.plusDays(1) == date && date.toEpochDay() - last.first.toEpochDay() < HealthConnect.CHUNK) {
                    out[out.lastIndex] = last.first to date
                } else {
                    out += date to date
                }
            }
            return out
        }
    }
}
