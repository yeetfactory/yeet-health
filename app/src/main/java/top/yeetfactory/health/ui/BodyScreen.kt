package top.yeetfactory.health.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Insights
import top.yeetfactory.health.core.Range
import top.yeetfactory.health.core.SLOT_MINUTES
import top.yeetfactory.health.core.Signal
import top.yeetfactory.health.core.ThemeMode
import top.yeetfactory.health.core.Weight
import top.yeetfactory.health.core.at
import top.yeetfactory.health.draw.Charts
import top.yeetfactory.health.draw.Glyph
import top.yeetfactory.health.draw.LineChart
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun BodyScreen(
    health: Health,
    format: Format,
    onOpen: (String) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) = Page("Body", modifier, actions = { ThemeButton(health.settings.theme, onTheme) }) {
    val rows = Signal.entries.mapNotNull { signal -> health.latest(signal)?.let { signal to it } }
    val known = rows.mapNotNull { (signal, day) -> health.range(signal, day.date)?.let { Triple(signal, signal.of(day)!!, it) } }
    val out = known.filter { (_, value, range) -> value !in range }
    val headline =
        when {
            rows.isEmpty() -> {
                "Your body signals come from sleep"
            }

            known.isEmpty() -> {
                "Learning what's usual for you"
            }

            out.isEmpty() -> {
                "Everything is in your usual range"
            }

            out.size == 1 -> {
                out[0].let { (signal, value, range) ->
                    "${signal.title} is ${if (value > range.high) "higher" else "lower"} than usual"
                }
            }

            else -> {
                "${out.size} signals are outside your usual range"
            }
        }
    Title(headline, Modifier.padding(start = 20.dp, end = 40.dp, bottom = 16.dp), 30)
    Stack {
        if (rows.isEmpty()) {
            Tile {
                Title("Wear your band tonight")
                Words(
                    "HRV, resting heart rate, breathing and skin temperature are measured while you sleep.",
                    Modifier.padding(top = 4.dp),
                    15,
                )
            }
        } else {
            Tile(padding = PaddingValues(horizontal = 20.dp, vertical = 6.dp)) {
                rows.forEachIndexed { i, (signal, day) ->
                    if (i > 0) Divider()
                    SignalRow(
                        signal,
                        signal.of(day)!!,
                        health.range(signal, day.date),
                        format,
                        Modifier.tap { onOpen("signal/${signal.name}") },
                    )
                }
                Words(
                    if (known.isEmpty()) {
                        "After a few more nights, a grey band shows your own usual range."
                    } else {
                        "Grey is your own usual range from the last 30 nights."
                    },
                    Modifier.padding(top = 2.dp, bottom = 12.dp),
                )
            }
        }
        Duo {
            Lowest(health, format, Modifier.weight(1f))
            WeightCard(health, format, { onOpen("weight") }, Modifier.weight(1f))
        }
    }
}

/** What a value says next to what's usual, and whether that's a good sign. Null when it says neither. */
private fun verdict(
    signal: Signal,
    value: Double,
    range: Range?,
    format: Format,
): Pair<String, Boolean?> {
    if (range == null) return "Not enough nights yet" to null
    val apart = value - range.middle
    if (abs(apart) < signal.step) return "Steady" to null
    val amount = format.decimal(abs(apart), signal.decimals)
    val text = if (apart > 0) "Up $amount" else "Down $amount"
    val good = signal.better?.let { (it == Signal.Better.UP) == (apart > 0) } ?: if (value in range) null else false
    return text to good
}

@Composable
private fun SignalRow(
    signal: Signal,
    value: Double,
    range: Range?,
    format: Format,
    modifier: Modifier = Modifier,
) = Column(modifier.padding(vertical = 11.dp)) {
    val (text, good) = verdict(signal, value, range, format)
    Between {
        Column {
            Title(signal.title)
            Words(text)
        }
        Figure(listOf(format.value(signal, value) to signal.unit), size = 27)
    }
    if (range != null) {
        val bad = good == false && value !in range
        Drawing(
            Modifier.fillMaxWidth().padding(top = 6.dp).height(18.dp),
        ) { Charts.range(this, range, value, if (bad) inks.move else inks.good) }
    }
}

