package top.yeetfactory.health.widget

import top.yeetfactory.health.core.Active
import top.yeetfactory.health.core.Compare
import top.yeetfactory.health.core.DayView
import top.yeetfactory.health.core.Doing
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Readiness
import top.yeetfactory.health.core.Series
import top.yeetfactory.health.core.Signal
import top.yeetfactory.health.core.Stage
import top.yeetfactory.health.core.at
import top.yeetfactory.health.core.minutesFrom
import top.yeetfactory.health.draw.Board
import top.yeetfactory.health.draw.Board.Side
import top.yeetfactory.health.draw.Charts
import top.yeetfactory.health.draw.Glyph
import top.yeetfactory.health.draw.Inks
import top.yeetfactory.health.draw.LineChart
import top.yeetfactory.health.draw.NightChart
import top.yeetfactory.health.draw.title
import java.time.temporal.WeekFields
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a widget has to draw with. */
class Scene(
    val board: Board,
    val health: Health,
    val format: Format,
) {
    val inks: Inks get() = board.inks
    val w: Float get() = board.width
    val h: Float get() = board.height
}

private const val EDGE = 16f

/** Everything the widgets draw. Each is one picture, so it looks the same on every launcher and lock screen. */
internal object WidgetArt {
    // ---- Pieces

    private fun Scene.label(
        text: String,
        right: String? = null,
    ) {
        board.text(text, EDGE, 29f, inks.sub, 14f, 500)
        if (right != null) board.text(right, w - EDGE, 29f, inks.sub, 13f, side = Side.RIGHT)
    }

    /** A number with a small unit, shrunk if it wouldn't fit. Returns the size it ended up. */
    private fun Scene.figure(
        parts: List<Pair<String, String>>,
        y: Float,
        size: Float,
        x: Float = EDGE,
        room: Float = w - x - EDGE,
        color: Int = inks.ink,
    ) {
        fun unit(at: Float) = (at * 0.42f).coerceIn(12f, 20f)

        fun wide(at: Float) =
            parts
                .sumOf { (value, unit) ->
                    (
                        board.measure(value, at, 600, -0.03f) +
                            if (unit.isEmpty()) 0f else board.measure(unit, unit(at), 500) + 8
                    ).toDouble()
                }.toFloat()
        val fit = minOf(size, size * room / wide(size))
        var at = x - fit * 0.04f
        for ((value, unit) in parts) {
            at += board.text(value, at, y, color, fit, 600, tracking = -0.03f)
            if (unit.isNotEmpty()) at += board.text(unit, at + 3, y, inks.sub, unit(fit), 500) + 8
        }
    }

    private fun Scene.note(
        text: String,
        y: Float,
        color: Int = inks.sub,
        weight: Int = 500,
    ) {
        val size = minOf(14f, 14f * (w - EDGE * 2) / board.measure(text, 14f, weight))
        board.text(text, EDGE, y, color, size, weight)
    }

    private fun Scene.nothing(
        name: String,
        why: String,
    ) {
        label(name)
        figure(listOf("–" to ""), 72f, 40f)
        if (h > 100) note(why, 94f)
    }

    private fun span(minutes: Int) =
        if (minutes <
            60
        ) {
            listOf("$minutes" to "min")
        } else {
            listOf("${minutes / 60}" to "h", "%02d".format(minutes % 60) to "m")
        }

    private fun Scene.dayLine(
        top: Float,
        floor: Float,
    ) {
        val view = DayView(health, health.today)
        val values = Series.heart(view.day)
        LineChart(
            values = values,
            min = 38f,
            max = maxOf(130f, values.filter { !it.isNaN() }.maxOrNull() ?: 0f),
            color = {
                when (view.doing[it]) {
                    Doing.ASLEEP -> inks.sleep
                    Doing.TRAINING -> inks.move
                    else -> inks.heart
                }
            },
            band = health.usualHeart.slots,
            at = view.lastHeart,
            left = EDGE,
            right = EDGE,
            top = top,
            bottom = floor,
            thick = 2.8f,
            behind = inks.card,
        ).draw(board)
    }

    private fun Scene.stages(
        y: Float,
        height: Float,
    ) {
        val night = health.night(health.today) ?: return
        board.canvas.save()
        board.canvas.translate(EDGE, y)
        NightChart(night.spans, night.start, night.end, labels = false).draw(board.inside(w - EDGE * 2, height))
        board.canvas.restore()
    }

