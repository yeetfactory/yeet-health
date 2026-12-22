package top.yeetfactory.health.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import top.yeetfactory.health.core.Compare
import top.yeetfactory.health.core.DayView
import top.yeetfactory.health.core.DeviceKind
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Readiness
import top.yeetfactory.health.core.SLOTS
import top.yeetfactory.health.core.SLOT_MINUTES
import top.yeetfactory.health.core.Series
import top.yeetfactory.health.core.ThemeMode
import top.yeetfactory.health.core.at
import top.yeetfactory.health.core.minutesFrom
import top.yeetfactory.health.data.SyncState
import top.yeetfactory.health.draw.Charts
import top.yeetfactory.health.draw.Glyph
import top.yeetfactory.health.draw.LineChart
import top.yeetfactory.health.draw.NightChart
import top.yeetfactory.health.draw.Tag
import java.time.LocalDate

/** The band is only worth mentioning as off after this long, since it reaches the phone through Google Health's own sync. */
private const val OFF_AFTER = 3 * 3600L

@Composable
fun TodayScreen(
    health: Health,
    sync: SyncState,
    format: Format,
    onOpen: (String) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val (date, choose) = rememberChosenDay(health.today)
    Page("Today", modifier, actions = {
        DeviceChip(health, sync, format) { onOpen("devices") }
        ThemeButton(health.settings.theme, onTheme)
    }) {
        when {
            health.isEmpty -> {
                NothingYet(sync, onOpen)
            }

            !health.hasHeart -> {
                PhoneDay(health, format, date, choose, onOpen)
            }

            else -> {
                HeartDay(health, format, date, onOpen)
                DayStrip(health.week, date, format, choose, Modifier.padding(top = 10.dp, bottom = 10.dp))
                Stack { DayCards(health, format, date, onOpen) }
            }
        }
    }
}

@Composable
private fun DeviceChip(
    health: Health,
    sync: SyncState,
    format: Format,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val silence = health.silence()
    val text =
        when {
            sync.running -> "Reading"
            !health.hasHeart -> "Phone"
            silence == null || silence > OFF_AFTER -> "Band quiet"
            else -> format.ago(silence)
        }
    val glyph =
        when {
            !health.hasHeart -> Glyph.PHONE
            health.band?.kind == DeviceKind.WATCH -> Glyph.WATCH
            else -> Glyph.BAND
        }
    Row(
        Modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(palette.card)
            .edge(CircleShape)
            .clickable(onClickLabel = "Devices", role = Role.Button, onClick = onClick)
            .padding(start = 13.dp, end = 16.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Mark(glyph)
        Words(text, size = 14, weight = 600, color = palette.ink, lines = 1)
    }
}

@Composable
private fun NothingYet(
    sync: SyncState,
    onOpen: (String) -> Unit,
) = Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
    val (title, about) =
        when {
            sync.running -> {
                "Reading your last 30 days" to "This takes a few seconds."
            }

            sync.problem == SyncState.Problem.NO_ACCESS -> {
                "Nothing to read yet" to
                    "Allow Health Connect, and your heart, sleep and steps show up here."
            }

            sync.problem == SyncState.Problem.FAILED -> {
                "Health Connect didn't answer" to "Unlock your phone, then try again."
            }

            else -> {
                "No data yet" to "Open Google Health and check that it shares with Health Connect. Then come back."
            }
        }
    Title(title, size = 30)
    Words(about, size = 16)
    if (!sync.running) {
        // With access already given, the missing piece is on Google Health's side.
        val (action, route) = if (sync.problem == null) "Open Google Health" to "google-health" else "Set up Health Connect" to "access"
        WideButton(action, { onOpen(route) }, Modifier.fillMaxWidth().padding(top = 8.dp))
        WideButton("Try again", { onOpen("refresh") }, Modifier.fillMaxWidth(), main = false)
    }
}

