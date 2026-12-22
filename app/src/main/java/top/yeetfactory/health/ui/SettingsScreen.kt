package top.yeetfactory.health.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yeetfactory.health.core.DeviceKind
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.NoticeKind
import top.yeetfactory.health.core.Settings
import top.yeetfactory.health.core.Source
import top.yeetfactory.health.core.ThemeMode
import top.yeetfactory.health.draw.DeviceArt
import top.yeetfactory.health.draw.Glyph
import kotlin.math.roundToInt

private enum class Goal { STEPS, SLEEP, ACTIVE, BIRTH }

@Composable
fun SettingsScreen(
    settings: Settings,
    reading: Int,
    format: Format,
    onChange: ((Settings) -> Settings) -> Unit,
    onOpen: (String) -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    var goal by rememberSaveable { mutableStateOf<Goal?>(null) }
    var sure by rememberSaveable { mutableStateOf(false) }
    Page("Settings", modifier, onBack) {
        Stack {
            Tile {
                Title("Appearance", Modifier.padding(bottom = 10.dp))
                Choice(ThemeMode.entries, settings.theme, { it.label }, { mode -> onChange { it.copy(theme = mode) } })
            }
            Tile(padding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp)) {
                Title("Goals and units")
                ValueRow("Steps a day", format.number(settings.stepGoal)) { goal = Goal.STEPS }
                Divider()
                ValueRow("Sleep", format.span(settings.sleepGoal)) { goal = Goal.SLEEP }
                Divider()
                ValueRow("Active minutes a week", "${settings.activeGoal}") { goal = Goal.ACTIVE }
                Divider()
                ValueRow("Year of birth, for heart zones", settings.birthYear?.toString() ?: "Not set") { goal = Goal.BIRTH }
                Divider()
                ValueRow(
                    "Distance and weight",
                    if (settings.miles) "Miles, lb" else "Kilometres, kg",
                ) { onChange { it.copy(miles = !it.miles) } }
            }
            Tile(padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                val next: @Composable () -> Unit = { Mark(Glyph.NEXT, size = 18.dp) }
                Item(
                    "Notifications",
                    "${settings.notices.size} of ${NoticeKind.entries.size} on",
                    Modifier.tap {
                        onOpen("notices")
                    },
                    Glyph.BELL,
                    end = next,
                )
                Divider()
                Item("Widgets", "Add one to your home screen", Modifier.tap { onOpen("widgets") }, Glyph.WIDGETS, end = next)
                Divider()
                Item(
                    "Health Connect",
                    if (reading ==
                        0
                    ) {
                        "Not reading anything"
                    } else {
                        "Reading $reading kinds of data"
                    },
                    Modifier.tap { onOpen("access") },
                    Glyph.LINK,
                    end = next,
                )
                Divider()
                SwitchItem("Tap with my heartbeat", "While you view your live heart", settings.tap, { on ->
                    onChange {
                        it.copy(tap = on)
                    }
                }, glyph = Glyph.HEART, color = palette.heart)
            }
            Tile(padding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 14.dp)) {
                Item("Your data stays on this phone", "No account and no uploads", Modifier.tap { onOpen("why") }, Glyph.LOCK, palette.good)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    SoftButton("Export a copy", onExport, Modifier.weight(1f))
                    SoftButton("Delete everything", { sure = true }, Modifier.weight(1f), color = palette.heart)
                }
            }
        }
    }
    when (goal) {
        Goal.STEPS -> {
            StepSheet("Steps a day", "Your usual day is a good place to start.", settings.stepGoal.toDouble(), 500.0, 1000.0..40000.0, {
                listOf(format.number(it.roundToInt()) to "")
            }, { value ->
                goal = null
                onChange { it.copy(stepGoal = value.roundToInt()) }
            }, { goal = null })
        }

        Goal.SLEEP -> {
            StepSheet("Sleep", "Most adults feel best with seven to nine hours.", settings.sleepGoal.toDouble(), 10.0, 300.0..660.0, {
                spanParts(it.roundToInt())
            }, { value ->
                goal = null
                onChange { it.copy(sleepGoal = value.roundToInt()) }
            }, { goal = null })
        }

        Goal.ACTIVE -> {
            StepSheet(
                "Active minutes a week",
                "The World Health Organization suggests at least 150.",
                settings.activeGoal.toDouble(),
                10.0,
                30.0..900.0,
                { listOf("${it.roundToInt()}" to "min") },
                { value ->
                    goal = null
                    onChange { it.copy(activeGoal = value.roundToInt()) }
                },
                { goal = null },
            )
        }

        Goal.BIRTH -> {
            StepSheet(
                "Year of birth",
                "Only used to estimate your highest heart rate. It stays on this phone.",
                (settings.birthYear ?: 1995).toDouble(),
                1.0,
                1920.0..2015.0,
                { listOf("${it.roundToInt()}" to "") },
                { value ->
                    goal = null
                    onChange { it.copy(birthYear = value.roundToInt()) }
                },
                { goal = null },
            )
        }

        null -> {}
    }
    if (sure) {
        DeleteDialog({ sure = false }) {
            sure = false
            onDelete()
        }
    }
}

