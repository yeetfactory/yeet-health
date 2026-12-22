package top.yeetfactory.health.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import top.yeetfactory.health.core.Doing
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.SLOTS
import top.yeetfactory.health.core.ThemeMode
import top.yeetfactory.health.core.WorkoutKind
import top.yeetfactory.health.draw.Glyph
import top.yeetfactory.health.draw.Inks
import java.time.LocalDate

/** The day a screen is showing. It returns to today when midnight passes. */
@Composable
fun rememberChosenDay(today: LocalDate): Pair<LocalDate, (LocalDate) -> Unit> {
    var back by rememberSaveable(today.toEpochDay()) { mutableLongStateOf(0L) }
    return today.minusDays(back) to { back = today.toEpochDay() - it.toEpochDay() }
}

@Composable
fun ThemeButton(
    mode: ThemeMode,
    onChoose: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        RoundButton(Glyph.THEME, "Appearance", { open = true })
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp)) {
            for (option in ThemeMode.entries) {
                DropdownMenuItem(
                    text = { Title(option.label) },
                    onClick = {
                        open = false
                        onChoose(option)
                    },
                    trailingIcon = { if (option == mode) Mark(Glyph.CHECK, label = "Chosen", size = 20.dp) },
                )
            }
        }
    }
}

@Composable
fun DayStrip(
    days: List<LocalDate>,
    chosen: LocalDate,
    format: Format,
    onChoose: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp).selectableGroup(), Arrangement.spacedBy(6.dp)) {
        for (day in days) {
            val on = day == chosen
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .clip(shape)
                    .background(if (on) palette.ink else palette.card)
                    .edge(shape)
                    .selectable(on, role = Role.Tab) { onChoose(day) }
                    .semantics { contentDescription = format.date(day) }
                    .padding(vertical = 6.dp),
                Arrangement.Center,
                Alignment.CenterHorizontally,
            ) {
                val ink = if (on) palette.page else palette.ink
                Words(format.weekday(day), size = 12, weight = 500, color = ink, lines = 1)
                Words(day.dayOfMonth.toString(), size = 16, weight = 600, color = ink)
            }
        }
    }
}

/** The big readout over a chart. A screen reader hears it again whenever it changes. */
@Composable
fun Readout(
    label: String,
    parts: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    size: Int = 76,
    about: @Composable () -> Unit = {},
) = Column(modifier.padding(horizontal = 20.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
    Words(label, size = 16, weight = 500)
    Figure(parts, Modifier.padding(top = 4.dp, bottom = 6.dp), size)
    about()
}

fun axis(format: Format): List<Pair<Int, String>> = listOf(0, 6, 12, 18, 24).map { minOf(it * SLOTS / 24, SLOTS - 1) to format.hour(it) }

fun Inks.of(doing: Doing): Int =
    when (doing) {
        Doing.ASLEEP -> sleep
        Doing.TRAINING -> move
        else -> heart
    }

val WorkoutKind.glyph: Glyph
    get() =
        when (this) {
            WorkoutKind.WALK, WorkoutKind.HIKE -> Glyph.SHOE
            WorkoutKind.STRENGTH -> Glyph.STRENGTH
            WorkoutKind.YOGA -> Glyph.LUNGS
            else -> Glyph.FITNESS
        }

/** What to call an app that wrote something. */
fun appName(source: String): String =
    source
        .split("\n")
        .map {
            when (it) {
                "com.fitbit.FitbitMobile", "com.google.android.apps.fitness" -> "Google Health"
                "com.strava" -> "Strava"
                "android" -> "Android"
                "" -> ""
                else -> it.substringAfterLast('.').replaceFirstChar(Char::uppercase)
            }
        }.filter { it.isNotEmpty() }
        .distinct()
        .joinToString(" and ")

fun title(
    workout: top.yeetfactory.health.core.Workout,
    health: Health,
): String {
    workout.title?.let { return it }
    val part =
        when (
            java.time.Instant
                .ofEpochSecond(workout.start)
                .atZone(health.zone)
                .hour
        ) {
            in 4..11 -> "Morning"
            in 12..13 -> "Lunch"
            in 14..17 -> "Afternoon"
            in 18..21 -> "Evening"
            else -> "Night"
        }
    return "$part ${workout.kind.label.lowercase()}"
}

/** A sheet for changing one number a step at a time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepSheet(
    title: String,
    about: String,
    start: Double,
    step: Double,
    range: ClosedFloatingPointRange<Double>,
    show: (Double) -> List<Pair<String, String>>,
    onSave: (Double) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var value by remember { mutableDoubleStateOf(start) }
    val palette = LocalPalette.current
    ModalBottomSheet(onDismiss, modifier, containerColor = palette.card, contentColor = palette.ink) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding(), Arrangement.spacedBy(6.dp)) {
            Title(title, size = 22)
            Words(about, size = 15)
            Between(Modifier.padding(vertical = 22.dp)) {
                Stepper(Glyph.MINUS, "Less") { value = (value - step).coerceIn(range) }
                Figure(show(value), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, 48)
                Stepper(Glyph.PLUS, "More") { value = (value + step).coerceIn(range) }
            }
            WideButton("Save", { onSave(value) }, Modifier.fillMaxWidth())
            PlainButton("Cancel", onDismiss, Modifier.padding(bottom = 8.dp))
        }
    }
}

@Composable
private fun Stepper(
    glyph: Glyph,
    label: String,
    onClick: () -> Unit,
) = Box(
    Modifier
        .clip(
            RoundedCornerShape(20.dp),
        ).background(LocalPalette.current.well)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(18.dp),
    Alignment.Center,
) { Mark(glyph, label = label, size = 24.dp) }
