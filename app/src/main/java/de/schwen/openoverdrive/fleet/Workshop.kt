package de.schwen.openoverdrive.fleet

import de.schwen.openoverdrive.trKey
import de.schwen.openoverdrive.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Verdict of the battery load test. */
enum class BatteryVerdict(private val labelDe: String, private val textDe: String) {
    GOOD("Akku in Ordnung", "Die Spannung bleibt unter Last stabil."),
    WEAK("Akku schwächelt", "Die Spannung sackt unter Last spürbar ab. Das Auto fährt noch, hält aber nicht lange durch."),
    WORN("Akku verschlissen", "Die Spannung bricht unter Last stark ein. Meist hilft nur ein neuer Akku."),
    SHUTDOWN("Schaltet unter Last ab", "Das Auto hat sich während der Fahrt abgeschaltet. Das passiert, wenn ein verschlissener Akku unter Last zusammenbricht. Meist hilft nur ein neuer Akku."),
    EMPTY("Akku fast leer", "Schon im Stand ist die Spannung niedrig. Erst voll laden, dann erneut testen."),
    NOT_MOVING("Auto fährt nicht", "Das Auto hat sich nicht bewegt. Steht es noch auf dem Ladegerät oder nicht richtig auf der Strecke?"),
    NO_DATA("Keine Messwerte", "Das Auto hat keine Spannung gemeldet. Verbindung prüfen und erneut testen.");

    val label: String get() = trKey(labelDe)
    val text: String get() = trKey(textDe)
}

/** Verdict of the charger test. */
enum class ChargeVerdict(private val labelDe: String, private val textDe: String) {
    FULL("Voll geladen", "Das Auto steht auf dem Lader und der Akku ist voll."),
    CHARGING("Lädt", "Die Spannung steigt, der Akku nimmt Strom an."),
    NOT_CHARGING("Lädt nicht", "Das Auto steht auf dem Lader, aber die Spannung steigt nicht. Kontakte reinigen. Bleibt es so, nimmt der Akku keine Ladung mehr an."),
    NO_CONTACT("Kein Ladekontakt", "Das Auto meldet nicht, dass es auf dem Lader steht. Richtig aufsetzen und Kontakte reinigen."),
    NO_DATA("Keine Messwerte", "Das Auto hat keine Spannung gemeldet.");

    val label: String get() = trKey(labelDe)
    val text: String get() = trKey(textDe)
}

data class BatteryTest(
    val address: String,
    val phase: Phase = Phase.REST,
    val progress: Float = 0f,
    val restMv: Int? = null,
    val loadAvgMv: Int? = null,
    val loadMinMv: Int? = null,
    val recoverMv: Int? = null,
    val lastMv: Int? = null,
    val shutdownAfterS: Int? = null,
    val verdict: BatteryVerdict? = null,
) {
    enum class Phase(private val labelDe: String) {
        REST("Messung im Stand"), LOAD("Fahrt unter Last"), RECOVER("Erholung"), DONE("Fertig");
        val label: String get() = trKey(labelDe)
    }
    val sagMv: Int? get() = if (restMv != null && loadAvgMv != null) restMv - loadAvgMv else null
}

/** Runtime test: drive until the battery is down, measure how long it lasts. */
data class RuntimeTest(
    val address: String,
    val done: Boolean = false,
    val elapsedS: Int = 0,
    val startMv: Int? = null,
    val lastMv: Int? = null,
    val endReason: String? = null,
    val verdict: BatteryVerdict? = null,
)

data class ChargeTest(
    val address: String,
    val done: Boolean = false,
    val progress: Float = 0f,
    val startMv: Int? = null,
    val endMv: Int? = null,
    val slopeMvPerMin: Int? = null,
    val onCharger: Boolean? = null,
    val verdict: ChargeVerdict? = null,
)

/**
 * Workshop: battery monitoring, a load test (off the charger, on the track)
 * and a charger test (on the charger) for one car. All results go to [BatteryHistory].
 * Thresholds are rules of thumb for a single-cell LiPo (4.2 V full, about 3.5 V empty).
 */
object Workshop {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pollJob: Job? = null
    private var testJob: Job? = null
    private val _test = MutableStateFlow<BatteryTest?>(null)
    val test: StateFlow<BatteryTest?> = _test.asStateFlow()
    private val _charge = MutableStateFlow<ChargeTest?>(null)
    val charge: StateFlow<ChargeTest?> = _charge.asStateFlow()

    const val TEST_SPEED = 600
    private const val REST_S = 5
    private const val LOAD_S = 20
    private const val RECOVER_S = 6
    const val CHARGE_S = 60
    const val RUNTIME_SPEED = 500
    private const val RUNTIME_MAX_S = 30 * 60
    private const val RUNTIME_STOP_MV = 3550
    private val _runtime = MutableStateFlow<RuntimeTest?>(null)
    val runtime: StateFlow<RuntimeTest?> = _runtime.asStateFlow()

