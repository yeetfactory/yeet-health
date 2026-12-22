package top.yeetfactory.health.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Night
import top.yeetfactory.health.core.Signal
import top.yeetfactory.health.core.Stage
import top.yeetfactory.health.core.ThemeMode
import top.yeetfactory.health.core.minutesFrom
import top.yeetfactory.health.draw.Charts
import top.yeetfactory.health.draw.NightChart
import top.yeetfactory.health.draw.title
import java.time.LocalDate

@Composable
fun SleepScreen(
    health: Health,
    format: Format,
    onOpen: (String) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val (date, choose) = rememberChosenDay(health.today)
    val night = health.night(date)
    Page("Sleep", modifier, actions = { ThemeButton(health.settings.theme, onTheme) }) {
        if (night == null) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                Words(if (date == health.today) "Last night" else "Night to ${format.date(date)}", size = 16, weight = 500)
                Title("No sleep recorded", Modifier.padding(vertical = 6.dp), 34)
                Words(
                    "Sleep can take a while to arrive after you wake up. A night without your band is left out of your averages.",
                    size = 16,
                )
            }
        } else {
            NightHero(health, format, night)
        }
        Stack(Modifier.padding(top = 10.dp)) {
            Bedtimes(health, format, date, choose)
            if (night != null && night.hasStages) Stages(night, format)
            Vitals(health, format, date, onOpen)
        }
    }
}

@Composable
private fun NightHero(
    health: Health,
    format: Format,
    night: Night,
) {
    val palette = LocalPalette.current
    var touched by rememberSaveable(night.start) { mutableLongStateOf(-1L) }
    val held = touched >= 0 && night.hasStages
    val label = if (night.day == health.today) "Last night" else "Night to ${format.date(night.day)}"
    Readout(label, spanParts(night.asleepMinutes), size = 68) {
        val stage = if (held) night.stageAt(touched) else null
        val short = health.settings.sleepGoal - night.asleepMinutes
        when {
            held && stage != null -> {
                Sentence(
                    if (stage == Stage.AWAKE) "Awake" else "${stage.title} sleep",
                    "at ${format.clock(touched.minutesFrom(night.day, health.zone))}",
                    tone = if (stage == Stage.AWAKE) palette.move else palette.sleep,
                )
            }

            short > 5 -> {
                Sentence("${format.span(short)} short", "of your ${format.span(health.settings.sleepGoal)} goal")
            }

            else -> {
                Sentence("All the sleep you wanted", "", tone = palette.good)
            }
        }
    }
    if (!night.hasStages) {
        Words("The app that recorded this night doesn't share sleep stages.", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), 15)
        return
    }
    val chart =
        remember(night, touched, format) {
            val hour = 3600L
            // Whole hours on both sides, so the times under the chart are round ones.
            val from = night.start - Math.floorMod(night.start - night.day.atStartOfDay(health.zone).toEpochSecond(), hour)
            val length = night.end - from
            val step = if (length > 9 * hour) 3 * hour else 2 * hour
            val to = from + (length + step - 1) / step * step
            val axis = (from..to step step).map { it to format.hour(Math.floorMod(it.minutesFrom(night.day, health.zone), 1440) / 60) }
            NightChart(night.spans, from, to, axis, at = touched.takeIf { held })
        }
    val minutes = ((night.end - night.start) / 60).toInt()
    Scrub(
        label = "Sleep stages through the night",
        reading =
            if (held) {
                "${night
                    .stageAt(
                        touched,
                    )?.title ?: ""}, ${format.clock(touched.minutesFrom(night.day, health.zone))}"
            } else {
                format.span(night.asleepMinutes)
            },
        at = if (held) ((touched - night.start) / 60).toInt() else 0,
        last = minutes,
        placeAt = { x, width -> ((chart.timeAt(x, width) - night.start) / 60).toInt().coerceIn(0, minutes - 1) },
        onScrub = { touched = night.start + it * 60L },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(172.dp),
    ) { chart.draw(this) }
}

