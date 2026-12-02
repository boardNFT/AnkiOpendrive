package de.schwen.openoverdrive.fleet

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
enum class BatteryVerdict(val label: String, val text: String) {
    GOOD("Akku in Ordnung", "Die Spannung bleibt unter Last stabil."),
    WEAK("Akku schwächelt", "Die Spannung sackt unter Last spürbar ab. Das Auto fährt noch, hält aber nicht lange durch."),
    WORN("Akku verschlissen", "Die Spannung bricht unter Last stark ein. Meist hilft nur ein neuer Akku."),
    EMPTY("Akku fast leer", "Schon im Stand ist die Spannung niedrig. Erst voll laden, dann erneut testen."),
    NO_DATA("Keine Messwerte", "Das Auto hat keine Spannung gemeldet. Verbindung prüfen und erneut testen."),
}

data class BatteryTest(
    val address: String,
    val phase: Phase = Phase.REST,
    val progress: Float = 0f,
    val restMv: Int? = null,
    val loadAvgMv: Int? = null,
    val loadMinMv: Int? = null,
    val recoverMv: Int? = null,
    val verdict: BatteryVerdict? = null,
) {
    enum class Phase(val label: String) { REST("Messung im Stand"), LOAD("Fahrt unter Last"), RECOVER("Erholung"), DONE("Fertig") }
    val sagMv: Int? get() = if (restMv != null && loadAvgMv != null) restMv - loadAvgMv else null
}

/**
 * Workshop: battery monitoring and a short load test for one car.
 * Thresholds are rules of thumb for a single-cell LiPo (4.2 V full, about 3.5 V empty).
 */
object Workshop {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pollJob: Job? = null
    private var testJob: Job? = null
    private val _test = MutableStateFlow<BatteryTest?>(null)
    val test: StateFlow<BatteryTest?> = _test.asStateFlow()

    const val TEST_SPEED = 600
    private const val REST_S = 5
    private const val LOAD_S = 20
    private const val RECOVER_S = 6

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

    fun startTest(address: String) {
        testJob?.cancel()
        testJob = scope.launch {
            fun samplesSince(t: Long) = Fleet.cars.value[address]?.batteryLog?.filter { it.first >= t }?.map { it.second } ?: emptyList()
            var st = BatteryTest(address)
            _test.value = st
            Fleet.brake(address)
            // 1) Rest
            val t0 = System.currentTimeMillis()
            for (i in 1..REST_S * 2) { Fleet.requestBattery(address); delay(500); _test.value = st.copy(progress = i / (REST_S * 2f)) }
            val rest = samplesSince(t0).takeIf { it.isNotEmpty() }?.average()?.toInt()
            st = st.copy(restMv = rest, phase = BatteryTest.Phase.LOAD, progress = 0f)
            _test.value = st
            // 2) Load
            Fleet.setSpeed(address, TEST_SPEED, 1000)
            delay(1500) // let it get up to speed before measuring
            val t1 = System.currentTimeMillis()
            for (i in 1..LOAD_S * 2) { Fleet.requestBattery(address); delay(500); _test.value = st.copy(progress = i / (LOAD_S * 2f)) }
            val load = samplesSince(t1)
            Fleet.brake(address)
            st = st.copy(
                loadAvgMv = load.takeIf { it.isNotEmpty() }?.average()?.toInt(),
                loadMinMv = load.minOrNull(),
                phase = BatteryTest.Phase.RECOVER, progress = 0f,
            )
            _test.value = st
            // 3) Recover
            val t2 = System.currentTimeMillis() + 2000
            for (i in 1..RECOVER_S * 2) { Fleet.requestBattery(address); delay(500); _test.value = st.copy(progress = i / (RECOVER_S * 2f)) }
            val rec = samplesSince(t2).takeIf { it.isNotEmpty() }?.average()?.toInt()
            st = st.copy(recoverMv = rec, phase = BatteryTest.Phase.DONE, progress = 1f)
            st = st.copy(verdict = judge(st))
            _test.value = st
            Sfx.play(if (st.verdict == BatteryVerdict.GOOD) "record" else "hit")
        }
    }

    fun cancelTest() {
        testJob?.cancel()
        _test.value?.let { Fleet.brake(it.address) }
        _test.value = null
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
        if (car.advLowBattery == true || car.lowBattery) out += "Das Auto meldet selbst: Akku schwach."
        if (car.advOnCharger == true || car.onCharger == true) out += "Das Auto meldet: steht auf dem Ladegerät. Auf dem Ladegerät schlafen Autos oft und verbinden sich schlecht."
        if (car.advFullBattery == true) out += "Das Auto meldet: Akku voll."
        car.batteryMv?.let { mv ->
            if (mv < 3600) out += "Spannung ${"%.2f".format(mv / 1000f)} V ist sehr niedrig. Laden!"
        }
        if (car.connectFailures > 0 && !car.isReady) {
            out += "Verbindung ${car.connectFailures}× fehlgeschlagen" + (car.lastError?.let { ": $it." } ?: ".")
            if ((car.rssi ?: 0) < -85) out += "Signal ist schwach (${car.rssi} dBm). Handy näher ans Auto halten."
            out += "Tipp: Auto kurz aufs Ladegerät stellen und wieder herunternehmen. Das weckt es auf und startet es neu."
        }
        if (car.drops >= 2) out += "Die Verbindung ist ${car.drops}× abgerissen. Häufige Ursache: schwacher Akku, der unter Last einbricht. Belastungstest machen."
        return out
    }
}
