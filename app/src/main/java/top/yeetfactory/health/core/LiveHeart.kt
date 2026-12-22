package top.yeetfactory.health.core

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** One message from any Bluetooth heart rate sensor: the standard Heart Rate Measurement, 0x2A37. */
data class HeartRatePacket(
    val bpm: Int,
    /** Seconds between beats, oldest first. Many devices never send these. */
    val gaps: List<Double>,
    /** Null when the device can't tell whether it's being worn. */
    val worn: Boolean?,
) {
    companion object {
        fun parse(bytes: ByteArray): HeartRatePacket? {
            if (bytes.size < 2) return null
            val flags = bytes[0].toInt()
            var at = 1

            fun byte(): Int = bytes[at++].toInt() and 0xFF

            fun short(): Int = byte() or (byte() shl 8)
            val wide = flags and 0x01 != 0
            if (wide && bytes.size < 3) return null
            val bpm = if (wide) short() else byte()
            val worn = if (flags and 0x04 != 0) flags and 0x02 != 0 else null
            if (flags and 0x08 != 0) at += 2
            val gaps = mutableListOf<Double>()
            if (flags and 0x10 != 0) while (at + 1 < bytes.size) gaps += short() / 1024.0
            return HeartRatePacket(bpm, gaps.filter { it in 0.25..2.5 }, worn)
        }
    }
}

object Beats {
    /** How much the time between beats changes from one to the next, in milliseconds. Null until there's enough. */
    fun variation(gaps: List<Double>): Int? {
        // A missed or doubled beat looks like a jump of a fifth or more. It says nothing about the heart.
        val steps = gaps.zipWithNext().filter { (a, b) -> kotlin.math.abs(a - b) < a * 0.2 }.map { (a, b) -> (a - b).pow(2) }
        return if (steps.size < 8) null else (sqrt(steps.average()) * 1000).roundToInt()
    }
}
