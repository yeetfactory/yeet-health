package top.yeetfactory.health.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Every piece of text made from numbers and dates. */
class Format(
    val use24: Boolean,
    val miles: Boolean = false,
    val locale: Locale = Locale.getDefault(),
) {
    /** A time from minutes since midnight, which can be negative for the evening before. */
    fun clock(minutes: Int): String {
        val time = Math.floorMod(minutes, 1440)
        val (hour, minute) = time / 60 to time % 60
        if (use24) return "%02d:%02d".format(Locale.ROOT, hour, minute)
        return "%d:%02d %s".format(Locale.ROOT, (hour % 12).let { if (it == 0) 12 else it }, minute, if (hour < 12) "am" else "pm")
    }

    /** A whole hour for a chart's axis, such as "6 am". */
    fun hour(hour: Int): String =
        if (use24) {
            "%02d:00".format(
                Locale.ROOT,
                hour % 24,
            )
        } else {
            "${(hour % 12).let { if (it == 0) 12 else it }} ${if (hour % 24 < 12) "am" else "pm"}"
        }

    fun number(value: Int): String = "%,d".format(locale, value)

    fun decimal(
        value: Double,
        places: Int = 1,
    ): String = "%.${places}f".format(locale, value)

    /** A value that can go either way, with a real minus sign. Never "−0.0". */
    fun signed(
        value: Double,
        places: Int,
    ): String {
        val text = decimal(abs(value), places)
        return if (text.none { it in '1'..'9' }) text else (if (value < 0) "−" else "+") + text
    }

    fun value(
        signal: Signal,
        value: Double,
    ): String = if (signal == Signal.SKIN) signed(value, 1) else decimal(value, signal.decimals)

    /** "7h 42m", or "24 min" under an hour. */
    fun span(minutes: Int): String = if (minutes >= 60) "${minutes / 60}h ${"%02d".format(Locale.ROOT, minutes % 60)}m" else "$minutes min"

    /** "42:06", or "1:04:10" from an hour. */
    fun stopwatch(seconds: Long): String {
        val (hour, minute, second) = Triple(seconds / 3600, seconds / 60 % 60, seconds % 60)
        return if (hour > 0) "%d:%02d:%02d".format(Locale.ROOT, hour, minute, second) else "%d:%02d".format(Locale.ROOT, minute, second)
    }

    val distanceUnit: String get() = if (miles) "mi" else "km"

    fun distance(metres: Double): String = decimal(metres / if (miles) MILE else 1000.0)

    /** Time for one kilometre or mile, from seconds a kilometre. */
    fun pace(secondsPerKm: Double): String = stopwatch((secondsPerKm * if (miles) MILE / 1000 else 1.0).roundToInt().toLong())

    fun weekday(date: LocalDate): String = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)

    fun letter(date: LocalDate): String = date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)

    fun date(date: LocalDate): String = DateTimeFormatter.ofPattern("EEE d MMM", locale).format(date)

    fun shortDate(date: LocalDate): String = DateTimeFormatter.ofPattern("d MMM", locale).format(date)

    fun month(date: LocalDate): String = DateTimeFormatter.ofPattern("MMM", locale).format(date)

    /** How a day is called next to today. */
    fun day(
        date: LocalDate,
        today: LocalDate,
    ): String =
        when (date) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> date(date)
        }

    fun ago(seconds: Long): String =
        when {
            seconds < 60 -> "Just now"
            seconds < 3600 -> "${seconds / 60} min ago"
            seconds < 86_400 -> "${seconds / 3600}h ago"
            seconds < 172_800 -> "1 day ago"
            else -> "${seconds / 86_400} days ago"
        }

    companion object {
        const val MILE = 1609.344
    }
}
