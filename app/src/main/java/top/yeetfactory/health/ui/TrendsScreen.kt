package top.yeetfactory.health.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Week
import top.yeetfactory.health.draw.Charts
import top.yeetfactory.health.draw.Glyph
import top.yeetfactory.health.draw.LineChart
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TrendsScreen(
    health: Health,
    format: Format,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) = Page("Trends", modifier, actions = { RoundButton(Glyph.SETTINGS, "Settings", { onOpen("settings") }) }) {
    val weeks = remember(health) { health.weeks() }
    Title(headline(weeks), Modifier.padding(start = 20.dp, end = 32.dp, bottom = 16.dp), 30)
    Stack {
        if (weeks.size < 2) {
            Tile {
                Title("Check back next week")
                Words("This page compares whole weeks, so it needs at least two.", Modifier.padding(top = 4.dp), 15)
            }
        } else {
            WeekLine("Resting heart rate", weeks, format, { it.resting }, { listOf("${it.roundToInt()}" to "bpm") }, 1.0, "bpm", false)
            WeekSleep(weeks, format)
            WeekLine(
                "Steps a day",
                weeks,
                format,
                { it.steps?.toDouble() },
                { listOf(format.number(it.roundToInt()) to "") },
                300.0,
                "",
                true,
            )
        }
        AfterWorkouts(health, format)
        health.restingAfterShortNight?.takeIf { it.apart >= 1 }?.let {
            Tile(padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                Item(
                    "${it.apart.roundToInt()} bpm higher after short nights",
                    "Your resting heart rate, over all your nights",
                    glyph = Glyph.HEART,
                    color = LocalPalette.current.heart,
                )
            }
        }
        if (health.weights.isNotEmpty()) {
            Tile(padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp), onClick = { onOpen("weight") }) {
                val (value, unit) = kilos(health.weights.last().kg, format)
                Item("Weight", "$value $unit now", glyph = Glyph.SCALE) { Mark(Glyph.NEXT, size = 18.dp) }
            }
        }
    }
}

/** The clearest change over these weeks, in words. */
private fun headline(weeks: List<Week>): String {
    fun change(value: (Week) -> Double?): Double? {
        val known = weeks.mapNotNull(value)
        if (known.size < 3) return null
        val part = maxOf(1, known.size / 3)
        return known.takeLast(part).average() - known.take(part).average()
    }
    val resting = change { it.resting } ?: 0.0
    val sleep = change { it.sleep?.toDouble() } ?: 0.0
    val steps = change { it.steps?.toDouble() } ?: 0.0
    return when {
        weeks.size < 2 -> "Your weeks will line up here"
        resting <= -1.5 -> "Your heart is getting calmer"
        sleep >= 15 -> "You're sleeping more"
        steps >= 1000 -> "You're moving more"
        resting >= 2 -> "Your resting heart rate is creeping up"
        sleep <= -20 -> "Your nights are getting shorter"
        steps <= -1500 -> "You're moving less than before"
        else -> "Steady as you go"
    }
}

private fun name(back: Int): String =
    when (back) {
        0 -> "Last 7 days"
        1 -> "A week ago"
        else -> "$back weeks ago"
    }

@Composable
private fun WeekLine(
    label: String,
    weeks: List<Week>,
    format: Format,
    value: (Week) -> Double?,
    show: (Double) -> List<Pair<String, String>>,
    step: Double,
    unit: String,
    more: Boolean,
) {
    val palette = LocalPalette.current
    val values = weeks.map { value(it)?.toFloat() ?: Float.NaN }.toFloatArray()
    val known = values.indices.filter { !values[it].isNaN() }
    if (known.size < 2) return
    var touched by rememberSaveable { mutableIntStateOf(-1) }
    val at = if (touched in known) touched else known.last()
    val apart = values[at] - values[known.first()]
    Tile(padding = PaddingValues(vertical = 16.dp)) {
        Between(Modifier.padding(horizontal = 20.dp)) {
            Column {
                Words("$label, ${name(weeks.size - 1 - at).lowercase()}", weight = 500)
                Figure(show(values[at].toDouble()), size = 34)
            }
            if (at != known.first()) {
                Column(horizontalAlignment = Alignment.End) {
                    val same = abs(apart) < step
                    val tone =
                        if (same) {
                            palette.ink
                        } else if (apart > 0 == more) {
                            palette.good
                        } else {
                            palette.move
                        }
                    Title(
                        if (same) {
                            "About the same"
                        } else {
                            "${format.number(
                                abs(apart).roundToInt(),
                            )} $unit ${if (apart > 0) "more" else "less"}".replace("  ", " ")
                        },
                        color = tone,
                    )
                    Words("than ${format.shortDate(weeks[known.first()].start)}")
                }
            }
        }
        val seen = known.map { values[it] }
        val pad = maxOf((seen.max() - seen.min()) * 0.2f, step.toFloat())
        val chart =
            LineChart(
                values = values,
                min = seen.min() - pad,
                max = seen.max() + pad,
                color = { if (more) palette.inks.move else palette.inks.heart },
                axis = months(weeks, format),
                at = at,
                held = touched >= 0,
                left = 28f,
                right = 28f,
                top = 18f,
                dots = true,
                filled = false,
                behind = palette.inks.card,
            )
        Scrub(
            label = "$label in each week",
            reading = "${name(weeks.size - 1 - at)}, ${show(values[at].toDouble()).joinToString(" ") { "${it.first} ${it.second}" }}",
            at = at,
            last = weeks.size - 1,
            placeAt = { x, width ->
                val raw = (x - 28) / (width - 56) * (weeks.size - 1)
                known.minBy { abs(it - raw) }
            },
            onScrub = { touched = it },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(140.dp),
        ) { chart.draw(this) }
    }
}