@Composable
private fun HeartDay(
    health: Health,
    format: Format,
    date: LocalDate,
    onOpen: (String) -> Unit,
) = Column {
    val palette = LocalPalette.current
    val view = remember(health, date) { DayView(health, date) }
    var touched by rememberSaveable(date.toEpochDay()) { mutableIntStateOf(-1) }
    val held = touched >= 0
    val at = if (held) view.nearestHeart(touched) else view.lastHeart
    val latest = health.lastBeat?.takeIf { view.isToday && !held && it.time.at(health.zone).toLocalDate() == date }
    val bpm = latest?.bpm ?: at?.let { view.day.heart[it] }
    Box(Modifier.fillMaxWidth()) {
        if (bpm == null || at == null) {
            NoHeart(health, format, date)
        } else {
            val time = latest?.let { format.clock(it.time.minutesFrom(date, health.zone)) } ?: format.clock(at * SLOT_MINUTES)
            val silence = health.silence() ?: Long.MAX_VALUE
            val label =
                when {
                    held -> if (view.isToday) time else "${format.date(date)}, $time"
                    !view.isToday -> "${format.date(date)}, $time"
                    silence < 120 -> "Now"
                    silence < 3600 -> format.ago(silence)
                    else -> "Last seen $time"
                }
            Readout(label, listOf("$bpm" to ""), size = 80) {
                val tone =
                    when (palette.inks.of(view.doing[at])) {
                        palette.inks.sleep -> palette.sleep
                        palette.inks.move -> palette.move
                        else -> palette.heart
                    }
                val note = Compare.heart(bpm, health.usualHeart.middle(at))
                Sentence(view.word(at) + if (note.isEmpty()) "" else ",", note, tone = tone)
            }
        }
        LiveButton({ onOpen("live") }, Modifier.align(Alignment.TopEnd).padding(end = 16.dp))
    }
    val values = remember(view) { Series.heart(view.day) }
    val shown = rememberMorph(values)
    val high = maxOf(150f, values.filter { !it.isNaN() }.maxOrNull() ?: 0f)
    val chart =
        LineChart(
            values = shown,
            min = 38f,
            max = high * 1.04f,
            color = { palette.inks.of(view.doing[it]) },
            band = health.usualHeart.slots,
            bandText = "Your usual",
            axis = axis(format),
            grid = listOf(50f to "50", 100f to "100", 150f to "150"),
            tags =
                view.workouts.filter { it.minutes >= 10 && it.highest != null }.sortedByDescending { it.minutes }.take(2).map {
                    val peak = it.beats.maxBy { beat -> beat.bpm }
                    Tag(view.slot(peak.time), "${it.kind.label}, ${it.highest}", palette.inks.move)
                },
            at = at,
            held = held,
            top = 40f,
        )
    Scrub(
        label = "Heart rate through the day",
        reading = if (at == null) "No heart rate" else "${format.clock(at * SLOT_MINUTES)}, $bpm beats a minute",
        at = at ?: 0,
        last = SLOTS - 1,
        placeAt = { x, width -> view.nearestHeart(chart.placeAt(x, width)) ?: 0 },
        onScrub = { touched = it },
        modifier = Modifier.fillMaxWidth().height(212.dp),
    ) { chart.draw(this) }
}

@Composable
private fun NoHeart(
    health: Health,
    format: Format,
    date: LocalDate,
) = Column(Modifier.padding(horizontal = 20.dp).heightIn(min = 128.dp)) {
    val last = health.lastBeat
    val today = date == health.today
    val seen =
        last?.let {
            "${format.day(
                it.time.at(health.zone).toLocalDate(),
                health.today,
            )}, ${format.clock(it.time.minutesFrom(health.today, health.zone))}"
        }
    Words(if (today && seen != null) "Last heartbeat $seen" else format.date(date), size = 16, weight = 500)
    Title(if (today) "Nothing from\nyour band today" else "Your band\nwas off", Modifier.padding(top = 6.dp), 30)
    if (today) Words("Put it on, or open Google Health to sync it.", Modifier.padding(top = 6.dp), 15)
}

@Composable
private fun LiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    Row(
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(palette.card)
            .edge(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, end = 12.dp),
        Arrangement.spacedBy(7.dp),
        Alignment.CenterVertically,
    ) {
        Mark(Glyph.HEART, color = palette.heart, size = 20.dp, filled = true)
        Words("Go live", size = 15, weight = 600, color = palette.ink)
        Mark(Glyph.NEXT, size = 16.dp)
    }
}

@Composable
private fun DayCards(
    health: Health,
    format: Format,
    date: LocalDate,
    onOpen: (String) -> Unit,
) {
    Duo {
        ReadinessCard(health, date, onOpen)
        StepsCard(health, format, date, onOpen)
    }
    SleepCard(health, format, date, onOpen)
    for (workout in health.workoutsOn(date)) WorkoutCard(workout, health, format) { onOpen("workout/${workout.id}") }
    if (date == health.today) TonightCard(health, format)
}

@Composable
private fun RowScope.ReadinessCard(
    health: Health,
    date: LocalDate,
    onOpen: (String) -> Unit,
) {
    val palette = LocalPalette.current
    val ready = health.readiness(date)
    Tile(Modifier.weight(1f).fillMaxHeight(), onClick = { onOpen("readiness") }) {
        Words("Readiness", weight = 500)
        if (ready == null) {
            Title(if (date == health.today) "Back after your next night" else "No score", Modifier.padding(top = 6.dp), 20)
            return@Tile
        }
        val tone = if (ready.level == Readiness.Level.EASY) palette.move else palette.good
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Figure(listOf("${ready.score}" to ""), size = 46)
                Words(Compare.score(ready.score, health.usualReadiness), Modifier.padding(top = 6.dp), 14, 500, tone)
            }
            Drawing(Modifier.width(18.dp).height(58.dp)) {
                Charts.gauge(this, (ready.score - 50) / 50f, if (ready.level == Readiness.Level.EASY) inks.move else inks.good)
            }
        }
    }
}

