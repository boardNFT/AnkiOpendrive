package de.schwen.openoverdrive.ui.screens

import de.schwen.openoverdrive.tr
import android.Manifest
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import de.schwen.openoverdrive.fleet.CarCatalog
import de.schwen.openoverdrive.fleet.CarState
import de.schwen.openoverdrive.fleet.Fleet
import de.schwen.openoverdrive.fleet.LinkStatus
import de.schwen.openoverdrive.ui.components.Backdrop
import de.schwen.openoverdrive.ui.components.BatteryPill
import de.schwen.openoverdrive.ui.components.CarGlyph
import de.schwen.openoverdrive.ui.components.GhostButton
import de.schwen.openoverdrive.ui.components.NeonButton
import de.schwen.openoverdrive.ui.components.NeonCard
import de.schwen.openoverdrive.ui.components.SignalBars
import de.schwen.openoverdrive.ui.components.StatusChip
import de.schwen.openoverdrive.ui.theme.Neon

@Composable
fun ScreenHeader(title: String, subtitle: String? = null, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = tr("Zurück", "Back"), tint = Neon.Text)
        }
        Column(Modifier.weight(1f)) {
            Text(title.uppercase(), style = MaterialTheme.typography.headlineMedium, color = Neon.Text)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Neon.Muted)
        }
        trailing()
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun BlePermissionGate(content: @Composable () -> Unit) {
    val perms = if (Build.VERSION.SDK_INT >= 31) {
        listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        listOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    val state = rememberMultiplePermissionsState(perms)
    LaunchedEffect(Unit) { if (!state.allPermissionsGranted) state.launchMultiplePermissionRequest() }
    if (state.allPermissionsGranted) {
        content()
    } else {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.BluetoothSearching, contentDescription = null, tint = Neon.Cyan, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(16.dp))
            Text(tr("Bluetooth-Zugriff nötig", "Bluetooth access needed"), style = MaterialTheme.typography.headlineMedium, color = Neon.Text)
            Spacer(Modifier.height(8.dp))
            Text(tr("Damit OpenDrive deine Autos finden und steuern kann, erlaube bitte „Geräte in der Nähe“.", "To find and control your cars, OpenDrive needs the “Nearby devices” permission."), color = Neon.Muted)
            Spacer(Modifier.height(20.dp))
            NeonButton(tr("Erlauben", "Allow"), onClick = { state.launchMultiplePermissionRequest() })
        }
    }
}

