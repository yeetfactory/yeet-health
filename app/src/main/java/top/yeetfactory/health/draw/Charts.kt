package top.yeetfactory.health.draw

import android.graphics.Path
import top.yeetfactory.health.core.Pulse
import top.yeetfactory.health.core.Range
import top.yeetfactory.health.core.Stage
import top.yeetfactory.health.core.StageSpan
import top.yeetfactory.health.draw.Board.Side
import kotlin.math.sqrt

/** A label on a line chart, at one place along it. */
data class Tag(
    val at: Int,
    val text: String,
    val color: Int,
    val value: Float? = null,
)

/** One line over time: heart rate, steps so far, weeks. */
class LineChart(
    /** NaN where nothing was measured. */
    val values: FloatArray,
    val min: Float,
    val max: Float,
    /** The colour of the line at each place. */
    val color: (Int) -> Int,
    /** What's usual, drawn in grey behind the line. */
    val band: List<Range?> = emptyList(),
    val axis: List<Pair<Int, String>> = emptyList(),
    val grid: List<Pair<Float, String>> = emptyList(),
    val goal: Pair<Float, String>? = null,
    val tags: List<Tag> = emptyList(),
    /** The place being read. */
    val at: Int? = null,
    /** Someone is touching the chart, so show exactly where. */
    val held: Boolean = false,
    val left: Float = 20f,
    val right: Float = 20f,
    val top: Float = 26f,
    val bottom: Float? = null,
    val thick: Float = 3f,
    val dots: Boolean = false,
    val filled: Boolean = true,
    val behind: Int? = null,
    val bandText: String? = null,
    /** How much of the line is drawn, for the opening animation. */
    val shown: Float = 1f,
) {
    private val last = maxOf(1, maxOf(values.size, band.size) - 1)

    fun placeAt(
        x: Float,
        width: Float,
    ): Int = ((x - left) / (width - left - right) * last).toInt().coerceIn(0, last)

    fun draw(board: Board) =
        with(board) {
            val end = width - right
            val floor = bottom ?: (height - if (axis.isEmpty()) 6f else 26f)

            fun x(place: Int) = left + place.toFloat() / last * (end - left)

            fun y(value: Float) = floor - (value - min) / (max - min) * (floor - top)

            for ((value, text) in grid) {
                line(left, y(value), end, y(value), inks.line)
                text(text, end, y(value) - 5, side = Side.RIGHT, size = 12.5f)
            }
            band(this, ::x, ::y)
            goal?.let { (value, text) ->
                line(left, y(value), end, y(value), inks.ink, 2f, 1f to 6f)
                text(text, left, y(value) - 8, weight = 500)
            }
            val clip = shown < 1f
            if (clip) {
                canvas.save()
                canvas.clipRect(0f, -40f, left + (end - left) * shown, height)
            }
            line(this, ::x, ::y, floor)
            if (clip) canvas.restore()
            if (!clip) marks(this, ::x, ::y, floor)
            axis.forEachIndexed { i, (place, text) ->
                val side =
                    if (i == 0 && place == 0) {
                        Side.LEFT
                    } else if (place >= last) {
                        Side.RIGHT
                    } else {
                        Side.CENTRE
                    }
                text(text, x(place), height - 5, side = side)
            }
        }

    private fun band(
        board: Board,
        x: (Int) -> Float,
        y: (Float) -> Float,
    ) {
        val known = band.withIndex().filter { it.value != null }
        if (known.size < 2) return
        val path = Board.curve(known.map { (i, range) -> x(i) to y(range!!.high.toFloat()) })
        known.asReversed().forEach { (i, range) -> path.lineTo(x(i), y(range!!.low.toFloat())) }
        path.close()
        board.fill(path, board.faded(board.inks.dim, 0.6f))
        val text = bandText ?: return
        if (held || (at ?: 0) > last * 0.8) return
        // Left of the numbers when the lines have any.
        val spot = last * if (grid.isEmpty()) 0.885 else 0.8
        val place = known.minBy { kotlin.math.abs(it.index - spot) }
        val above = goal != null
        val height = if (above) y(place.value!!.high.toFloat()) - 9 else y(place.value!!.low.toFloat()) + 17
        board.text(text, x(place.index), height, weight = 500, side = Side.CENTRE)
    }

    private fun line(
        board: Board,
        x: (Int) -> Float,
        y: (Float) -> Float,
        floor: Float,
    ) {
        var from = 0
        while (from < values.size) {
            if (values[from].isNaN()) {
                from++
                continue
            }
            var to = from
            while (to + 1 < values.size && !values[to + 1].isNaN() && color(to + 1) == color(from)) to++
            // Reach the next colour's first point, so the line has no break where it changes.
            val reach = if (to + 1 < values.size && !values[to + 1].isNaN()) to + 1 else to
            val points = (from..reach).map { x(it) to y(values[it]) }
            val ink = color(from)
            if (points.size == 1) {
                board.dot(points[0].first, points[0].second, thick / 2 + 0.5f, ink)
            } else {
                if (filled) {
                    val area = if (dots) Board.straight(points) else Board.curve(points)
                    area.lineTo(points.last().first, floor)
                    area.lineTo(points.first().first, floor)
                    area.close()
                    board.fill(area, board.faded(ink, 0.1f))
                }
                board.stroke(if (dots) Board.straight(points) else Board.curve(points), ink, thick)
            }
            from = to + 1
        }
        if (dots) {
            values.forEachIndexed { i, value ->
                if (!value.isNaN() && i != at) {
                    board.dot(x(i), y(value), 5f, behind ?: board.inks.page)
                    board.ring(x(i), y(value), 4f, color(i), 2.2f)
                }
            }
        }
    }

    private fun marks(
        board: Board,
        x: (Int) -> Float,
        y: (Float) -> Float,
        floor: Float,
    ) {
        for (tag in tags) {
            if (held && at != null && kotlin.math.abs(tag.at - at) < last * 0.09) continue
            val value = tag.value ?: values.getOrNull(tag.at)?.takeIf { !it.isNaN() } ?: continue
            board.pill(tag.text, x(tag.at), y(value) - 21, tag.color)
        }
        if (at == null) return
        if (held) board.line(x(at), top - 14, x(at), floor, board.inks.ink, 1.5f)
        val value = values.getOrNull(at)?.takeIf { !it.isNaN() } ?: return
        board.dot(x(at), y(value), 9f, color(at), behind ?: board.inks.page)
    }
}