    private fun Scene.weekLetters() {
        val wide = (w - EDGE * 2) / 7
        health.week.forEachIndexed { i, day ->
            val today = day == health.today
            board.text(
                format.letter(day),
                EDGE + wide * (i + 0.5f),
                h - 12,
                if (today) inks.ink else inks.sub,
                12f,
                if (today) 600 else 400,
                Side.CENTRE,
            )
        }
    }

    // ---- Heart

    fun heart(scene: Scene): Unit =
        with(scene) {
            val beat = health.lastBeat ?: return nothing("Heart", "Put your band on")
            label("Heart")
            Glyph.HEART.draw(board, w - EDGE - 20, 14f, 20f, inks.heart, true)
            figure(listOf("${beat.bpm}" to ""), minOf(96f, h * 0.56f), 62f)
            if (h > 130) {
                val slot = DayView(health, health.today).slot(beat.time)
                note(DayView(health, health.today).word(slot), h - 36, inks.ink, 600)
                note("At ${clock(beat.time)}", h - 17, weight = 400)
            }
        }

    private fun Scene.clock(time: Long) = format.clock(time.minutesFrom(time.at(health.zone).toLocalDate(), health.zone))

    fun day(scene: Scene): Unit =
        with(scene) {
            val beat = health.lastBeat ?: return nothing("Today", "Put your band on to see your heart")
            label("Today")
            figure(listOf("${beat.bpm}" to "bpm"), 62f, 34f)
            val day = health.day(health.today)
            day.highest?.let { board.text("$it at the top", w - EDGE, 30f, inks.ink, 14f, 600, Side.RIGHT) }
            day.lowest?.let { board.text("$it at the lowest", w - EDGE, 49f, inks.sub, 13f, side = Side.RIGHT) }
            dayLine(76f, h - 12)
        }

    fun signal(
        scene: Scene,
        signal: Signal,
        name: String,
    ): Unit =
        with(scene) {
            val day = health.latest(signal) ?: return nothing(name, "After your next night")
            val value = signal.of(day)!!
            val range = health.range(signal, day.date)
            label(name)
            val unit = if (signal == Signal.BREATHING) "/min" else signal.unit
            figure(listOf(format.value(signal, value) to unit), 72f, 42f)
            val apart = value - (range?.middle ?: value)
            val good = signal.better?.let { (it == Signal.Better.UP) == (apart > 0) } ?: (range == null || value in range)
            val text =
                if (abs(apart) <
                    signal.step
                ) {
                    "Steady"
                } else {
                    "${format.decimal(abs(apart), signal.decimals)} ${if (apart > 0) "above" else "below"} usual"
                }
            note(
                text,
                94f,
                if (abs(apart) < signal.step) {
                    inks.sub
                } else if (good) {
                    inks.good
                } else {
                    inks.move
                },
            )
            if (h < 140) return
            if (signal == Signal.RESTING && range != null) {
                Charts.range(board, range, value, if (good) inks.good else inks.move, EDGE, h - 34, w - EDGE * 2)
            } else {
                week(health.week.map { signal.of(health.day(it)) }, 108f, inks.good)
            }
        }

    /** Seven bars that start a little under the lowest, so small differences can be seen. */
    private fun Scene.week(
        values: List<Double?>,
        top: Float,
        color: Int,
        rest: Int = inks.dim,
        floor: Float = h - EDGE,
    ) {
        val known = values.filterNotNull()
        if (known.size < 2) return
        val low = known.min() - (known.max() - known.min()) * 0.5 - 0.01
        Charts.bars(board, values.map { v -> v?.let { ((it - low) / (known.max() - low)).toFloat() } }, {
            if (it ==
                6
            ) {
                color
            } else {
                rest
            }
        }, EDGE, top, w - EDGE * 2, floor - top, 6f)
    }

    fun readiness(scene: Scene): Unit =
        with(scene) {
            val ready = health.readiness(health.today) ?: return nothing("Readiness", "After your next night")
            label("Readiness")
            figure(listOf("${ready.score}" to ""), minOf(100f, h * 0.58f), 66f, room = w - EDGE * 2 - 26)
            val tone = if (ready.level == Readiness.Level.EASY) inks.move else inks.good
            note(Compare.score(ready.score, health.usualReadiness), h - 18, tone)
            if (h > 130) Charts.gauge(board, (ready.score - 50) / 50f, tone, w - EDGE - 18, h - 96, 58f)
        }

    // ---- Sleep

