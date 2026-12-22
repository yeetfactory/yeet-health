package top.yeetfactory.health.live

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import top.yeetfactory.health.HealthApp
import top.yeetfactory.health.notify.Notifier

/** Keeps the live heart going while the screen is off, with a notification that can stop it. */
class LiveService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as HealthApp
        startForeground(Notifier.LIVE_ID, app.notifier.live(app.live.state.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        scope.launch {
            app.live.state.collectLatest { state ->
                app.notifier.showLive(state)
                // A heart rate can change every second. Android drops notifications that update more often than this.
                delay(1_000)
            }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == STOP) (application as HealthApp).live.stop()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val STOP = "stop"
    }
}
