package de.schwen.openoverdrive.fleet

import de.schwen.openoverdrive.trKey
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Upgrades a car can buy with the points it earns by levelling up. Our own system. */
enum class Upgrade(private val labelDe: String, private val textDe: String, private val perPointDe: String) {
    SPEED("Tempo", "Höhere Endgeschwindigkeit", "+3 % Tempo"),
    ACCEL("Beschleunigung", "Schneller auf Touren", "+12 % Beschleunigung"),
    ENERGY("Energie", "Waffen im Battle laden schneller", "+10 % Aufladung"),
    ARMOR("Panzerung", "Weniger Schaden im Battle", "−8 % Schaden");

    val label: String get() = trKey(labelDe)
    val text: String get() = trKey(textDe)
    val perPoint: String get() = trKey(perPointDe)
}

data class CarProfile(
    val xp: Int = 0,
    val laps: Int = 0,
    val distanceCm: Long = 0,
    val races: Int = 0,
    val wins: Int = 0,
    val podiums: Int = 0,
    val battles: Int = 0,
    val kos: Int = 0,
    val bestLapMs: Long? = null,
    val nickname: String? = null,
    val upgrades: Map<Upgrade, Int> = emptyMap(),
    val firstSeenMs: Long = 0,
) {
    val level: Int get() = CarProfiles.levelFor(xp)
    val pointsTotal: Int get() = level - 1
    val pointsSpent: Int get() = upgrades.values.sum()
    val pointsFree: Int get() = (pointsTotal - pointsSpent).coerceAtLeast(0)
    fun stage(u: Upgrade) = upgrades[u] ?: 0
}

/**
 * Per-car progression, kept by Bluetooth address so every physical car levels up on its own.
 * XP: 10 per lap, race 20/40/60/100 by place, 25 per KO, 15 per battle.
 */
object CarProfiles {
    private const val PREFS = "car_profiles"
    const val MAX_STAGE = 5
    const val MAX_LEVEL = 20
    private var ctx: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _all = MutableStateFlow<Map<String, CarProfile>>(emptyMap())
    val all: StateFlow<Map<String, CarProfile>> = _all.asStateFlow()

    /** XP needed to reach [level] (level 1 = 0 XP). Grows gently: 100, 250, 450, 700, ... */
    fun xpFor(level: Int): Int = if (level <= 1) 0 else (2..level).sumOf { 50 * it }
    fun levelFor(xp: Int): Int { var l = 1; while (l < MAX_LEVEL && xp >= xpFor(l + 1)) l++; return l }

    fun get(address: String): CarProfile = _all.value[address] ?: CarProfile()

    fun init(context: Context) {
        ctx = context.applicationContext
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _all.value = p.all.mapNotNull { (k, v) -> runCatching { k to fromJson(JSONObject(v as String)) }.getOrNull() }.toMap()
        watch()
    }

    private fun edit(address: String, f: (CarProfile) -> CarProfile) {
        if (Sim.isSim(address)) return
        val now = System.currentTimeMillis()
        _all.update { m ->
            val old = m[address] ?: CarProfile(firstSeenMs = now)
            m + (address to f(old))
        }
        val p = _all.value[address] ?: return
        ctx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString(address, toJson(p).toString())?.apply()
    }

    /** Puts a profile in place without saving it (store screenshots). */
    internal fun seed(address: String, p: CarProfile) = _all.update { it + (address to p) }

    fun buy(address: String, u: Upgrade): Boolean {
        val p = get(address)
        if (p.pointsFree <= 0 || p.stage(u) >= MAX_STAGE) return false
        edit(address) { it.copy(upgrades = it.upgrades + (u to it.stage(u) + 1)) }
        return true
    }

    fun resetUpgrades(address: String) = edit(address) { it.copy(upgrades = emptyMap()) }
    fun rename(address: String, name: String?) = edit(address) { it.copy(nickname = name?.trim()?.takeIf { n -> n.isNotEmpty() }) }