@Composable
private fun Lowest(
    health: Health,
    format: Format,
    modifier: Modifier = Modifier,
) = Tile(modifier.fillMaxHeight(), PaddingValues(horizontal = 18.dp, vertical = 16.dp)) {
    Words("Lowest asleep", weight = 500)
    val night = health.night(health.today) ?: health.night(health.today.minusDays(1))
    val low =
        night?.let {
            val day = health.day(it.day)
            val start = it.day.atStartOfDay(health.zone).toEpochSecond()
            day.heart
                .withIndex()
                .filter { (slot, bpm) ->
                    bpm > 0 && it.covers(start + slot * SLOT_MINUTES * 60L)
                }.minByOrNull { (_, bpm) -> bpm }
        }
    Figure(if (low == null) listOf("–" to "") else listOf("${low.value}" to "bpm"), size = 32)
    Words(if (low == null) "No sleep yet" else "At ${format.clock(low.index * SLOT_MINUTES)}", Modifier.padding(top = 4.dp))
}

@Composable
private fun WeightCard(
    health: Health,
    format: Format,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = Tile(modifier.fillMaxHeight(), PaddingValues(horizontal = 18.dp, vertical = 16.dp), onClick) {
    Words("Weight", weight = 500)
    val last = health.weights.lastOrNull()
    if (last == null) {
        Title("None yet", Modifier.padding(top = 4.dp), 20)
        return@Tile
    }
    Figure(listOf(kilos(last.kg, format)), size = 32)
    Spacer(Modifier.weight(1f))
    val recent = health.weights.takeLast(20).map { it.kg.toFloat() }
    if (recent.size >
        2
    ) {
        Drawing(Modifier.fillMaxWidth().padding(top = 8.dp).height(34.dp)) { Charts.spark(this, recent, inks.ink, end = inks.good) }
    }
}

private const val POUND = 0.45359237

/** Weight follows the same switch as distance: kilograms with kilometres, pounds with miles. */
fun kilos(
    kg: Double,
    format: Format,
): Pair<String, String> = if (format.miles) format.decimal(kg / POUND) to "lb" else format.decimal(kg) to "kg"

@Composable
fun SignalScreen(
    signal: Signal,
    health: Health,
    format: Format,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val dates = remember(health) { (29L downTo 0).map { health.today.minusDays(it) } }
    val values = remember(health, signal) { FloatArray(30) { signal.of(health.day(dates[it]))?.toFloat() ?: Float.NaN } }
    val last = values.indexOfLast { !it.isNaN() }
    var touched by rememberSaveable { mutableIntStateOf(-1) }
    val at = if (touched >= 0 && !values[touched].isNaN()) touched else last
    Page(signal.title, modifier, onBack) {
        if (at < 0) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Title("Nothing in the last 30 nights", Modifier.padding(vertical = 6.dp), 30)
                Words(signal.meaning, size = 16)
            }
            return@Page
        }
        val range = health.range(signal, dates[at]) ?: health.range(signal)
        val (text, good) = verdict(signal, values[at].toDouble(), range, format)
        Readout(
            if (at == 29) "Last night" else "Night to ${format.date(dates[at])}",
            listOf(format.value(signal, values[at].toDouble()) to signal.unit),
        ) {
            val usual = range?.let { "next to your usual ${format.value(signal, it.middle)}" }.orEmpty()
            Sentence(
                text,
                usual,
                tone =
                    if (good == true) {
                        palette.good
                    } else if (good == false) {
                        palette.move
                    } else {
                        palette.ink
                    },
            )
        }
        Stack(Modifier.padding(top = 14.dp)) {
            Tile(padding = PaddingValues(vertical = 16.dp)) {
                Between(Modifier.padding(horizontal = 20.dp)) {
                    Title("Last 30 nights")
                    if (range != null) Words("Usually ${format.value(signal, range.low)} to ${format.value(signal, range.high)}")
                }
                NightDots(signal, values, range, at, touched >= 0, dates, format) { touched = it }
            }
            Tile {
                Title("What it means")
                Words(signal.meaning, Modifier.padding(top = 4.dp), 16, color = palette.ink)
            }
            Movers(signal, health, format)
        }
    }
}

