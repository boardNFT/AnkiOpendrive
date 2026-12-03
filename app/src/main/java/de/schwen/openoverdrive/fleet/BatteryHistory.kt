package de.schwen.openoverdrive.fleet

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** One saved measurement or event for one car. */
data class BatteryRecord(
    val atMs: Long,
    /** "load" = load test, "charge" = charger test, "runtime" = runtime test, "drop" = connection lost while connected. */
    val kind: String,
    val verdict: String? = null,
    val restMv: Int? = null,
    val loadAvgMv: Int? = null,
    val loadMinMv: Int? = null,
    val recoverMv: Int? = null,
    val startMv: Int? = null,
    val endMv: Int? = null,
    val slopeMvPerMin: Int? = null,
    /** Seconds under load before the car switched off (load test) or speed at the drop (drop event). */
    val dropAfterS: Int? = null,
    val lastMv: Int? = null,
    val speedMmps: Int? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("t", atMs); put("k", kind)
        verdict?.let { put("v", it) }
        restMv?.let { put("rest", it) }; loadAvgMv?.let { put("avg", it) }; loadMinMv?.let { put("min", it) }
        recoverMv?.let { put("rec", it) }; startMv?.let { put("start", it) }; endMv?.let { put("end", it) }
        slopeMvPerMin?.let { put("slope", it) }; dropAfterS?.let { put("dropS", it) }
        lastMv?.let { put("last", it) }; speedMmps?.let { put("spd", it) }
    }

    companion object {
        private fun JSONObject.int(k: String): Int? = if (has(k)) optInt(k) else null
        fun fromJson(o: JSONObject) = BatteryRecord(
            atMs = o.optLong("t"), kind = o.optString("k"), verdict = o.optString("v").ifEmpty { null },
            restMv = o.int("rest"), loadAvgMv = o.int("avg"), loadMinMv = o.int("min"), recoverMv = o.int("rec"),
            startMv = o.int("start"), endMv = o.int("end"), slopeMvPerMin = o.int("slope"), dropAfterS = o.int("dropS"),
            lastMv = o.int("last"), speedMmps = o.int("spd"),
        )
    }
}

/** Summary over everything saved for one car. */
data class BatterySummary(
    val tests: Int,
    val loadTests: Int,
    val shutdownsInTest: Int,
    val drops: Int,
    val lastVerdict: String?,
    val lastMv: Int?,
    val avgSagMv: Int?,
    val avgShutdownAfterS: Int?,
    val overall: BatteryVerdict?,
    val lastRuntimeMin: Float?,
)

/**
 * Keeps battery tests and connection drops per car (by Bluetooth address) across
 * reconnects and app restarts, so results from several attempts add up.
 */
object BatteryHistory {
    private const val PREFS = "battery_history"
    private const val MAX_PER_CAR = 40
    private var ctx: Context? = null
    private val _all = MutableStateFlow<Map<String, List<BatteryRecord>>>(emptyMap())
    val all: StateFlow<Map<String, List<BatteryRecord>>> = _all.asStateFlow()

    fun init(context: Context) {
        ctx = context.applicationContext
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _all.value = p.all.mapNotNull { (k, v) ->
            val arr = runCatching { JSONArray(v as String) }.getOrNull() ?: return@mapNotNull null
            k to (0 until arr.length()).mapNotNull { i -> runCatching { BatteryRecord.fromJson(arr.getJSONObject(i)) }.getOrNull() }
        }.toMap()
    }

    fun add(address: String, r: BatteryRecord) {
        if (Sim.isSim(address) && r.kind == "drop") return
        val list = ((_all.value[address] ?: emptyList()) + r).takeLast(MAX_PER_CAR)
        _all.value = _all.value + (address to list)
        save(address, list)
    }

    fun clear(address: String) {
        _all.value = _all.value - address
        ctx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.remove(address)?.apply()
    }

    private fun save(address: String, list: List<BatteryRecord>) {
        val arr = JSONArray().also { a -> list.forEach { a.put(it.toJson()) } }
        ctx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString(address, arr.toString())?.apply()
    }

    fun summary(list: List<BatteryRecord>?): BatterySummary? {
        if (list.isNullOrEmpty()) return null
        val load = list.filter { it.kind == "load" }
        val shut = load.filter { it.verdict == BatteryVerdict.SHUTDOWN.name }
        val sags = load.mapNotNull { r -> if (r.restMv != null && r.loadAvgMv != null) r.restMv - r.loadAvgMv else null }
        val tests = list.filter { it.kind != "drop" }
        val lastMv = list.lastOrNull { (it.endMv ?: it.recoverMv ?: it.lastMv ?: it.restMv) != null }
            ?.let { it.endMv ?: it.recoverMv ?: it.lastMv ?: it.restMv }
        // Overall: shutting off under load at least twice, or in most load tests, means worn out.
        val lastRun = list.lastOrNull { it.kind == "runtime" }?.verdict?.let { runCatching { BatteryVerdict.valueOf(it) }.getOrNull() }
        val overall = lastRun?.takeIf { it != BatteryVerdict.NOT_MOVING } ?: when {
            shut.size >= 2 || (load.isNotEmpty() && shut.size * 2 > load.size) -> BatteryVerdict.SHUTDOWN
            load.any { it.verdict == BatteryVerdict.WORN.name } -> BatteryVerdict.WORN
            load.any { it.verdict == BatteryVerdict.WEAK.name } -> BatteryVerdict.WEAK
            load.lastOrNull()?.verdict == BatteryVerdict.GOOD.name -> BatteryVerdict.GOOD
            else -> null
        }
        return BatterySummary(
            tests = tests.size,
            loadTests = load.size,
            shutdownsInTest = shut.size,
            drops = list.count { it.kind == "drop" },
            lastVerdict = tests.lastOrNull()?.verdict,
            lastMv = lastMv,
            avgSagMv = sags.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            avgShutdownAfterS = shut.mapNotNull { it.dropAfterS }.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            overall = overall,
            lastRuntimeMin = list.lastOrNull { it.kind == "runtime" }?.dropAfterS?.let { it / 60f },
        )
    }
}
