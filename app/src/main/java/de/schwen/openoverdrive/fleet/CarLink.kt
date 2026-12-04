package de.schwen.openoverdrive.fleet

import de.schwen.openoverdrive.tr
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.util.Log
import core.ble.AnkiUuids
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

enum class LinkStatus { IDLE, CONNECTING, READY, RECONNECTING, FAILED }

/**
 * One BLE connection to one car.
 *
 * All GATT operations are strictly serialized: Android only allows one
 * outstanding operation per connection, so every write waits for its
 * callback (with a timeout) before the next one is sent. This is the main
 * fix for "commands get lost" with several cars.
 */
@SuppressLint("MissingPermission")
class CarLink(
    private val context: Context,
    val address: String,
    private val scope: CoroutineScope,
) {
    private val _status = MutableStateFlow(LinkStatus.IDLE)
    val status: StateFlow<LinkStatus> = _status.asStateFlow()

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 256)
    val incoming: SharedFlow<ByteArray> = _incoming.asSharedFlow()

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var readChar: BluetoothGattCharacteristic? = null

    private var connectedSignal: CompletableDeferred<Boolean>? = null
    private var servicesSignal: CompletableDeferred<Boolean>? = null
    private var descriptorSignal: CompletableDeferred<Boolean>? = null
    @Volatile private var writeSignal: CompletableDeferred<Boolean>? = null

    private var outbox = Channel<ByteArray>(Channel.UNLIMITED)
    private var writerJob: Job? = null
    @Volatile private var userWantsConnection = false

    /** Plain-language reason of the last failed connect, for the workshop diagnosis. */
    @Volatile var lastError: String? = null
        private set
    /** Last GATT status code seen on a disconnect (133 = typical Android/Samsung stack error). */
    @Volatile var lastGattStatus: Int? = null
        private set
    /** Duration of the last successful connect in ms. */
    @Volatile var lastConnectMs: Long? = null
        private set
    @Volatile var drops: Int = 0
        private set

    /** Called after an unexpected drop so the owner can reconnect. */
    var onUnexpectedDisconnect: (() -> Unit)? = null

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connectedSignal?.complete(true)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (status != BluetoothGatt.GATT_SUCCESS) lastGattStatus = status
                connectedSignal?.complete(false)
                servicesSignal?.complete(false)
                descriptorSignal?.complete(false)
                writeSignal?.complete(false)
                val wasReady = _status.value == LinkStatus.READY
                closeGatt()
                if (userWantsConnection && wasReady) {
                    drops++
                    _status.value = LinkStatus.RECONNECTING
                    onUnexpectedDisconnect?.invoke()
                } else if (!userWantsConnection) {
                    _status.value = LinkStatus.IDLE
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val service = g.getService(AnkiUuids.SERVICE)
            readChar = service?.getCharacteristic(AnkiUuids.READ_CHAR)
            writeChar = service?.getCharacteristic(AnkiUuids.WRITE_CHAR)
            servicesSignal?.complete(status == BluetoothGatt.GATT_SUCCESS && readChar != null && writeChar != null)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            descriptorSignal?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            writeSignal?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33 && characteristic.uuid == AnkiUuids.READ_CHAR) {
                characteristic.value?.let { _incoming.tryEmit(it.copyOf()) }
            }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            if (characteristic.uuid == AnkiUuids.READ_CHAR) _incoming.tryEmit(value.copyOf())
        }
    }

    /** Connects and enables notifications. Returns true when the car is ready for commands. */
    suspend fun connect(): Boolean {
        userWantsConnection = true
        if (_status.value != LinkStatus.RECONNECTING) _status.value = LinkStatus.CONNECTING
        val t0 = System.currentTimeMillis()
        val ok = runCatching { connectOnce() }.getOrElse { lastError = tr("Fehler: ${it.message}", "Error: ${it.message}"); false }
        if (ok) {
            lastError = null
            lastConnectMs = System.currentTimeMillis() - t0
            _status.value = LinkStatus.READY
        } else {
            closeGatt()
            if (_status.value != LinkStatus.RECONNECTING) _status.value = LinkStatus.FAILED
        }
        return ok
    }

    private suspend fun connectOnce(): Boolean {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val device = manager.adapter?.getRemoteDevice(address) ?: return fail(tr("Bluetooth ist aus", "Bluetooth is off"))
        closeGatt()
        lastGattStatus = null
        connectedSignal = CompletableDeferred()
        gatt = if (Build.VERSION.SDK_INT >= 23) {
            device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        } else {
            device.connectGatt(context, false, callback)
        }
        val g = gatt ?: return fail(tr("Verbindung konnte nicht gestartet werden", "Could not start the connection"))
        if (withTimeoutOrNull(10_000) { connectedSignal?.await() } != true) {
            return fail(if (lastGattStatus != null) tr("Auto antwortet nicht (Code $lastGattStatus)", "Car does not respond (code $lastGattStatus)") else tr("Auto antwortet nicht (Zeitüberschreitung)", "Car does not respond (timeout)"))
        }

        delay(150) // give the stack a moment, helps on Samsung devices
        servicesSignal = CompletableDeferred()
        if (!g.discoverServices()) return fail(tr("Dienste konnten nicht abgefragt werden", "Could not read the car's services"))
        if (withTimeoutOrNull(8_000) { servicesSignal?.await() } != true) return fail(tr("Verbunden, aber Auto-Dienst fehlt", "Connected, but the car service is missing"))

        val r = readChar ?: return fail(tr("Verbunden, aber Auto-Dienst fehlt", "Connected, but the car service is missing"))
        g.setCharacteristicNotification(r, true)
        val cccd = r.getDescriptor(CCCD) ?: return fail(tr("Benachrichtigungen nicht verfügbar", "Notifications not available"))
        repeat(3) {
            descriptorSignal = CompletableDeferred()
            val started = if (Build.VERSION.SDK_INT >= 33) {
                g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(cccd)
            }
            if (started && withTimeoutOrNull(3_000) { descriptorSignal?.await() } == true) {
                startWriter()
                return true
            }
            delay(200)
        }
        return fail(tr("Auto nimmt keine Befehle an", "Car does not accept commands"))
    }

    private fun fail(reason: String): Boolean { lastError = reason; return false }

    private fun startWriter() {
        writerJob?.cancel()
        outbox = Channel(Channel.UNLIMITED)
        val box = outbox
        writerJob = scope.launch {
            for (packet in box) {
                writeNow(packet)
            }
        }
    }

    private val writeMutex = Mutex()

    private suspend fun writeNow(packet: ByteArray): Boolean = writeMutex.withLock { writeLocked(packet) }

    private suspend fun writeLocked(packet: ByteArray): Boolean {
        repeat(4) { attempt ->
            val g = gatt ?: return false
            val w = writeChar ?: return false
            val signal = CompletableDeferred<Boolean>()
            writeSignal = signal
            val type = if ((w.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            }
            val started = try {
                if (Build.VERSION.SDK_INT >= 33) {
                    g.writeCharacteristic(w, packet, type) == BluetoothStatusCodes.SUCCESS
                } else {
                    w.writeType = type
                    @Suppress("DEPRECATION")
                    w.value = packet
                    @Suppress("DEPRECATION")
                    g.writeCharacteristic(w)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "write failed", t)
                false
            }
            if (started) {
                val ok = withTimeoutOrNull(600) { signal.await() }
                if (ok == true) return true
                if (ok == null) return true // no callback in time; assume delivered and move on
            }
            delay(15L * (attempt + 1))
        }
        return false
    }

    /** Queue a packet. Never blocks the caller. */
    fun send(packet: ByteArray) {
        if (_status.value == LinkStatus.READY) outbox.trySend(packet)
    }

    /**
     * Send immediately ahead of anything queued (used for stop / emergency brake).
     * Drops queued packets first, so an old speed command can't undo the brake.
     */
    suspend fun sendNow(packet: ByteArray) {
        if (_status.value != LinkStatus.READY) return
        while (outbox.tryReceive().isSuccess) { /* drain */ }
        writeNow(packet)
    }

    fun disconnect() {
        userWantsConnection = false
        writerJob?.cancel()
        closeGatt()
        _status.value = LinkStatus.IDLE
    }

    private fun closeGatt() {
        try { gatt?.disconnect() } catch (_: Throwable) {}
        try { gatt?.close() } catch (_: Throwable) {}
        gatt = null
        readChar = null
        writeChar = null
    }

    companion object {
        private const val TAG = "CarLink"
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
