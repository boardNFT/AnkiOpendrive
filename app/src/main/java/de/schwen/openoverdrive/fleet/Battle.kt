package de.schwen.openoverdrive.fleet

import de.schwen.openoverdrive.trKey
import de.schwen.openoverdrive.tr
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
import kotlin.math.abs
import kotlin.random.Random

/** Our own weapon set (not the original game's). Energy regenerates over time. */
enum class Weapon(private val labelDe: String, val cost: Int, val cooldownMs: Long, private val descriptionDe: String) {
    PULSE("Pulse", 14, 900, "Schuss nach vorn, 10–16 Schaden"),
    RAIL("Railgun", 40, 4000, "Langsam laden, 30 Schaden, große Reichweite"),
    EMP("EMP", 35, 6000, "Bremst alle Gegner in der Nähe"),
    SHIELD("Schild", 25, 7000, "3 Sekunden unverwundbar"),
    TURBO("Turbo", 20, 5000, "2 Sekunden +35 % Tempo");

    val label: String get() = trKey(labelDe)
    val description: String get() = trKey(descriptionDe)
}

data class Fighter(
    val address: String,
    val bot: BotLevel? = null,
    val hp: Int = 100,
    val energy: Float = 100f,
    val kos: Int = 0,
    val downs: Int = 0,
    val shieldUntil: Long = 0L,
    val disabledUntil: Long = 0L,
    val cooldowns: Map<Weapon, Long> = emptyMap(),
) {
    fun ready(w: Weapon, now: Long) = energy >= w.cost && (cooldowns[w] ?: 0L) <= now && disabledUntil <= now
}

data class BattleEvent(val text: String, val atMs: Long, val kind: Kind) {
    enum class Kind { HIT, MISS, KO, POWER, INFO }
}

object Battle {
    enum class Phase { SETUP, COUNTDOWN, RUNNING, FINISHED }

