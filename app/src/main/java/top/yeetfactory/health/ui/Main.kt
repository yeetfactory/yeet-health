package top.yeetfactory.health.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import top.yeetfactory.health.HealthApp
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Signal
import top.yeetfactory.health.core.ThemeMode
import top.yeetfactory.health.core.WorkoutKind
import top.yeetfactory.health.data.SyncState
import top.yeetfactory.health.draw.Glyph
import top.yeetfactory.health.live.HeartLink
import top.yeetfactory.health.live.LiveState
import top.yeetfactory.health.widget.WidgetKind
import top.yeetfactory.health.widget.WidgetStyle
import java.time.LocalDate

private enum class Tab(
    val route: String,
    val label: String,
    val glyph: Glyph,
) {
    TODAY("today", "Today", Glyph.TODAY),
    SLEEP("sleep", "Sleep", Glyph.SLEEP),
    FITNESS("fitness", "Fitness", Glyph.FITNESS),
    BODY("body", "Body", Glyph.HEART),
    TRENDS("trends", "Trends", Glyph.TRENDS),
}

private fun tabOf(route: String) = Tab.entries.firstOrNull { it.route == route }

/** These keep the Bluetooth link open. Leaving both closes it. */
private val listening = setOf("live", "breathe")

/** The app after setup: five tabs, and screens that open on top of them. */
@Composable
fun Main(
    app: HealthApp,
    health: Health,
    sync: SyncState,
    live: LiveState,
    format: Format,
    want: String?,
    onArrive: () -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onAccess: () -> Unit,
    onGoogleHealth: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    onAddWidget: (WidgetKind, WidgetStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var stack by rememberSaveable { mutableStateOf(listOf(Tab.TODAY.route)) }
    val here = stack.last()
    val saved = rememberSaveableStateHolder()
    val bluetooth =
        rememberLauncherForActivityResult(RequestMultiplePermissions()) {
            if (HeartLink.allowed(app)) app.live.start()
        }
    val notices = rememberLauncherForActivityResult(RequestPermission()) { }

    fun go(next: List<String>) {
        stack = next
        if (next.last() !in listening) app.live.stop()
        if (next.last() in listening && !live.isOn) {
            if (HeartLink.allowed(app)) {
                app.live.start()
            } else if (next.last() == "live") {
                bluetooth.launch(HeartLink.permissions)
            }
        }
    }

    fun back() = go(if (stack.size > 1) stack.dropLast(1) else listOf(Tab.TODAY.route))

    fun open(route: String) {
        when {
            route == "access" -> onAccess()
            route == "refresh" -> app.refresh()
            route == "google-health" -> onGoogleHealth()
            tabOf(route) != null -> go(if (route == Tab.TODAY.route) listOf(route) else listOf(Tab.TODAY.route, route))
            route != here -> go(stack + route)
        }
    }
    val arrive by rememberUpdatedState(onArrive)
    LaunchedEffect(want) {
        if (want != null) {
            open(want)
            arrive()
        }
    }
    BackHandler(stack.size > 1 || here != Tab.TODAY.route) { back() }
    Column(modifier.fillMaxSize().background(LocalPalette.current.page)) {
        Box(Modifier.weight(1f)) {
            key(here) {
                saved.SaveableStateProvider(here) {
                    val argument = here.substringAfter('/', "")
                    when (here.substringBefore('/')) {
                        "today" -> {
                            TodayScreen(health, sync, format, ::open, onTheme)
                        }

                        "sleep" -> {
                            SleepScreen(health, format, ::open, onTheme)
                        }

                        "fitness" -> {
                            FitnessScreen(health, format, ::open, onTheme)
                        }

                        "body" -> {
                            BodyScreen(health, format, ::open, onTheme)
                        }

                        "trends" -> {
                            TrendsScreen(health, format, ::open)
                        }

                        "readiness" -> {
                            ReadinessScreen(health, format, ::back, ::open)
                        }

                        "steps" -> {
                            StepsScreen(health, format, ::back)
                        }

                        "signal" -> {
                            SignalScreen(Signal.entries.firstOrNull { it.name == argument } ?: Signal.HRV, health, format, ::back)
                        }

                        "why" -> {
                            WhyScreen(::back)
                        }

                        "widgets" -> {
                            WidgetsScreen(health, format, onAddWidget, ::back)
                        }

                        "live" -> {
                            LiveScreen(live, health, ::back, ::open, { on -> app.store.change { it.copy(tap = on) } }, app.live::tap)
                        }

                        "breathe" -> {
                            BreatheScreen(live, ::back)
                        }

                        "workout" -> {
                            val workout = health.workouts.firstOrNull { it.id == argument }
                            if (workout == null) GoneScreen(::back) else WorkoutScreen(workout, health, format, ::back)
                        }

                        "weight" -> {
                            WeightScreen(
                                health = health,
                                format = format,
                                onBack = ::back,
                                onGoal = { goal -> app.store.change { it.copy(weightGoal = goal) } },
                            )
                        }

                        "devices" -> {
                            DevicesScreen(health, format, sync.running, app::refresh, ::open, ::back)
                        }

                        "settings" -> {
                            SettingsScreen(
                                settings = health.settings,
                                reading = app.connect.granted().size,
                                format = format,
                                onChange = { change ->
                                    val theme = app.store.value.theme
                                    app.store.change(change)
                                    if (app.store.value.theme != theme) onTheme(app.store.value.theme)
                                },
                                onOpen = ::open,
                                onExport = onExport,
                                onDelete = onDelete,
                                onBack = ::back,
                            )
                        }

                        "notices" -> {
                            NoticesScreen(
                                settings = health.settings,
                                allowed = app.notifier.allowed,
                                background = app.connect.canReadInBackground,
                                hasBand = health.hasHeart,
                                onChange = { on -> app.store.change { it.copy(notices = on) } },
                                onAllow = { notices.launch(android.Manifest.permission.POST_NOTIFICATIONS) },
                                onOpen = ::open,
                                onBack = ::back,
                            )
                        }
                    }
                }
            }
        }
        tabOf(here)?.let { TabBar(it, ::open) }
    }
}

@Composable
private fun TabBar(
    chosen: Tab,
    onOpen: (String) -> Unit,
) {
    val palette = LocalPalette.current
    Column(Modifier.background(palette.card)) {
        Divider()
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp)
                .selectableGroup(),
        ) {
            for (tab in Tab.entries) {
                val on = tab == chosen
                Column(
                    Modifier.weight(1f).heightIn(min = 62.dp).selectable(on, role = Role.Tab) { onOpen(tab.route) },
                    Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    Alignment.CenterHorizontally,
                ) {
                    val ink = if (on) palette.ink else palette.sub
                    Mark(tab.glyph, color = ink, size = 24.dp, filled = on && tab != Tab.FITNESS && tab != Tab.TRENDS)
                    Words(tab.label, size = 12, weight = if (on) 600 else 500, color = ink, lines = 1)
                }
            }
        }
    }
}