@Composable
private fun NightDots(
    signal: Signal,
    values: FloatArray,
    range: Range?,
    at: Int,
    held: Boolean,
    dates: List<LocalDate>,
    format: Format,
    onScrub: (Int) -> Unit,
) {
    val seen = values.filter { !it.isNaN() } + listOfNotNull(range?.low?.toFloat(), range?.high?.toFloat())
    val (low, high) = seen.min() to seen.max()
    val pad = maxOf((high - low) * 0.18f, signal.step.toFloat())

    fun place(
        x: Float,
        width: Float,
    ): Int {
        val raw = ((x - 26) / (width - 52) * 29).roundToInt()
        return values.indices.filter { !values[it].isNaN() }.minBy { abs(it - raw) }
    }
    Scrub(
        label = "${signal.title} over 30 nights",
        reading = "${format.date(dates[at])}, ${format.value(signal, values[at].toDouble())} ${signal.unit}",
        at = at,
        last = 29,
        placeAt = ::place,
        onScrub = { onScrub(it.coerceIn(0, 29)) },
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(170.dp),
    ) {
        val floor = height - 28

        fun x(i: Int) = 26 + i / 29f * (width - 52)

        fun y(value: Float) = floor - (value - low + pad) / (high - low + pad * 2) * floor
        if (range !=
            null
        ) {
            box(16f, y(range.high.toFloat()), width - 32, maxOf(4f, y(range.low.toFloat()) - y(range.high.toFloat())), 12f, inks.well)
        }
        if (held) line(x(at), 0f, x(at), floor, inks.ink, 1.5f)
        values.forEachIndexed { i, value -> if (!value.isNaN() && i != at) dot(x(i), y(value), 4f, inks.sub) }
        dot(x(at), y(values[at]), 8.5f, inks.good, inks.card)
        text(format.shortDate(dates[0]), 20f, height - 4)
        text("Last night", width - 20, height - 4, side = top.yeetfactory.health.draw.Board.Side.RIGHT)
    }
}

@Composable
private fun Movers(
    signal: Signal,
    health: Health,
    format: Format,
) {
    val palette = LocalPalette.current
    val movers = remember(health, signal) { health.movers(signal) }
    Tile {
        Title("What moves yours")
        if (movers.isEmpty()) {
            Words("No clear pattern yet. This compares your own nights, and needs a few of each kind.", Modifier.padding(top = 4.dp), 15)
        }
        movers.forEachIndexed { i, (habit, difference) ->
            if (i > 0) Divider()
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                val color =
                    when (habit) {
                        Insights.Habit.LONG_SLEEP -> palette.sleep
                        Insights.Habit.HARD_DAY -> palette.move
                        Insights.Habit.LATE_BED -> palette.sub
                    }
                Box(Modifier.size(12.dp).clip(CircleShape).background(color))
                Title(habit.label, Modifier.weight(1f))
                val good = signal.better?.let { (it == Signal.Better.UP) == (difference.apart > 0) }
                val tone =
                    if (good == null) {
                        palette.ink
                    } else if (good) {
                        palette.good
                    } else {
                        palette.move
                    }
                Title(
                    "${format.signed(difference.apart, maxOf(signal.decimals, if (abs(difference.apart) < 1) 1 else 0))} ${signal.unit}",
                    size = 18,
                    color = tone,
                )
            }
        }
        if (movers.isNotEmpty()) Words("These happened together. One may not cause the other.")
    }
}

