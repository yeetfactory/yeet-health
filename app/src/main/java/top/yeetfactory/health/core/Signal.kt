package top.yeetfactory.health.core

/** Measures taken while asleep, each compared with the person's own usual range. */
enum class Signal(
    val title: String,
    val unit: String,
    val decimals: Int,
    /** Which way is a good sign. Null when any change is worth knowing about and none is better. */
    val better: Better?,
    val meaning: String,
) {
    HRV(
        "HRV",
        "ms",
        0,
        Better.UP,
        "HRV is the tiny difference in time between heartbeats. Higher than your usual often means your body has recovered well.",
    ),
    RESTING(
        "Resting heart rate",
        "bpm",
        0,
        Better.DOWN,
        "How fast your heart beats when you're fully at rest. It tends to drop as you get fitter, and to rise when you're " +
            "tired, stressed or getting ill.",
    ),
    BREATHING(
        "Breathing asleep",
        "a minute",
        1,
        null,
        "Breaths a minute while you sleep. It hardly changes from night to night, so a clear rise is worth noticing.",
    ),
    SKIN(
        "Skin temperature",
        "°C",
        1,
        null,
        "How much warmer or cooler your skin was than your own average while asleep. A warm room can move it too.",
    ),
    ;

    enum class Better { UP, DOWN }

    fun of(day: Day): Double? =
        when (this) {
            HRV -> day.hrv
            RESTING -> day.resting?.toDouble()
            BREATHING -> day.breathing
            SKIN -> day.skin
        }

    /** The smallest difference worth mentioning. */
    val step: Double get() =
        when (this) {
            HRV -> 2.0
            RESTING -> 1.0
            BREATHING -> 0.4
            SKIN -> 0.3
        }
}
