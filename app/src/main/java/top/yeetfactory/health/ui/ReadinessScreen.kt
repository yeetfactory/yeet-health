package top.yeetfactory.health.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yeetfactory.health.core.Compare
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Readiness
import top.yeetfactory.health.draw.LineChart
import kotlin.math.roundToInt

@Composable
fun ReadinessScreen(
    health: Health,
    format: Format,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val (date, choose) = rememberChosenDay(health.today)
    val ready = health.readiness(date)
    Page("Readiness", modifier, onBack) {
        val label = format.day(date, health.today)
        if (ready == null) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Words(label, size = 16, weight = 500)
                Title("No score yet", Modifier.padding(vertical = 6.dp), 34)
                Words("It needs one night with your band on, and five earlier ones to compare with.", size = 16)
            }
        } else {
            Readout(label, listOf("${ready.score}" to ""), size = 96) {
                val tone = if (ready.level == Readiness.Level.EASY) palette.move else palette.good
                Sentence(advice(ready.level).first, Compare.score(ready.score, health.usualReadiness).lowercase(), tone = tone)
            }
        }
        val scores = health.week.map { health.readiness(it)?.score?.toFloat() ?: Float.NaN }.toFloatArray()
        val at = health.week.indexOf(date)
        val chart =
            LineChart(
                values = scores,
                min = 40f,
                max = 100f,
                color = { palette.inks.good },
                axis = health.week.mapIndexed { i, day -> i to format.weekday(day) },
                grid = listOf(65f to "", 80f to ""),
                at = at,
                dots = true,
                filled = false,
                left = 32f,
                right = 32f,
                top = 20f,
            )
        if (scores.any { !it.isNaN() }) {
            Scrub(
                label = "Readiness over the last 7 days",
                reading = "${format.day(date, health.today)}, ${ready?.score ?: "no score"}",
                at = at,
                last = 6,
                placeAt = { x, width -> ((x - 32) / (width - 64) * 6).roundToInt().coerceIn(0, 6) },
                onScrub = { choose(health.week[it.coerceIn(0, 6)]) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(150.dp),
            ) { chart.draw(this) }
        }
        if (ready == null) return@Page
        Stack(Modifier.padding(top = 10.dp)) {
            Tile {
                Between {
                    Title("Why")
                    Words("A normal morning is ${Readiness.START}")
                }
                ready.reasons.forEachIndexed { i, reason ->
                    if (i > 0) Divider()
                    ReasonRow(reason, format)
                }
            }
            Tile {
                Title(advice(ready.level).second)
                Words(
                    "Worked out on your phone from your own usual numbers. It's a guide, not medical advice.",
                    Modifier.padding(top = 4.dp),
                )
            }
            WideButton("See your body signals", { onOpen("body") }, Modifier.fillMaxWidth(), main = false)
        }
    }
}

@Composable
private fun ReasonRow(
    reason: Readiness.Reason,
    format: Format,
) {
    val palette = LocalPalette.current
    val (title, about) =
        when (reason.kind) {
            Readiness.Kind.HRV -> "HRV" to "${reason.value.roundToInt()} ms, usually ${reason.usual.roundToInt()}"
            Readiness.Kind.RESTING -> "Resting heart rate" to "${reason.value.roundToInt()} bpm, usually ${reason.usual.roundToInt()}"
            Readiness.Kind.SLEEP -> "Sleep" to "${format.span(reason.value.roundToInt())} of ${format.span(reason.usual.roundToInt())}"
            Readiness.Kind.LOAD -> "Yesterday's effort" to "${reason.value.roundToInt()} active min, usually ${reason.usual.roundToInt()}"
        }
    Item(title, about) {
        val color =
            if (reason.points > 0) {
                palette.good
            } else if (reason.points < 0) {
                palette.move
            } else {
                palette.sub
            }
        Title(if (reason.points == 0) "0" else format.signed(reason.points.toDouble(), 0), size = 20, color = color)
    }
}

fun advice(level: Readiness.Level): Pair<String, String> =
    when (level) {
        Readiness.Level.READY -> "Go for it today," to "Your body looks recovered. A hard session fits today."
        Readiness.Level.NORMAL -> "A normal day," to "Nothing stands out. Train as you planned."
        Readiness.Level.EASY -> "Take it easier," to "Something is asking for rest. A walk and an early night help most."
    }
