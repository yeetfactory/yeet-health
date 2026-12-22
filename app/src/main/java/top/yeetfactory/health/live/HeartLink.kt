package top.yeetfactory.health.live

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattConnectionSettings
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yeetfactory.health.core.HeartRatePacket
import java.util.UUID

/**
 * Finds a heart rate sensor nearby and listens to it. It speaks the standard Bluetooth heart rate service, so it works
 * with a Fitbit that has Share heart rate on, and with chest straps and other watches too.
 */
class HeartLink(
    private val context: Context,
    private val scope: CoroutineScope,
    private val listener: Listener,
) {
    interface Listener {
        fun onSearching()

        fun onBluetoothOff()

        fun onConnected(
            address: String,
            name: String?,
        )

        fun onPacket(packet: HeartRatePacket)
    }

    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var gatt: BluetoothGatt? = null
    private var running = false
    private var known: String? = null
    private var waiting: Job? = null
    private var fallback: BluetoothDevice? = null

    /** [sensor] is the one used last time. It gets a few seconds' head start over any other. */
    fun start(sensor: String?) {
        if (running) return
        running = true
        known = sensor
        search()
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        running = false
        waiting?.cancel()
        if (allowed(context)) {
            runCatching { adapter?.bluetoothLeScanner?.stopScan(scan) }
            gatt?.disconnect()
            gatt?.close()
        }
        gatt = null
        fallback = null
    }

    @SuppressLint("MissingPermission")
    private fun search() {
        if (!running || !allowed(context)) return
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
        if (scanner == null) {
            listener.onBluetoothOff()
            again()
            return
        }
        listener.onSearching()
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        runCatching { scanner.startScan(listOf(filter), settings, scan) }.onFailure { again() }
    }

    private fun again() {
        waiting?.cancel()
        waiting =
            scope.launch {
                delay(RETRY)
                search()
            }
    }

    private val scan =
        object : ScanCallback() {
            override fun onScanResult(
                type: Int,
                result: ScanResult,
            ) {
                if (!running || gatt != null) return
                if (known == null || result.device.address == known) return connect(result.device)
                if (fallback != null) return
                fallback = result.device
                waiting?.cancel()
                waiting =
                    scope.launch {
                        delay(HEAD_START)
                        fallback?.let(::connect)
                    }
            }

            override fun onScanFailed(code: Int) = again()
        }

    @SuppressLint("MissingPermission")
    private fun connect(device: BluetoothDevice) {
        if (!running || gatt != null || !allowed(context)) return
        waiting?.cancel()
        fallback = null
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scan) }
        gatt = open(device)
    }

    // Before Android 17 the older call is the only one there is.
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun open(device: BluetoothDevice): BluetoothGatt? {
        if (Build.VERSION.SDK_INT <
            Build.VERSION_CODES.CINNAMON_BUN
        ) {
            return device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        }
        val settings =
            BluetoothGattConnectionSettings
                .Builder()
                .setTransport(BluetoothDevice.TRANSPORT_LE)
                .build()
        return device.connectGatt(settings, context.mainExecutor, callback)
    }

    private val callback =
        object : BluetoothGattCallback() {
            @SuppressLint("MissingPermission")
            override fun onConnectionStateChange(
                from: BluetoothGatt,
                status: Int,
                state: Int,
            ) {
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    from.discoverServices()
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    from.close()
                    gatt = null
                    if (running) {
                        listener.onSearching()
                        again()
                    }
                }
            }

            @SuppressLint("MissingPermission")
            override fun onServicesDiscovered(
                from: BluetoothGatt,
                status: Int,
            ) {
                val measurement = from.getService(SERVICE)?.getCharacteristic(MEASUREMENT)
                val switch = measurement?.getDescriptor(SWITCH)
                if (measurement == null || switch == null) {
                    from.disconnect()
                    return
                }
                from.setCharacteristicNotification(measurement, true)
                from.writeDescriptor(switch, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                listener.onConnected(from.device.address, from.device.name)
            }

            override fun onCharacteristicChanged(
                from: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
            ) {
                if (characteristic.uuid == MEASUREMENT) HeartRatePacket.parse(value)?.let(listener::onPacket)
            }
        }

    companion object {
        private val SERVICE = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        private val MEASUREMENT = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        private val SWITCH = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val RETRY = 2_000L
        private const val HEAD_START = 4_000L

        val permissions = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)

        fun allowed(context: Context): Boolean = permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }
}
