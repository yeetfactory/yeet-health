package top.yeetfactory.health.live

import android.content.Context
import android.content.Intent
import android.os.VibrationEffect
import android.os.Vibrator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import top.yeetfactory.health.core.Beat
import top.yeetfactory.health.core.Beats
import top.yeetfactory.health.core.HeartRatePacket
import top.yeetfactory.health.core.LastBeat
import top.yeetfactory.health.core.WorkoutKind
import top.yeetfactory.health.core.Zone
import top.yeetfactory.health.core.Zones
import top.yeetfactory.health.data.Repository
import top.yeetfactory.health.data.SettingsStore

data class LiveState(
    val status: Status = Status.OFF,
    val name: String? = null,
    val bpm: Int? = null,
    /** The latest gaps between beats in seconds, oldest first. Empty when the sensor only sends a rate. */
    val gaps: List<Double> = emptyList(),
    /** Only the gaps from the newest packet, for drawing beats as they come. */
    val fresh: List<Double> = emptyList(),
    val packets: Int = 0,
    val worn: Boolean = true,
    val since: Long = 0,
) {
    enum class Status { OFF, NO_PERMISSION, BLUETOOTH_OFF, SEARCHING, CONNECTED }

    val isOn: Boolean get() = status != Status.OFF && status != Status.NO_PERMISSION
    val variation: Int? get() = Beats.variation(gaps)
}

/** The live heart, whoever is watching: the Live screen, slow breathing, or the notification. */
class Live(
    private val context: Context,
    private val scope: CoroutineScope,
    private val store: SettingsStore,
) {
    private val live = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = live.asStateFlow()
    private val vibrator by lazy { context.getSystemService(Vibrator::class.java) }

    private val link =
        HeartLink(
            context,
            scope,
            object : HeartLink.Listener {
                override fun onSearching() =
                    live.update { it.copy(status = LiveState.Status.SEARCHING, bpm = null, gaps = emptyList(), packets = 0) }

                override fun onBluetoothOff() = live.update { it.copy(status = LiveState.Status.BLUETOOTH_OFF, bpm = null) }

                override fun onConnected(
                    address: String,
                    name: String?,
                ) {
                    store.change { it.copy(sensor = address) }
                    live.update { it.copy(status = LiveState.Status.CONNECTED, name = name) }
                }

                override fun onPacket(packet: HeartRatePacket) = heard(packet)
            },
        )

    fun start() {
        if (live.value.isOn) return
        if (!HeartLink.allowed(context)) {
            live.update { it.copy(status = LiveState.Status.NO_PERMISSION) }
            return
        }
        live.update { it.copy(status = LiveState.Status.SEARCHING, since = now()) }
        context.startForegroundService(Intent(context, LiveService::class.java))
        link.start(store.value.sensor)
    }

    fun stop() {
        link.stop()
        live.value = LiveState()
        context.stopService(Intent(context, LiveService::class.java))
    }

    private fun heard(packet: HeartRatePacket) {
        val worn = packet.worn != false && packet.bpm > 0
        live.update { state ->
            state.copy(
                bpm = packet.bpm.takeIf { worn } ?: state.bpm,
                worn = worn,
                gaps = (state.gaps + packet.gaps).takeLast(40),
                fresh = packet.gaps,
                packets = state.packets + 1,
            )
        }
        if (worn) store.heard(LastBeat(now(), packet.bpm))
    }

    /** One soft tap, felt on each beat. */
    fun tap() {
        vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
    }

    private fun now() = System.currentTimeMillis() / 1000
}
