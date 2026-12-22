package top.yeetfactory.health.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import top.yeetfactory.health.core.DayView
import top.yeetfactory.health.core.DeviceKind
import top.yeetfactory.health.core.Doing
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.NoticeKind
import top.yeetfactory.health.core.Sample
import top.yeetfactory.health.core.Series
import top.yeetfactory.health.core.Signal
import top.yeetfactory.health.data.Access
import top.yeetfactory.health.data.SyncState
import top.yeetfactory.health.draw.DeviceArt
import top.yeetfactory.health.draw.Glyph
import top.yeetfactory.health.draw.LineChart
import top.yeetfactory.health.draw.Tag

enum class SetupStep { WELCOME, DEVICE, GOOGLE_HEALTH, ACCESS, NOTICES, LIVE, READING }

/** Someone with only a phone has no band to share and no heartbeat to hear, so those steps are left out. */
fun stepsFor(kind: DeviceKind): List<SetupStep> =
    SetupStep.entries.filter { kind != DeviceKind.PHONE || it !in setOf(SetupStep.LIVE, SetupStep.GOOGLE_HEALTH) }

@Composable
fun WelcomeScreen(
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(
    modifier
        .fillMaxSize()
        .background(LocalPalette.current.page)
        .statusBarsPadding()
        .navigationBarsPadding(),
) {
    val palette = LocalPalette.current
    val sample = remember { Sample.health() }
    val view = remember { DayView(sample, sample.today) }
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(1500)) }
    Box(Modifier.weight(1f).fillMaxWidth(), Alignment.BottomCenter) {
        val values = remember { Series.heart(view.day) }
        val run = view.workouts.first()
        val chart =
            LineChart(
                values = values,
                min = 38f,
                max = 175f,
                color = { palette.inks.of(view.doing[it]) },
                tags =
                    listOf(
                        Tag(42, "Asleep", palette.inks.sleep),
                        Tag(98, "Walk to work", palette.inks.heart),
                        Tag(view.slot(run.beats.maxBy { it.bpm }.time), "Run, ${run.highest}", palette.inks.move),
                    ),
                left = 0f,
                right = 0f,
                top = 60f,
                thick = 4.5f,
                shown = shown.value,
            )
        Drawing(Modifier.fillMaxWidth().height(330.dp), "A day of heart rate, from sleep to an evening run") { chart.draw(this) }
    }
    Column(Modifier.padding(24.dp)) {
        Title("Every day\nleaves a shape", Modifier.semantics { heading() }, 44)
        Words(
            "Sleep, workouts and every heartbeat from your Fitbit, in one app that stays on your phone.",
            Modifier.padding(top = 12.dp, bottom = 28.dp),
            17,
        )
        WideButton("Get started", onStart, Modifier.fillMaxWidth())
        Words("No account. Setup takes about two minutes.", Modifier.fillMaxWidth().padding(top = 14.dp), align = TextAlign.Center)
    }
}

