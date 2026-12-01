package de.schwen.openoverdrive.fleet

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Tiny synthesizer for game sounds. Everything is generated in code,
 * so there are no audio files and no copyright questions.
 */
object Sfx {
    private const val RATE = 22050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile var enabled = true

    private fun tone(
        startHz: Double, endHz: Double, ms: Int,
        volume: Double = 0.5, square: Boolean = false, noise: Double = 0.0, decay: Double = 3.0,
    ): ShortArray {
        val n = RATE * ms / 1000
        val out = ShortArray(n)
        var phase = 0.0
        val rnd = Random(1)
        for (i in 0 until n) {
            val t = i.toDouble() / n
            val f = startHz + (endHz - startHz) * t
            phase += 2 * PI * f / RATE
            var s = if (square) (if (sin(phase) >= 0) 1.0 else -1.0) * 0.6 else sin(phase)
            if (noise > 0) s = s * (1 - noise) + (rnd.nextDouble() * 2 - 1) * noise
            val env = exp(-decay * t) * minOf(1.0, i / (RATE * 0.004))
            out[i] = (s * env * volume * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun concat(vararg parts: ShortArray): ShortArray {
        val out = ShortArray(parts.sumOf { it.size })
        var o = 0
        parts.forEach { p -> p.copyInto(out, o); o += p.size }
        return out
    }

    private val sounds: Map<String, ShortArray> by lazy {
        mapOf(
            "beep" to tone(660.0, 660.0, 180, 0.45, square = true, decay = 1.5),
            "go" to tone(990.0, 990.0, 450, 0.5, square = true, decay = 1.2),
            "lap" to concat(tone(784.0, 784.0, 90, 0.4), tone(1046.0, 1046.0, 160, 0.4)),
            "record" to concat(tone(523.0, 523.0, 90, 0.4), tone(659.0, 659.0, 90, 0.4), tone(784.0, 784.0, 90, 0.4), tone(1046.0, 1046.0, 300, 0.45, decay = 1.5)),
            "pulse" to tone(1400.0, 300.0, 140, 0.35, square = true, decay = 4.0),
            "rail" to tone(200.0, 1800.0, 380, 0.35, noise = 0.15, decay = 2.0),
            "emp" to tone(120.0, 60.0, 600, 0.45, noise = 0.35, decay = 2.5),
            "shield" to tone(300.0, 900.0, 300, 0.3, decay = 1.0),
            "turbo" to tone(150.0, 700.0, 500, 0.35, square = true, noise = 0.2, decay = 1.2),
            "hit" to tone(220.0, 80.0, 220, 0.5, noise = 0.6, decay = 5.0),
            "ko" to concat(tone(400.0, 60.0, 500, 0.5, noise = 0.5, decay = 2.0), tone(60.0, 40.0, 300, 0.4, noise = 0.8, decay = 4.0)),
            "connect" to concat(tone(523.0, 523.0, 70, 0.3), tone(784.0, 784.0, 120, 0.3)),
        )
    }

    fun play(name: String) {
        if (!enabled) return
        val data = sounds[name] ?: return
        scope.launch {
            runCatching {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(data.size * 2)
                    .build()
                track.write(data, 0, data.size)
                track.play()
                kotlinx.coroutines.delay((data.size * 1000L / RATE) + 100)
                track.release()
            }
        }
    }

    fun weapon(w: Weapon) = play(
        when (w) {
            Weapon.PULSE -> "pulse"
            Weapon.RAIL -> "rail"
            Weapon.EMP -> "emp"
            Weapon.SHIELD -> "shield"
            Weapon.TURBO -> "turbo"
        }
    )
}
