package top.yeetfactory.health.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yeetfactory.health.core.Beat
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Workout
import top.yeetfactory.health.core.Workouts
import top.yeetfactory.health.core.Zone
import top.yeetfactory.health.core.minutesFrom
import top.yeetfactory.health.draw.Board
import top.yeetfactory.health.draw.Charts
import top.yeetfactory.health.draw.LineChart
import top.yeetfactory.health.draw.Route
import kotlin.math.hypot

@Composable
fun WorkoutScreen(
    workout: Workout,
    health: Health,
    format: Format,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Page(title(workout, health), modifier, onBack) {
        val moment = "${format.day(
            workout.day(health.zone),
            health.today,
        )}, ${format.clock(workout.start.minutesFrom(workout.day(health.zone), health.zone))}"
        if (workout.route.size > 5) {
            RouteView(workout, health, format)
        } else {
            Readout(moment, if (workout.distance != null) size(workout, format) else spanParts(workout.minutes), size = 72) {
                workout.average?.let { Sentence("$it bpm", "on average", tone = LocalPalette.current.heart) }
            }
        }
        Stack(Modifier.padding(top = 10.dp)) {
            Duo {
                val distance = workout.distance
                if (distance != null) Small("Distance", listOf(format.distance(distance) to format.distanceUnit), Modifier.weight(1f))
                Small("Time", listOf(format.stopwatch(workout.end - workout.start) to ""), Modifier.weight(1f))
                if (distance != null && distance > 200 && workout.kind.travels) {
                    if (workout.kind.paced) {
                        Small(
                            "Pace",
                            listOf(format.pace((workout.end - workout.start) / (distance / 1000)) to "/${format.distanceUnit}"),
                            Modifier.weight(1f),
                        )
                    } else {
                        val speed = distance / (workout.end - workout.start) * 3600
                        Small("Speed", listOf(format.distance(speed) to "${format.distanceUnit}/h"), Modifier.weight(1f))
                    }
                }
            }
            if (workout.beats.size > 5) {
                if (workout.route.size <= 5) HeartOver(workout, health, format)
                ZoneSplit(workout, health)
            }
            Splits(workout, format)
            Tile {
                val energy = workout.energy?.let { "${format.number(it.toInt())} calories" }
                val top = workout.highest?.let { "$it bpm at the top" }
                Title(listOfNotNull(energy, top).joinToString(", ").ifEmpty { "${workout.minutes} minutes" })
                Words("$moment, from ${appName(workout.source).ifEmpty { "Health Connect" }}")
            }
        }
    }
}

private fun nearestBeat(
    beats: List<Beat>,
    time: Long,
): Beat? = beats.minByOrNull { kotlin.math.abs(it.time - time) }

/** The route from above, coloured by how hard the heart worked. Slide along it to read any moment. */
@Composable
private fun RouteView(
    workout: Workout,
    health: Health,
    format: Format,
) {
    val palette = LocalPalette.current
    val route = workout.route
    val covered = remember(workout) { Workouts.covered(route, workout.distance) }
    val beats = remember(workout) { route.map { nearestBeat(workout.beats, it.time)?.bpm } }
    var touched by rememberSaveable(workout.id) { mutableIntStateOf(-1) }
    val held = touched >= 0
    val at = if (held) touched else beats.indices.maxByOrNull { beats[it] ?: 0 } ?: 0
    val seconds = route[at].time - workout.start
    val points = remember(workout) { route.map { it.lat to it.lng } }

    fun color(place: Int) = beats[place]?.let { palette.inks.of(health.zones.of(it)) } ?: palette.inks.move
    Readout(
        if (held) {
            "${format.distance(
                covered[at],
            )} ${format.distanceUnit} in, ${format.stopwatch(
                seconds,
            )}"
        } else {
            "Hardest at ${format.distance(covered[at])} ${format.distanceUnit}"
        },
        listOf((beats[at]?.toString() ?: "–") to "bpm"),
        size = 60,
    )
    Scrub(
        label = "Your route. Slide along it to read your heart rate at each place.",
        reading = "${format.distance(covered[at])} ${format.distanceUnit}, ${beats[at] ?: "unknown"} beats a minute",
        at = at,
        last = route.size - 1,
        placeAt = { x, width -> alongRoute(points, x, width, touched.takeIf { it >= 0 } ?: at) },
        onScrub = { touched = it.coerceIn(0, route.size - 1) },
        modifier = Modifier.fillMaxWidth().height(300.dp),
    ) { Charts.route(this, points, ::color, at = at) }
}

/** The place on the route nearest to a finger's sideways position. Of several, the one closest to where it was wins. */
private fun alongRoute(
    points: List<Pair<Double, Double>>,
    x: Float,
    width: Float,
    before: Int,
): Int {
    val placed = Route.fit(points, width - PAD * 2, HEIGHT)
    return placed.indices.minByOrNull {
        hypot(
            (placed[it].first - (x - PAD)).toDouble(),
            kotlin.math.abs(it - before) * 60.0 / placed.size,
        )
    }
        ?: 0
}