    /**
     * Drives at moderate speed until the voltage under load falls below 3.55 V,
     * the car switches off, or 30 minutes pass. Rough guide: a healthy car lasts
     * 15+ minutes, a weak one under 8.
     */
    fun startRuntimeTest(address: String) {
        val c = car(address) ?: return
        if (loadTestBlocker(c) != null) return
        testJob?.cancel()
        _test.value = null; _charge.value = null
        testJob = scope.launch {
            val t0 = System.currentTimeMillis()
            Fleet.requestBattery(address); delay(800)
            var st = RuntimeTest(address, startMv = car(address)?.batteryMv)
            _runtime.value = st
            Fleet.setSpeed(address, RUNTIME_SPEED, 800)
            var moved = false
            var reason = ""
            while (true) {
                delay(2000)
                val now = System.currentTimeMillis()
                val el = ((now - t0) / 1000).toInt()
                val cs = car(address)
                if (cs?.isReady != true) { reason = tr("Auto hat abgeschaltet", "Car switched off"); break }
                if (cs.speedMmps > 100) moved = true
                if (!moved && el > 6) { Fleet.brake(address); _runtime.value = st.copy(done = true, elapsedS = el, endReason = tr("Auto fährt nicht", "Car doesn't move"), verdict = BatteryVerdict.NOT_MOVING); return@launch }
                Fleet.requestBattery(address)
                // keep it going, some cars stop after a lane glitch
                if (el % 20 == 0) Fleet.setSpeed(address, RUNTIME_SPEED, 800)
                val recent = cs.batteryLog.filter { it.first >= now - 10_000 }.map { it.second }
                st = st.copy(elapsedS = el, lastMv = cs.batteryMv)
                _runtime.value = st
                if (recent.size >= 3 && el > 30 && recent.average() < RUNTIME_STOP_MV) { reason = tr("Akku leer gefahren", "Battery run down"); break }
                if (el >= RUNTIME_MAX_S) { reason = tr("30 Minuten erreicht", "30 minutes reached"); break }
            }
            Fleet.brake(address)
            val min = st.elapsedS / 60f
            val v = when {
                st.elapsedS >= RUNTIME_MAX_S || min >= 15 -> BatteryVerdict.GOOD
                min >= 8 -> BatteryVerdict.WEAK
                reason == tr("Auto hat abgeschaltet", "Car switched off") && min < 3 -> BatteryVerdict.SHUTDOWN
                else -> BatteryVerdict.WORN
            }
            st = st.copy(done = true, endReason = reason, verdict = v)
            _runtime.value = st
            BatteryHistory.add(address, BatteryRecord(
                atMs = System.currentTimeMillis(), kind = "runtime", verdict = v.name,
                startMv = st.startMv, endMv = st.lastMv, dropAfterS = st.elapsedS,
            ))
            Sfx.play(if (v == BatteryVerdict.GOOD) "record" else "hit")
        }
    }

    /** Polls the battery of [address] every 2 s while the workshop is open. */
    fun watch(address: String?) {
        pollJob?.cancel()
        if (address == null) return
        pollJob = scope.launch {
            while (isActive) {
                if (Fleet.cars.value[address]?.isReady == true) Fleet.requestBattery(address)
                delay(2000)
            }
        }
    }

    fun stopWatching() { pollJob?.cancel(); pollJob = null }

    private fun car(address: String) = Fleet.cars.value[address]
    private fun samplesSince(address: String, t: Long) = car(address)?.batteryLog?.filter { it.first >= t }?.map { it.second } ?: emptyList()

    /** Why the load test can't start right now, or null if it can. */
    fun loadTestBlocker(c: CarState): String? = when {
        !c.isReady -> tr("Das Auto ist nicht verbunden.", "The car is not connected.")
        c.onCharger == true -> tr("Das Auto steht auf dem Ladegerät. Nimm es herunter und stell es auf die Strecke. Auf dem Lader misst man nur die Ladespannung.", "The car is on the charger. Take it off and put it on the track. On the charger you only see the charging voltage.")
        else -> null
    }

