package top.yeetfactory.health.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.ThemeMode
import top.yeetfactory.health.core.Workout
import top.yeetfactory.health.core.WorkoutKind
import top.yeetfactory.health.draw.Charts
import top.yeetfactory.health.draw.Glyph
import java.time.temporal.WeekFields

@Composable
fun FitnessScreen(
    health: Health,
    format: Format,
    onOpen: (String) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Page("Fitness", modifier, actions = { ThemeButton(health.settings.theme, onTheme) }) {
        Stack {
            ActiveWeek(health, format)
            Tile(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                Title("Recent")
                if (health.workouts.isEmpty()) {
                    Words("Workouts from Google Health, Strava and other apps show up here.", Modifier.padding(top = 4.dp), 15)
                }
                health.workouts.take(20).forEachIndexed { i, workout ->
                    if (i > 0) Divider()
                    WorkoutRow(workout, health, format, Modifier.tap { onOpen("workout/${workout.id}") })
                }
            }
        }
    }
}

@Composable
private fun ActiveWeek(
    health: Health,
    format: Format,
) {
    val palette = LocalPalette.current
    val days = health.weekSoFar(WeekFields.of(format.locale).firstDayOfWeek)
    val total = days.sumOf { health.active(it) }
    val goal = health.settings.activeGoal
    Tile {
        Between {
            Column {
                Words("This week", weight = 500)
                Figure(spanParts(total), size = 38)
            }
            Column(horizontalAlignment = Alignment.End) {
                Title(
                    if (total >=
                        goal
                    ) {
                        "Goal reached"
                    } else {
                        "${goal - total} to go"
                    },
                    color = if (total >= goal) palette.good else palette.ink,
                )
                Words("of $goal active min")
            }
        }
        Drawing(Modifier.fillMaxWidth().padding(top = 14.dp).height(12.dp)) { Charts.progress(this, total.toFloat() / goal, inks.move) }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.SpaceBetween) {
            for (day in days) {
                val minutes = health.active(day)
                Column(
                    Modifier.semantics(mergeDescendants = true) { contentDescription = "${format.date(day)}, $minutes active minutes" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val on = minutes >= 20
                    Box(Modifier.size(38.dp).clip(CircleShape).background(if (on) palette.move else palette.well), Alignment.Center) {
                        if (on) {
                            Mark(Glyph.CHECK, color = androidx.compose.ui.graphics.Color.White, size = 20.dp)
                        } else if (minutes > 0) {
                            Words("$minutes", size = 13, weight = 600)
                        }
                    }
                    Words(
                        format.letter(day),
                        Modifier.padding(top = 4.dp),
                        13,
                        if (day ==
                            health.today
                        ) {
                            600
                        } else {
                            500
                        },
                        if (day == health.today) palette.ink else palette.sub,
                    )
                }
            }
        }
    }
}

@Composable
fun WorkoutRow(
    workout: Workout,
    health: Health,
    format: Format,
    modifier: Modifier = Modifier,
) {
    val source = appName(workout.source)
    val day = format.day(workout.day(health.zone), health.today)
    Item(title(workout, health), if (source.isEmpty()) day else "$day, $source", modifier, workout.kind.glyph, LocalPalette.current.move) {
        Figure(size(workout, format), size = 20)
    }
}

/** The one number that sums a workout up: distance if it covered any, time if not. */
fun size(
    workout: Workout,
    format: Format,
): List<Pair<String, String>> =
    workout.distance?.takeIf { it >= 100 && workout.kind.travels }?.let {
        listOf(format.distance(it) to format.distanceUnit)
    } ?: listOf("${workout.minutes}" to "min")

@Composable
fun WorkoutCard(
    workout: Workout,
    health: Health,
    format: Format,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) = Tile(modifier, PaddingValues(horizontal = 14.dp, vertical = 2.dp), onClick) {
    val pace =
        workout.distance
            ?.takeIf {
                workout.kind.paced && it > 200
            }?.let { ", ${format.pace((workout.end - workout.start) / (it / 1000))} per ${format.distanceUnit}" }
    Item(title(workout, health), "${workout.minutes} min${pace.orEmpty()}", glyph = workout.kind.glyph, color = LocalPalette.current.move) {
        Figure(size(workout, format), size = 20)
    }
}
