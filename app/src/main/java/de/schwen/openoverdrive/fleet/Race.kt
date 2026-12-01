package de.schwen.openoverdrive.fleet

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

/** Driver personalities for computer-controlled cars. */
enum class BotLevel(val label: String, val baseSpeed: Int, val curveFactor: Float, val laneChangeEveryMs: LongRange, val aggression: Float) {
    ROOKIE("Rookie", 480, 0.85f, 6000L..11000L, 0.2f),
    PRO("Profi", 720, 0.88f, 4000L..8000L, 0.5f),
    ACE("Ass", 950, 0.92f, 2500L..6000L, 0.8f),
    LEGEND("Legende", 1150, 0.95f, 1800L..4000L, 1.0f),
}

data class Racer(
    val address: String,
    val bot: BotLevel? = null,
    val finishedAtMs: Long? = null,
    val place: Int? = null,
)

/**
 * Lap race for any mix of human and computer cars.
 * Lap counting uses the start/finish piece, so it works even without a scanned track.
 */
object Race {
    enum class Phase { SETUP, COUNTDOWN, RUNNING, FINISHED }

    data class State(
        val phase: Phase = Phase.SETUP,
        val racers: List<Racer> = emptyList(),
        val laps: Int = 3,
        val countdown: Int = 0,
        val goMs: Long? = null,
        val nowMs: Long = 0L,
    ) {
        val humans: List<Racer> get() = racers.filter { it.bot == null }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var raceJob: Job? = null
    private val botJobs = mutableListOf<Job>()
    private val baseLapCount = HashMap<String, Int>()

    fun configure(racers: List<Racer>, laps: Int) {
        if (_state.value.phase == Phase.RUNNING || _state.value.phase == Phase.COUNTDOWN) return
        _state.value = State(Phase.SETUP, racers, laps)
    }

    /** Completed laps of a car in the current race. */
    fun lapsOf(address: String): Int {
        val total = TrackTracker.progress.value[address]?.laps ?: 0
        return (total - (baseLapCount[address] ?: 0)).coerceAtLeast(0)
    }

    fun start() {
        val s = _state.value
        if (s.racers.isEmpty()) return
        raceJob?.cancel()
        botJobs.forEach { it.cancel() }
        botJobs.clear()
        raceJob = scope.launch {
            // Everyone stops, lights go red.
            s.racers.forEach { Fleet.setSpeed(it.address, 0, 4000); Fleet.setLights(it.address, 0xFFFF0000, true) }
            TrackTracker.resetLaps()
            baseLapCount.clear()
            _state.update { it.copy(phase = Phase.COUNTDOWN, countdown = 3, racers = it.racers.map { r -> r.copy(finishedAtMs = null, place = null) }) }
            for (n in 3 downTo 1) {
                _state.update { it.copy(countdown = n) }
                val color = if (n == 1) 0xFFFBBF24 else 0xFFFF0000
                s.racers.forEach { Fleet.setLights(it.address, color, true) }
                delay(1000)
            }
            val go = System.currentTimeMillis()
            _state.update { it.copy(phase = Phase.RUNNING, countdown = 0, goMs = go, nowMs = go) }
            s.racers.forEach { r ->
                Fleet.setLights(r.address, 0xFF34D399, true)
                r.bot?.let { level -> botJobs += launchBot(r.address, level) }
            }
            // Referee loop
            while (isActive) {
                delay(100)
                val now = System.currentTimeMillis()
                val cur = _state.value
                var places = cur.racers.count { it.finishedAtMs != null }
                val updated = cur.racers.map { r ->
                    if (r.finishedAtMs == null && lapsOf(r.address) >= cur.laps) {
                        places += 1
                        Fleet.brake(r.address)
                        Fleet.flash(r.address, if (places == 1) 0xFFFBBF24 else 0xFF22D3EE)
                        r.copy(finishedAtMs = now, place = places)
                    } else r
                }
                _state.update { it.copy(racers = updated, nowMs = now) }
                val allHumansDone = updated.filter { it.bot == null }.all { it.finishedAtMs != null }
                val allDone = updated.all { it.finishedAtMs != null }
                if (allDone || (allHumansDone && updated.any { it.bot == null } && now - (updated.mapNotNull { it.finishedAtMs }.maxOrNull() ?: now) > 4000)) {
                    finish()
                    break
                }
            }
        }
    }

    private fun finish() {
        botJobs.forEach { it.cancel() }
        botJobs.clear()
        val cur = _state.value
        cur.racers.forEach { Fleet.brake(it.address) }
        // Unfinished cars are ranked by laps, then by pieces driven.
        val finished = cur.racers.filter { it.place != null }.sortedBy { it.place }
        val rest = cur.racers.filter { it.place == null }
            .sortedWith(compareByDescending<Racer> { lapsOf(it.address) }.thenByDescending { TrackTracker.progress.value[it.address]?.totalPieces ?: 0 })
        val ranked = finished + rest.mapIndexed { i, r -> r.copy(place = finished.size + i + 1) }
        _state.update { it.copy(phase = Phase.FINISHED, racers = ranked) }
    }

    fun abort() {
        raceJob?.cancel()
        botJobs.forEach { it.cancel() }
        botJobs.clear()
        _state.value.racers.forEach { Fleet.brake(it.address) }
        _state.update { it.copy(phase = Phase.SETUP, countdown = 0, goMs = null) }
    }

    fun reset() {
        abort()
        _state.update { State(racers = it.racers.map { r -> r.copy(finishedAtMs = null, place = null) }, laps = it.laps) }
    }

    /** Computer driver: varies speed, slows in curves, changes lanes, rubber-bands to keep races close. */
    private fun launchBot(address: String, level: BotLevel): Job = scope.launch {
        val rnd = Random(address.hashCode())
        var nextLaneChange = System.currentTimeMillis() + rnd.nextLong(level.laneChangeEveryMs.first, level.laneChangeEveryMs.last)
        var t = 0.0
        while (isActive) {
            val car = Fleet.cars.value[address] ?: break
            val inCurve = car.pieceId?.let { PieceIds.kindOf(it) == PieceKind.CURVE } ?: false
            var speed = level.baseSpeed * (1.0 + 0.08 * sin(t)).toFloat()
            if (inCurve) speed *= level.curveFactor
            // Rubber band: compare against the best human.
            val humans = _state.value.humans
            if (humans.isNotEmpty()) {
                val myProgress = TrackTracker.progress.value[address]?.totalPieces ?: 0
                val best = humans.maxOf { TrackTracker.progress.value[it.address]?.totalPieces ?: 0 }
                val lead = myProgress - best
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

fun formatMs(ms: Long?): String {
    if (ms == null) return "–"
    val m = ms / 60000
    val s = (ms % 60000) / 1000
    val h = (ms % 1000) / 10
    return if (m > 0) "%d:%02d.%02d".format(m, s, h) else "%d.%02d".format(s, h)
}
