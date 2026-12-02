package de.schwen.openoverdrive.fleet

import core.protocol.MsgId
import core.protocol.VehicleMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.sign

/**
 * Demo mode: virtual cars on a virtual oval, speaking the same messages as real cars.
 * Lets you try every screen (garage, drive, scan, race, battle) without hardware.
 */
object Sim {
    private const val PREFIX = "SIM:"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Oval: start, straight, 2 left curves, 2 straights, 2 left curves (closes on itself). */
    private val pieces = listOf(33, 36, 17, 17, 36, 36, 17, 17)
    private fun lengthOf(id: Int) = when (id) { 33 -> 340.0; 17 -> 440.0; else -> 560.0 }

    private class Car(val address: String) {
        var piece = 0
        var pos = 0.0          // mm into the current piece
        var speed = 0.0        // mm/s
        var target = 0.0
        var accel = 1500.0
        var offset = 0f        // mm from center
        var targetOffset = 0f
        var leftCm = 0.0
        var rightCm = 0.0
        var sinceReport = 0L
        var reverse = false
        var restMv = 4120.0
    }

    private val cars = ConcurrentHashMap<String, Car>()
    private var loop: Job? = null

    fun isSim(address: String) = address.startsWith(PREFIX)

    /** Creates three demo cars; returns (address, modelId). */
    fun spawn(): List<Pair<String, Int>> {
        val models = listOf(9, 8, 10) // Skull, Groundshock, Thermo
        val out = models.mapIndexed { i, m ->
            val addr = "$PREFIX${m}"
            val c = cars.getOrPut(addr) { Car(addr) }
            c.piece = 0
            c.pos = 60.0 + i * 70.0
            c.offset = Lanes.offsets[i % Lanes.offsets.size]
            c.targetOffset = c.offset
            addr to m
        }
        ensureLoop()
        return out
    }

    fun remove(address: String) { cars.remove(address) }
    fun clear() { cars.clear() }

    private fun ensureLoop() {
        if (loop?.isActive == true) return
        loop = scope.launch {
            var last = System.currentTimeMillis()
            while (isActive) {
                delay(40)
                val now = System.currentTimeMillis()
                val dt = (now - last) / 1000.0
                last = now
                cars.values.forEach { step(it, dt, now) }
            }
        }
    }

    private fun step(c: Car, dt: Double, now: Long) {
        // speed towards target
        val dv = c.target - c.speed
        val maxDv = c.accel * dt
        c.speed += if (abs(dv) <= maxDv) dv else maxDv * sign(dv)
        // lane towards target
        val dOff = c.targetOffset - c.offset
        val maxOff = (450.0 * dt).toFloat()
        c.offset += if (abs(dOff) <= maxOff) dOff else maxOff * sign(dOff)

        c.restMv = (c.restMv - c.speed * dt * 0.004).coerceAtLeast(3500.0)
        val pieceId = pieces[c.piece]
        val dist = c.speed * dt
        c.pos += dist
        if (pieceId == 17) {
            // left curve: the right wheel travels further
            c.rightCm += dist / 10 * 1.15
            c.leftCm += dist / 10 * 0.85
        } else {
            c.rightCm += dist / 10
            c.leftCm += dist / 10
        }
        if (c.pos >= lengthOf(pieceId)) {
            c.pos -= lengthOf(pieceId)
            val prev = c.piece
            c.piece = (c.piece + 1) % pieces.size
            Fleet.onMessage(c.address, VehicleMessage.TransitionUpdate(
                roadPieceIdx = c.piece, roadPieceIdxPrev = prev, offsetFromCenter = c.offset,
                leftWheelDistanceCm = c.leftCm.toInt(), rightWheelDistanceCm = c.rightCm.toInt(),
            ))
            c.leftCm = 0.0
            c.rightCm = 0.0
            report(c)
            c.sinceReport = now
        } else if (now - c.sinceReport > 120 && c.speed > 1) {
            report(c)
            c.sinceReport = now
        }
    }

    private fun report(c: Car) {
        Fleet.onMessage(c.address, VehicleMessage.PositionUpdate(
            locationId = (c.pos / 20).toInt(),
            roadPieceId = pieces[c.piece],
            offsetFromCenter = c.offset,
            speedMmPerSec = c.speed.toInt(),
            parsingFlags = 0,
        ))
    }

    /** Interprets the same command bytes a real car would receive. */
    fun handle(address: String, packet: ByteArray) {
        val c = cars[address] ?: return
        if (packet.size < 2) return
        val bb = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN)
        bb.get() // size
        when (bb.get()) {
            MsgId.C2V_SET_SPEED -> if (bb.remaining() >= 4) {
                c.target = (bb.short.toInt()).toDouble().coerceAtLeast(0.0)
                c.accel = (bb.short.toInt()).toDouble().coerceAtLeast(200.0)
            }
            MsgId.C2V_CHANGE_LANE -> if (bb.remaining() >= 8) {
                bb.short; bb.short
                c.targetOffset = bb.float.coerceIn(-70f, 70f)
            }
            MsgId.C2V_TURN -> {
                // A U-turn on a one-way demo oval: just a quick stop-and-go.
                c.speed = 0.0
            }
            MsgId.C2V_BATTERY_REQ -> {
                // Voltage sags under load like a real LiPo; the "Thermo" demo car has a tired battery.
                val sag = c.speed * if (address.endsWith(":10")) 0.32 else 0.12
                val noise = (Math.random() - 0.5) * 12
                Fleet.onMessage(address, VehicleMessage.BatteryLevel((c.restMv - sag + noise).toInt()))
            }
            else -> {}
        }
    }
}
