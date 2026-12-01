package de.schwen.openoverdrive.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * Tilt steering: tilting the phone left or right past ~25° triggers one lane change.
 * The phone has to come back to level before the next change.
 */
@Composable
fun TiltSteering(enabled: Boolean, onTilt: (direction: Int) -> Unit) {
    val ctx = LocalContext.current
    val callback by rememberUpdatedState(onTilt)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var armed = true
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val x = e.values[0]
                if (armed && x > 4.2f) { armed = false; callback(-1) }
                else if (armed && x < -4.2f) { armed = false; callback(1) }
                else if (!armed && kotlin.math.abs(x) < 1.8f) armed = true
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(listener) }
    }
}
