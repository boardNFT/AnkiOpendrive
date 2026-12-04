package de.schwen.openoverdrive.ui.screens

import de.schwen.openoverdrive.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Highlight
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import de.schwen.openoverdrive.fleet.CarCatalog
import de.schwen.openoverdrive.fleet.CarState
import de.schwen.openoverdrive.fleet.Fleet
import de.schwen.openoverdrive.fleet.Lanes
import de.schwen.openoverdrive.fleet.Settings
import de.schwen.openoverdrive.ui.components.TiltSteering
import de.schwen.openoverdrive.ui.components.Backdrop
import de.schwen.openoverdrive.ui.components.BatteryPill
import de.schwen.openoverdrive.ui.components.CarGlyph
import de.schwen.openoverdrive.ui.components.NeonButton
import de.schwen.openoverdrive.ui.components.SpeedGauge
import de.schwen.openoverdrive.ui.components.ThrottleSlider
import de.schwen.openoverdrive.ui.theme.Neon
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.sample

val LightPalette = listOf(0xFF22D3EE, 0xFFF43F7F, 0xFFFBBF24, 0xFF34D399, 0xFFA78BFA, 0xFFFFFFFF, 0xFFFF3B30, 0xFF000000)

fun carColor(car: CarState): Color = car.model?.color ?: CarCatalog.fallbackColor(car.address)

@OptIn(FlowPreview::class)
@Composable
fun DriveScreen(onBack: () -> Unit, onGarage: () -> Unit) {
    val cars by Fleet.cars.collectAsState()
    val ready = cars.values.filter { it.isReady }.sortedBy { it.displayName }
    var selected by remember { mutableStateOf<String?>(null) }
    if (selected == null || ready.none { it.address == selected }) selected = ready.firstOrNull()?.address
    val car = ready.firstOrNull { it.address == selected }
    val throttles = remember { mutableStateMapOf<String, Float>() }
    val maxSpeed by Fleet.maxSpeed.collectAsState()
    val settings by Settings.state.collectAsState()
    val haptic = LocalHapticFeedback.current

    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            ScreenHeader(tr("Fahren", "Drive"), car?.let { "${it.displayName} · ${it.model?.series ?: ""}" } ?: tr("Kein Auto verbunden", "No car connected"), onBack = {
                Fleet.stopAll(); onBack()
            }) {
                if (car != null) BatteryPill(car.batteryPct, car.onCharger)
            }
            if (car == null) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    de.schwen.openoverdrive.ui.components.NoCarsHint(tr("Verbinde zuerst ein Auto in der Garage.", "Connect a car in the garage first."), onGarage)
                }
                return@Column
            }

            // Car switcher
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ready.forEach { c ->
                    val sel = c.address == car.address
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) carColor(c).copy(alpha = 0.22f) else Neon.Surface)
                            .border(1.dp, if (sel) carColor(c) else Neon.Stroke, RoundedCornerShape(14.dp))
                            .clickable { selected = c.address }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.width(44.dp).height(22.dp)) {
                            CarGlyph(carColor(c), c.model?.accent ?: Neon.Text, truck = c.isTruck, glow = false, modelId = c.modelId, modifier = Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(c.displayName, color = Neon.Text, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // Send throttle changes for the selected car, max ~12 updates/s.
            val address = car.address
            var throttle by remember(address) { mutableFloatStateOf(throttles[address] ?: 0f) }
            LaunchedEffect(address) {
                snapshotFlow { throttle }
                    .sample(80)
                    .distinctUntilChanged()
                    .collect { v ->
                        throttles[address] = v
                        Fleet.setSpeed(address, (v * maxSpeed).toInt())
                    }
            }

            TiltSteering(settings.tiltSteering) { dir ->
                if (settings.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                Fleet.shiftLane(address, dir)
            }

            Row(Modifier.fillMaxWidth().weight(1f)) {
                // Left column: gauge, lanes, actions
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    SpeedGauge(car.speedMmps, car.targetSpeedMmps, maxSpeed, Modifier.fillMaxWidth().height(200.dp), color = carColor(car))
                    Spacer(Modifier.height(8.dp))
                    LaneStrip(car, Modifier.fillMaxWidth().height(70.dp))
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BigPad(Icons.AutoMirrored.Outlined.ArrowBack, tr("Links", "Left"), Neon.Cyan, Modifier.weight(1f)) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            Fleet.shiftLane(address, -1)
                        }
                        BigPad(Icons.AutoMirrored.Outlined.ArrowForward, tr("Rechts", "Right"), Neon.Cyan, Modifier.weight(1f)) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            Fleet.shiftLane(address, +1)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BigPad(Icons.Outlined.PanTool, tr("Bremse", "Brake"), Neon.Red, Modifier.weight(1f)) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            throttle = 0f
                            Fleet.brake(address)
                        }
                        BigPad(Icons.Outlined.Undo, tr("Wenden", "U-turn"), Neon.Amber, Modifier.weight(1f)) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            Fleet.uTurn(address)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    // Light color picker
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        LightPalette.forEach { c ->
                            val sel = car.lightColor == c
                            Box(
                                Modifier
                                    .size(if (sel) 28.dp else 22.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .border(2.dp, if (sel) Color.White else Neon.Stroke, CircleShape)
                                    .clickable { Fleet.setLights(address, c, car.headlights) }
                            )
                        }
                        Icon(
                            Icons.Outlined.Highlight, contentDescription = tr("Scheinwerfer", "Headlights"),
                            tint = if (car.headlights) Neon.Amber else Neon.Muted,
                            modifier = Modifier.size(28.dp).clickable { Fleet.setLights(address, car.lightColor, !car.headlights) }
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                // Right column: throttle
                ThrottleSlider(
                    value = throttle,
                    onChange = { throttle = it },
                    modifier = Modifier.width(96.dp).fillMaxHeight().padding(bottom = 8.dp),
                    color = carColor(car),
                    onRelease = { if (settings.springThrottle) throttle = 0f },
                )
            }
            NeonButton(
                tr("Alle stoppen", "Stop all"),
                brush = Neon.warmGradient,
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    throttle = 0f
                    throttles.keys.toList().forEach { throttles[it] = 0f }
                    Fleet.stopAll()
                }
            )
        }
    }
}