    fun startTest(address: String) {
        val c = car(address) ?: return
        if (loadTestBlocker(c) != null) return
        testJob?.cancel()
        _charge.value = null; _runtime.value = null
        testJob = scope.launch {
            var st = BatteryTest(address)
            _test.value = st
            Fleet.brake(address)
            // 1) Rest
            val t0 = System.currentTimeMillis()
            for (i in 1..REST_S * 2) {
                if (car(address)?.isReady != true) { finishLoad(st.copy(lastMv = car(address)?.batteryMv), shutdownAfter = 0); return@launch }
                Fleet.requestBattery(address); delay(500); _test.value = st.copy(progress = i / (REST_S * 2f))
            }
            if (car(address)?.onCharger == true) { finishLoad(st, verdict = BatteryVerdict.NOT_MOVING); return@launch }
            val rest = samplesSince(address, t0).takeIf { it.isNotEmpty() }?.average()?.toInt()
            st = st.copy(restMv = rest, phase = BatteryTest.Phase.LOAD, progress = 0f)
            _test.value = st
            // 2) Load: watch for the car switching off and for not moving at all.
            Fleet.setSpeed(address, TEST_SPEED, 1000)
            val loadStart = System.currentTimeMillis()
            var moved = false
            val measureFrom = loadStart + 1500 // let it get up to speed before measuring
            for (i in 1..(LOAD_S * 2 + 3)) {
                delay(500)
                val now = System.currentTimeMillis()
                val cs = car(address)
                if (cs?.isReady != true) {
                    val load = samplesSince(address, measureFrom)
                    finishLoad(
                        st.copy(loadAvgMv = load.takeIf { it.isNotEmpty() }?.average()?.toInt(), loadMinMv = load.minOrNull(), lastMv = cs?.batteryMv),
                        shutdownAfter = ((now - loadStart) / 1000).toInt(),
                    )
                    return@launch
                }
                if (cs.speedMmps > 100) moved = true
                if (!moved && now - loadStart > 4000) {
                    Fleet.brake(address)
                    finishLoad(st, verdict = BatteryVerdict.NOT_MOVING)
                    return@launch
                }
                Fleet.requestBattery(address)
                _test.value = st.copy(progress = (i / (LOAD_S * 2f + 3)).coerceAtMost(1f), lastMv = cs.batteryMv)
            }
            val load = samplesSince(address, measureFrom)
            Fleet.brake(address)
            st = st.copy(loadAvgMv = load.takeIf { it.isNotEmpty() }?.average()?.toInt(), loadMinMv = load.minOrNull(), phase = BatteryTest.Phase.RECOVER, progress = 0f)
            _test.value = st
            // 3) Recover
            val t2 = System.currentTimeMillis() + 2000
            for (i in 1..RECOVER_S * 2) {
                if (car(address)?.isReady != true) break
                Fleet.requestBattery(address); delay(500); _test.value = st.copy(progress = i / (RECOVER_S * 2f))
            }
            val rec = samplesSince(address, t2).takeIf { it.isNotEmpty() }?.average()?.toInt()
            finishLoad(st.copy(recoverMv = rec))
        }
    }

    private fun finishLoad(st: BatteryTest, shutdownAfter: Int? = null, verdict: BatteryVerdict? = null) {
        val v = verdict ?: if (shutdownAfter != null) BatteryVerdict.SHUTDOWN else judge(st)
        val done = st.copy(phase = BatteryTest.Phase.DONE, progress = 1f, shutdownAfterS = shutdownAfter, verdict = v)
        _test.value = done
        if (v != BatteryVerdict.NOT_MOVING) {
            BatteryHistory.add(st.address, BatteryRecord(
                atMs = System.currentTimeMillis(), kind = "load", verdict = v.name,
                restMv = done.restMv, loadAvgMv = done.loadAvgMv, loadMinMv = done.loadMinMv, recoverMv = done.recoverMv,
                dropAfterS = shutdownAfter, lastMv = done.lastMv,
            ))
        }
        Sfx.play(if (v == BatteryVerdict.GOOD) "record" else "hit")
    }

    fun startChargeTest(address: String) {
        if (car(address)?.isReady != true) return
        testJob?.cancel()
        _test.value = null; _runtime.value = null
        testJob = scope.launch {
            Fleet.brake(address)
            var st = ChargeTest(address)
            _charge.value = st
            val t0 = System.currentTimeMillis()
            for (i in 1..CHARGE_S / 2) {
                if (car(address)?.isReady != true) break
                Fleet.requestBattery(address)
                delay(2000)
                st = st.copy(progress = i / (CHARGE_S / 2f), onCharger = car(address)?.onCharger ?: st.onCharger)
                _charge.value = st
            }
            val log = car(address)?.batteryLog?.filter { it.first >= t0 } ?: emptyList()
            val slope = slopePerMin(log)
            val startMv = log.take(3).map { it.second }.takeIf { it.isNotEmpty() }?.average()?.toInt()
            val endMv = log.takeLast(3).map { it.second }.takeIf { it.isNotEmpty() }?.average()?.toInt()
            val onCharger = car(address)?.onCharger
            val v = when {
                log.size < 5 || endMv == null -> ChargeVerdict.NO_DATA
                onCharger == false -> ChargeVerdict.NO_CONTACT
                endMv >= 4150 || car(address)?.advFullBattery == true -> ChargeVerdict.FULL
                (slope ?: 0) >= 3 -> ChargeVerdict.CHARGING
                else -> ChargeVerdict.NOT_CHARGING
            }
            st = st.copy(done = true, progress = 1f, startMv = startMv, endMv = endMv, slopeMvPerMin = slope, onCharger = onCharger, verdict = v)
            _charge.value = st
            if (v != ChargeVerdict.NO_DATA) {
                BatteryHistory.add(address, BatteryRecord(
                    atMs = System.currentTimeMillis(), kind = "charge", verdict = v.name,
                    startMv = startMv, endMv = endMv, slopeMvPerMin = slope,
                ))
            }
            Sfx.play(if (v == ChargeVerdict.CHARGING || v == ChargeVerdict.FULL) "record" else "hit")
        }
    }

