package top.yeetfactory.health.draw

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.core.graphics.ColorUtils

/** A small set of drawing tools shared by the app's charts and the widgets. Sizes are in dp: the canvas is already scaled. */
class Board(
    val canvas: Canvas,
    val width: Float,
    val height: Float,
    val inks: Inks,
    private val faces: Faces,
    private val textScale: Float = 1f,
) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pen =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val type =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            fontFeatureSettings = "tnum"
        }

    /** The same tools for a smaller part of the canvas, once it has been moved there. */
    fun inside(
        width: Float,
        height: Float,
    ) = Board(canvas, width, height, inks, faces, textScale)

    fun faded(
        color: Int,
        alpha: Float,
    ): Int = ColorUtils.setAlphaComponent(color, (alpha * 255).toInt().coerceIn(0, 255))

    fun line(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        color: Int,
        thick: Float = 1f,
        dash: Pair<Float, Float>? = null,
    ) {
        pen.color = color
        pen.strokeWidth = thick
        pen.pathEffect = dash?.let { DashPathEffect(floatArrayOf(it.first, it.second), 0f) }
        canvas.drawLine(x0, y0, x1, y1, pen)
        pen.pathEffect = null
    }

    fun stroke(
        path: Path,
        color: Int,
        thick: Float,
        shader: Shader? = null,
    ) {
        pen.color = color
        pen.strokeWidth = thick
        pen.shader = shader
        canvas.drawPath(path, pen)
        pen.shader = null
    }

    fun fill(
        path: Path,
        color: Int,
    ) {
        fill.color = color
        canvas.drawPath(path, fill)
    }

    fun box(
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        radius: Float,
        color: Int,
    ) {
        fill.color = color
        canvas.drawRoundRect(x, y, x + w, y + h, radius, radius, fill)
    }

    fun outline(
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        radius: Float,
        color: Int,
        thick: Float = 1f,
    ) {
        pen.color = color
        pen.strokeWidth = thick
        canvas.drawRoundRect(x, y, x + w, y + h, radius, radius, pen)
    }

    /** A dot with a ring of [ring] around it, so it stands clear of the line it sits on. */
    fun dot(
        x: Float,
        y: Float,
        radius: Float,
        color: Int,
        ring: Int? = null,
        thick: Float = 3f,
    ) {
        if (ring != null) {
            fill.color = ring
            canvas.drawCircle(x, y, radius + thick / 2, fill)
        }
        fill.color = color
        canvas.drawCircle(x, y, radius - if (ring != null) thick / 2 else 0f, fill)
    }

    fun ring(
        x: Float,
        y: Float,
        radius: Float,
        color: Int,
        thick: Float,
    ) {
        pen.color = color
        pen.strokeWidth = thick
        canvas.drawCircle(x, y, radius, pen)
    }

    enum class Side { LEFT, CENTRE, RIGHT }

    private fun prepare(
        size: Float,
        weight: Int,
        tracking: Float,
    ) {
        type.typeface = faces.of(size)
        type.textSize = size * textScale
        type.letterSpacing = tracking
        type.fontVariationSettings = "'wght' $weight"
    }

    fun measure(
        text: String,
        size: Float,
        weight: Int = 400,
        tracking: Float = 0f,
    ): Float {
        prepare(size, weight, tracking)
        return type.measureText(text)
    }

    /** Draws [text] with its baseline at [y], and returns how wide it is. */
    fun text(
        text: String,
        x: Float,
        y: Float,
        color: Int = inks.sub,
        size: Float = 13f,
        weight: Int = 400,
        side: Side = Side.LEFT,
        tracking: Float = 0f,
    ): Float {
        val wide = measure(text, size, weight, tracking)
        type.color = color
        val at =
            when (side) {
                Side.LEFT -> x
                Side.CENTRE -> x - wide / 2
                Side.RIGHT -> x - wide
            }
        canvas.drawText(text, at, y, type)
        return wide
    }

    /** A small label on the chart, kept inside its edges. */
    fun pill(
        text: String,
        x: Float,
        y: Float,
        color: Int,
    ) {
        val half = measure(text, 13f, 600) / 2 + 10
        val at = x.coerceIn(half + 4, maxOf(half + 4, width - half - 4))
        val tall = 12 * textScale
        box(at - half, y - tall, half * 2, tall * 2, tall, inks.card)
        outline(at - half, y - tall, half * 2, tall * 2, tall, inks.line)
        text(text, at, y + 4.5f * textScale, color, 13f, 600, Side.CENTRE)
    }

    fun fadeIn(
        color: Int,
        to: Float,
    ): Shader =
        LinearGradient(0f, 0f, to, 0f, intArrayOf(faded(color, 0f), color, color), floatArrayOf(0f, 0.22f, 1f), Shader.TileMode.CLAMP)

    companion object {
        /** A smooth line through points, given as x and y in turn. */
        fun curve(points: List<Pair<Float, Float>>): Path =
            Path().apply {
                if (points.isEmpty()) return@apply
                moveTo(points[0].first, points[0].second)
                for (i in 1..<points.size - 1) {
                    val (x, y) = points[i]
                    val (nx, ny) = points[i + 1]
                    quadTo(x, y, (x + nx) / 2, (y + ny) / 2)
                }
                points.last().let { lineTo(it.first, it.second) }
            }

        fun straight(points: List<Pair<Float, Float>>): Path =
            Path().apply { points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) } }
    }
}