/** Sleep stages through one night. Times are epoch seconds. */
class NightChart(
    val spans: List<StageSpan>,
    val from: Long,
    val to: Long,
    val axis: List<Pair<Long, String>> = emptyList(),
    val labels: Boolean = true,
    val at: Long? = null,
) {
    val left: Float get() = if (labels) 66f else 0f
    val right: Float get() = if (labels) 20f else 0f

    fun timeAt(
        x: Float,
        width: Float,
    ): Long = from + ((x - left) / (width - left - right) * (to - from)).toLong()

    fun draw(board: Board) =
        with(board) {
            val end = width - right
            val floor = height - if (axis.isEmpty()) 0f else 28f
            val gap = floor / 4
            val tall = minOf(16f, gap * 0.66f)

            fun x(time: Long) = left + (time - from).toFloat() / (to - from) * (end - left)

            fun y(stage: Stage) = gap * (stage.ordinal + 0.5f)
            if (labels) {
                for (stage in Stage.entries) {
                    text(stage.title, 20f, y(stage) + 4.5f)
                    line(left, y(stage), end, y(stage), inks.line)
                }
            }
            spans.zipWithNext { a, b ->
                if (b.start - a.end < 600) line(x(b.start), y(a.stage), x(b.start), y(b.stage), inks.dim, 1.5f)
            }
            for (span in spans) {
                val wide = maxOf(3.5f, x(span.end) - x(span.start))
                box(x(span.start), y(span.stage) - tall / 2, wide, tall, minOf(5f, wide / 2), inks.of(span.stage))
            }
            if (at != null) {
                line(x(at), 0f, x(at), floor, inks.ink, 1.5f)
                spans.firstOrNull { at >= it.start && at < it.end }?.let { dot(x(at), y(it.stage), 9.5f, inks.of(it.stage), inks.page) }
            }
            axis.forEachIndexed { i, (time, text) ->
                val side =
                    if (i == 0) {
                        Side.LEFT
                    } else if (i == axis.lastIndex) {
                        Side.RIGHT
                    } else {
                        Side.CENTRE
                    }
                text(text, x(time), height - 5, side = side)
            }
        }
}