@Composable
fun WeightScreen(
    health: Health,
    format: Format,
    onBack: () -> Unit,
    onGoal: (Double?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var aiming by rememberSaveable { mutableStateOf(false) }
    val palette = LocalPalette.current
    val since =
        health.today
            .minusDays(90)
            .atStartOfDay(health.zone)
            .toEpochSecond()
    val all = health.weights.filter { it.time >= since }.ifEmpty { health.weights.takeLast(1) }
    val goal = health.settings.weightGoal
    Page("Weight", modifier, onBack) {
        if (all.isEmpty()) {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(8.dp)) {
                Title("No weight yet", size = 30)
                Words("Your weight shows up here once it's in Google Health, from a smart scale or entered there.", size = 16)
            }
        } else {
            WeightChart(all, goal, health, format)
            Stack(Modifier.padding(top = 10.dp)) {
                val month =
                    health.weights.lastOrNull {
                        it.time <
                            health.now
                                .minusDays(30)
                                .atZone(health.zone)
                                .toEpochSecond()
                    }
                val change = month?.let { all.last().kg - it.kg }
                Duo {
                    val (amount, unit) = kilos(abs(change ?: 0.0), format)
                    val sign =
                        if (change == null || amount.none { it in '1'..'9' }) {
                            ""
                        } else if (change < 0) {
                            "−"
                        } else {
                            "+"
                        }
                    Small("Last 30 days", if (change == null) null else listOf(sign + amount to unit), Modifier.weight(1f))
                    Small(
                        "Goal",
                        goal?.let { listOf(kilos(it, format)) },
                        Modifier.weight(1f).tap { aiming = true },
                        if (goal ==
                            null
                        ) {
                            "Tap to set one"
                        } else {
                            "Tap to change"
                        },
                    )
                }
                Words("From Google Health.", Modifier.padding(horizontal = 8.dp))
            }
        }
    }
    val step = if (format.miles) POUND / 5 else 0.1
    if (aiming) {
        StepSheet("Weight goal", "A line on the chart to head for.", goal ?: all.lastOrNull()?.kg ?: 70.0, step * 5, 25.0..300.0, {
            listOf(kilos(it, format))
        }, {
            aiming = false
            onGoal(it)
        }, { aiming = false })
    }
}

@Composable
private fun WeightChart(
    all: List<Weight>,
    goal: Double?,
    health: Health,
    format: Format,
) {
    val palette = LocalPalette.current
    // One place a day, so a week without a reading looks as long as it was.
    val first =
        all
            .first()
            .time
            .at(health.zone)
            .toLocalDate()
    val length = maxOf(2, (health.today.toEpochDay() - first.toEpochDay()).toInt() + 1)
    val values =
        remember(all, length) {
            FloatArray(length) { Float.NaN }.also { days ->
                for (weight in all) {
                    days[
                        (
                            weight.time
                                .at(health.zone)
                                .toLocalDate()
                                .toEpochDay() - first.toEpochDay()
                        ).toInt().coerceIn(
                            0,
                            length - 1,
                        ),
                    ] =
                        weight.kg.toFloat()
                }
                var last = -1
                for (i in days.indices) {
                    if (days[i].isNaN()) continue
                    if (last >= 0) for (gap in last + 1..<i) days[gap] = days[last] + (days[i] - days[last]) * (gap - last) / (i - last)
                    last = i
                }
            }
        }
    val end = values.indexOfLast { !it.isNaN() }
    var touched by rememberSaveable { mutableIntStateOf(-1) }
    val at = if (touched in 0..end) touched else end
    val change = values[at] - values.first { !it.isNaN() }
    val (amount, unit) = kilos(abs(change).toDouble(), format)
    Readout(format.day(first.plusDays(at.toLong()), health.today), listOf(kilos(values[at].toDouble(), format))) {
        if (at > 0) Sentence("$amount $unit ${if (change <= 0) "less" else "more"}", "than on ${format.shortDate(first)}")
    }
    val seen = values.filter { !it.isNaN() } + listOfNotNull(goal?.toFloat())
    val chart =
        LineChart(
            values = values,
            min = seen.min() - 0.6f,
            max = seen.max() + 0.6f,
            color = { palette.inks.ink },
            goal = goal?.let { it.toFloat() to "Goal" },
            axis = listOf(0 to format.shortDate(first), length - 1 to "Today"),
            at = at,
            held = touched >= 0,
            filled = false,
        )
    Scrub(
        label = "Weight over time",
        reading = "${format.date(first.plusDays(at.toLong()))}, ${kilos(values[at].toDouble(), format).let { "${it.first} ${it.second}" }}",
        at = at,
        last = length - 1,
        placeAt = { x, width -> chart.placeAt(x, width).coerceAtMost(end) },
        onScrub = { touched = it },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(210.dp),
    ) { chart.draw(this) }
}