    fun sleep(scene: Scene): Unit =
        with(scene) {
            val night = health.night(health.today) ?: return nothing("Last night", "No sleep recorded yet")
            label("Last night", "${clock(night.start)} to ${clock(night.end)}")
            figure(span(night.asleepMinutes), 64f, 36f)
            if (night.hasStages) stages(78f, h - 78 - EDGE)
        }

    fun bedtime(scene: Scene): Unit =
        with(scene) {
            val bed = health.bedBy ?: return nothing("Bed by", "After a few nights")
            label("Bed by")
            val (time, half) = format.clock(bed).split(" ").let { it[0] to it.getOrElse(1) { "" } }
            figure(listOf(time to half), 74f, 46f)
            note("For ${format.span(health.settings.sleepGoal)} of sleep", 96f, weight = 400)
        }

    fun sleepWeek(scene: Scene): Unit =
        with(scene) {
            val nights = health.week.map { health.night(it)?.asleepMinutes }
            val known = nights.filterNotNull()
            if (known.isEmpty()) return nothing("Sleep this week", "No nights yet")
            label("A night this week")
            figure(span(known.average().roundToInt()), 66f, 36f)
            if (h < 140) return
            week(nights.map { it?.toDouble() }, 84f, inks.sleep, inks.sleep3, h - 30)
            weekLetters()
        }

    fun stagesRow(scene: Scene): Unit =
        with(scene) {
            val night = health.night(health.today)?.takeIf { it.hasStages } ?: return nothing("Sleep stages", "")
            val order = listOf(Stage.DEEP, Stage.REM, Stage.LIGHT, Stage.AWAKE)
            Charts.split(board, order.map { night.minutes(it).toFloat() to inks.of(it) }, EDGE, h / 2 - 22, w - EDGE * 2, 15f)
            val texts = order.take(3).map { "${it.title} ${format.span(night.minutes(it))}" }
            board.text(texts[0], EDGE, h / 2 + 18, inks.ink, 13f, 500)
            board.text(texts[1], w / 2, h / 2 + 18, inks.ink, 13f, 500, Side.CENTRE)
            board.text(texts[2], w - EDGE, h / 2 + 18, inks.ink, 13f, 500, Side.RIGHT)
        }

    // ---- Movement

    fun steps(scene: Scene): Unit =
        with(scene) {
            val day = health.day(health.today)
            val left = health.settings.stepGoal - day.totalSteps
            label("Steps")
            figure(listOf(format.number(day.totalSteps) to ""), 72f, 42f)
            note(
                if (left >
                    0
                ) {
                    "${format.number(left)} to go"
                } else {
                    "${format.number(-left)} past goal"
                },
                94f,
                if (left > 0) inks.sub else inks.good,
            )
            if (h < 140) return
            val hours = day.steps.toList().chunked(12) { it.sum() }
            val busy =
                health
                    .workoutsOn(health.today)
                    .filter { it.kind.paced }
                    .flatMap {
                        it.start.at(health.zone).hour..it.end.at(health.zone).hour
                    }.toSet()
            Charts.hours(board, hours, busy, EDGE, 106f, w - EDGE * 2, h - 106 - EDGE)
        }

    fun stepsWeek(scene: Scene): Unit =
        with(scene) {
            label("Steps this week")
            val counts = health.week.map { health.day(it).totalSteps }
            val goal = health.settings.stepGoal
            val top = maxOf(goal * 1.15f, counts.max().toFloat())
            val (from, floor) = 44f to h - 30
            val line = floor - goal / top * (floor - from)
            board.line(EDGE, line, w - EDGE, line, inks.dim, 1.6f, 4f to 5f)
            Charts.bars(board, counts.map { it / top }, {
                if (it ==
                    6
                ) {
                    inks.move
                } else if (counts[it] >= goal) {
                    inks.ink
                } else {
                    inks.dim
                }
            }, EDGE, from, w - EDGE * 2, floor - from, 6f)
            weekLetters()
        }

    fun movement(scene: Scene): Unit =
        with(scene) {
            val day = health.day(health.today)
            val moving = Active.moving(day)
            val items =
                listOf(
                    "Distance" to (day.distance?.let { format.distance(it) to format.distanceUnit } ?: ("–" to "")),
                    "Moving" to ("${moving / 60}:${"%02d".format(moving % 60)}" to "h"),
                    "Energy" to (day.energy?.let { format.number(it.toInt()) to "cal" } ?: ("–" to "")),
                )
            columns(items, h / 2)
        }