/** One step of setup: where you are, one question, and one main button. */
@Composable
private fun StepPage(
    title: String,
    about: String,
    step: SetupStep,
    kind: DeviceKind,
    onBack: () -> Unit,
    button: String,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    skip: String? = null,
    onSkip: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalPalette.current
    val steps = stepsFor(kind) - SetupStep.WELCOME
    Column(
        modifier
            .fillMaxSize()
            .background(palette.page)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Between(Modifier.padding(horizontal = 16.dp).height(64.dp)) {
            RoundButton(Glyph.BACK, "Back", onBack)
            Row(
                Modifier.semantics { contentDescription = "Step ${steps.indexOf(step) + 1} of ${steps.size}" },
                Arrangement.spacedBy(6.dp),
            ) {
                for (dot in steps) {
                    Box(
                        Modifier
                            .height(7.dp)
                            .width(
                                if (dot ==
                                    step
                                ) {
                                    22.dp
                                } else {
                                    7.dp
                                },
                            ).clip(CircleShape)
                            .background(if (dot == step) palette.ink else palette.dim),
                    )
                }
            }
            Spacer(Modifier.width(48.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 22.dp)) {
                Title(title, Modifier.semantics { heading() }, 32)
                Words(about, Modifier.padding(top = 8.dp), 16)
            }
            content()
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp)) {
            WideButton(button, onNext, Modifier.fillMaxWidth())
            if (skip != null) PlainButton(skip, onSkip, Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
fun DeviceStep(
    kind: DeviceKind,
    onChoose: (DeviceKind) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) = StepPage(
    "What do you use?",
    "Pick one to start. You can change it later.",
    SetupStep.DEVICE,
    kind,
    onBack,
    "Continue",
    onNext,
    modifier,
) {
    val palette = LocalPalette.current
    Stack(Modifier.selectableGroup()) {
        for (option in DeviceKind.entries) {
            val on = option == kind
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .clip(CardShape)
                    .background(palette.card)
                    .then(if (on) Modifier.border(2.5.dp, palette.ink, CardShape) else Modifier.edge())
                    .selectable(on, role = Role.RadioButton) { onChoose(option) }
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Title(option.label, size = 28)
                    Words(option.example, Modifier.padding(top = 2.dp), 15, 500, palette.ink)
                    Words(option.gives, Modifier.padding(top = 4.dp))
                }
                Drawing(Modifier.width(120.dp).height(140.dp)) { DeviceArt.draw(this, option, palette.isDark) }
            }
        }
    }
}

@Composable
fun GoogleHealthStep(
    kind: DeviceKind,
    installed: Boolean,
    onOpen: () -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) = StepPage(
    "Let Google Health share your data",
    "Your ${kind.label.lowercase()} syncs through Google Health. Turn this on once, then you rarely need to open it again.",
    SetupStep.GOOGLE_HEALTH,
    kind,
    onBack,
    if (installed) "Open Google Health" else "Get Google Health",
    onOpen,
    modifier,
    "It's on, continue",
    onNext,
) {
    Stack {
        Tile {
            NumberedSteps(
                listOf(
                    "Tap the battery at the top left" to "It opens Connections",
                    "Open Partner apps" to "Under Apps and services",
                    "Tap Manage Health Connect" to "At the bottom, under Settings",
                    "Tap Review, then Allow all" to "Come back here when it's done",
                ),
            )
        }
        Words("Keep Google Health installed. It's what collects from your ${kind.label.lowercase()}.", Modifier.padding(horizontal = 8.dp))
    }
}

val Access.glyph: Glyph
    get() =
        when (this) {
            Access.HEART -> Glyph.HEART
            Access.SLEEP -> Glyph.SLEEP
            Access.WORKOUTS -> Glyph.FITNESS
            Access.STEPS -> Glyph.SHOE
            Access.BODY -> Glyph.LUNGS
        }

@Composable
fun AccessStep(
    kind: DeviceKind,
    chosen: Set<Access>,
    onChange: (Set<Access>) -> Unit,
    onBack: () -> Unit,
    onAsk: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) = StepPage(
    "Choose what we can read",
    "We read from Health Connect on this phone. Nothing is uploaded.",
    SetupStep.ACCESS,
    kind,
    onBack,
    "Continue",
    { if (chosen.isEmpty()) onSkip() else onAsk() },
    modifier,
    "Not now",
    onSkip,
) {
    Stack {
        for (access in Access.entries) {
            Tile(padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                SwitchItem(access.title, access.about, access in chosen, {
                    onChange(if (it) chosen + access else chosen - access)
                }, glyph = access.glyph, color = tone(access))
            }
        }
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), Arrangement.spacedBy(10.dp)) {
            Mark(Glyph.LOCK, color = LocalPalette.current.sub, size = 20.dp)
            Words(
                "Android asks you to confirm next. Allow reading in the background and past data too, and your widgets and trends work better.",
            )
        }
    }
}

@Composable
private fun tone(access: Access) =
    LocalPalette.current.let {
        when (access) {
            Access.HEART -> it.heart
            Access.SLEEP -> it.sleep
            Access.WORKOUTS -> it.move
            Access.STEPS -> it.ink
            Access.BODY -> it.good
        }
    }

@Composable
fun NoticesStep(
    kind: DeviceKind,
    chosen: Set<NoticeKind>,
    onChange: (Set<NoticeKind>) -> Unit,
    onBack: () -> Unit,
    onAsk: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) = StepPage(
    "When should\nwe speak up?",
    "A few useful moments. Never streaks or nagging.",
    SetupStep.NOTICES,
    kind,
    onBack,
    if (chosen.isEmpty()) "Continue" else "Allow notifications",
    { if (chosen.isEmpty()) onSkip() else onAsk() },
    modifier,
    "Skip",
    onSkip,
) { Stack { NoticeSwitches(chosen, onChange, kind != DeviceKind.PHONE) } }

@Composable
fun NoticeSwitches(
    chosen: Set<NoticeKind>,
    onChange: (Set<NoticeKind>) -> Unit,
    band: Boolean,
) {
    val kinds = if (band) NoticeKind.entries else listOf(NoticeKind.WORKOUT)
    for (kind in kinds) {
        Tile(padding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
            SwitchItem(kind.title, kind.about, kind in chosen, { onChange(if (it) chosen + kind else chosen - kind) })
        }
    }
}

