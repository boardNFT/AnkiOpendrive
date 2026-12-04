package de.schwen.openoverdrive.fleet

import de.schwen.openoverdrive.tr
import android.content.Context
import core.protocol.VehicleMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class PieceKind { STRAIGHT, CURVE, START, INTERSECTION }

/** One physical track piece. [turn]: -1 left, 0 straight, +1 right (as driven during the scan). */
data class TrackPiece(val pieceId: Int, val kind: PieceKind, val turn: Int = 0)

data class Track(val pieces: List<TrackPiece>) {
    val startIndex: Int get() = pieces.indexOfFirst { it.kind == PieceKind.START }.coerceAtLeast(0)
    val size: Int get() = pieces.size
}

object PieceIds {
    private val curves = setOf(17, 18, 20, 23, 24, 27)
    private val starts = setOf(33, 34)
    private val intersections = setOf(10)
    fun kindOf(id: Int): PieceKind = when (id) {
        in starts -> PieceKind.START
        in curves -> PieceKind.CURVE
        in intersections -> PieceKind.INTERSECTION
        else -> PieceKind.STRAIGHT
    }
    fun isStart(id: Int?) = id != null && id in starts
}

/** Saves the last scanned track so it survives app restarts. */
object TrackStore {
    private const val PREFS = "track"
    private val _track = MutableStateFlow<Track?>(null)
    val track: StateFlow<Track?> = _track.asStateFlow()
    private var ctx: Context? = null

    fun init(context: Context) {
        ctx = context.applicationContext
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("pieces", null)
        _track.value = raw?.let { decode(it) }
    }

    fun save(track: Track) {
        _track.value = track
        ctx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString("pieces", encode(track))?.apply()
    }

    fun clear() {
        _track.value = null
        ctx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.remove("pieces")?.apply()
    }

    private fun encode(t: Track) = t.pieces.joinToString(";") { "${it.pieceId},${it.kind.name},${it.turn}" }
    private fun decode(s: String): Track? = runCatching {
        Track(s.split(";").filter { it.isNotBlank() }.map { e ->
            val (id, kind, turn) = e.split(",")
            TrackPiece(id.toInt(), PieceKind.valueOf(kind), turn.toInt())
        })
    }.getOrNull()?.takeIf { it.pieces.isNotEmpty() }
}

/**
 * Drives one car slowly around the track and records the sequence of pieces.
 * A new piece is detected on each transition message (0x29); its id comes
 * with the next position message (0x27). Curve direction comes from the
 * difference of left/right wheel distance reported on the transition.
 */
object TrackScanner {
    enum class Phase { IDLE, FIND_START, SCANNING, DONE, FAILED }
    data class State(val phase: Phase = Phase.IDLE, val address: String? = null, val pieces: List<TrackPiece> = emptyList(), val message: String = "")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    fun start(address: String, speed: Int = 380) {
        job?.cancel()
        _state.value = State(Phase.FIND_START, address, emptyList(), tr("Fahre zur Startlinie …", "Driving to the start line …"))
        job = scope.launch {
            val recorded = mutableListOf<TrackPiece>()
            var awaitingId = false
            var lastPieceId: Int? = null
            var startedAt = 0L
            Fleet.changeLaneTo(address, 1)
            Fleet.setSpeed(address, speed, 800)
            val timeout = launch {
                delay(120_000)
                Fleet.brake(address)
                _state.update { it.copy(phase = Phase.FAILED, message = tr("Zeitüberschreitung. Steht das Auto richtig auf der Strecke?", "Timeout. Is the car placed correctly on the track?")) }
                job?.cancel()
            }
            Fleet.events.collect { ev ->
                if (ev.address != address) return@collect
                when (val m = ev.message) {
                    is VehicleMessage.TransitionUpdate -> {
                        // Wheel distance difference tells the direction of the piece just left.
                        val l = m.leftWheelDistanceCm
                        val r = m.rightWheelDistanceCm
                        if (l != null && r != null && recorded.isNotEmpty()) {
                            val diff = l - r
                            val last = recorded.last()
                            if (last.kind == PieceKind.CURVE && abs(diff) >= 2) {
                                recorded[recorded.lastIndex] = last.copy(turn = if (diff > 0) 1 else -1)
                            }
                        }
                        awaitingId = true
                    }
                    is VehicleMessage.PositionUpdate -> {
                        val id = m.roadPieceId
                        val phase = _state.value.phase
                        if (phase == Phase.FIND_START) {
                            if (PieceIds.isStart(id) && !PieceIds.isStart(lastPieceId)) {
                                recorded.clear()
                                recorded += TrackPiece(id, PieceKind.START)
                                startedAt = ev.atMs
                                awaitingId = false
                                _state.update { it.copy(phase = Phase.SCANNING, pieces = recorded.toList(), message = tr("Strecke wird vermessen …", "Measuring the track …")) }
                            }
                        } else if (phase == Phase.SCANNING && awaitingId) {
                            awaitingId = false
                            val kind = PieceIds.kindOf(id)
                            val isNewStart = kind == PieceKind.START
                            if (isNewStart && recorded.size >= 3 && ev.atMs - startedAt > 3000) {
                                // Lap complete.
                                Fleet.brake(address)
                                timeout.cancel()
                                val track = Track(recorded.toList())
                                TrackStore.save(track)
                                _state.update { it.copy(phase = Phase.DONE, pieces = track.pieces, message = tr("Fertig: ${track.size} Teile erkannt", "Done: ${track.size} pieces found")) }
                                job?.cancel()
                                return@collect
                            }
                            // A start piece directly after a start piece is the same physical piece (two segments).
                            if (!(isNewStart && recorded.lastOrNull()?.kind == PieceKind.START)) {
                                recorded += TrackPiece(id, kind, if (kind == PieceKind.CURVE) -1 else 0)
                                _state.update { it.copy(pieces = recorded.toList(), message = tr("${recorded.size} Teile erkannt …", "${recorded.size} pieces found …")) }
                            }
                        }
                        lastPieceId = id
                    }
                    else -> {}
                }
            }
        }
    }

