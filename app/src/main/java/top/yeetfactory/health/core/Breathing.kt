package top.yeetfactory.health.core

import kotlin.math.PI
import kotlin.math.cos

/** Four seconds in and six seconds out, which is six breaths a minute: slow enough to settle a racing heart. */
object Breathing {
    const val IN = 4.0
    const val OUT = 6.0
    const val LENGTH = 120

    fun isIn(seconds: Double): Boolean = seconds % (IN + OUT) < IN

    /** How full the lungs are, from 0 to 1, easing at both ends. */
    fun full(seconds: Double): Float {
        val at = seconds % (IN + OUT)
        val share = if (at < IN) at / IN else 1 - (at - IN) / OUT
        return ((1 - cos(share * PI)) / 2).toFloat()
    }
}