val Stage.title: String
    get() =
        when (this) {
            Stage.AWAKE -> "Awake"
            Stage.REM -> "REM"
            Stage.LIGHT -> "Light"
            Stage.DEEP -> "Deep"
        }

object Charts {
    /** Steps in each hour. The square root keeps a quiet hour visible next to a run. */
    fun hours(
        board: Board,
        hours: List<Int>,
        workoutHours: Set<Int>,
        x: Float = 0f,
        y: Float = 0f,
        width: Float = board.width,
        height: Float = board.height,
    ) {
        val wide = width / 24
        for (hour in 0..<24) {
            val count = hours.getOrElse(hour) { 0 }
            val tall = if (count > 5) maxOf(4f, sqrt(minOf(1f, count / 6500f)) * height) else 4f
            val color =
                if (count <= 5) {
                    board.inks.dim
                } else if (hour in workoutHours) {
                    board.inks.move
                } else {
                    board.inks.ink
                }
            board.box(x + hour * wide + wide * 0.2f, y + height - tall, wide * 0.6f, tall, wide * 0.3f, color)
        }
    }

    /** One bar for each value. [values] run from 0 to 1, and null leaves a small stub. */
    fun bars(
        board: Board,
        values: List<Float?>,
        color: (Int) -> Int,
        x: Float = 0f,
        y: Float = 0f,
        width: Float = board.width,
        height: Float = board.height,
        gap: Float = 7f,
    ) {
        if (values.isEmpty()) return
        val wide = (width - gap * (values.size - 1)) / values.size
        values.forEachIndexed { i, value ->
            val tall = if (value == null) 4f else maxOf(6f, value.coerceIn(0f, 1f) * height)
            val ink = if (value == null) board.inks.dim else color(i)
            board.box(x + i * (wide + gap), y + height - tall, wide, tall, minOf(10f, wide * 0.34f, tall / 2), ink)
        }
    }

    /** Where [value] sits next to what's usual. The usual part always fills the middle, so rows can be compared. */
    fun range(
        board: Board,
        range: Range,
        value: Double,
        color: Int,
        x: Float = 0f,
        y: Float = 0f,
        width: Float = board.width,
        behind: Int = board.inks.card,
        track: Int = board.inks.well,
    ) {
        val spread = maxOf(range.high - range.low, 0.0001)
        val place = (((value - range.low) / spread * 0.44 + 0.28).coerceIn(0.03, 0.97) * width).toFloat()
        val middle = y + 8
        board.box(x, middle - 5, width, 10f, 5f, track)
        board.box(x + width * 0.28f, middle - 5, width * 0.44f, 10f, 5f, board.inks.dim)
        board.dot(x + place, middle, 8f, color, behind, 2.5f)
    }

    /** The same idea standing up, for small cards. [share] is 0 at the bottom and 1 at the top. */
    fun gauge(
        board: Board,
        share: Float,
        color: Int,
        x: Float = 0f,
        y: Float = 0f,
        height: Float = board.height,
    ) {
        board.box(x + 5, y, 8f, height, 4f, board.faded(board.inks.dim, 0.5f))
        board.canvas.drawRect(
            x + 5,
            y + height * 0.3f,
            x + 13,
            y + height * 0.6f,
            android.graphics.Paint().apply {
                this.color =
                    board.inks.dim
            },
        )
        board.dot(x + 9, y + height * (1 - share.coerceIn(0.1f, 0.9f)), 8.2f, color, board.inks.card, 2.5f)
    }

    fun progress(
        board: Board,
        share: Float,
        color: Int,
        x: Float = 0f,
        y: Float = 0f,
        width: Float = board.width,
        height: Float = board.height,
        track: Int = board.inks.dim,
    ) {
        board.box(x, y, width, height, height / 2, track)
        if (share > 0) board.box(x, y, maxOf(height, width * share.coerceAtMost(1f)), height, height / 2, color)
    }