    private fun Scene.columns(
        items: List<Pair<String, Pair<String, String>>>,
        middle: Float,
    ) {
        val wide = (w - EDGE * 2) / items.size
        items.forEachIndexed { i, (name, value) ->
            board.text(name, EDGE + i * wide, middle - 9, inks.sub, 13f)
            figure(listOf(value), middle + 18, 24f, EDGE + i * wide, wide - 8)
        }
    }

    fun active(scene: Scene): Unit =
        with(scene) {
            val days = health.weekSoFar(WeekFields.of(format.locale).firstDayOfWeek)
            val total = days.sumOf { health.active(it) }
            val goal = health.settings.activeGoal
            label("This week")
            figure(span(total), 64f, 36f)
            board.text(
                if (total >=
                    goal
                ) {
                    "Goal reached"
                } else {
                    "${goal - total} to go"
                },
                w - EDGE,
                30f,
                if (total >=
                    goal
                ) {
                    inks.good
                } else {
                    inks.ink
                },
                14f,
                600,
                Side.RIGHT,
            )
            board.text("of $goal active min", w - EDGE, 49f, inks.sub, 13f, side = Side.RIGHT)
            Charts.progress(board, total.toFloat() / goal, inks.move, EDGE, 80f, w - EDGE * 2, 11f)
            if (h < 150) return
            val size = minOf(34f, (h - 106 - EDGE), (w - EDGE * 2) / 7 - 5)
            days.forEachIndexed { i, day ->
                val x = EDGE + size / 2 + i * (w - EDGE * 2 - size) / 6
                val y = 104 + size / 2
                val on = health.active(day) >= 20
                board.dot(x, y, size / 2, if (on) inks.move else inks.well)
                board.text(format.letter(day), x, y + 4.5f, if (on) 0xFFFFFFFF.toInt() else inks.sub, 13f, 600, Side.CENTRE)
            }
        }

    fun workout(scene: Scene): Unit =
        with(scene) {
            val last = health.workouts.firstOrNull() ?: return nothing("Last workout", "Nothing recorded yet")
            val name = last.kind.label
            val parts =
                last.distance?.takeIf { it > 100 && last.kind.travels }?.let { listOf(format.distance(it) to format.distanceUnit) }
                    ?: listOf("${last.minutes}" to "min")
            if (last.route.size > 5 && h > 140) {
                Charts.route(
                    board,
                    last.route.map { it.lat to it.lng },
                    { inks.move },
                    5f,
                    8f,
                    x = EDGE,
                    y = EDGE,
                    width = w - EDGE * 2,
                    height =
                        h - 78,
                    behind = inks.card,
                )
                figure(parts, h - 36, 26f)
                note("$name, ${last.minutes} min", h - 16, weight = 400)
            } else {
                label(name)
                figure(parts, 72f, 42f)
                note(format.day(last.day(health.zone), health.today), 94f, weight = 400)
            }
        }

    fun weight(scene: Scene): Unit =
        with(scene) {
            val last = health.weights.lastOrNull() ?: return nothing("Weight", "None in Google Health yet")
            label("Weight")

            fun show(kg: Double) = if (format.miles) format.decimal(kg / 0.45359237) to "lb" else format.decimal(kg) to "kg"
            figure(listOf(show(last.kg)), 72f, 42f)
            val month = health.weights.lastOrNull { it.time < last.time - 30 * 86_400 }
            if (month !=
                null
            ) {
                note("${show(abs(last.kg - month.kg)).first} ${if (last.kg <= month.kg) "less" else "more"} than a month ago", 94f)
            }
            if (h >
                140
            ) {
                Charts.spark(
                    board,
                    health.weights.takeLast(16).map { it.kg.toFloat() },
                    inks.ink,
                    EDGE,
                    104f,
                    w - EDGE * 2,
                    h - 104 - 10,
                    inks.good,
                )
            }
        }

    // ---- All together

