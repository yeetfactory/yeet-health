package top.yeetfactory.health

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import top.yeetfactory.health.core.Zones
import top.yeetfactory.health.data.HealthConnect
import top.yeetfactory.health.data.HealthDatabase
import top.yeetfactory.health.data.Repository
import top.yeetfactory.health.data.SettingsStore
import top.yeetfactory.health.live.Live
import top.yeetfactory.health.notify.Notifier
import top.yeetfactory.health.notify.SyncWorker
import top.yeetfactory.health.widget.Widgets

class HealthApp : Application() {
    /** Work that must finish even when no screen is open. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: HealthDatabase by lazy { HealthDatabase.create(this) }
    val store: SettingsStore by lazy { SettingsStore(this) }
    val connect: HealthConnect by lazy { HealthConnect(this) }
    val repository: Repository by lazy { Repository(database.dao(), store, connect, scope) }
    val notifier: Notifier by lazy { Notifier(this) }
    val live: Live by lazy { Live(this, scope, store) }

    override fun onCreate() {
        super.onCreate()
        notifier.createChannels()
        SyncWorker.schedule(this)
        scope.launch { Widgets.publishPreviews(this@HealthApp) }
    }

    /** Reads what's new, then brings the widgets along. */
    fun refresh() {
        scope.launch {
            if (repository.refresh()) Widgets.update(this@HealthApp, repository.now())
        }
    }

    /** Removes everything this app stored. Health Connect and Google Health keep their own copies. */
    suspend fun deleteEverything() {
        live.stop()
        database.clearAllTables()
        store.clear()
        Widgets.update(this, repository.now())
    }
}
