package top.yeetfactory.health.widget

import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Signal
import top.yeetfactory.health.draw.Glyph

/** Every widget: what it's called, how many cells it takes, what it opens, how it's drawn and how it's read aloud. */
enum class WidgetKind(
    val title: String,
    val group: String,
    val columns: Int,
    val rows: Int,
    val opens: String,
    val receiver: Class<out HealthWidget>,
    val draw: (Scene) -> Unit,
    val say: (Health, Format) -> String,
) {
    OVERVIEW("Everything today", "Heart", 4, 4, "today", OverviewWidget::class.java, WidgetArt::overview, { health, format ->
        "Readiness ${health
            .readiness(
                health.today,
            )?.score ?: "unknown"}. Heart ${health.lastBeat?.bpm ?: "unknown"}. ${format.number(health.day(health.today).totalSteps)} steps"
    }),
    HEART("Heart rate", "Heart", 2, 2, "today", HeartWidget::class.java, WidgetArt::heart, {
        health,
        _,
        ->
        "Heart rate ${health.lastBeat?.bpm ?: "unknown"}"
    }),
    DAY("Heart through the day", "Heart", 4, 2, "today", DayWidget::class.java, WidgetArt::day, { health, _ ->
        "Heart rate through the day, now ${health.lastBeat?.bpm ?: "unknown"}, highest ${health.day(health.today).highest ?: "unknown"}"
    }),
    READINESS("Readiness", "Heart", 2, 2, "readiness", ReadinessWidget::class.java, WidgetArt::readiness, { health, _ ->
        "Readiness ${health.readiness(health.today)?.score ?: "unknown"}"
    }),
    RESTING("Resting heart rate", "Heart", 2, 2, "signal/RESTING", RestingWidget::class.java, {
        WidgetArt.signal(it, Signal.RESTING, "Resting heart")
    }, {
        health,
        format,
        ->
        say(health, format, Signal.RESTING)
    }),
    HRV("HRV", "Heart", 2, 2, "signal/HRV", HrvWidget::class.java, { WidgetArt.signal(it, Signal.HRV, "HRV") }, {
        health,
        format,
        ->
        say(health, format, Signal.HRV)
    }),
    SENTENCE("One good sentence", "Heart", 4, 1, "today", SentenceWidget::class.java, WidgetArt::sentence, { health, format ->
        WidgetArt.words(health, format).let { "${it.first}. ${it.second}" }
    }),
    SLEEP("Last night", "Sleep", 4, 2, "sleep", SleepWidget::class.java, WidgetArt::sleep, { health, format ->
        "Last night, ${health.night(health.today)?.let { format.span(it.asleepMinutes) } ?: "no sleep recorded"}"
    }),
    BEDTIME("Bed by", "Sleep", 2, 2, "sleep", BedtimeWidget::class.java, WidgetArt::bedtime, {
        health,
        format,
        ->
        "Bed by ${health.bedBy?.let(format::clock) ?: "unknown"}"
    }),
    SLEEP_WEEK("Sleep this week", "Sleep", 2, 2, "sleep", SleepWeekWidget::class.java, WidgetArt::sleepWeek, { health, format ->
        val nights = health.week.mapNotNull { health.night(it)?.asleepMinutes }
        if (nights.isEmpty()) "No sleep this week" else "${format.span(nights.average().toInt())} a night this week"
    }),
    STAGES("Sleep stages", "Sleep", 4, 1, "sleep", StagesWidget::class.java, WidgetArt::stagesRow, { _, _ -> "Sleep stages last night" }),
    BREATHING("Breathing asleep", "Sleep", 2, 2, "signal/BREATHING", BreathingWidget::class.java, {
        WidgetArt.signal(it, Signal.BREATHING, "Breathing")
    }, {
        health,
        format,
        ->
        say(health, format, Signal.BREATHING)
    }),
    SKIN("Skin temperature", "Sleep", 2, 2, "signal/SKIN", SkinWidget::class.java, {
        WidgetArt.signal(
            it,
            Signal.SKIN,
            "Skin temperature",
        )
    }, {
        health,
        format,
        ->
        say(health, format, Signal.SKIN)
    }),
    STEPS("Steps", "Movement", 2, 2, "steps", StepsWidget::class.java, WidgetArt::steps, {
        health,
        format,
        ->
        "${format.number(health.day(health.today).totalSteps)} steps today"
    }),
    ACTIVE("Active minutes", "Movement", 4, 2, "fitness", ActiveWidget::class.java, WidgetArt::active, { health, format ->
        "${health.activeThisWeek(
            java.time.temporal.WeekFields
                .of(format.locale)
                .firstDayOfWeek,
        )} active minutes this week, goal ${health.settings.activeGoal}"
    }),
    STEPS_WEEK("Steps this week", "Movement", 2, 2, "steps", StepsWeekWidget::class.java, WidgetArt::stepsWeek, {
        _,
        _,
        ->
        "Steps this week"
    }),
    WORKOUT("Last workout", "Movement", 2, 2, "fitness", WorkoutWidget::class.java, WidgetArt::workout, { health, _ ->
        health.workouts.firstOrNull()?.let { "Last workout, ${it.kind.label}, ${it.minutes} minutes" } ?: "No workouts yet"
    }),
    MOVEMENT("Distance and energy", "Movement", 4, 1, "steps", MovementWidget::class.java, WidgetArt::movement, { health, format ->
        "${format.distance(health.day(health.today).distance ?: 0.0)} ${format.distanceUnit} today"
    }),
    WEIGHT("Weight", "Movement", 2, 2, "weight", WeightWidget::class.java, WidgetArt::weight, {
        health,
        format,
        ->
        "Weight ${health.weights.lastOrNull()?.let { format.decimal(it.kg) } ?: "unknown"} kilograms"
    }),
    GO_LIVE("Go live", "Shortcuts", 2, 1, "live", GoLiveWidget::class.java, {
        WidgetArt.button(it, Glyph.PLAY, "Go live", "Heart rate") { inks -> inks.heart }
    }, {
        _,
        _,
        ->
        "Go live with your heart rate"
    }),
    CALM("Calm down", "Shortcuts", 2, 1, "breathe", CalmWidget::class.java, {
        WidgetArt.button(it, Glyph.LUNGS, "Calm down", "2 minutes") { inks -> inks.sleep }
    }, {
        _,
        _,
        ->
        "Two minutes of slow breathing"
    }),
    BAND("Your band", "Shortcuts", 4, 1, "devices", BandWidget::class.java, WidgetArt::band, { health, _ ->
        health.band?.model
            ?: "Your band"
    }),
    MINI_HEART("Heart, tiny", "Tiny", 1, 1, "today", MiniHeartWidget::class.java, {
        WidgetArt.mini(
            it,
            Glyph.HEART,
            it.health.lastBeat
                ?.bpm
                ?.toString() ?: "–",
        )
    }, { health, _ -> "Heart rate ${health.lastBeat?.bpm ?: "unknown"}" }),
    MINI_SLEEP("Sleep, tiny", "Tiny", 1, 1, "sleep", MiniSleepWidget::class.java, {
        WidgetArt.mini(
            it,
            Glyph.SLEEP,
            it.health.night(it.health.today)?.let { night -> "${night.asleepMinutes / 60}:${"%02d".format(night.asleepMinutes % 60)}" }
                ?: "–",
        )
    }, { health, format -> "Slept ${health.night(health.today)?.let { format.span(it.asleepMinutes) } ?: "unknown"}" }),
    MINI_STEPS("Steps, tiny", "Tiny", 1, 1, "steps", MiniStepsWidget::class.java, {
        val steps = it.health.day(it.health.today).totalSteps
        WidgetArt.mini(it, Glyph.SHOE, if (steps < 1000) "$steps" else "${it.format.decimal(steps / 1000.0)}k")
    }, { health, format -> "${format.number(health.day(health.today).totalSteps)} steps" }),
    MINI_READY("Readiness, tiny", "Tiny", 1, 1, "readiness", MiniReadyWidget::class.java, {
        WidgetArt.mini(
            it,
            Glyph.FITNESS,
            it.health
                .readiness(it.health.today)
                ?.score
                ?.toString() ?: "–",
        )
    }, { health, _ -> "Readiness ${health.readiness(health.today)?.score ?: "unknown"}" }),
}