    // -------- effects used by Fleet and Battle
    fun speedFactor(address: String) = 1f + 0.03f * get(address).stage(Upgrade.SPEED)
    fun accelFactor(address: String) = 1f + 0.12f * get(address).stage(Upgrade.ACCEL)
    fun energyFactor(address: String) = 1f + 0.10f * get(address).stage(Upgrade.ENERGY)
    fun armorFactor(address: String) = 1f - 0.08f * get(address).stage(Upgrade.ARMOR)

    // -------- XP sources
    private fun watch() {
        // Laps and distance from the track tracker
        scope.launch {
            val lastLaps = HashMap<String, Int>()
            TrackTracker.progress.collect { map ->
                map.forEach { (addr, pr) ->
                    val before = lastLaps[addr]
                    lastLaps[addr] = pr.laps
                    if (before != null && pr.laps > before) {
                        val n = pr.laps - before
                        edit(addr) { p ->
                            p.copy(
                                xp = p.xp + 10 * n, laps = p.laps + n,
                                bestLapMs = listOfNotNull(p.bestLapMs, pr.bestLapMs).minOrNull(),
                            )
                        }
                    }
                }
            }
        }
        // Distance from transition updates (wheel distance per piece)
        scope.launch {
            Fleet.events.collect { e ->
                val m = e.message
                if (m is core.protocol.VehicleMessage.TransitionUpdate) {
                    val cm = maxOf(m.leftWheelDistanceCm ?: 0, m.rightWheelDistanceCm ?: 0)
                    if (cm in 1..200) edit(e.address) { it.copy(distanceCm = it.distanceCm + cm) }
                }
            }
        }
        // Races
        scope.launch {
            var lastPhase = Race.Phase.SETUP
            Race.state.collect { s ->
                if (s.phase == Race.Phase.FINISHED && lastPhase != Race.Phase.FINISHED) {
                    s.racers.forEach { r ->
                        val place = r.place ?: s.racers.size
                        val xp = when (place) { 1 -> 100; 2 -> 60; 3 -> 40; else -> 20 }
                        edit(r.address) { it.copy(xp = it.xp + xp, races = it.races + 1, wins = it.wins + if (place == 1) 1 else 0, podiums = it.podiums + if (place <= 3) 1 else 0) }
                    }
                }
                lastPhase = s.phase
            }
        }
    }

    /** Called by [Battle] when a fighter knocks out another one. */
    fun onKo(address: String) = edit(address) { it.copy(xp = it.xp + 25, kos = it.kos + 1) }

    /** Called by [Battle] when a battle ends. */
    fun onBattleEnd(addresses: Collection<String>) = addresses.forEach { a -> edit(a) { it.copy(xp = it.xp + 15, battles = it.battles + 1) } }

    private fun toJson(p: CarProfile) = JSONObject().apply {
        put("xp", p.xp); put("laps", p.laps); put("dist", p.distanceCm); put("races", p.races); put("wins", p.wins)
        put("pod", p.podiums); put("battles", p.battles); put("kos", p.kos); p.bestLapMs?.let { put("best", it) }
        p.nickname?.let { put("nick", it) }; put("first", p.firstSeenMs)
        put("up", JSONObject().also { o -> p.upgrades.forEach { (k, v) -> o.put(k.name, v) } })
    }

    private fun fromJson(o: JSONObject): CarProfile {
        val up = o.optJSONObject("up")
        val ups = Upgrade.values().mapNotNull { u -> up?.takeIf { it.has(u.name) }?.let { u to it.optInt(u.name) } }.toMap()
        return CarProfile(
            xp = o.optInt("xp"), laps = o.optInt("laps"), distanceCm = o.optLong("dist"), races = o.optInt("races"),
            wins = o.optInt("wins"), podiums = o.optInt("pod"), battles = o.optInt("battles"), kos = o.optInt("kos"),
            bestLapMs = if (o.has("best")) o.optLong("best") else null, nickname = o.optString("nick").ifEmpty { null },
            upgrades = ups, firstSeenMs = o.optLong("first"),
        )
    }
}
