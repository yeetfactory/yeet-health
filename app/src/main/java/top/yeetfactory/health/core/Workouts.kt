package top.yeetfactory.health.core

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class Split(
    /** One for the first kilometre. */
    val number: Int,
    val seconds: Int,
    /** Less than one for the last stretch. */
    val km: Double,
) {
    val pace: Int get() = (seconds / km).toInt()
}

object Workouts {
    /**
     * A run recorded by the band and by Strava is one run. Two that overlap for most of the shorter one are the same,
     * and the one with more detail is kept, with what only the other one knew.
     */
    fun distinct(workouts: List<Workout>): List<Workout> {
        val kept = mutableListOf<Workout>()
        for (workout in workouts.sortedByDescending(::detail)) {
            val twin = kept.indexOfFirst { same(it, workout) }
            if (twin < 0) {
                kept += workout
            } else {
                val best = kept[twin]
                kept[twin] =
                    best.copy(
                        title = best.title ?: workout.title,
                        distance = best.distance ?: workout.distance,
                        energy = best.energy ?: workout.energy,
                        beats = best.beats.ifEmpty { workout.beats },
                        route = best.route.ifEmpty { workout.route },
                        source =
                            (
                                best.source.split(
                                    "\n",
                                ) + workout.source.split("\n")
                            ).filter { it.isNotEmpty() }.distinct().joinToString("\n"),
                    )
            }
        }
        return kept.sortedByDescending { it.start }
    }

    private fun detail(workout: Workout): Int =
        (if (workout.route.isNotEmpty()) 8 else 0) + (if (workout.beats.isNotEmpty()) 4 else 0) + (if (workout.distance != null) 2 else 0) +
            (if (workout.energy != null) 1 else 0)

    private fun same(
        a: Workout,
        b: Workout,
    ): Boolean {
        val shared = minOf(a.end, b.end) - maxOf(a.start, b.start)
        return shared > 0 && shared * 10 >= minOf(a.end - a.start, b.end - b.start) * 6
    }

    fun metres(
        a: GeoPoint,
        b: GeoPoint,
    ): Double {
        val up = Math.toRadians(b.lat - a.lat)
        val across = Math.toRadians(b.lng - a.lng)
        val part = sin(up / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(across / 2).pow(2)
        return 2 * 6_371_000.0 * asin(sqrt(part))
    }

    /** Metres covered at each point of the route. [total] stretches it to match the distance the band reported. */
    fun covered(
        route: List<GeoPoint>,
        total: Double? = null,
    ): List<Double> {
        val raw = runningTotals(route)
        val scale = if (total != null && raw.isNotEmpty() && raw.last() > 0) total / raw.last() else 1.0
        return raw.map { it * scale }
    }

    private fun runningTotals(route: List<GeoPoint>): List<Double> {
        var sum = 0.0
        return route.indices.map { i ->
            if (i > 0) sum += metres(route[i - 1], route[i])
            sum
        }
    }

    /** Time for each kilometre along the route. A last stretch under 100 m is left out. */
    fun splits(
        route: List<GeoPoint>,
        total: Double? = null,
    ): List<Split> {
        if (route.size < 2) return emptyList()
        val covered = covered(route, total)
        val splits = mutableListOf<Split>()
        var began = route.first().time.toDouble()
        var mark = 1000.0
        for (i in 1..route.lastIndex) {
            while (covered[i] >= mark) {
                val step = covered[i] - covered[i - 1]
                val share = if (step > 0) (mark - covered[i - 1]) / step else 1.0
                val at = route[i - 1].time + (route[i].time - route[i - 1].time) * share
                splits += Split(splits.size + 1, (at - began).toInt(), 1.0)
                began = at
                mark += 1000
            }
        }
        val rest = covered.last() - (mark - 1000)
        if (rest >= 100) splits += Split(splits.size + 1, (route.last().time - began).toInt(), rest / 1000)
        return splits
    }

    /** Keeps at most [size] of a long list, evenly spread, always with the first and last. */
    fun <T> thin(
        list: List<T>,
        size: Int,
    ): List<T> = if (list.size <= size) list else List(size) { list[(it.toLong() * (list.size - 1) / (size - 1)).toInt()] }

    /** Heart rates averaged into [size] even stretches, so a long run keeps its real shape. */
    fun thinBeats(
        beats: List<Beat>,
        size: Int = 240,
    ): List<Beat> {
        if (beats.size <= size) return beats
        val start = beats.first().time
        val step = maxOf(1L, (beats.last().time - start) / size + 1)
        return beats
            .groupBy { (it.time - start) / step }
            .toSortedMap()
            .map { (part, group) -> Beat(start + part * step, group.map { it.bpm }.average().toInt()) }
    }
}
