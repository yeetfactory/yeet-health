package top.yeetfactory.health.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.text.format.DateFormat
import top.yeetfactory.health.MainActivity
import top.yeetfactory.health.R
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Notice
import top.yeetfactory.health.core.NoticeKind
import top.yeetfactory.health.core.Readiness
import top.yeetfactory.health.core.Workout
import top.yeetfactory.health.live.LiveService
import top.yeetfactory.health.live.LiveState

/** Builds and shows every notification. */
class Notifier(
    private val context: Context,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    val allowed: Boolean get() = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun createChannels() {
        manager.createNotificationChannels(
            NoticeKind.entries.map {
                NotificationChannel(it.name, it.title, NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description =
                        it.about
                }
            } +
                NotificationChannel(LIVE, "Live heart rate", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shown while your heart rate is live or a workout is running"
                },
        )
    }

    private fun format(health: Health) = Format(DateFormat.is24HourFormat(context), health.settings.miles)

    fun show(
        notice: Notice,
        health: Health,
    ) {
        if (!allowed) return
        val format = format(health)
        val (title, text, screen) =
            when (notice.kind) {
                NoticeKind.MORNING -> {
                    morning(health, format)
                }

                NoticeKind.WORKOUT -> {
                    workout(notice.workout ?: return, health, format)
                }

                NoticeKind.RESTING -> {
                    Triple(
                        "Resting heart rate is up",
                        "It's been above your usual for three days. Being tired, stressed or unwell can all do that.",
                        "signal/RESTING",
                    )
                }

                NoticeKind.SYNC -> {
                    Triple(
                        "Nothing from your ${health.settings.device.label.lowercase()} for ${format.ago(
                            health.silence() ?: 0,
                        ).removeSuffix(" ago")}",
                        "Open Google Health once to sync it.",
                        "devices",
                    )
                }

                NoticeKind.WEAR -> {
                    Triple("Your band is off", "Put it on before bed to see tonight's sleep.", "today")
                }
            }
        val notification =
            Notification
                .Builder(context, notice.kind.name)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(context.getColor(R.color.brand))
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open(screen))
                .setAutoCancel(true)
                // Health details stay hidden on a locked screen unless the phone is set to show them.
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .build()
        manager.notify(notice.kind.name, 1, notification)
    }

    private fun morning(
        health: Health,
        format: Format,
    ): Triple<String, String, String> {
        val night = health.night(health.today)
        val slept = night?.let { "You slept ${format.span(it.asleepMinutes)}." }.orEmpty()
        val ready = health.readiness(health.today) ?: return Triple("Good morning", slept, "sleep")
        val advice =
            when (ready.level) {
                Readiness.Level.READY -> "A hard session is fine today."
                Readiness.Level.NORMAL -> "A normal day for you."
                Readiness.Level.EASY -> "Take it easier today if you can."
            }
        return Triple("Good morning, you're at ${ready.score}", "$slept $advice".trim(), "readiness")
    }

    private fun workout(
        workout: Workout,
        health: Health,
        format: Format,
    ): Triple<String, String, String> {
        val parts =
            listOfNotNull(
                workout.distance?.let { "${format.distance(it)} ${format.distanceUnit} in ${workout.minutes} min" }
                    ?: "${workout.minutes} min",
                workout.average?.let { "average $it bpm" },
                workout.highest?.let { "highest $it" },
            )
        val today = health.workouts.firstOrNull { it.id == workout.id } ?: workout
        return Triple("Your ${workout.kind.label.lowercase()} is in", parts.joinToString(", ") + ".", "workout/${today.id}")
    }

    fun showLive(state: LiveState) {
        if (state.isOn) manager.notify(LIVE_ID, live(state))
    }

    fun live(state: LiveState): Notification {
        val title =
            when {
                state.bpm != null -> "Live heart rate, ${state.bpm}"
                else -> "Live heart rate"
            }
        val text =
            when (state.status) {
                LiveState.Status.CONNECTED -> "From ${state.name ?: "your heart rate sensor"}"
                LiveState.Status.BLUETOOTH_OFF -> "Bluetooth is off"
                else -> "Looking for your band"
            }
        return Notification
            .Builder(context, LIVE)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(context.getColor(R.color.brand))
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open("live"))
            .setShowWhen(false)
            .addAction(action("Stop", LiveService.STOP))
            .build()
    }

    private fun action(
        title: String,
        name: String,
    ): Notification.Action {
        val intent = Intent(context, LiveService::class.java).setAction(name)
        val pending = PendingIntent.getService(context, name.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(null as Icon?, title, pending).build()
    }

    private fun open(screen: String): PendingIntent =
        PendingIntent.getActivity(
            context,
            screen.hashCode(),
            MainActivity.intent(context, screen),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    companion object {
        const val LIVE_ID = 7
        private const val LIVE = "LIVE"
    }
}
