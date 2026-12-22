package top.yeetfactory.health.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import top.yeetfactory.health.HealthApp
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Notices
import top.yeetfactory.health.core.Signal
import top.yeetfactory.health.data.SettingsStore
import top.yeetfactory.health.widget.Widgets
import java.util.concurrent.TimeUnit

/** Every half hour: reads what's new, then updates the widgets and sends any notification that's due. */
class SyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as HealthApp
        if (!app.store.value.onboarded) return Result.success()
        if (app.connect.canReadInBackground) app.repository.refresh()
        val health = app.repository.now()
        notify(app.store, app.notifier, health)
        Widgets.update(applicationContext, health)
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager
                .getInstance(context)
                .enqueueUniquePeriodicWork(
                    "sync",
                    ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES).build(),
                )
        }

        fun notify(
            store: SettingsStore,
            notifier: Notifier,
            health: Health,
        ) {
            if (!notifier.allowed) return
            val facts =
                Notices.Facts(
                    now = health.now,
                    zone = health.zone,
                    on = health.settings.notices,
                    sent = store.sent,
                    lastBeat = health.lastBeat?.time,
                    lastNight = health.night(health.today),
                    readiness = health.readiness(health.today),
                    workouts = health.workouts,
                    resting = (0L..2).map { health.day(health.today.minusDays(it)).resting },
                    usualResting = health.range(Signal.RESTING, health.today.minusDays(3)),
                    hasBand = health.hasHeart,
                )
            for (notice in Notices.due(facts)) {
                notifier.show(notice, health)
                store.sent += notice.key
            }
        }
    }
}
