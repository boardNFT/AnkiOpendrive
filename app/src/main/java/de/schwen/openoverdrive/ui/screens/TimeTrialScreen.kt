package de.schwen.openoverdrive.ui.screens

import de.schwen.openoverdrive.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.schwen.openoverdrive.fleet.Fleet
import de.schwen.openoverdrive.fleet.Records
import de.schwen.openoverdrive.fleet.Settings
import de.schwen.openoverdrive.fleet.Sfx
import de.schwen.openoverdrive.fleet.TrackTracker
import de.schwen.openoverdrive.fleet.formatMs
import de.schwen.openoverdrive.ui.components.Backdrop
import de.schwen.openoverdrive.ui.components.NeonButton
import de.schwen.openoverdrive.ui.components.NeonCard
import de.schwen.openoverdrive.ui.components.StatBlock
import de.schwen.openoverdrive.ui.components.ThrottleSlider
import de.schwen.openoverdrive.ui.components.TiltSteering
import de.schwen.openoverdrive.ui.theme.Neon
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.sample

@OptIn(FlowPreview::class)
@Composable
fun TimeTrialScreen(onBack: () -> Unit, onGarage: () -> Unit) {
    val cars by Fleet.cars.collectAsState()
    val ready = cars.values.filter { it.isReady }.sortedBy { it.displayName }
    val progress by TrackTracker.progress.collectAsState()
    val records by Records.records.collectAsState()
    val settings by Settings.state.collectAsState()
    var selected by remember { mutableStateOf<String?>(null) }
    if (selected == null || ready.none { it.address == selected }) selected = ready.firstOrNull()?.address
    val car = ready.firstOrNull { it.address == selected }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var recordBanner by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(50) } }

    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            ScreenHeader(tr("Zeitfahren", "Time trial"), tr("Jag deine Bestzeit", "Chase your best lap"), onBack = { Fleet.stopAll(); onBack() })
            if (car == null) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    de.schwen.openoverdrive.ui.components.NoCarsHint(tr("Verbinde zuerst ein Auto, dann jagst du deine Bestzeit.", "Connect a car first, then chase your best lap."), onGarage)
                }
                return@Column
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ready.forEach { c ->
                    val sel = c.address == car.address
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp))
                            .background(if (sel) carColor(c).copy(alpha = 0.2f) else Neon.Surface)
                            .border(1.dp, if (sel) carColor(c) else Neon.Stroke, RoundedCornerShape(12.dp))
                            .clickable { Fleet.stopAll(); selected = c.address }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) { Text(c.displayName, color = Neon.Text, style = MaterialTheme.typography.labelLarge) }
                }
            }
            Spacer(Modifier.height(12.dp))
            val p = progress[car.address]
            val record = records[Records.key(car)]
            // Record check whenever a lap completes.
            val lapCount = p?.lapTimes?.size ?: 0
            LaunchedEffect(car.address, lapCount) {
                val last = p?.lastLapMs ?: return@LaunchedEffect
                if (lapCount == 0) return@LaunchedEffect
                val isRecord = Records.submit(car, last)
                Sfx.play(if (isRecord) "record" else "lap")
                if (isRecord) {
                    recordBanner = true
                    Fleet.flash(car.address, 0xFFFBBF24)
                    delay(2500)
                    recordBanner = false
                }
            }
            NeonCard(Modifier.fillMaxWidth(), glow = Neon.Amber) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val running = p?.lapStartMs?.let { now - it }
                    Text(tr("AKTUELLE RUNDE", "CURRENT LAP"), style = MaterialTheme.typography.labelSmall, color = Neon.Muted)
                    Text(if (running == null) tr("Über die Linie fahren", "Cross the line") else formatMs(running), fontSize = if (running == null) 26.sp else 64.sp, fontWeight = FontWeight.Black, color = Neon.Text)
                    if (running != null && record != null) {
                        val delta = running - record
                        Text(
                            (if (delta > 0) "+" else "−") + formatMs(kotlin.math.abs(delta)) + tr(" zum Rekord", " to the record"),
                            color = if (delta > 0) Neon.Red else Neon.Green, style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatBlock(tr("Letzte", "Last"), formatMs(p?.lastLapMs))
                        StatBlock(tr("Beste heute", "Best today"), formatMs(p?.bestLapMs), color = Neon.Cyan)
                        StatBlock(tr("Rekord", "Record"), formatMs(record), color = Neon.Amber)
                        StatBlock(tr("Runden", "Laps"), "$lapCount")
                    }
                }
            }
            AnimatedVisibility(recordBanner, enter = fadeIn() + scaleIn(), exit = fadeOut()) {
                Text(tr("NEUER REKORD!", "NEW RECORD!"), fontSize = 34.sp, fontWeight = FontWeight.Black, color = Neon.Amber, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            }
            // Recent laps
            if (!p?.lapTimes.isNullOrEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(p!!.lapTimes.takeLast(6).reversed().joinToString("   ") { formatMs(it) }, color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(12.dp))
            val address = car.address
            var throttle by remember(address) { mutableFloatStateOf(0f) }
            val maxSpeed by Fleet.maxSpeed.collectAsState()
            LaunchedEffect(address) {
                snapshotFlow { throttle }.sample(80).distinctUntilChanged().collect { v -> Fleet.setSpeed(address, (v * maxSpeed).toInt()) }
            }
            TiltSteering(settings.tiltSteering) { dir -> Fleet.shiftLane(address, dir) }
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                    LaneStrip(car, Modifier.fillMaxWidth().height(70.dp))
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BigPad(Icons.AutoMirrored.Outlined.ArrowBack, tr("Links", "Left"), Neon.Cyan, Modifier.weight(1f)) { Fleet.shiftLane(address, -1) }
                        BigPad(Icons.AutoMirrored.Outlined.ArrowForward, tr("Rechts", "Right"), Neon.Cyan, Modifier.weight(1f)) { Fleet.shiftLane(address, +1) }
                    }
                    Spacer(Modifier.height(10.dp))
                    NeonButton(tr("Stopp", "Stop"), brush = Neon.warmGradient, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) { throttle = 0f; Fleet.brake(address) }
                }
                Spacer(Modifier.width(12.dp))
                ThrottleSlider(
                    throttle, { throttle = it }, Modifier.width(92.dp).fillMaxHeight().padding(bottom = 10.dp),
                    color = carColor(car), onRelease = { if (settings.springThrottle) throttle = 0f }
                )
            }
        }
    }
}