    data class State(
        val phase: Phase = Phase.SETUP,
        val fighters: List<Fighter> = emptyList(),
        val durationSec: Int = 180,
        val koTarget: Int = 5,
        val countdown: Int = 0,
        val startMs: Long? = null,
        val nowMs: Long = 0L,
        val feed: List<BattleEvent> = emptyList(),
    ) {
        fun fighter(address: String) = fighters.firstOrNull { it.address == address }
        val remainingSec: Int get() = startMs?.let { (durationSec - ((nowMs - it) / 1000)).toInt().coerceAtLeast(0) } ?: durationSec
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private val _hits = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** Emits the address of a car that was hit (for phone vibration). */
    val hits: SharedFlow<String> = _hits.asSharedFlow()
    private var job: Job? = null
    private val bots = mutableListOf<Job>()
    private val rnd = Random(System.currentTimeMillis())

    fun configure(fighters: List<Fighter>, durationSec: Int, koTarget: Int) {
        if (_state.value.phase == Phase.RUNNING || _state.value.phase == Phase.COUNTDOWN) return
        _state.value = State(Phase.SETUP, fighters, durationSec, koTarget)
    }

    fun start() {
        val s = _state.value
        if (s.fighters.size < 2) return
        stopJobs()
        Fleet.clearEffects()
        job = scope.launch {
            _state.update { it.copy(phase = Phase.COUNTDOWN, fighters = it.fighters.map { f -> Fighter(f.address, f.bot) }, feed = emptyList()) }
            s.fighters.forEach { Fleet.setSpeed(it.address, 0, 4000) }
            for (n in 3 downTo 1) {
                _state.update { it.copy(countdown = n) }
                s.fighters.forEach { Fleet.setLights(it.address, if (n == 1) 0xFFFBBF24 else 0xFFF43F7F, true) }
                Sfx.play("beep")
                delay(1000)
            }
            Sfx.play("go")
            val start = System.currentTimeMillis()
            _state.update { it.copy(phase = Phase.RUNNING, countdown = 0, startMs = start, nowMs = start) }
            log(tr("Kampf beginnt!", "Fight!"), BattleEvent.Kind.INFO)
            s.fighters.forEach { f ->
                Fleet.setLights(f.address, colorOf(f.address), true)
                f.bot?.let { lvl ->
                    bots += BotDriver.launch(scope, f.address, lvl) { null }
                    bots += launchGunner(f.address, lvl)
                }
            }
            var last = start
            while (isActive) {
                delay(100)
                val now = System.currentTimeMillis()
                val dt = (now - last) / 1000f
                last = now
                _state.update { st ->
                    st.copy(nowMs = now, fighters = st.fighters.map { f ->
                        f.copy(energy = (f.energy + dt * 9f * CarProfiles.energyFactor(f.address)).coerceAtMost(100f))
                    })
                }
                val st = _state.value
                if (st.remainingSec <= 0 || st.fighters.any { it.kos >= st.koTarget }) {
                    finish()
                    break
                }
            }
        }
    }

    private fun colorOf(address: String): Long {
        val st = Fleet.cars.value[address]
        return st?.lightColor ?: 0xFF22D3EE
    }

    /** Fire a weapon for [address]. Returns false if not possible right now. */
    fun fire(address: String, weapon: Weapon): Boolean {
        val now = System.currentTimeMillis()
        val st = _state.value
        if (st.phase != Phase.RUNNING) return false
        val me = st.fighter(address) ?: return false
        if (!me.ready(weapon, now)) return false
        spend(address, weapon, now)
        Sfx.weapon(weapon)
        val name = nameOf(address)
        when (weapon) {
            Weapon.SHIELD -> {
                updateFighter(address) { it.copy(shieldUntil = now + 3000) }
                Fleet.flash(address, 0xFF22D3EE)
                log(tr("$name aktiviert das Schild", "$name raises the shield"), BattleEvent.Kind.POWER)
            }
            Weapon.TURBO -> {
                Fleet.applySpeedEffect(address, 1.35f, 2000)
                Fleet.flash(address, 0xFFFBBF24)
                log(tr("$name zündet den Turbo", "$name fires the turbo"), BattleEvent.Kind.POWER)
            }
            Weapon.EMP -> {
                val victims = opponentsNear(address, 3)
                if (victims.isEmpty()) log(tr("$name: EMP ins Leere", "$name: EMP hits nothing"), BattleEvent.Kind.MISS)
                victims.forEach { v ->
                    if (shielded(v, now)) {
                        log(tr("${nameOf(v)} blockt den EMP", "${nameOf(v)} blocks the EMP"), BattleEvent.Kind.MISS)
                    } else {
                        Fleet.applySpeedEffect(v, 0.4f, 2500)
                        Fleet.flash(v, 0xFFA78BFA)
                        damage(address, v, 6, "EMP")
                    }
                }
            }
            Weapon.PULSE, Weapon.RAIL -> {
                val range = if (weapon == Weapon.RAIL) 6 else 3
                val target = targetAhead(address, range)
                if (target == null) {
                    log(tr("$name schießt daneben", "$name misses"), BattleEvent.Kind.MISS)
                } else {
                    val sameLane = Fleet.cars.value[address]?.laneIndex == Fleet.cars.value[target]?.laneIndex
                    val chance = if (weapon == Weapon.RAIL) 0.8 else if (sameLane) 0.9 else 0.6
                    if (rnd.nextDouble() > chance) {
                        log(tr("$name verfehlt ${nameOf(target)}", "$name misses ${nameOf(target)}"), BattleEvent.Kind.MISS)
                    } else if (shielded(target, now)) {
                        log(tr("${nameOf(target)} blockt mit dem Schild", "${nameOf(target)} blocks with the shield"), BattleEvent.Kind.MISS)
                        Fleet.flash(target, 0xFF22D3EE)
                    } else {
                        val dmg = if (weapon == Weapon.RAIL) 30 else rnd.nextInt(10, 17)
                        Fleet.applySpeedEffect(target, if (weapon == Weapon.RAIL) 0.45f else 0.7f, 900)
                        Fleet.flash(target, 0xFFFF0000)
                        damage(address, target, dmg, weapon.label)
                    }
                }
            }
        }
        return true
    }

    private fun spend(address: String, w: Weapon, now: Long) = updateFighter(address) {
        it.copy(energy = it.energy - w.cost, cooldowns = it.cooldowns + (w to now + w.cooldownMs))
    }

    private fun shielded(address: String, now: Long) = (_state.value.fighter(address)?.shieldUntil ?: 0L) > now

    private fun damage(from: String, to: String, amount: Int, source: String) {
        val now = System.currentTimeMillis()
        val target = _state.value.fighter(to) ?: return
        if (target.disabledUntil > now) return
        val hp = target.hp - maxOf(1, Math.round(amount * CarProfiles.armorFactor(to)))
        _hits.tryEmit(to)
        if (hp <= 0) {
            updateFighter(to) { it.copy(hp = 0, downs = it.downs + 1, disabledUntil = now + 4000) }
            updateFighter(from) { it.copy(kos = it.kos + 1) }
            CarProfiles.onKo(from)
            log(tr("${nameOf(from)} schaltet ${nameOf(to)} aus! ($source)", "${nameOf(from)} knocks out ${nameOf(to)}! ($source)"), BattleEvent.Kind.KO)
            Sfx.play("ko")
            Fleet.applySpeedEffect(to, 0f, 3500)
            Fleet.flash(to, 0xFFFF0000)
            scope.launch {
                delay(4000)
                updateFighter(to) { it.copy(hp = 70) }
                Fleet.setLights(to, colorOf(to), true)
                log(tr("${nameOf(to)} ist wieder im Spiel", "${nameOf(to)} is back in the game"), BattleEvent.Kind.INFO)
            }
        } else {
            updateFighter(to) { it.copy(hp = hp) }
            Sfx.play("hit")
            log(tr("${nameOf(from)} trifft ${nameOf(to)} −$amount ($source)", "${nameOf(from)} hits ${nameOf(to)} −$amount ($source)"), BattleEvent.Kind.HIT)
        }
    }

    /** Opponent ahead within [range] pieces, using the scanned track if available. */
    private fun targetAhead(address: String, range: Int): String? {
        val others = _state.value.fighters.map { it.address }.filter { it != address && (_state.value.fighter(it)?.disabledUntil ?: 0L) <= System.currentTimeMillis() }
        if (others.isEmpty()) return null
        val track = TrackStore.track.value
        val prog = TrackTracker.progress.value
        val myIdx = prog[address]?.index
        if (track == null || myIdx == null) {
            // No map: pick the opponent closest in total driven pieces.
            val mine = prog[address]?.totalPieces ?: 0
            return others.minByOrNull { abs((prog[it]?.totalPieces ?: 0) - mine) }?.takeIf { rnd.nextDouble() < 0.85 }
        }
        val n = track.size
        return others.mapNotNull { o ->
            val oi = prog[o]?.index ?: return@mapNotNull null
            val ahead = ((oi - myIdx) % n + n) % n
            if (ahead in 0..range) o to ahead else null
        }.minByOrNull { it.second }?.first
    }

    private fun opponentsNear(address: String, range: Int): List<String> {
        val others = _state.value.fighters.map { it.address }.filter { it != address }
        val track = TrackStore.track.value
        val prog = TrackTracker.progress.value
        val myIdx = prog[address]?.index
        if (track == null || myIdx == null) return others.shuffled(rnd).take(1)
        val n = track.size
        return others.filter { o ->
            val oi = prog[o]?.index ?: return@filter false
            val d = ((oi - myIdx) % n + n) % n
            d <= range || n - d <= range
        }
    }

    /** Bots fire depending on their level. */
    private fun launchGunner(address: String, level: BotLevel): Job = scope.launch {
        while (isActive) {
            delay((2600 - level.aggression * 1400).toLong() + rnd.nextLong(0, 1200))
            val now = System.currentTimeMillis()
            val me = _state.value.fighter(address) ?: continue
            val choice = when {
                me.hp < 35 && me.ready(Weapon.SHIELD, now) -> Weapon.SHIELD
                me.ready(Weapon.RAIL, now) && rnd.nextDouble() < 0.25 * level.aggression -> Weapon.RAIL
                me.ready(Weapon.EMP, now) && rnd.nextDouble() < 0.2 -> Weapon.EMP
                me.ready(Weapon.TURBO, now) && rnd.nextDouble() < 0.15 -> Weapon.TURBO
                me.ready(Weapon.PULSE, now) -> Weapon.PULSE
                else -> null
            }
            choice?.let { fire(address, it) }
        }
    }

    private fun finish() {
        stopJobs()
        _state.value.fighters.forEach { Fleet.brake(it.address) }
        Fleet.clearEffects()
        val winner = _state.value.fighters.maxByOrNull { it.kos * 1000 - it.downs * 10 + it.hp }
        winner?.let { Fleet.flash(it.address, 0xFFFBBF24); log(tr("${nameOf(it.address)} gewinnt!", "${nameOf(it.address)} wins!"), BattleEvent.Kind.KO) }
        CarProfiles.onBattleEnd(_state.value.fighters.map { it.address })
        _state.update { it.copy(phase = Phase.FINISHED) }
    }

    fun abort() {
        stopJobs()
        _state.value.fighters.forEach { Fleet.brake(it.address) }
        Fleet.clearEffects()
        _state.update { it.copy(phase = Phase.SETUP, countdown = 0, startMs = null) }
    }

    private fun stopJobs() {
        job?.cancel()
        bots.forEach { it.cancel() }
        bots.clear()
    }

    private fun updateFighter(address: String, f: (Fighter) -> Fighter) {
        _state.update { st -> st.copy(fighters = st.fighters.map { if (it.address == address) f(it) else it }) }
    }

    private fun log(text: String, kind: BattleEvent.Kind) {
        _state.update { it.copy(feed = (listOf(BattleEvent(text, System.currentTimeMillis(), kind)) + it.feed).take(30)) }
    }

    private fun nameOf(address: String) = Fleet.cars.value[address]?.displayName ?: "?"
}
