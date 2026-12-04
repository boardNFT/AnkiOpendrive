package de.schwen.openoverdrive.fleet

import de.schwen.openoverdrive.tr
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import core.ble.AnkiUuids
import core.protocol.LightChannel
import core.protocol.LightEffect
import core.protocol.VehicleMessage
import core.protocol.VehicleMsg
import core.protocol.VehicleMsgParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

/** Everything the UI needs to know about one car. */
data class CarState(
    val address: String,
    val modelId: Int? = null,
    val advertisedName: String? = null,
    val rssi: Int? = null,
    val lastSeenMs: Long = 0L,
    val link: LinkStatus = LinkStatus.IDLE,
    val batteryPct: Int? = null,
    val onCharger: Boolean? = null,
    val onTrack: Boolean? = null,
    val lowBattery: Boolean = false,
    val firmware: Int? = null,
    val speedMmps: Int = 0,
    val targetSpeedMmps: Int = 0,
    val pieceId: Int? = null,
    val locationId: Int? = null,
    val offsetMm: Float? = null,
    val reverse: Boolean = false,
    val packets: Long = 0,
    val lightColor: Long = 0xFF22D3EE,
    val headlights: Boolean = true,
    /** Raw battery reading in millivolts (null if the car reports percent only). */
    val batteryMv: Int? = null,
    /** Battery samples (time, mV) for the workshop chart. */
    val batteryLog: List<Pair<Long, Int>> = emptyList(),
    /** Flags from the advertisement, readable even when the car will not connect. */
    val advLowBattery: Boolean? = null,
    val advFullBattery: Boolean? = null,
    val advOnCharger: Boolean? = null,
    val advVersion: Int? = null,
    val connectAttempts: Int = 0,
    val connectFailures: Int = 0,
    val drops: Int = 0,
    val lastError: String? = null,
    val lastConnectMs: Long? = null,
) {
    val model: CarModel? get() = CarCatalog.byId(modelId)
    val displayName: String get() = model?.name ?: advertisedName?.takeIf { it.isNotBlank() } ?: tr("Fahrzeug ${address.takeLast(5)}", "Vehicle ${address.takeLast(5)}")
    val isReady: Boolean get() = link == LinkStatus.READY
    val isTruck: Boolean get() = model?.vehicleClass == VehicleClass.TRUCK

    /** Lane index 0..3 (left to right) estimated from the offset reported by the car. */
    val laneIndex: Int?
        get() = offsetMm?.let { Lanes.indexFor(it) }
}

/** A message from a car, for game modes and the track mapper. */
data class CarEvent(val address: String, val message: VehicleMessage, val atMs: Long)

object Lanes {
    /** Approximate lane centers in mm from the track center (negative = left). */
    val offsets = floatArrayOf(-67.5f, -22.5f, 22.5f, 67.5f)
    fun indexFor(offset: Float): Int = offsets.indices.minByOrNull { kotlin.math.abs(offsets[it] - offset) } ?: 0
}

/**
 * Central manager for all cars: scanning, connections, commands and live state.
 * Lives for the whole app process, so connections survive screen changes.
 */
@SuppressLint("MissingPermission")
object Fleet {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var appContext: Context

    private val _cars = MutableStateFlow<Map<String, CarState>>(emptyMap())
    val cars: StateFlow<Map<String, CarState>> = _cars.asStateFlow()

    private val _events = MutableSharedFlow<CarEvent>(extraBufferCapacity = 512)
    val events: SharedFlow<CarEvent> = _events.asSharedFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val links = ConcurrentHashMap<String, CarLink>()
    private val linkJobs = ConcurrentHashMap<String, MutableList<Job>>()
    private var scanCallback: ScanCallback? = null
    private var pruneJob: Job? = null

    /** Max speed the throttle maps to, adjustable in settings. */
    val maxSpeed = MutableStateFlow(1000)