/** A month's name where its first week begins, leaving out any that would touch the one before. */
private fun months(
    weeks: List<Week>,
    format: Format,
): List<Pair<Int, String>> {
    val out = mutableListOf<Pair<Int, String>>()
    weeks.forEachIndexed { i, week ->
        val fresh = i == 0 || weeks[i - 1].start.month != week.start.month
        if (fresh && (out.isEmpty() || i - out.last().first >= maxOf(2, weeks.size / 6))) out += i to format.month(week.start)
    }
    return out
}

@Composable
private fun WeekSleep(
    weeks: List<Week>,
    format: Format,
) {
    val palette = LocalPalette.current
    val known = weeks.mapNotNull { it.sleep }
    if (known.size < 2) return
    val apart = known.last() - known.first()
    Tile {
        Between {
            Column {
                Words("Sleep a night, last 7 days", weight = 500)
                Figure(spanParts(known.last()), size = 32)
            }
            Column(horizontalAlignment = Alignment.End) {
                Title(
                    if (abs(apart) <
                        5
                    ) {
                        "About the same"
                    } else {
                        "${format.span(abs(apart))} ${if (apart > 0) "more" else "less"}"
                    },
                    color =
                        if (apart >
                            4
                        ) {
                            palette.good
                        } else if (apart < -4) {
                            palette.move
                        } else {
                            palette.ink
                        },
                )
                Words("than ${format.shortDate(weeks.first { it.sleep != null }.start)}")
            }
        }
        // Starting the bars at zero hides a half-hour change, so they start a little under the shortest week.
        val low = known.min() - 60f
        val high = known.max().toFloat()
        Drawing(
            Modifier.fillMaxWidth().padding(top = 12.dp).height(74.dp),
            weeks
                .mapIndexed {
                    i,
                    week,
                    ->
                    "${name(weeks.size - 1 - i)}, ${week.sleep?.let(format::span) ?: "no sleep"}"
                }.joinToString(". "),
        ) {
            Charts.bars(this, weeks.map { week -> week.sleep?.let { (it - low) / (high - low) } }, {
                if (it ==
                    weeks.lastIndex
                ) {
                    inks.sleep
                } else {
                    inks.sleep3
                }
            })
        }
    }
}

@Composable
private fun AfterWorkouts(
    health: Health,
    format: Format,
) {
    val found = health.sleepAfterWorkout ?: return
    if (abs(found.apart) < 5) return
    val palette = LocalPalette.current
    Tile {
        Title("After a workout you sleep ${abs(found.apart).roundToInt()} minutes ${if (found.apart > 0) "longer" else "less"}")
        val top = maxOf(found.with, found.without).toFloat()
        for ((label, minutes, main) in listOf(Triple("After workouts", found.with, true), Triple("Other nights", found.without, false))) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Words(label, Modifier.width(104.dp), 15, lines = 1)
                Drawing(Modifier.weight(1f).height(12.dp)) {
                    Charts.progress(this, minutes.toFloat() / top * 0.98f, if (main) inks.sleep else inks.sleep3, track = inks.card)
                }
                Words(format.span(minutes.roundToInt()), Modifier.width(66.dp), 15, 600, palette.ink, TextAlign.End, 1)
            }
        }
    }
}