@Composable
fun LiveStep(
    kind: DeviceKind,
    onBack: () -> Unit,
    onAsk: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) = StepPage(
    "Feel your heart live",
    "Turn on Share heart rate and your ${kind.label.lowercase()} sends your heart rate straight to this phone over Bluetooth.",
    SetupStep.LIVE,
    kind,
    onBack,
    "Allow Bluetooth",
    onAsk,
    modifier,
    "Set up later",
    onSkip,
) {
    val pulse =
        remember {
            top.yeetfactory.health.core
                .Pulse(System.nanoTime() / 1e9)
        }
    val now = rememberSeconds { pulse.advance(it) }
    Drawing(Modifier.fillMaxWidth().padding(bottom = 18.dp).height(170.dp)) {
        top.yeetfactory.health.draw.Charts
            .pulse(this, pulse.beats, now(), inks.heart, gaps = false)
    }
    Stack {
        Tile {
            NumberedSteps(
                listOf(
                    "In Google Health, open your ${kind.label.lowercase()}" to "",
                    "Tap Share heart rate and turn it on" to "",
                    "Come back and allow Bluetooth" to "",
                ),
            )
        }
        Words(
            "It uses more battery on your ${kind.label.lowercase()}, so turn it off when you're done.",
            Modifier.padding(horizontal = 8.dp),
        )
    }
}

@Composable
fun ReadingStep(
    kind: DeviceKind,
    health: Health?,
    sync: SyncState,
    onBack: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val band = health?.band
    val found = health != null && !health.isEmpty
    val title =
        when {
            band != null && band.model.isNotEmpty() -> "We found your ${band.model}"
            found -> "We found your data"
            sync.running -> "Looking for your data"
            else -> "Nothing here yet"
        }
    val about =
        when {
            sync.running -> "Reading your last days, newest first. You can start looking around now."
            found -> "Everything is on this phone and ready."
            sync.problem == SyncState.Problem.NO_ACCESS -> "You can allow Health Connect any time from Today."
            else -> "Google Health may need a few minutes to share for the first time. This app keeps checking."
        }
    StepPage(title, about, SetupStep.READING, kind, onBack, "Go to Today", onDone, modifier) {
        if (kind != DeviceKind.PHONE) {
            Drawing(
                Modifier.fillMaxWidth().padding(bottom = 16.dp).height(176.dp),
            ) { DeviceArt.draw(this, band?.kind ?: kind, palette.isDark) }
        }
        Stack {
            Tile(padding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)) {
                val days = health?.days?.values.orEmpty()
                val nights = health?.nights?.size ?: 0
                val signals = days.count { day -> Signal.entries.any { it.of(day) != null } }
                val rows =
                    listOf(
                        Triple(Glyph.SHOE, "Steps", days.count { it.totalSteps > 0 } to "days"),
                        Triple(Glyph.FITNESS, "Workouts", (health?.workouts?.size ?: 0) to "found"),
                        Triple(Glyph.HEART, "Heart rate", days.count { it.hasHeart } to "days"),
                        Triple(Glyph.SLEEP, "Sleep", nights to "nights"),
                        Triple(Glyph.LUNGS, "Body signals", signals to "days"),
                    ).filter { kind != DeviceKind.PHONE || it.second == "Steps" || it.second == "Workouts" }
                rows.forEachIndexed { i, (glyph, name, count) ->
                    if (i > 0) Divider()
                    Item(
                        name,
                        if (count.first >
                            0
                        ) {
                            "${count.first} ${count.second}"
                        } else if (sync.running) {
                            "Looking"
                        } else {
                            "None yet"
                        },
                        glyph = glyph,
                    ) {
                        if (sync.running) {
                            CircularProgressIndicator(Modifier.size(20.dp), palette.ink, 2.5.dp, palette.dim)
                        } else if (count.first > 0) {
                            Mark(Glyph.CHECK, label = "Done", color = palette.good)
                        }
                    }
                }
            }
        }
    }
}

/** Opened by Health Connect when someone asks why this app reads their data. */
@Composable
fun WhyScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Page("Your data", modifier, onBack) {
    Column(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(14.dp)) {
        Title("It stays on this phone", size = 32)
        Words(
            "Yeet Health reads your heart rate, sleep, workouts, steps and body signals from Health Connect to draw them for you.",
            size = 17,
        )
        Words(
            "It can't send them anywhere: the app has no permission to use the internet. There's no account, no ads and no tracking.",
            size = 17,
        )
        Words("It only reads. It never changes or deletes anything in Health Connect.", size = 17)
        Words("You can take back any permission in Health Connect, or delete everything the app has stored in its settings.", size = 17)
    }
}
