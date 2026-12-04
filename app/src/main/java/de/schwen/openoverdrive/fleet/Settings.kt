package de.schwen.openoverdrive.fleet

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val maxSpeed: Int = 1000,
    val springThrottle: Boolean = false,
    val tiltSteering: Boolean = false,
    val haptics: Boolean = true,
    val sound: Boolean = true,
    val showGuide: Boolean = true,
    val language: de.schwen.openoverdrive.Lang.Mode = de.schwen.openoverdrive.Lang.Mode.AUTO,
)

/** Persistent user settings. */
object Settings {
    private const val PREFS = "settings"
    private val _s = MutableStateFlow(AppSettings())
    val state: StateFlow<AppSettings> = _s.asStateFlow()
    private var ctx: Context? = null

    fun init(context: Context) {
        ctx = context.applicationContext
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _s.value = AppSettings(
            maxSpeed = p.getInt("maxSpeed", 1000),
            springThrottle = p.getBoolean("springThrottle", false),
            tiltSteering = p.getBoolean("tiltSteering", false),
            haptics = p.getBoolean("haptics", true),
            sound = p.getBoolean("sound", true),
            showGuide = p.getBoolean("showGuide", true),
            language = runCatching { de.schwen.openoverdrive.Lang.Mode.valueOf(p.getString("language", null) ?: "AUTO") }.getOrDefault(de.schwen.openoverdrive.Lang.Mode.AUTO),
        )
        de.schwen.openoverdrive.Lang.apply(_s.value.language)
        Fleet.maxSpeed.value = _s.value.maxSpeed
        Sfx.enabled = _s.value.sound
    }

    fun update(f: (AppSettings) -> AppSettings) {
        val n = f(_s.value)
        _s.value = n
        Fleet.maxSpeed.value = n.maxSpeed
        Sfx.enabled = n.sound
        de.schwen.openoverdrive.Lang.apply(n.language)
        ctx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()
            ?.putInt("maxSpeed", n.maxSpeed)
            ?.putBoolean("springThrottle", n.springThrottle)
            ?.putBoolean("tiltSteering", n.tiltSteering)
            ?.putBoolean("haptics", n.haptics)
            ?.putBoolean("sound", n.sound)
            ?.putBoolean("showGuide", n.showGuide)
            ?.putString("language", n.language.name)
            ?.apply()
    }
}

/** Best lap per car model (and per track length, so different layouts don't mix). */
object Records {
    private const val PREFS = "records"
    private var ctx: Context? = null
    private val _records = MutableStateFlow<Map<String, Long>>(emptyMap())
    val records: StateFlow<Map<String, Long>> = _records.asStateFlow()

    fun init(context: Context) {
        ctx = context.applicationContext
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _records.value = p.all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap()
    }

    fun key(car: CarState): String = "${car.modelId ?: car.address}@${TrackStore.track.value?.size ?: 0}"

    fun best(car: CarState): Long? = _records.value[key(car)]

    fun clear() {
        _records.value = emptyMap()
        ctx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
    }

    /** Returns true if [lapMs] is a new record. */
    fun submit(car: CarState, lapMs: Long): Boolean {
        val k = key(car)
        val old = _records.value[k]
        if (old != null && old <= lapMs) return false
        _records.value = _records.value + (k to lapMs)
        ctx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putLong(k, lapMs)?.apply()
        return true
    }
}