@Composable
private fun DeleteDialog(
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Title("Delete everything?", size = 22) },
    text = {
        Words(
            "This removes all history, settings and weights kept by Yeet Health. Health Connect and Google Health keep theirs.",
            size = 16,
        )
    },
    confirmButton = { TextButton(onDelete) { Title("Delete everything", color = LocalPalette.current.heart) } },
    dismissButton = { TextButton(onDismiss) { Title("Keep it") } },
)

@Composable
private fun ValueRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) = Between(Modifier.tap(onClick).padding(vertical = 14.dp)) {
    Words(label, Modifier.weight(1f), 16, color = LocalPalette.current.ink)
    Title(value)
}

@Composable
fun NoticesScreen(
    settings: Settings,
    allowed: Boolean,
    background: Boolean,
    hasBand: Boolean,
    onChange: (Set<NoticeKind>) -> Unit,
    onAllow: () -> Unit,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Page("Notifications", modifier, onBack) {
    Stack {
        if (!allowed) {
            Tile {
                Title("Notifications are off")
                Words("Android blocks them for this app right now.", Modifier.padding(top = 2.dp, bottom = 10.dp), 15)
                SoftButton("Allow notifications", onAllow, Modifier.fillMaxWidth(), main = true)
            }
        } else if (!background) {
            Tile {
                Title("They wait until you open the app")
                Words(
                    "Let Health Connect share in the background, and they arrive on time.",
                    Modifier.padding(top = 2.dp, bottom = 10.dp),
                    15,
                )
                SoftButton("Open Health Connect", { onOpen("access") }, Modifier.fillMaxWidth(), main = true)
            }
        }
        NoticeSwitches(settings.notices, onChange, hasBand)
        Words("Never between 10 pm and 8 am, except the morning summary and the bedtime reminder.", Modifier.padding(horizontal = 8.dp))
    }
}

@Composable
fun DevicesScreen(
    health: Health,
    format: Format,
    syncing: Boolean,
    onRefresh: () -> Unit,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Page("Devices", modifier, onBack) {
    val palette = LocalPalette.current
    val now = health.now.atZone(health.zone).toEpochSecond()
    val main = health.band
    Stack {
        Tile(padding = PaddingValues(24.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    val kind = main?.kind ?: if (health.hasHeart) DeviceKind.BAND else DeviceKind.PHONE
                    Words(kind.label, size = 15, weight = 500)
                    Title(main?.model?.ifEmpty { null } ?: if (health.hasHeart) "Your band" else "This phone", size = 30)
                    health.silence()?.let { Words("Last heartbeat ${format.ago(it).lowercase()}", Modifier.padding(top = 2.dp)) }
                    val worn = health.day(health.today.minusDays(1)).wornMinutes
                    if (worn > 0) {
                        Figure(spanParts(worn), Modifier.padding(top = 60.dp), 26)
                        Words("worn yesterday")
                    }
                }
                Drawing(Modifier.width(110.dp).height(210.dp)) {
                    DeviceArt.draw(this, main?.kind ?: if (health.hasHeart) DeviceKind.BAND else DeviceKind.PHONE, palette.isDark)
                }
            }
        }
        Tile(padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
            Item(
                "Live heart rate",
                "Straight from your band over Bluetooth",
                Modifier.tap {
                    onOpen("live")
                },
                Glyph.HEART,
                palette.heart,
            ) { Mark(Glyph.NEXT, size = 18.dp) }
            Divider()
            Item(
                if (syncing) "Reading Health Connect" else "Read Health Connect now",
                health.syncedAt?.let { "Last read ${format.ago(now - it).lowercase()}" } ?: "Not read yet",
                Modifier.tap(onRefresh),
                Glyph.LINK,
            )
            Divider()
            Item(
                "Open Google Health",
                "Opening it makes your band sync",
                Modifier.tap {
                    onOpen("google-health")
                },
                Glyph.BAND,
            ) { Mark(Glyph.NEXT, size = 18.dp) }
        }
        val others =
            health.sources
                .filter { it != main && !(it.app == main?.app && it.model.isEmpty()) }
                .sortedByDescending { it.lastSeen }
                .distinctBy { it.model.ifEmpty { it.app } }
        if (others.isNotEmpty()) {
            Tile(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
                Title("Also adding data")
                others.forEachIndexed { i, source ->
                    if (i > 0) Divider()
                    SourceRow(source, format, now)
                }
            }
        }
        Tile {
            Title("Counted once")
            Words("If two devices record the same run, we keep the one with more detail.", Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun SourceRow(
    source: Source,
    format: Format,
    now: Long,
) {
    val glyph =
        when (source.kind) {
            DeviceKind.PHONE -> Glyph.PHONE
            DeviceKind.WATCH -> Glyph.WATCH
            DeviceKind.BAND -> Glyph.BAND
            null -> Glyph.FITNESS
        }
    val ago = format.ago((now - source.lastSeen).coerceAtLeast(0))
    Item(
        source.model.ifEmpty {
            appName(source.app)
        },
        if (source.model.isEmpty()) ago else "Through ${appName(source.app)}, ${ago.lowercase()}",
        glyph = glyph,
    )
}