@Composable
fun BigPad(icon: ImageVector, label: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .height(72.dp)
            .clip(shape)
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.6f), shape)
            .clickable { onClick() },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(28.dp))
        Text(label.uppercase(), color = color, style = MaterialTheme.typography.labelSmall)
    }
}

/** Four lanes seen from above with the car's current position. */
@Composable
fun LaneStrip(car: CarState, modifier: Modifier = Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF0A0F1C))) {
        val lanes = Lanes.offsets.size
        val laneH = size.height / lanes
        for (i in 1 until lanes) {
            var x = 0f
            while (x < size.width) {
                drawLine(Color.White.copy(alpha = 0.18f), Offset(x, i * laneH), Offset(x + 18f, i * laneH), strokeWidth = 3f)
                x += 34f
            }
        }
        drawLine(Neon.Cyan.copy(alpha = 0.6f), Offset(0f, 1f), Offset(size.width, 1f), strokeWidth = 3f)
        drawLine(Neon.Magenta.copy(alpha = 0.6f), Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), strokeWidth = 3f)
        val offset = car.offsetMm ?: 0f
        val min = Lanes.offsets.first() - 22f
        val max = Lanes.offsets.last() + 22f
        val y = ((offset - min) / (max - min)).coerceIn(0f, 1f) * size.height
        val x = size.width * 0.5f
        val c = carColor(car)
        drawRoundRect(c.copy(alpha = 0.25f), topLeft = Offset(x - 40f, y - 18f), size = Size(80f, 36f), cornerRadius = CornerRadius(18f))
        drawRoundRect(c, topLeft = Offset(x - 26f, y - 10f), size = Size(52f, 20f), cornerRadius = CornerRadius(8f))
        drawCircle(Color.White, radius = 4f, center = Offset(x + 22f, y))
    }
}