    fun overview(scene: Scene): Unit =
        with(scene) {
            val ready = health.readiness(health.today)
            label("Readiness")
            figure(listOf((ready?.score?.toString() ?: "–") to ""), 88f, 62f, room = w / 2)
            val words =
                when (ready?.level) {
                    Readiness.Level.READY -> "Go for it today"
                    Readiness.Level.NORMAL -> "A normal day"
                    Readiness.Level.EASY -> "Take it easier"
                    null -> "After your next night"
                }
            board.text(words, w - EDGE, 30f, inks.ink, 14f, 600, Side.RIGHT)
            if (ready !=
                null
            ) {
                board.text(Compare.score(ready.score, health.usualReadiness), w - EDGE, 49f, inks.sub, 13f, side = Side.RIGHT)
            }
            val room = h - 104 - 66
            dayLine(108f, 104 + room * 0.56f)
            stages(112 + room * 0.6f, room * 0.36f)
            val night = health.night(health.today)
            columns(
                listOf(
                    "Heart" to ((health.lastBeat?.bpm?.toString() ?: "–") to "bpm"),
                    "Sleep" to ((night?.let { "${it.asleepMinutes / 60}:${"%02d".format(it.asleepMinutes % 60)}" } ?: "–") to "h"),
                    "Steps" to (format.number(health.day(health.today).totalSteps) to ""),
                ),
                h - 36,
            )
        }

    /** One sentence that's true today. */
    fun words(
        health: Health,
        format: Format,
    ): Pair<String, String> {
        val left = health.settings.stepGoal - health.day(health.today).totalSteps
        val night = health.night(health.today)
        val ranToday = health.today in health.workoutDays
        val longer = health.sleepAfterWorkout?.apart?.roundToInt()
        val bed = health.bedBy
        return when {
            health.now.hour < 11 && night != null -> {
                "You slept ${format.span(night.asleepMinutes)}" to
                    (health.readiness(health.today)?.let { "Readiness is ${it.score} this morning" } ?: "Good morning")
            }

            health.now.hour >= 20 && bed != null -> {
                "Bed by ${format.clock(bed)}" to
                    "For ${format.span(health.settings.sleepGoal)} of sleep"
            }

            ranToday && longer != null && longer >= 5 -> {
                "You sleep $longer minutes longer after a workout" to "Tonight should be good"
            }

            left in 1..4000 -> {
                "${format.number(left)} steps to your goal" to "About ${left / 110} minutes of walking"
            }

            left <= 0 -> {
                "You reached your step goal" to "${format.number(health.day(health.today).totalSteps)} so far today"
            }

            else -> {
                "${format.number(health.day(health.today).totalSteps)} steps so far" to "${format.number(left)} to your goal"
            }
        }
    }

    fun sentence(scene: Scene): Unit =
        with(scene) {
            val (first, second) = words(health, format)
            val size = minOf(17f, 17f * (w - EDGE * 2) / board.measure(first, 17f, 600))
            board.text(first, EDGE, h / 2 - 3, inks.ink, size, 600)
            board.text(second, EDGE, h / 2 + 18, inks.sub, 14f)
        }

    fun band(scene: Scene): Unit =
        with(scene) {
            val beat = health.lastBeat
            val name = health.band?.model?.ifEmpty { null } ?: "Your band"
            board.box(EDGE, h / 2 - 22, 44f, 44f, 14f, inks.well)
            Glyph.BAND.draw(board, EDGE + 11, h / 2 - 11, 22f, inks.ink)
            board.text(name, EDGE + 56, h / 2 - 3, inks.ink, 16f, 600)
            board.text(if (beat == null) "Nothing yet" else "Last heartbeat ${clock(beat.time)}", EDGE + 56, h / 2 + 16, inks.sub, 14f)
            val worn = health.day(health.today).wornMinutes / 60
            if (w > 300) board.text("${worn}h worn", w - EDGE, h / 2 + 5, inks.ink, 15f, 600, Side.RIGHT)
        }

    fun button(
        scene: Scene,
        glyph: Glyph,
        title: String,
        about: String,
        color: (Inks) -> Int,
    ): Unit =
        with(scene) {
            if (w < 120) {
                glyph.draw(board, w / 2 - 14, h / 2 - 14, 28f, color(inks))
                return
            }
            glyph.draw(board, EDGE, h / 2 - 12, 24f, color(inks))
            board.text(title, EDGE + 36, h / 2 - 2, inks.ink, 16f, 600)
            board.text(about, EDGE + 36, h / 2 + 17, inks.sub, 13f)
        }

    fun mini(
        scene: Scene,
        glyph: Glyph,
        value: String,
    ) = with(scene) {
        glyph.draw(board, w / 2 - 11, h / 2 - 24, 22f, inks.ink)
        val size = minOf(18f, 18f * (w - 12) / board.measure(value, 18f, 600))
        board.text(value, w / 2, h / 2 + 18, inks.ink, size, 600, Side.CENTRE)
    }
}
