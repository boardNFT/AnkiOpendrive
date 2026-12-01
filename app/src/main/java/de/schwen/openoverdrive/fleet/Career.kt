package de.schwen.openoverdrive.fleet

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** A rival who runs a chapter. All characters are original to OpenDrive. */
data class Rival(val name: String, val title: String, val intro: String, val onWin: String, val onLose: String, val colorArgb: Long)

data class Mission(
    val id: String,
    val title: String,
    val text: String,
    val laps: Int,
    val bots: List<BotLevel>,
    /** Place you need for the first star. */
    val goalPlace: Int,
)

data class Chapter(val id: Int, val name: String, val rival: Rival, val missions: List<Mission>)

data class CareerResult(
    val mission: Mission,
    val place: Int,
    val stars: Int,
    val newBest: Boolean,
    val leadMs: Long?,
)

/**
 * Career: three chapters of races against computer cars, each led by a rival.
 * Stars: 1 = goal place reached, 2 = win, 3 = win with at least 2 s lead.
 */
object Career {
    private const val PREFS = "career"
    const val DOMINANT_LEAD_MS = 2000L

    val chapters = listOf(
        Chapter(
            1, "Garagen-Liga",
            Rival(
                "Funke", "Mechanikerin aus Halle 7",
                "„Du willst also fahren? Dann zeig mir erst mal, dass du die Kurven überlebst.“",
                "„Nicht schlecht. Die Garage gehört dir. Fürs Erste.“",
                "„Mehr Gefühl im Daumen, weniger Panik. Nochmal.“",
                0xFFFBBF24,
            ),
            listOf(
                Mission("1-1", "Erste Runde", "Zwei Runden gegen einen gemütlichen Rookie. Einfach ankommen.", 2, listOf(BotLevel.ROOKIE), 2),
                Mission("1-2", "Überholen lernen", "Diesmal zählt nur Platz 1. Wechsel die Spur, um vorbeizukommen.", 3, listOf(BotLevel.ROOKIE), 1),
                Mission("1-3", "Funkes Prüfung", "Funke schickt ihren Profi-Wagen. Schlag ihn.", 3, listOf(BotLevel.PRO), 1),
            ),
        ),
        Chapter(
            2, "Neon-Cup",
            Rival(
                "Vex", "Cup-Champion, drei Jahre in Folge",
                "„Neue Gesichter halten bei mir selten länger als zwei Runden.“",
                "„…Zufall. Wir sehen uns im Finale.“",
                "„Wie erwartet. Komm wieder, wenn du schneller bist.“",
                0xFFF43F7F,
            ),
            listOf(
                Mission("2-1", "Qualifikation", "Zwei Profis auf der Strecke. Komm aufs Podest, Platz 2 reicht.", 3, listOf(BotLevel.PRO, BotLevel.PRO), 2),
                Mission("2-2", "Gedränge", "Drei Gegner, vier Runden. Halte dich aus dem Pulk raus.", 4, listOf(BotLevel.PRO, BotLevel.ROOKIE, BotLevel.PRO), 1),
                Mission("2-3", "Vex' Revier", "Das Finale. Vex fährt wie ein Ass.", 5, listOf(BotLevel.ACE), 1),
            ),
        ),
        Chapter(
            3, "Mitternachtsserie",
            Rival(
                "Nox", "Legende der Nachtrennen",
                "„Nachts zählt nur eins: Wer bremst, verliert.“",
                "„Endlich jemand, der mithält. Die Nacht gehört dir.“",
                "„Die Strecke merkt sich jeden Fehler. Ich auch.“",
                0xFFA78BFA,
            ),
            listOf(
                Mission("3-1", "Schattenstart", "Ein Ass und ein Profi. Platz 2 reicht für den Einstieg.", 4, listOf(BotLevel.ACE, BotLevel.PRO), 2),
                Mission("3-2", "Langstrecke", "Acht Runden gegen zwei Asse. Gleichmäßig fahren gewinnt.", 8, listOf(BotLevel.ACE, BotLevel.ACE), 1),
                Mission("3-3", "Nox", "Das letzte Rennen. Nox fährt als Legende.", 5, listOf(BotLevel.LEGEND), 1),
            ),
        ),
    )