@Composable
private fun RowScope.StepsCard(
    health: Health,
    format: Format,
    date: LocalDate,
    onOpen: (String) -> Unit,
) {
    val day = health.day(date)
    val busy = remember(health, date) { workoutHours(health, date) }
    Tile(Modifier.weight(1f).fillMaxHeight(), onClick = { onOpen("steps") }) {
        Words("Steps", weight = 500)
        Figure(listOf(format.number(day.totalSteps) to ""), size = 32)
        Spacer(Modifier.weight(1f))
        Drawing(Modifier.fillMaxWidth().padding(top = 8.dp).height(44.dp)) { Charts.hours(this, hours(day.steps), busy) }
    }
}

fun hours(steps: IntArray): List<Int> = steps.toList().chunked(SLOTS / 24) { it.sum() }

fun workoutHours(
    health: Health,
    date: LocalDate,
): Set<Int> =
    health
        .workoutsOn(date)
        .filter {
            it.kind.paced
        }.flatMap { it.start.at(health.zone).hour..it.end.at(health.zone).hour }
        .toSet()

@Composable
private fun SleepCard(
    health: Health,
    format: Format,
    date: LocalDate,
    onOpen: (String) -> Unit,
) {
    val night = health.night(date)
    if (night == null) {
        Tile {
            Words("Sleep", weight = 500)
            Title("No sleep recorded", Modifier.padding(top = 2.dp), 20)
            Words("Your averages skip this night, so nothing drops.", Modifier.padding(top = 4.dp), 15)
        }
        return
    }
    val times = "${format.clock(night.start.minutesFrom(date, health.zone))} to ${format.clock(night.end.minutesFrom(date, health.zone))}"
    Tile(onClick = { onOpen("sleep") }) {
        Between {
            Words("Sleep", weight = 500)
            Words(times)
        }
        Figure(spanParts(night.asleepMinutes), size = 34)
        if (night.hasStages) {
            Drawing(Modifier.fillMaxWidth().padding(top = 12.dp).height(68.dp), "Sleep stages through the night") {
                NightChart(night.spans, night.start, night.end, labels = false).draw(this)
            }
        }
    }
}

@Composable
private fun TonightCard(
    health: Health,
    format: Format,
) {
    val bed = health.bedBy ?: return
    if (health.now.hour < 15) return
    Tile(
        padding =
            androidx.compose.foundation.layout
                .PaddingValues(horizontal = 14.dp, vertical = 2.dp),
    ) {
        Item(
            "Bed by ${format.clock(bed)}",
            "To reach ${format.span(health.settings.sleepGoal)} by your usual wake-up time",
            glyph = Glyph.SLEEP,
            color = LocalPalette.current.sleep,
        )
    }
}

/** Today for someone with only a phone: steps lead, and nothing asks for data that can't exist. */
@Composable
private fun PhoneDay(
    health: Health,
    format: Format,
    date: LocalDate,
    onChoose: (LocalDate) -> Unit,
    onOpen: (String) -> Unit,
) {
    val palette = LocalPalette.current
    val day = health.day(date)
    StepsChart(health, format, date)
    DayStrip(health.week, date, format, onChoose, Modifier.padding(vertical = 10.dp))
    Stack {
        Duo {
            Small("Distance", day.distance?.let { listOf(format.distance(it) to format.distanceUnit) }, Modifier.weight(1f))
            Small("Energy", day.energy?.let { listOf(format.number(it.toInt()) to "cal") }, Modifier.weight(1f))
        }
        for (workout in health.workoutsOn(date)) WorkoutCard(workout, health, format) { onOpen("workout/${workout.id}") }
        Tile(onClick = { onOpen("devices") }) {
            Title("See your heart too", size = 20)
            Words("Connect a Fitbit or Pixel Watch to add heart rate, sleep and readiness.", Modifier.padding(top = 4.dp), 15)
            Words("Add a device", Modifier.padding(top = 12.dp), 15, 600, palette.ink)
        }
    }
}

@Composable
fun Small(
    label: String,
    parts: List<Pair<String, String>>?,
    modifier: Modifier = Modifier,
    about: String? = null,
) = Tile(
    modifier.fillMaxHeight(),
    androidx.compose.foundation.layout
        .PaddingValues(horizontal = 16.dp, vertical = 14.dp),
) {
    Words(label, weight = 500, lines = 1)
    Figure(parts ?: listOf("–" to ""), Modifier.padding(top = 2.dp), 26)
    if (about != null) Words(about, Modifier.padding(top = 2.dp))
}