@Composable
private fun Bedtimes(
    health: Health,
    format: Format,
    date: LocalDate,
    onChoose: (LocalDate) -> Unit,
) {
    val palette = LocalPalette.current
    val nights = health.week.map { it to health.night(it) }
    if (nights.all { it.second == null }) return
    val usual = health.usualBedtime
    val starts = nights.mapNotNull { (day, night) -> night?.start?.minutesFrom(day, health.zone) } + listOfNotNull(usual)
    val ends = nights.mapNotNull { (day, night) -> night?.end?.minutesFrom(day, health.zone) }
    val top = starts.min() - 20
    val scale = 82f / (ends.max() - top)
    Tile {
        Between {
            Title("Bedtimes")
            if (usual != null) Words("Usually ${format.clock(usual)}")
        }
        Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(106.dp)) {
            if (usual != null) {
                Drawing(Modifier.fillMaxWidth().height(82.dp)) {
                    line(0f, (usual - top) * scale, width, (usual - top) * scale, faded(inks.sub, 0.55f), 2f, 0.5f to 5f)
                }
            }
            Row(Modifier.fillMaxWidth().fillMaxHeight().selectableGroup()) {
                for ((day, night) in nights) {
                    val on = day == date
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(on, role = Role.Tab) { onChoose(day) }
                            .semantics {
                                contentDescription =
                                    "${format.date(day)}, ${night?.let { format.span(it.asleepMinutes) } ?: "no sleep recorded"}"
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.weight(1f)) {
                            if (night != null) {
                                val from = night.start.minutesFrom(day, health.zone) - top
                                val length = night.end.minutesFrom(day, health.zone) - top - from
                                Box(
                                    Modifier
                                        .offset(y = (from * scale).dp)
                                        .width(24.dp)
                                        .height((length * scale).dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (on) palette.sleep else palette.sleep3),
                                )
                            }
                        }
                        Words(
                            format.weekday(day),
                            size = 13,
                            weight = if (on) 600 else 500,
                            color = if (on) palette.ink else palette.sub,
                            lines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Stages(
    night: Night,
    format: Format,
) = Tile(padding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)) {
    val longest = maxOf(1, Stage.entries.maxOf { night.minutes(it) })
    for (stage in Stage.entries.reversed()) {
        val minutes = night.minutes(stage)
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Words(stage.title, Modifier.width(60.dp), 15, 500, LocalPalette.current.ink, lines = 1)
            Drawing(
                Modifier.weight(1f).height(10.dp),
            ) { Charts.progress(this, minutes * 0.94f / longest, inks.of(stage), track = inks.well) }
            Words(
                format.span(minutes),
                Modifier.width(68.dp),
                15,
                600,
                LocalPalette.current.ink,
                androidx.compose.ui.text.style.TextAlign.End,
                1,
            )
        }
    }
}

/** The four body signals from the same night. */
@Composable
private fun Vitals(
    health: Health,
    format: Format,
    date: LocalDate,
    onOpen: (String) -> Unit,
) {
    val day = health.day(date)
    if (Signal.entries.all { it.of(day) == null }) return
    Tile(padding = PaddingValues(horizontal = 20.dp, vertical = 13.dp), onClick = { onOpen("body") }) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            for (signal in Signal.entries) {
                val value = signal.of(day)
                Column {
                    Words(
                        when (signal) {
                            Signal.RESTING -> "Resting"
                            Signal.BREATHING -> "Breathing"
                            Signal.SKIN -> "Skin"
                            Signal.HRV -> "HRV"
                        },
                    )
                    Figure(
                        listOf(
                            if (value ==
                                null
                            ) {
                                "–" to ""
                            } else {
                                format.value(signal, value) to
                                    if (signal ==
                                        Signal.BREATHING
                                    ) {
                                        "/min"
                                    } else {
                                        signal.unit
                                    }
                            },
                        ),
                        size = 23,
                    )
                }
            }
        }
    }
}