private const val PAD = 34f
private const val HEIGHT = 300f - PAD * 2

@Composable
private fun HeartOver(
    workout: Workout,
    health: Health,
    format: Format,
) {
    val palette = LocalPalette.current
    val beats = workout.beats
    var touched by rememberSaveable(workout.id) { mutableIntStateOf(-1) }
    val held = touched >= 0
    val at = if (held) touched.coerceAtMost(beats.size - 1) else beats.indices.maxBy { beats[it].bpm }
    val chart =
        LineChart(
            values = FloatArray(beats.size) { beats[it].bpm.toFloat() },
            min = beats.minOf { it.bpm } - 8f,
            max = beats.maxOf { it.bpm } + 6f,
            color = { palette.inks.of(health.zones.of(beats[it].bpm)) },
            axis = listOf(0 to "Start", beats.size - 1 to format.stopwatch(workout.end - workout.start)),
            at = at,
            held = held,
            behind = palette.inks.card,
            top = 20f,
        )
    Tile(
        padding =
            androidx.compose.foundation.layout
                .PaddingValues(vertical = 16.dp),
    ) {
        Between(Modifier.padding(horizontal = 20.dp)) {
            Title("${beats[at].bpm} bpm")
            Words("at ${format.stopwatch(beats[at].time - workout.start)}")
        }
        Scrub(
            label = "Heart rate through the workout",
            reading = "${format.stopwatch(beats[at].time - workout.start)}, ${beats[at].bpm} beats a minute",
            at = at,
            last = beats.size - 1,
            placeAt = chart::placeAt,
            onScrub = { touched = it },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(150.dp),
        ) { chart.draw(this) }
    }
}

@Composable
private fun ZoneSplit(
    workout: Workout,
    health: Health,
) {
    val time = health.zones.seconds(workout.beats)
    if (time.values.sum() < 60) return
    Tile {
        Between {
            Title("Time in each zone")
            workout.average?.let { Words("Average $it bpm") }
        }
        Drawing(Modifier.fillMaxWidth().padding(vertical = 12.dp).height(26.dp)) {
            Charts.split(this, Zone.entries.map { time.getValue(it).toFloat() to inks.of(it) })
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            for (zone in Zone.entries) {
                val minutes = (time.getValue(zone) + 30) / 60
                if (minutes > 0) Words("${zone.label} ${minutes}m", size = 13)
            }
        }
    }
}

@Composable
private fun Splits(
    workout: Workout,
    format: Format,
) {
    if (!workout.kind.paced || workout.route.size <= 5) return
    val palette = LocalPalette.current
    val splits = remember(workout) { Workouts.splits(workout.route, workout.distance) }.filter { it.km >= 0.2 }
    if (splits.size < 2) return
    val (slow, fast) = splits.maxOf { it.pace } to splits.minOf { it.pace }
    val spread = maxOf(slow - fast, 20)
    val best = splits.indexOfFirst { it.pace == fast }
    val steady = slow - fast < 15
    val quicker = splits.last().pace < splits.first().pace
    Tile {
        Between {
            Title("Each kilometre")
            Words(
                if (steady) {
                    "Very even"
                } else if (quicker) {
                    "Faster at the end"
                } else {
                    "Faster at the start"
                },
            )
        }
        // Past ten kilometres the times no longer fit over the bars, so only the fastest keeps its label.
        val all = splits.size <= 9
        Drawing(
            Modifier.fillMaxWidth().padding(top = 12.dp).height(112.dp),
            splits.withIndex().joinToString(". ") { (i, split) -> "Kilometre ${i + 1}, ${format.stopwatch(split.pace.toLong())}" },
        ) {
            val gap = if (all) 8f else 4f
            val wide = (width - gap * (splits.size - 1)) / splits.size
            splits.forEachIndexed { i, split ->
                val tall = 34 + (slow - split.pace).toFloat() / spread * 52
                val x = i * (wide + gap)
                box(x, height - tall, wide, tall, minOf(10f, wide / 3), if (i == best) palette.inks.move else palette.inks.dim)
                if (all || i == best) {
                    val at = (x + wide / 2).coerceIn(16f, width - 16f)
                    text(format.stopwatch(split.pace.toLong()), at, height - tall - 8, inks.ink, 13f, 600, Board.Side.CENTRE)
                }
            }
        }
    }
}

/** Shown when a workout was deleted in the app it came from. */
@Composable
fun GoneScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Page("Workout", modifier, onBack) {
    Column(Modifier.padding(20.dp), Arrangement.spacedBy(6.dp), Alignment.Start) {
        Title("This workout is gone", size = 26)
        Words("It was removed from the app that recorded it.", size = 16)
    }
}