    /** Parts of a whole, side by side. */
    fun split(
        board: Board,
        parts: List<Pair<Float, Int>>,
        x: Float = 0f,
        y: Float = 0f,
        width: Float = board.width,
        height: Float = board.height,
    ) {
        val shown = parts.filter { it.first > 0 }
        val total = shown.sumOf { it.first.toDouble() }.toFloat()
        if (total <= 0) return
        val room = width - 3 * (shown.size - 1)
        // Every part stays wide enough to see, and the big ones give up the space.
        val least = 12f
        val widths = shown.map { maxOf(least, it.first / total * room) }
        val extra = widths.sum() - room
        val big = widths.filter { it > least * 2 }.sum()
        var at = x
        shown.forEachIndexed { i, (_, color) ->
            val wide = widths[i] - if (widths[i] > least * 2 && big > 0) extra * widths[i] / big else 0f
            board.box(at, y, wide, height, 7f, color)
            at += wide + 3
        }
    }

    /** A quiet line with a dot at the end. */
    fun spark(
        board: Board,
        values: List<Float>,
        color: Int,
        x: Float = 0f,
        y: Float = 0f,
        width: Float = board.width,
        height: Float = board.height,
        end: Int = color,
    ) {
        if (values.size < 2) return
        val (low, high) = values.min() to values.max()
        val spread = maxOf(high - low, 0.001f)
        val points =
            values.mapIndexed { i, v ->
                x + 3 + i * (width - 12) / (values.size - 1) to
                    y + height - 6 - (v - low) / spread * (height - 12)
            }
        board.stroke(Board.curve(points), color, 2.6f)
        board.dot(points.last().first, points.last().second, 6f, end, board.inks.card, 2.5f)
    }

    /** A live pulse with the newest moment at the right. */
    fun pulse(
        board: Board,
        beats: List<Pulse.Moment>,
        now: Double,
        color: Int,
        span: Double = 3.3,
        gaps: Boolean = true,
        thick: Float = 3.2f,
        right: Float = 26f,
        flat: Boolean = false,
    ) {
        val floor = board.height - if (gaps) 44f else 10f
        val end = board.width - right
        val path = Path()
        var y = floor
        var px = 0f
        while (px <= end) {
            val time = now - (end - px) / end * span
            val lift = if (flat) 0.0 else beats.sumOf { if (kotlin.math.abs(time - it.time) < 0.5) Pulse.shape(time - it.time) else 0.0 }
            y = floor - lift.toFloat() * (floor - 12)
            if (px == 0f) path.moveTo(px, y) else path.lineTo(px, y)
            px += 1.5f
        }
        board.stroke(path, color, thick, board.fadeIn(color, end))
        board.dot(end, y, 6f, color)
        if (!gaps) return
        beats.zipWithNext { a, b ->
            val gap = b.gap ?: return@zipWithNext
            val from = (end - (now - a.time) / span * end).toFloat()
            val to = (end - (now - b.time) / span * end).toFloat()
            if (from < 14) return@zipWithNext
            val alpha = ((from - 14) / 50).coerceIn(0f, 1f)
            board.line(from + 5, floor + 16, to - 5, floor + 16, board.faded(board.inks.dim, alpha), 2f)
            board.text("%.2f s".format(gap), (from + to) / 2, floor + 36, board.faded(board.inks.ink, alpha), 14f, 600, Side.CENTRE)
        }
    }

    /** A route from above. [color] says how hard each part was. Returns where each point landed. */
    fun route(
        board: Board,
        points: List<Pair<Double, Double>>,
        color: (Int) -> Int,
        thick: Float = 8f,
        pad: Float = 34f,
        at: Int? = null,
        x: Float = 0f,
        y: Float = 0f,
        width: Float = board.width,
        height: Float = board.height,
        behind: Int = board.inks.page,
    ): List<Pair<Float, Float>> {
        if (points.size < 2) return emptyList()
        val placed = Route.fit(points, width - pad * 2, height - pad * 2).map { (px, py) -> x + pad + px to y + pad + py }
        var from = 0
        while (from < placed.size - 1) {
            var to = from + 1
            while (to < placed.size - 1 && color(to) == color(from)) to++
            board.stroke(Board.straight(placed.subList(from, to + 1)), color(from), thick)
            from = to
        }
        board.dot(placed[0].first, placed[0].second, thick * 0.95f, behind, board.inks.ink, 3.4f)
        if (at != null) placed.getOrNull(at)?.let { (px, py) -> board.dot(px, py, 10f, color(at), behind, 3.5f) }
        return placed
    }
}
