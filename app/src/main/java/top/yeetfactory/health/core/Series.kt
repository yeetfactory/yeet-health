package top.yeetfactory.health.core

/** Turns a day into a line that's calm enough to read. Missing slots are NaN. */
object Series {
    fun heart(day: Day): FloatArray {
        val raw = FloatArray(SLOTS) { if (day.heart[it] > 0) day.heart[it].toFloat() else Float.NaN }
        bridge(raw, 3)
        return smooth(raw)
    }

    /** Steps so far, up to [until]. */
    fun steps(
        day: Day,
        until: Int = SLOTS - 1,
    ): FloatArray {
        val climb = day.climb()
        return FloatArray(SLOTS) { if (it <= until) climb[it].toFloat() else Float.NaN }
    }

    /** Joins the line across short breaks. A band slips for a few minutes all the time. */
    private fun bridge(
        values: FloatArray,
        most: Int,
    ) {
        var last = -1
        for (i in values.indices) {
            if (values[i].isNaN()) continue
            if (last >= 0 && i - last in 2..most + 1) {
                for (gap in last + 1..<i) values[gap] = values[last] + (values[i] - values[last]) * (gap - last) / (i - last)
            }
            last = i
        }
    }

    private fun smooth(values: FloatArray): FloatArray =
        FloatArray(values.size) { i ->
            if (values[i].isNaN()) return@FloatArray Float.NaN
            var sum = 0f
            var weight = 0f
            for ((offset, share) in listOf(-1 to 1f, 0 to 2f, 1 to 1f)) {
                val near = values.getOrNull(i + offset) ?: continue
                if (near.isNaN()) continue
                sum += near * share
                weight += share
            }
            sum / weight
        }
}