    val allMissions: List<Mission> get() = chapters.flatMap { it.missions }
    fun chapterOf(m: Mission): Chapter = chapters.first { c -> c.missions.any { it.id == m.id } }

    private var ctx: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _stars = MutableStateFlow<Map<String, Int>>(emptyMap())
    val stars: StateFlow<Map<String, Int>> = _stars.asStateFlow()

    private val _active = MutableStateFlow<Mission?>(null)
    val active: StateFlow<Mission?> = _active.asStateFlow()
    private val _result = MutableStateFlow<CareerResult?>(null)
    val result: StateFlow<CareerResult?> = _result.asStateFlow()
    private var watcher: Job? = null

    fun init(context: Context) {
        ctx = context.applicationContext
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _stars.value = p.all.mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }.toMap()
    }

    val totalStars: Int get() = _stars.value.values.sum()
    val maxStars: Int get() = allMissions.size * 3

    fun isUnlocked(m: Mission): Boolean {
        val list = allMissions
        val i = list.indexOfFirst { it.id == m.id }
        return i <= 0 || (_stars.value[list[i - 1].id] ?: 0) > 0
    }

    fun next(m: Mission): Mission? {
        val list = allMissions
        return list.getOrNull(list.indexOfFirst { it.id == m.id } + 1)
    }

    /** How many bots actually race when [availableCars] cars (including yours) are ready. */
    fun botsFor(m: Mission, availableCars: Int): List<BotLevel> = m.bots.take((availableCars - 1).coerceAtLeast(0))

    /** Starts [m] with [me] as the player and the other ready cars as bots. Returns false if no opponent is available. */
    fun start(m: Mission, me: String, others: List<String>): Boolean {
        val bots = m.bots.zip(others)
        if (bots.isEmpty()) return false
        val racers = listOf(Racer(me)) + bots.map { (level, addr) -> Racer(addr, level) }
        _active.value = m
        _result.value = null
        Race.configure(racers, m.laps)
        Race.start()
        watcher?.cancel()
        watcher = scope.launch {
            Race.state.first { it.phase == Race.Phase.COUNTDOWN || it.phase == Race.Phase.RUNNING }
            val done = Race.state.first { it.phase == Race.Phase.FINISHED || it.phase == Race.Phase.SETUP }
            if (done.phase == Race.Phase.FINISHED) evaluate(m, done, me)
        }
        return true
    }

    private fun evaluate(m: Mission, s: Race.State, me: String) {
        val mine = s.racers.firstOrNull { it.address == me } ?: return
        val place = mine.place ?: s.racers.size
        val second = s.racers.firstOrNull { it.place == 2 }
        val lead = if (place == 1 && mine.finishedAtMs != null) {
            second?.finishedAtMs?.let { it - mine.finishedAtMs } ?: Long.MAX_VALUE
        } else null
        val stars = when {
            place == 1 && (lead ?: 0) >= DOMINANT_LEAD_MS -> 3
            place == 1 -> 2
            place <= m.goalPlace -> 1
            else -> 0
        }
        val old = _stars.value[m.id] ?: 0
        if (stars > old) {
            _stars.value = _stars.value + (m.id to stars)
            ctx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putInt(m.id, stars)?.apply()
        }
        Sfx.play(if (stars > 0) "record" else "ko")
        _result.value = CareerResult(m, place, stars, stars > old, lead?.takeIf { it != Long.MAX_VALUE })
    }

    /** Leave the mission and go back to the chapter list. */
    fun leave() {
        watcher?.cancel()
        if (Race.state.value.phase != Race.Phase.SETUP) Race.reset()
        _active.value = null
        _result.value = null
    }

    fun resetProgress() {
        _stars.value = emptyMap()
        ctx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
    }
}
