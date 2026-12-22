package top.yeetfactory.health.ui

import android.animation.ValueAnimator
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import top.yeetfactory.health.core.Breathing
import top.yeetfactory.health.core.Compare
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Pulse
import top.yeetfactory.health.core.Range
import top.yeetfactory.health.core.Zone
import top.yeetfactory.health.draw.Charts
import top.yeetfactory.health.draw.Glyph
import top.yeetfactory.health.draw.LineChart
import top.yeetfactory.health.live.LiveState

private fun clockSeconds() = System.nanoTime() / 1e9

/** Seconds that keep moving with the screen, or once a second when someone has turned animations off. */
@Composable
fun rememberSeconds(onFrame: (Double) -> Unit = {}): () -> Double {
    val now = remember { mutableDoubleStateOf(clockSeconds()) }
    val frame by rememberUpdatedState(onFrame)
    LaunchedEffect(Unit) {
        while (true) {
            if (ValueAnimator.areAnimatorsEnabled()) withFrameNanos {} else delay(1_000)
            now.doubleValue = clockSeconds()
            frame(now.doubleValue)
        }
    }
    return { now.doubleValue }
}

@Composable
fun KeepScreenOn() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

/** The pulse, drawn from real beats. It taps the phone as each one passes. */
@Composable
fun PulseView(
    live: LiveState,
    onBeat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pulse = remember { Pulse(clockSeconds()) }
    val beating by rememberUpdatedState(live.bpm != null && live.worn)
    val beat by rememberUpdatedState(onBeat)
    LaunchedEffect(live.packets) {
        val bpm = live.bpm ?: return@LaunchedEffect
        pulse.hear(bpm, live.fresh)
    }
    val now = rememberSeconds { if (pulse.advance(it) > 0 && beating) beat() }
    Drawing(modifier) { Charts.pulse(this, pulse.beats, now(), inks.heart, flat = !beating) }
}

@Composable
fun LiveScreen(
    live: LiveState,
    health: Health,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onTap: (Boolean) -> Unit,
    onBeat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    KeepScreenOn()
    val tap = health.settings.tap
    val palette = LocalPalette.current
    Page("Live heart", modifier, onBack, footer = {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            WideButton("Calm down", { onOpen("breathe") }, Modifier.weight(1f), main = false)
            WideButton("Stop", onBack, Modifier.weight(1f), glyph = Glyph.STOP)
        }
    }) {
        PulseView(live, { if (tap) onBeat() }, Modifier.fillMaxWidth().padding(top = 8.dp).height(270.dp))
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp).semantics(mergeDescendants = true) {
                liveRegion =
                    LiveRegionMode.Polite
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Figure(listOf((live.bpm?.toString() ?: "–") to ""), size = 108)
            val usual = health.usualHeart.middle(health.nowSlot)
            val text =
                when {
                    live.status == LiveState.Status.BLUETOOTH_OFF -> "Turn on Bluetooth to connect"
                    live.status != LiveState.Status.CONNECTED -> "Looking for your band"
                    !live.worn -> "Your band is loose or off"
                    live.bpm == null -> "Connected, waiting for a beat"
                    else -> Compare.heart(live.bpm, usual).replaceFirstChar(Char::uppercase).ifEmpty { "Beats a minute" }
                }
            Words(text, Modifier.padding(top = 10.dp), 16, 500, align = TextAlign.Center)
        }
        Stack {
            if (live.bpm == null) {
                ShareSteps(onOpen)
            } else {
                live.variation?.let { vary ->
                    Tile {
                        Between {
                            Column(Modifier.weight(1f)) {
                                Title("Your beats vary by $vary ms")
                                Words("More variation usually means more relaxed")
                            }
                            val range = health.range(top.yeetfactory.health.core.Signal.HRV) ?: Range(25.0, 45.0, 65.0)
                            Drawing(
                                Modifier.padding(start = 12.dp).width(92.dp).height(18.dp),
                            ) { Charts.range(this, range, vary.toDouble(), palette.inks.good) }
                        }
                    }
                }
            }
            Tile(padding = PaddingValues(horizontal = 14.dp)) {
                SwitchItem("Feel it in your hand", "Your phone taps with every beat", tap, onTap, glyph = Glyph.BELL, color = palette.heart)
            }
        }
    }
}

/** What to do in Google Health before a Fitbit shows up. */
@Composable
fun ShareSteps(
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) = Tile(modifier) {
    Title("Not showing up?")
    NumberedSteps(listOf("In Google Health, open your Fitbit" to "", "Tap Share heart rate and turn it on" to "", "Come back here" to ""))
    SoftButton("Open Google Health", { onOpen("google-health") }, Modifier.fillMaxWidth().padding(top = 8.dp))
}

@Composable
fun NumberedSteps(
    steps: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    steps.forEachIndexed { i, (step, about) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(16.dp)) {
            Words("${i + 1}", Modifier.width(14.dp), 16, 600)
            Column(Modifier.weight(1f)) {
                Words(step, size = 16, weight = 500, color = LocalPalette.current.ink)
                if (about.isNotEmpty()) Words(about)
            }
        }
    }
}

@Composable
fun BreatheScreen(
    live: LiveState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    KeepScreenOn()
    val start = remember { clockSeconds() }
    var second by remember { mutableIntStateOf(0) }
    val now = rememberSeconds { second = (it - start).toInt() }
    val left = (Breathing.LENGTH - second).coerceAtLeast(0)
    var first by rememberSaveable { mutableStateOf<Int?>(null) }
    val seen = remember { mutableListOf<Float>() }
    LaunchedEffect(live.packets) {
        val bpm = live.bpm ?: return@LaunchedEffect
        if (first == null) first = bpm
        if (left > 0) seen += bpm.toFloat()
    }
    Page("Calm down", modifier, onBack, footer = { WideButton("Finish", onBack, Modifier.fillMaxWidth()) }) {
        Drawing(Modifier.fillMaxWidth().padding(top = 24.dp).height(300.dp)) {
            val full = if (left > 0) Breathing.full(now() - start) else 0f
            val radius = 52 + full * 82
            ring(width / 2, height / 2, 140f, inks.dim, 2f)
            dot(width / 2, height / 2, radius + 9, faded(inks.sleep, 0.28f))
            dot(width / 2, height / 2, radius, inks.sleep)
        }
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val word =
                if (left == 0) {
                    "Well done"
                } else if (Breathing.isIn(second.toDouble())) {
                    "Breathe in"
                } else {
                    "Breathe out"
                }
            Title(word, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, 34)
            Words(
                if (left ==
                    0
                ) {
                    "Two minutes of slow breathing"
                } else {
                    "Follow the circle, ${left / 60}:${"%02d".format(left % 60)} left"
                },
                Modifier.padding(top = 8.dp),
                16,
            )
        }
        val began = first
        val bpm = live.bpm
        if (began != null && bpm != null) {
            Stack {
                Tile {
                    Between {
                        Column {
                            Words("Your heart", weight = 500)
                            Figure(listOf("$bpm" to ""), size = 44)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val apart = began - bpm
                            if (apart > 0) Title("$apart slower", color = LocalPalette.current.good)
                            Words("Started at $began")
                        }
                    }
                    if (seen.size > 6) {
                        val line = remember(live.packets) { seen.chunked(maxOf(1, seen.size / 60)) { it.average().toFloat() } }
                        Drawing(Modifier.fillMaxWidth().padding(top = 6.dp).height(56.dp)) { Charts.spark(this, line, inks.sleep) }
                    }
                }
            }
        }
    }
}
