package top.yeetfactory.health

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import top.yeetfactory.health.core.Sample
import top.yeetfactory.health.data.DayRow
import top.yeetfactory.health.data.NightRow
import top.yeetfactory.health.data.SourceRow
import top.yeetfactory.health.data.WeightRow
import top.yeetfactory.health.data.WorkoutRow
import top.yeetfactory.health.widget.Widgets
import java.time.LocalDateTime
import java.time.ZoneId

/** Fills an empty debug build with an invented person's days, for screenshots. Only adb can send this. */
class SampleReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val app = context.applicationContext as HealthApp
        val pending = goAsync()
        app.scope.launch {
            val data = Sample.data(LocalDateTime.now(), ZoneId.systemDefault(), intent.getIntExtra("days", 90))
            val dao = app.database.dao()
            dao.putDays(data.days.map(DayRow::of))
            dao.putNights(data.nights.map { NightRow.of("sample:${it.day}", it) })
            dao.putWorkouts(data.workouts.map { WorkoutRow.of(it) })
            dao.putWeights(data.weights.map { WeightRow(it.time, it.kg) })
            dao.putSources(data.sources.map(SourceRow::of))
            app.store.heard(data.last)
            app.store.syncedNow(data.last.time)
            app.store.change { it.copy(onboarded = true) }
            Widgets.update(app, app.repository.now())
            pending.finish()
        }
    }
}
