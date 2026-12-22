package top.yeetfactory.health.draw

import kotlin.math.cos

/** Flattens a route onto the screen: north is up, and its shape is never stretched. */
object Route {
    /** [points] are latitude and longitude. */
    fun fit(
        points: List<Pair<Double, Double>>,
        width: Float,
        height: Float,
    ): List<Pair<Float, Float>> {
        // A degree of longitude gets shorter away from the equator.
        val squeeze = cos(Math.toRadians(points.map { it.first }.average()))
        val flat = points.map { (lat, lng) -> lng * squeeze to -lat }
        val (left, top) = flat.minOf { it.first } to flat.minOf { it.second }
        val wide = maxOf(flat.maxOf { it.first } - left, 1e-6)
        val tall = maxOf(flat.maxOf { it.second } - top, 1e-6)
        val scale = minOf(width / wide, height / tall)
        val (dx, dy) = (width - wide * scale) / 2 to (height - tall * scale) / 2
        return flat.map { (x, y) -> ((x - left) * scale + dx).toFloat() to ((y - top) * scale + dy).toFloat() }
    }
}