    /** Linear regression slope of the samples in mV per minute. */
    private fun slopePerMin(log: List<Pair<Long, Int>>): Int? {
        if (log.size < 3) return null
        val t0 = log.first().first
        val xs = log.map { (it.first - t0) / 60000.0 }
        val ys = log.map { it.second.toDouble() }
        val mx = xs.average(); val my = ys.average()
        val den = xs.sumOf { (it - mx) * (it - mx) }
        if (den == 0.0) return null
        return (xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / den).toInt()
    }

    fun cancelTest() {
        testJob?.cancel()
        _runtime.value?.let { if (!it.done) Fleet.brake(it.address) }
        _runtime.value = null
        _test.value?.let { if (it.phase != BatteryTest.Phase.DONE) Fleet.brake(it.address) }
        _test.value = null
        _charge.value = null
    }

    /** Called by [Fleet] when a connected car drops unexpectedly (outside a running test). */
    internal fun onDrop(c: CarState) {
        val running = _test.value?.takeIf { it.address == c.address && it.phase != BatteryTest.Phase.DONE }
            ?: _runtime.value?.takeIf { it.address == c.address && !it.done }
        if (running != null) return // the load test records this itself
        BatteryHistory.add(c.address, BatteryRecord(
            atMs = System.currentTimeMillis(), kind = "drop", lastMv = c.batteryMv,
            speedMmps = c.speedMmps, verdict = if (c.onCharger == true) "ON_CHARGER" else null,
        ))
    }

    fun judge(t: BatteryTest): BatteryVerdict {
        val rest = t.restMv ?: return BatteryVerdict.NO_DATA
        val avg = t.loadAvgMv ?: return BatteryVerdict.NO_DATA
        val min = t.loadMinMv ?: avg
        val sag = rest - avg
        return when {
            rest < 3600 -> BatteryVerdict.EMPTY
            sag >= 300 || min < 3400 -> BatteryVerdict.WORN
            sag >= 160 || min < 3550 -> BatteryVerdict.WEAK
            else -> BatteryVerdict.GOOD
        }
    }

    /** Plain-language hints for a car, based on what we know about it. */
    fun hints(car: CarState): List<String> {
        val out = mutableListOf<String>()
        if (car.advLowBattery == true || car.lowBattery) out += tr("Das Auto meldet selbst: Akku schwach.", "The car itself reports: battery low.")
        if (car.onCharger == true || (!car.isReady && car.advOnCharger == true)) out += tr("Das Auto steht auf dem Ladegerät. Die angezeigte Spannung ist dann die Ladespannung und sagt wenig über den Akku.", "The car is on the charger. The voltage shown is then the charging voltage and says little about the battery.")
        if (car.advFullBattery == true) out += tr("Das Auto meldet: Akku voll.", "The car reports: battery full.")
        car.batteryMv?.let { mv ->
            if (mv < 3600 && car.onCharger != true) out += tr("Spannung ${"%.2f".format(mv / 1000f)} V ist sehr niedrig. Laden!", "Voltage ${"%.2f".format(mv / 1000f)} V is very low. Charge it!")
        }
        if (car.connectFailures > 0 && !car.isReady) {
            out += tr("Verbindung ${car.connectFailures}× fehlgeschlagen", "Connection failed ${car.connectFailures}×") + (car.lastError?.let { ": $it." } ?: ".")
            if ((car.rssi ?: 0) < -85) out += tr("Signal ist schwach (${car.rssi} dBm). Handy näher ans Auto halten.", "Signal is weak (${car.rssi} dBm). Hold the phone closer to the car.")
            out += tr("Tipp: Auto kurz aufs Ladegerät stellen und wieder herunternehmen. Das weckt es auf und startet es neu.", "Tip: put the car on the charger briefly and take it off again. That wakes it up and restarts it.")
        }
        if (car.drops >= 2) out += tr("Die Verbindung ist ${car.drops}× abgerissen. Häufige Ursache: schwacher Akku, der unter Last einbricht. Belastungstest machen.", "The connection dropped ${car.drops}×. Common cause: a weak battery that collapses under load. Run a load test.")
        return out
    }
}
