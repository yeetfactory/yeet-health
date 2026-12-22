package top.yeetfactory.health.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

val utc: ZoneId = ZoneOffset.UTC
val tuesday: LocalDate = LocalDate.of(2026, 12, 22)

fun seconds(
    day: LocalDate,
    hour: Int,
    minute: Int = 0,
): Long =
    LocalDateTime
        .of(day, java.time.LocalTime.MIDNIGHT)
        .plusHours(hour.toLong())
        .plusMinutes(minute.toLong())
        .toEpochSecond(ZoneOffset.UTC)

fun night(
    day: LocalDate,
    fromMinute: Int,
    toMinute: Int,
    source: String = "band",
    stages: Boolean = true,
): Night {
    val start = seconds(day, 0) + fromMinute * 60
    val end = seconds(day, 0) + toMinute * 60
    val spans = if (stages) listOf(StageSpan(Stage.LIGHT, start, end - 1200), StageSpan(Stage.AWAKE, end - 1200, end)) else emptyList()
    return Night(day, start, end, spans, source)
}

fun day(
    date: LocalDate,
    hrv: Double? = null,
    resting: Int? = null,
    heart: Int = 60,
    steps: Int = 0,
) = Day(date, IntArray(SLOTS) { heart }, IntArray(SLOTS).also { it[150] = steps }, hrv = hrv, resting = resting)
