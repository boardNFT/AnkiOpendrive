package de.schwen.openoverdrive.fleet

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

/**
 * Computer driver shared by race and battle.
 * [leadProvider] returns how many pieces this bot is ahead of the best human (negative = behind),
 * or null if there is no human to compare with. Used for rubber-banding.
 */
object BotDriver {
    fun launch(scope: CoroutineScope, address: String, level: BotLevel, leadProvider: () -> Long?): Job = scope.launch {
        val rnd = Random(address.hashCode() xor System.currentTimeMillis().toInt())
        var nextLaneChange = System.currentTimeMillis() + rnd.nextLong(level.laneChangeEveryMs.first, level.laneChangeEveryMs.last)
        var t = rnd.nextDouble(0.0, 6.0)
        while (isActive) {
            val car = Fleet.cars.value[address] ?: break
            val inCurve = car.pieceId?.let { PieceIds.kindOf(it) == PieceKind.CURVE } ?: false
            var speed = level.baseSpeed * (1.0 + 0.08 * sin(t)).toFloat()
            if (inCurve) speed *= level.curveFactor
            leadProvider()?.let { lead ->
                if (lead > 6) speed *= 0.82f
                if (lead < -6) speed *= 1.0f + 0.15f * level.aggression
            }
            Fleet.setSpeed(address, speed.toInt().coerceIn(300, 1400), 1200)
            val now = System.currentTimeMillis()
            if (now >= nextLaneChange) {
                val lane = car.laneIndex ?: 1
                val dir = if (lane <= 0) 1 else if (lane >= Lanes.offsets.size - 1) -1 else if (rnd.nextBoolean()) 1 else -1
                Fleet.shiftLane(address, dir)
                nextLaneChange = now + rnd.nextLong(level.laneChangeEveryMs.first, level.laneChangeEveryMs.last)
            }
            t += 0.35
            delay(450)
        }
    }
}