@Composable
fun GarageScreen(onBack: () -> Unit, onDrive: () -> Unit, onOpenCar: (String) -> Unit = {}) {
    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
            val scanning by Fleet.scanning.collectAsState()
            ScreenHeader("Garage", if (scanning) tr("Suche nach Autos …", "Searching for cars …") else tr("Suche pausiert", "Search paused"), onBack) {
                RadarPulse(active = scanning, modifier = Modifier.size(40.dp))
            }
            BlePermissionGate {
                DisposableEffect(Unit) {
                    Fleet.startScan()
                    onDispose { Fleet.stopScan() }
                }
                val cars by Fleet.cars.collectAsState()
                val list = cars.values.sortedWith(compareByDescending<CarState> { it.isReady }.thenBy { it.displayName })
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GhostButton(tr("Alle verbinden", "Connect all"), icon = Icons.Outlined.Link, modifier = Modifier.weight(1f)) { Fleet.connectAll() }
                        GhostButton(tr("Alle trennen", "Disconnect all"), icon = Icons.Outlined.LinkOff, color = Neon.Magenta, modifier = Modifier.weight(1f)) { Fleet.disconnectAll() }
                    }
                    Spacer(Modifier.height(8.dp))
                    val hasDemo = list.any { de.schwen.openoverdrive.fleet.Sim.isSim(it.address) }
                    GhostButton(
                        if (hasDemo) tr("Demo-Autos entfernen", "Remove demo cars") else tr("Demo-Modus: 3 virtuelle Autos", "Demo mode: 3 virtual cars"),
                        icon = Icons.Outlined.SportsEsports,
                        color = Neon.Violet,
                        modifier = Modifier.fillMaxWidth()
                    ) { if (hasDemo) Fleet.removeDemoCars() else Fleet.addDemoCars() }
                    Spacer(Modifier.height(12.dp))
                    if (list.isEmpty()) {
                        EmptyGarage(Modifier.weight(1f))
                    } else {
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(list, key = { it.address }) { car -> CarCard(car) { onOpenCar(car.address) } }
                            item { Spacer(Modifier.height(8.dp)) }
                        }
                    }
                    val readyCount = list.count { it.isReady }
                    NeonButton(
                        if (readyCount == 0) tr("Zuerst ein Auto verbinden", "Connect a car first") else tr("Losfahren ($readyCount)", "Let's go ($readyCount)"),
                        enabled = readyCount > 0,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        onClick = onDrive
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyGarage(modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        RadarPulse(true, Modifier.size(140.dp))
        Spacer(Modifier.height(16.dp))
        Text(tr("Noch keine Autos gefunden", "No cars found yet"), style = MaterialTheme.typography.titleLarge, color = Neon.Text)
        Spacer(Modifier.height(6.dp))
        Text(tr("Stell ein geladenes Auto auf die Strecke.\nAutos auf dem Ladegerät schlafen oft.", "Put a charged car on the track.\nCars on the charger often sleep."), color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun CarCard(car: CarState, onOpen: () -> Unit) {
    val model = car.model
    val body = model?.color ?: CarCatalog.fallbackColor(car.address)
    val accent = model?.accent ?: Neon.Text
    val profiles by de.schwen.openoverdrive.fleet.CarProfiles.all.collectAsState()
    val profile = profiles[car.address]
    NeonCard(Modifier.fillMaxWidth(), glow = if (car.isReady) body else Neon.Stroke, onClick = onOpen) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(96.dp).height(48.dp)) {
                CarGlyph(body, accent, truck = car.isTruck, glow = car.isReady, modelId = car.modelId, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(profile?.nickname ?: car.displayName, style = MaterialTheme.typography.titleLarge, color = Neon.Text, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                    if (!de.schwen.openoverdrive.fleet.Sim.isSim(car.address)) {
                        Spacer(Modifier.width(8.dp))
                        LevelBadge(profile?.level ?: 1, (profile?.pointsFree ?: 0) > 0)
                    }
                }
                Text(if (de.schwen.openoverdrive.fleet.Sim.isSim(car.address)) tr("Demo · virtuell", "Demo · virtual") else model?.series ?: tr("Unbekannt", "Unknown"), style = MaterialTheme.typography.labelSmall, color = Neon.Muted, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SignalBars(car.rssi)
                    Spacer(Modifier.width(8.dp))
                    if (car.isReady) BatteryPill(car.batteryPct, car.onCharger)
                }
                Spacer(Modifier.height(6.dp))
                when (car.link) {
                    LinkStatus.READY -> StatusChip(tr("Verbunden", "Connected"), Neon.Green)
                    LinkStatus.CONNECTING -> StatusChip(tr("Verbinde …", "Connecting …"), Neon.Amber)
                    LinkStatus.RECONNECTING -> StatusChip(tr("Verbindung weg, neuer Versuch", "Connection lost, retrying"), Neon.Amber)
                    LinkStatus.FAILED -> StatusChip(tr("Fehlgeschlagen", "Failed"), Neon.Red)
                    LinkStatus.IDLE -> StatusChip(tr("Bereit zum Verbinden", "Ready to connect"), Neon.Muted)
                }
            }
            Spacer(Modifier.width(8.dp))
            when (car.link) {
                LinkStatus.CONNECTING, LinkStatus.RECONNECTING ->
                    CircularProgressIndicator(color = Neon.Amber, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                LinkStatus.READY ->
                    RoundAction(Icons.Outlined.LinkOff, tr("Trennen", "Disconnect"), Neon.Magenta) { Fleet.disconnect(car.address) }
                else ->
                    RoundAction(Icons.Outlined.Link, tr("Verbinden", "Connect"), Neon.Cyan) { Fleet.connect(car.address) }
            }
        }
    }
}

/** Small "LV 3" badge; a dot shows unspent upgrade points. */
@Composable
fun LevelBadge(level: Int, pointsFree: Boolean) {
    Box {
        Text(
            "LV $level",
            style = MaterialTheme.typography.labelSmall,
            color = Neon.Amber,
            modifier = Modifier.clip(CircleShape).background(Neon.Amber.copy(alpha = 0.15f)).border(1.dp, Neon.Amber.copy(alpha = 0.7f), CircleShape).padding(horizontal = 7.dp, vertical = 2.dp)
        )
        if (pointsFree) Box(Modifier.align(Alignment.TopEnd).size(8.dp).clip(CircleShape).background(Neon.Magenta))
    }
}

/** Compact round icon button with a tiny label, so it never squeezes the card content. */
@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.15f))
                .border(1.5.dp, color, CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}

@Composable
fun RadarPulse(active: Boolean, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "radar")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "p")
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2
        drawCircle(Neon.Cyan.copy(alpha = 0.25f), radius = r * 0.18f, center = c)
        drawCircle(Neon.Cyan, radius = r * 0.08f, center = c)
        if (active) {
            for (k in 0..2) {
                val q = (p + k / 3f) % 1f
                drawCircle(Neon.Cyan.copy(alpha = (1f - q) * 0.6f), radius = r * q, center = c, style = Stroke(width = 2.dp.toPx()))
            }
        } else {
            drawCircle(Neon.Stroke, radius = r * 0.9f, center = c, style = Stroke(width = 2.dp.toPx()))
        }
    }
}