    fun cancel() {
        _state.value.address?.let { Fleet.brake(it) }
        job?.cancel()
        _state.value = State()
    }
}

/** Grid layout of a track for drawing. Directions: 0=east, 1=south, 2=west, 3=north. */
object TrackLayout {
    data class Cell(val x: Int, val y: Int, val entry: Int, val exit: Int, val piece: TrackPiece, val index: Int)
    data class Layout(val cells: List<Cell>, val minX: Int, val minY: Int, val maxX: Int, val maxY: Int, val closed: Boolean)

    private val dx = intArrayOf(1, 0, -1, 0)
    private val dy = intArrayOf(0, 1, 0, -1)

    fun build(track: Track): Layout {
        var x = 0
        var y = 0
        var heading = 0
        val cells = mutableListOf<Cell>()
        track.pieces.forEachIndexed { i, p ->
            val entry = heading
            val exit = when {
                p.kind == PieceKind.CURVE && p.turn > 0 -> (heading + 1) % 4
                p.kind == PieceKind.CURVE -> (heading + 3) % 4
                else -> heading
            }
            cells += Cell(x, y, entry, exit, p, i)
            heading = exit
            x += dx[heading]
            y += dy[heading]
        }
        val closed = x == 0 && y == 0 && heading == 0
        return Layout(
            cells,
            cells.minOf { it.x }, cells.minOf { it.y }, cells.maxOf { it.x }, cells.maxOf { it.y },
            closed
        )
    }
}

/**
 * Follows every car along the scanned track: piece index, laps and lap times.
 * Used by the live map and the race mode.
 */
object TrackTracker {
    data class Progress(
        val index: Int? = null,
        val laps: Int = 0,
        val lapStartMs: Long? = null,
        val lastLapMs: Long? = null,
        val bestLapMs: Long? = null,
        val lapTimes: List<Long> = emptyList(),
        val totalPieces: Long = 0,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _progress = MutableStateFlow<Map<String, Progress>>(emptyMap())
    val progress: StateFlow<Map<String, Progress>> = _progress.asStateFlow()
    private val awaiting = HashMap<String, Boolean>()
    private val lastId = HashMap<String, Int>()
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            Fleet.events.collect { ev ->
                when (val m = ev.message) {
                    is VehicleMessage.TransitionUpdate -> awaiting[ev.address] = true
                    is VehicleMessage.PositionUpdate -> onPosition(ev.address, m.roadPieceId, m.speedMmPerSec, ev.atMs)
                    else -> {}
                }
            }
        }
    }

    fun resetLaps() {
        _progress.update { map -> map.mapValues { (_, p) -> p.copy(laps = 0, lapStartMs = null, lastLapMs = null, bestLapMs = null, lapTimes = emptyList()) } }
    }

    private fun onPosition(address: String, pieceId: Int, speed: Int, now: Long) {
        val track = TrackStore.track.value
        val enteringStart = PieceIds.isStart(pieceId) && !PieceIds.isStart(lastId[address])
        lastId[address] = pieceId
        val isNewPiece = awaiting.remove(address) == true
        _progress.update { map ->
            var p = map[address] ?: Progress()
            if (isNewPiece) p = p.copy(totalPieces = p.totalPieces + 1)
            if (track != null && track.size > 0) {
                val idx = when {
                    enteringStart -> track.startIndex
                    isNewPiece && p.index != null -> (p.index!! + 1) % track.size
                    else -> p.index
                }
                p = p.copy(index = idx)
            }
            if (enteringStart && speed > 80) {
                val start = p.lapStartMs
                p = if (start == null) {
                    p.copy(lapStartMs = now)
                } else if (now - start > 2500) {
                    val lap = now - start
                    p.copy(
                        laps = p.laps + 1,
                        lapStartMs = now,
                        lastLapMs = lap,
                        bestLapMs = listOfNotNull(p.bestLapMs, lap).minOrNull(),
                        lapTimes = p.lapTimes + lap,
                    )
                } else p
            }
            map + (address to p)
        }
    }
}
