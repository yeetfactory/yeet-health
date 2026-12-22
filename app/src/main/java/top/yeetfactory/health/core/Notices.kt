package top.yeetfactory.health.core

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

enum class NoticeKind(
    val title: String,
    val about: String,
    val byDefault: Boolean = true,
) {
    MORNING("Morning summary", "How you slept and how ready you are"),
    WORKOUT("Workout synced", "A short recap after each workout"),
    RESTING("Unusual resting heart rate", "Only if it stays high for three days"),
    SYNC("Band stopped syncing", "If nothing arrives for six hours"),
    WEAR("Wear it tonight", "If your band is off at 10 pm", byDefault = false),
}

data class Notice(
    val kind: NoticeKind,
    /** Sending the same key twice would be nagging, so each key is sent once. */
    val key: String,
    val workout: Workout? = null,
)

/** Decides which notifications are worth sending. The rules live here so they can be tested without a phone. */
object Notices {
    data class Facts(
        val now: LocalDateTime,
        val zone: ZoneId,
        val on: Set<NoticeKind>,
        val sent: Set<String>,
        val lastBeat: Long?,
        val lastNight: Night?,
        val readiness: Readiness?,
        val workouts: List<Workout>,
        /** Resting heart rates for the latest days, newest first, and what's usual. */
        val resting: List<Int?>,
        val usualResting: Range?,
        val hasBand: Boolean,
    )

    fun due(facts: Facts): List<Notice> =
        listOfNotNull(morning(facts), workout(facts), resting(facts), sync(facts), wear(facts))
            .filter { it.kind in facts.on && it.key !in facts.sent }

    private fun morning(facts: Facts): Notice? {
        val night = facts.lastNight ?: return null
        val today = facts.now.toLocalDate()
        // Google Health can take a while to work out a night. After noon it's no longer a morning summary.
        return if (night.day == today && facts.now.hour in 5..11) Notice(NoticeKind.MORNING, "morning:$today") else null
    }

    private fun workout(facts: Facts): Notice? {
        val latest = facts.workouts.maxByOrNull { it.end } ?: return null
        val age = Duration.between(latest.end.at(facts.zone), facts.now)
        val fresh = !age.isNegative && age.toHours() < 12 && latest.minutes >= 10
        return if (fresh && !quiet(facts.now)) Notice(NoticeKind.WORKOUT, "workout:${latest.start}", latest) else null
    }

    private fun resting(facts: Facts): Notice? {
        val usual = facts.usualResting ?: return null
        val three = facts.resting.take(3)
        val high = three.size == 3 && three.all { it != null && it >= usual.high + 3 }
        // Once a week at most, however long it lasts.
        return if (high && !quiet(facts.now)) Notice(NoticeKind.RESTING, "resting:${week(facts.now.toLocalDate())}") else null
    }

    private fun sync(facts: Facts): Notice? {
        val last = facts.lastBeat ?: return null
        if (!facts.hasBand || quiet(facts.now)) return null
        val hours = Duration.between(last.at(facts.zone), facts.now).toHours()
        // After two days the band is simply not in use, and saying so again helps nobody.
        return if (hours in 6..48) Notice(NoticeKind.SYNC, "sync:$last") else null
    }

    private fun wear(facts: Facts): Notice? {
        val last = facts.lastBeat ?: return null
        val off = Duration.between(last.at(facts.zone), facts.now).toMinutes() > 90
        return if (facts.hasBand && facts.now.hour == 22 && off) Notice(NoticeKind.WEAR, "wear:${facts.now.toLocalDate()}") else null
    }

    private fun quiet(now: LocalDateTime): Boolean = now.hour < 8 || now.hour >= 22

    private fun week(date: LocalDate): Long = date.toEpochDay() / 7
}