    fun init(context: Context) {
        if (!::appContext.isInitialized) appContext = context.applicationContext
    }

    fun readyCars(): List<CarState> = _cars.value.values.filter { it.isReady }.sortedBy { it.displayName }

    // ---------------------------------------------------------------- scanning

    fun startScan() {
        if (_scanning.value) return
        val adapter = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter ?: return
        val scanner = adapter.bluetoothLeScanner ?: return
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) = handle(result)
            override fun onBatchScanResults(results: MutableList<ScanResult>) = results.forEach { handle(it) }
        }
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(AnkiUuids.SERVICE)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        runCatching { scanner.startScan(listOf(filter), settings, cb) }.onSuccess {
            scanCallback = cb
            _scanning.value = true
        }
        pruneJob?.cancel()
        pruneJob = scope.launch {
            while (isActive) {
                delay(3000)
                val now = System.currentTimeMillis()
                _cars.update { map -> map.filterValues { it.link != LinkStatus.IDLE && it.link != LinkStatus.FAILED || now - it.lastSeenMs < 12_000 } }
            }
        }
    }

    fun stopScan() {
        val adapter = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        scanCallback?.let { cb -> runCatching { adapter?.bluetoothLeScanner?.stopScan(cb) } }
        scanCallback = null
        pruneJob?.cancel()
        _scanning.value = false
    }

    private fun handle(result: ScanResult) {
        val address = result.device?.address ?: return
        val modelId = parseModelId(result)
        val name = runCatching { result.scanRecord?.deviceName ?: result.device?.name }.getOrNull()
        val adv = parseAdvState(result.scanRecord?.bytes)
        val now = System.currentTimeMillis()
        _cars.update { map ->
            val old = map[address] ?: CarState(address = address)
            map + (address to old.copy(
                advLowBattery = adv?.let { (it.first and 0x20) != 0 } ?: old.advLowBattery,
                advFullBattery = adv?.let { (it.first and 0x10) != 0 } ?: old.advFullBattery,
                advOnCharger = adv?.let { (it.first and 0x40) != 0 } ?: old.advOnCharger,
                advVersion = adv?.second ?: old.advVersion,
                modelId = modelId ?: old.modelId,
                advertisedName = name?.trim() ?: old.advertisedName,
                rssi = result.rssi,
                lastSeenMs = now,
            ))
        }
    }

    /**
     * Anki cars put a status byte in front of their name: bit 0x10 full battery,
     * 0x20 low battery, 0x40 on charger; then a 16-bit firmware version.
     * Returns (state, version) or null.
     */
    private fun parseAdvState(raw: ByteArray?): Pair<Int, Int>? {
        raw ?: return null
        var i = 0
        while (i < raw.size) {
            val len = raw[i].toInt() and 0xFF
            if (len == 0 || i + len >= raw.size) break
            val type = raw[i + 1].toInt() and 0xFF
            if ((type == 0x08 || type == 0x09) && len >= 4) {
                val state = raw[i + 2].toInt() and 0xFF
                val version = (raw[i + 3].toInt() and 0xFF) or ((raw[i + 4].toInt() and 0xFF) shl 8)
                return state to version
            }
            i += len + 1
        }
        return null
    }

    private fun parseModelId(result: ScanResult): Int? {
        val msd = result.scanRecord?.manufacturerSpecificData ?: return null
        msd.get(ANKI_COMPANY_ID)?.let { if (it.size >= 2) return it[1].toInt() and 0xFF }
        for (i in 0 until msd.size()) {
            val data = msd.valueAt(i) ?: continue
            if (data.size >= 2) return data[1].toInt() and 0xFF
        }
        return null
    }

    // ------------------------------------------------------------- connections

    fun connect(address: String) {
        if (Sim.isSim(address)) return
        val link = links.getOrPut(address) { CarLink(appContext, address, scope) }
        if (link.status.value == LinkStatus.READY || link.status.value == LinkStatus.CONNECTING) return
        linkJobs.remove(address)?.forEach { it.cancel() }
        val jobs = mutableListOf<Job>()
        jobs += scope.launch { link.status.collect { s -> patch(address) { it.copy(link = s) } } }
        jobs += scope.launch { link.incoming.collect { bytes -> onPacket(address, bytes) } }
        linkJobs[address] = jobs
        link.onUnexpectedDisconnect = {
            _cars.value[address]?.let { Workshop.onDrop(it) }
            scope.launch { reconnect(address) }
        }
        patch(address) { it.copy(connectAttempts = it.connectAttempts + 1) }
        scope.launch {
            // Samsung stacks often fail the first attempt (GATT 133); one quiet retry helps a lot.
            val ok = link.connect() || run { delay(700); link.connect() }
            patch(address) {
                it.copy(
                    connectFailures = it.connectFailures + if (ok) 0 else 1,
                    lastError = link.lastError, lastConnectMs = link.lastConnectMs ?: it.lastConnectMs, drops = link.drops,
                )
            }
            if (ok) onReady(address, link)
        }
    }

    private suspend fun reconnect(address: String) {
        val link = links[address] ?: return
        for (attempt in 1..4) {
            delay(800L * attempt)
            if (link.status.value != LinkStatus.RECONNECTING) return
            if (link.connect()) { patch(address) { it.copy(drops = link.drops, lastError = null) }; onReady(address, link); return }
        }
        patch(address) { it.copy(link = LinkStatus.FAILED, drops = link.drops, lastError = link.lastError ?: tr("Verbindung verloren, Neuverbinden fehlgeschlagen", "Connection lost, reconnect failed")) }
    }

    private suspend fun onReady(address: String, link: CarLink) {
        Sfx.play("connect")
        // Handshake: SDK mode (sent twice, some firmware ignores the first), version, battery.
        link.send(VehicleMsg.sdkMode(true))
        delay(120)
        link.send(VehicleMsg.sdkMode(true))
        link.send(VehicleMsg.versionRequest())
        link.send(VehicleMsg.batteryRequest())
        val st = _cars.value[address]
        lights(st?.lightColor ?: 0xFF22D3EE, st?.headlights ?: true).forEach { link.send(it) }
        // Battery polling for as long as the link lives.
        linkJobs[address]?.add(scope.launch {
            while (isActive && link.status.value == LinkStatus.READY) {
                delay(20_000)
                link.send(VehicleMsg.batteryRequest())
            }
        })
    }

    fun disconnect(address: String) {
        if (Sim.isSim(address)) { Sim.remove(address); _cars.update { it - address }; return }
        val link = links[address] ?: return
        scope.launch {
            runCatching { link.sendNow(VehicleMsg.setSpeed(0, 25000)) }
            delay(80)
            runCatching { link.sendNow(VehicleMsg.disconnect()) }
            delay(80)
            link.disconnect()
            linkJobs.remove(address)?.forEach { it.cancel() }
            patch(address) { it.copy(link = LinkStatus.IDLE, speedMmps = 0, targetSpeedMmps = 0) }
        }
    }

    /** Ask a car for its battery right now (the workshop polls this). */
    fun requestBattery(address: String) {
        send(address, VehicleMsg.batteryRequest())
    }

    fun clearBatteryLog(address: String) = patch(address) { it.copy(batteryLog = emptyList()) }

    fun connectAll() = _cars.value.values.filter { !it.isReady }.forEach { connect(it.address) }
    fun disconnectAll() = _cars.value.values.filter { it.link != LinkStatus.IDLE }.forEach { disconnect(it.address) }

    // ---------------------------------------------------------------- incoming

    private fun onPacket(address: String, bytes: ByteArray) = onMessage(address, VehicleMsgParser.parse(bytes))

    /** Also used by the demo simulator to feed in messages from virtual cars. */
    internal fun onMessage(address: String, msg: VehicleMessage?) {
        val now = System.currentTimeMillis()
        patch(address) { s ->
            val base = s.copy(packets = s.packets + 1)
            when (msg) {
                is VehicleMessage.BatteryLevel -> {
                    val mv = msg.raw.takeIf { it in 2500..5000 }
                    base.copy(
                        batteryPct = msg.percent,
                        batteryMv = mv ?: base.batteryMv,
                        batteryLog = if (mv != null) (base.batteryLog + (now to mv)).takeLast(300) else base.batteryLog,
                    )
                }
                is VehicleMessage.Version -> base.copy(firmware = msg.version)
                is VehicleMessage.CarStatus -> base.copy(onCharger = msg.onCharger, lowBattery = msg.lowBattery, onTrack = msg.onTrack)
                is VehicleMessage.PositionUpdate -> base.copy(
                    speedMmps = msg.speedMmPerSec,
                    pieceId = msg.roadPieceId,
                    locationId = msg.locationId,
                    offsetMm = msg.offsetFromCenter,
                    reverse = ((msg.parsingFlags ?: 0) and 0x40) != 0,
                )
                is VehicleMessage.TransitionUpdate -> base.copy(offsetMm = msg.offsetFromCenter ?: base.offsetMm)
                null -> base
            }
        }
        if (msg != null) _events.tryEmit(CarEvent(address, msg, now))
    }

    private fun patch(address: String, f: (CarState) -> CarState) {
        _cars.update { map -> map + (address to f(map[address] ?: CarState(address = address))) }
    }

    // ---------------------------------------------------------------- commands

    private fun send(address: String, packet: ByteArray) {
        if (Sim.isSim(address)) Sim.handle(address, packet) else links[address]?.send(packet)
    }

    /** Adds virtual demo cars that drive on a virtual track (no hardware needed). */
    fun addDemoCars() {
        Sim.spawn().forEach { (address, modelId) ->
            patch(address) { it.copy(modelId = modelId, link = LinkStatus.READY, batteryPct = 87, firmware = 12400, lastSeenMs = System.currentTimeMillis()) }
        }
    }

    fun removeDemoCars() {
        Sim.clear()
        _cars.update { map -> map.filterKeys { !Sim.isSim(it) } }
    }

    internal fun patchSim(address: String, f: (CarState) -> CarState) = patch(address, f)

    /** Speed the driver (human or bot) asked for, before game effects. */
    private val requestedSpeed = ConcurrentHashMap<String, Int>()
    private data class SpeedEffect(val factor: Float, val untilMs: Long)
    private val effects = ConcurrentHashMap<String, SpeedEffect>()

    fun setSpeed(address: String, speedMmps: Int, accel: Int = 1500) {
        requestedSpeed[address] = speedMmps
        val effect = effects[address]?.takeIf { it.untilMs > System.currentTimeMillis() }
        val effective = (speedMmps * (effect?.factor ?: 1f) * CarProfiles.speedFactor(address)).toInt()
        val st = _cars.value[address]
        val useV4 = (st?.firmware ?: Int.MAX_VALUE) >= 12385
        val clamped = effective.coerceIn(0, 1500)
        val acc = (accel * CarProfiles.accelFactor(address)).toInt()
        send(address, if (useV4) VehicleMsg.setSpeedV4(clamped, acc) else VehicleMsg.setSpeed(clamped, acc))
        patch(address) { it.copy(targetSpeedMmps = clamped) }
    }

    /** Temporarily scale a car's speed (hit = slower, turbo = faster), then restore what the driver wants. */
    fun applySpeedEffect(address: String, factor: Float, durationMs: Long) {
        val until = System.currentTimeMillis() + durationMs
        effects[address] = SpeedEffect(factor, until)
        setSpeed(address, requestedSpeed[address] ?: 0, 6000)
        scope.launch {
            delay(durationMs + 30)
            val e = effects[address]
            if (e != null && e.untilMs <= System.currentTimeMillis()) {
                effects.remove(address)
                setSpeed(address, requestedSpeed[address] ?: 0, 2500)
            }
        }
    }

    fun clearEffects() = effects.clear()

    fun brake(address: String) {
        requestedSpeed[address] = 0
        if (Sim.isSim(address)) { send(address, VehicleMsg.setSpeed(0, 6000)); patch(address) { it.copy(targetSpeedMmps = 0) }; return }
        val link = links[address] ?: return
        scope.launch { runCatching { link.sendNow(VehicleMsg.setSpeed(0, 6000)) } }
        patch(address) { it.copy(targetSpeedMmps = 0) }
    }

    fun stopAll() = _cars.value.values.filter { it.isReady }.forEach { brake(it.address) }

    fun changeLaneTo(address: String, laneIndex: Int) {
        val target = Lanes.offsets[laneIndex.coerceIn(0, Lanes.offsets.size - 1)]
        val current = _cars.value[address]?.offsetMm ?: 0f
        send(address, VehicleMsg.setOffsetFromCenter(current))
        send(address, VehicleMsg.changeLane(hSpeedMmPerSec = 600, hAccelMmPerSec2 = 8000, offsetFromCenterMm = target))
    }

    /** Move one lane left (-1) or right (+1) relative to the current lane. */
    fun shiftLane(address: String, direction: Int) {
        val st = _cars.value[address] ?: return
        val cur = st.laneIndex ?: 1
        changeLaneTo(address, cur + direction)
    }

    fun uTurn(address: String) {
        send(address, byteArrayOf(3, 0x32, 3, 0))
    }

    fun setLights(address: String, color: Long, headlights: Boolean) {
        patch(address) { it.copy(lightColor = color, headlights = headlights) }
        lights(color, headlights).forEach { send(address, it) }
    }

    /** Flash the tail lights, e.g. when hit in battle. */
    fun flash(address: String, color: Long = 0xFFFF0000) {
        val r = ((color shr 16) and 0xFF).toInt()
        val g = ((color shr 8) and 0xFF).toInt()
        val b = (color and 0xFF).toInt()
        // Max 3 light entries per packet: a BLE write is limited to 20 bytes.
        send(address, VehicleMsg.setLightsPattern(
            byteArrayOf(LightChannel.RED, LightEffect.FLASH, r.toByte(), 0, 40),
            byteArrayOf(LightChannel.GREEN, LightEffect.FLASH, g.toByte(), 0, 40),
            byteArrayOf(LightChannel.BLUE, LightEffect.FLASH, b.toByte(), 0, 40),
        ))
        send(address, VehicleMsg.setLightsPattern(
            byteArrayOf(LightChannel.TAIL, LightEffect.FLASH, 255.toByte(), 0, 40),
        ))
        scope.launch {
            delay(1200)
            val st = _cars.value[address] ?: return@launch
            lights(st.lightColor, st.headlights).forEach { send(address, it) }
        }
    }

    /** Engine color + headlights, split into two packets (BLE writes max 20 bytes). */
    private fun lights(color: Long, headlights: Boolean): List<ByteArray> {
        val r = ((color shr 16) and 0xFF).toInt()
        val g = ((color shr 8) and 0xFF).toInt()
        val b = (color and 0xFF).toInt()
        val head = if (headlights) 255 else 0
        fun steady(ch: Byte, v: Int) = byteArrayOf(ch, LightEffect.STEADY, v.toByte(), 0, 0)
        return listOf(
            VehicleMsg.setLightsPattern(steady(LightChannel.RED, r), steady(LightChannel.GREEN, g), steady(LightChannel.BLUE, b)),
            VehicleMsg.setLightsPattern(steady(LightChannel.FRONTL, head), steady(LightChannel.FRONTR, head)),
        )
    }

    @Suppress("unused")
    private fun le(size: Int) = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)

    private const val ANKI_COMPANY_ID = 61374
}
