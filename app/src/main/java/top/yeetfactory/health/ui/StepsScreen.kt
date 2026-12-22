package top.yeetfactory.health.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import top.yeetfactory.health.core.Active
import top.yeetfactory.health.core.DayView
import top.yeetfactory.health.core.Doing
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.SLOTS
import top.yeetfactory.health.core.SLOT_MINUTES
import top.yeetfactory.health.core.Series
import top.yeetfactory.health.draw.LineChart
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun StepsScreen(
    health: Health,
    format: Format,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (date, choose) = rememberChosenDay(health.today)
    val day = health.day(date)
    Page("Steps", modifier, onBack) {
        StepsChart(health, format, date)
        Stack(Modifier.padding(top = 10.dp)) {
            Duo {
                Small("Distance", day.distance?.let { listOf(format.distance(it) to format.distanceUnit) }, Modifier.weight(1f))
                Small("Moving", Active.moving(day).let { listOf("${it / 60}:${"%02d".format(it % 60)}" to "h") }, Modifier.weight(1f))
                Small("Energy", day.energy?.let { listOf(format.number(it.toInt()) to "cal") }, Modifier.weight(1f))
            }
            Tile {
                val counts = health.week.map { health.day(it).totalSteps }
                Between {
                    Title("Last 7 days")
                    Words(format.number(counts.sum()))
                }
                val top = maxOf(health.settings.stepGoal * 1.2, counts.max() * 1.05).toFloat()
                WeekBars(
                    days = health.week,
                    chosen = date,
                    format = format,
                    share = { health.day(it).totalSteps / top },
                    color = { day, on ->
                        val palette = LocalPalette.current
                        if (on) {
                            palette.move
                        } else if (health.day(day).totalSteps >= health.settings.stepGoal) {
                            palette.ink
                        } else {
                            palette.dim
                        }
                    },
                    describe = { "${format.date(it)}, ${format.number(health.day(it).totalSteps)} steps" },
                    onChoose = choose,
                    goal = health.settings.stepGoal / top,
                )
            }
            Words(
                if (health.hasHeart) "Health Connect adds up your band and phone, and counts each step once." else "Counted by your phone.",
                Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

/** Bars for seven days that are also the way to pick one. */
@Composable
fun WeekBars(
    days: List<LocalDate>,
    chosen: LocalDate,
    format: Format,
    share: (LocalDate) -> Float?,
    color: @Composable (LocalDate, Boolean) -> Color,
    describe: (LocalDate) -> String,
    onChoose: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    goal: Float? = null,
) {
    val palette = LocalPalette.current
    Box(modifier.fillMaxWidth().padding(top = 12.dp).height(150.dp)) {
        if (goal != null) {
            Drawing(Modifier.fillMaxWidth().padding(bottom = 26.dp).fillMaxHeight()) {
                line(0f, height * (1 - goal), width, height * (1 - goal), inks.dim, 2f, 5f to 6f)
            }
        }
        Row(Modifier.fillMaxWidth().fillMaxHeight().selectableGroup(), Arrangement.spacedBy(12.dp)) {
            for (day in days) {
                val on = day == chosen
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(on, role = Role.Tab) { onChoose(day) }
                        .semantics { contentDescription = describe(day) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth(), Alignment.BottomCenter) {
                        val tall = share(day)
                        if (tall != null) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(tall.coerceIn(0.03f, 1f))
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(color(day, on)),
                            )
                        }
                    }
                    Words(
                        format.weekday(day),
                        Modifier.padding(top = 6.dp),
                        13,
                        if (on) 600 else 500,
                        if (on) palette.ink else palette.sub,
                        lines = 1,
                    )
                }
            }
        }
    }
}

/** Steps adding up through the day, next to a usual day. */
@Composable
fun StepsChart(
    health: Health,
    format: Format,
    date: LocalDate,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val view = remember(health, date) { DayView(health, date) }
    val end = if (view.isToday) health.nowSlot else SLOTS - 1
    val values = remember(view, end) { Series.steps(view.day, end) }
    var touched by rememberSaveable(date.toEpochDay()) { mutableIntStateOf(-1) }
    val held = touched >= 0
    val at = if (held) touched.coerceAtMost(end) else end
    val count = values[at].toInt()
    val usual = health.usualSteps.middle(at)
    val apart = usual?.let { count - it }
    val goal = health.settings.stepGoal
    val reached = health.goalSlot(date)
    Column(modifier) {
        val label = if (view.isToday) "Today" else format.date(date)
        Readout(if (held) "$label by ${format.clock((at + 1) * SLOT_MINUTES)}" else label, listOf(format.number(count) to ""), size = 72) {
            val lead =
                when {
                    apart == null -> if (count >= goal) "Goal reached" else format.number(goal - count)
                    abs(apart) < 50 -> "Right on"
                    else -> "${format.number(abs(apart))} ${if (apart > 0) "ahead" else "behind"}"
                }
            val rest =
                when {
                    apart == null -> if (count >= goal) "" else "to your goal"
                    abs(apart) < 50 -> "your usual"
                    else -> "of your usual"
                } + if (!held && reached != null) ", goal at ${format.clock((reached + 1) * SLOT_MINUTES)}" else ""
            Sentence(lead, rest, tone = if (apart == null || apart >= -50) palette.good else palette.move)
        }
        val shown = rememberMorph(values)
        val top = maxOf(goal * 1.25f, view.day.totalSteps * 1.08f, health.usualSteps.slots.maxOf { it?.high?.toFloat() ?: 0f } * 1.05f)
        val chart =
            LineChart(
                values = shown,
                min = 0f,
                max = top,
                color = { if (view.doing[it] == Doing.TRAINING) palette.inks.move else palette.inks.ink },
                band = health.usualSteps.slots,
                bandText = "Your usual",
                axis = axis(format),
                goal = goal.toFloat() to "Goal",
                at = at,
                held = held,
                thick = 3.4f,
            )
        Scrub(
            label = "Steps through the day",
            reading = "${format.clock((at + 1) * SLOT_MINUTES)}, ${format.number(count)} steps",
            at = at,
            last = SLOTS - 1,
            placeAt = { x, width -> chart.placeAt(x, width).coerceAtMost(end) },
            onScrub = { touched = it },
            modifier = Modifier.fillMaxWidth().height(226.dp),
        ) { chart.draw(this) }
    }
}