private fun say(
    health: Health,
    format: Format,
    signal: Signal,
): String =
    "${signal.title} ${health.latest(signal)?.let { signal.of(it) }?.let { "${format.value(signal, it)} ${signal.unit}" } ?: "unknown"}"

class OverviewWidget : HealthWidget()

class HeartWidget : HealthWidget()

class DayWidget : HealthWidget()

class ReadinessWidget : HealthWidget()

class RestingWidget : HealthWidget()

class HrvWidget : HealthWidget()

class SentenceWidget : HealthWidget()

class SleepWidget : HealthWidget()

class BedtimeWidget : HealthWidget()

class SleepWeekWidget : HealthWidget()

class StagesWidget : HealthWidget()

class BreathingWidget : HealthWidget()

class SkinWidget : HealthWidget()

class StepsWidget : HealthWidget()

class ActiveWidget : HealthWidget()

class StepsWeekWidget : HealthWidget()

class WorkoutWidget : HealthWidget()

class MovementWidget : HealthWidget()

class WeightWidget : HealthWidget()

class GoLiveWidget : HealthWidget()

class CalmWidget : HealthWidget()

class BandWidget : HealthWidget()

class MiniHeartWidget : HealthWidget()

class MiniSleepWidget : HealthWidget()

class MiniStepsWidget : HealthWidget()

class MiniReadyWidget : HealthWidget()
