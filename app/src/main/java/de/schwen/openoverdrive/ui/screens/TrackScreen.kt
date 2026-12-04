package de.schwen.openoverdrive.ui.screens

import de.schwen.openoverdrive.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import de.schwen.openoverdrive.fleet.Fleet
import de.schwen.openoverdrive.fleet.PieceKind
import de.schwen.openoverdrive.fleet.Track
import de.schwen.openoverdrive.fleet.TrackLayout
import de.schwen.openoverdrive.fleet.TrackScanner
import de.schwen.openoverdrive.fleet.TrackStore
import de.schwen.openoverdrive.fleet.TrackTracker
import de.schwen.openoverdrive.ui.components.Backdrop
import de.schwen.openoverdrive.ui.components.GhostButton
import de.schwen.openoverdrive.ui.components.MapMarker
import de.schwen.openoverdrive.ui.components.NeonButton
import de.schwen.openoverdrive.ui.components.NeonCard
import de.schwen.openoverdrive.ui.components.StatBlock
import de.schwen.openoverdrive.ui.components.StatusChip
import de.schwen.openoverdrive.ui.components.TrackLoopLogo
import de.schwen.openoverdrive.ui.components.TrackMap
import de.schwen.openoverdrive.ui.theme.Neon

@Composable
fun TrackScreen(onBack: () -> Unit, onGarage: () -> Unit) {
    val cars by Fleet.cars.collectAsState()
    val ready = cars.values.filter { it.isReady }.sortedBy { it.displayName }
    val scan by TrackScanner.state.collectAsState()
    val track by TrackStore.track.collectAsState()
    val progress by TrackTracker.progress.collectAsState()
    var scanCar by remember { mutableStateOf<String?>(null) }
    if (scanCar == null || ready.none { it.address == scanCar }) scanCar = ready.firstOrNull()?.address
    val scanning = scan.phase == TrackScanner.Phase.FIND_START || scan.phase == TrackScanner.Phase.SCANNING

    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            ScreenHeader(tr("Strecke", "Track"), track?.let { tr("${it.size} Teile gespeichert", "${it.size} pieces saved") } ?: tr("Noch nicht vermessen", "Not scanned yet"), onBack = {
                if (scanning) TrackScanner.cancel(); onBack()
            })

            // Map area
            NeonCard(Modifier.fillMaxWidth().weight(1f), glow = Neon.Green) {
                val shown: Track? = when {
                    scanning && scan.pieces.size >= 2 -> Track(scan.pieces)
                    else -> track
                }
                if (shown == null) {
                    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        TrackLoopLogo(Modifier.fillMaxWidth().height(120.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(tr("Lass ein Auto die Strecke abfahren.", "Let a car drive the track."), color = Neon.Text, style = MaterialTheme.typography.titleMedium)
                        Text(tr("Es fährt langsam eine Runde und zeichnet dabei die Karte.", "It drives one slow lap and draws the map."), color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    val markers = ready.mapNotNull { c ->
                        val idx = if (scanning && c.address == scan.address) shown.size - 1 else progress[c.address]?.index
                        idx?.let { MapMarker(c.address, it, carColor(c), c.displayName) }
                    }
                    TrackMap(shown, markers, Modifier.fillMaxSize().padding(12.dp))
                }
            }
            Spacer(Modifier.height(12.dp))

            // Stats
            track?.let { t ->
                if (!scanning) {
                    val layout = remember(t) { TrackLayout.build(t) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatBlock(tr("Teile", "Pieces"), "${t.size}")
                        StatBlock(tr("Kurven", "Curves"), "${t.pieces.count { it.kind == PieceKind.CURVE }}")
                        StatBlock(tr("Geraden", "Straights"), "${t.pieces.count { it.kind != PieceKind.CURVE }}")
                        StatBlock(tr("Rundkurs", "Closed loop"), if (layout.closed) tr("Ja", "Yes") else tr("Ungefähr", "Roughly"), color = if (layout.closed) Neon.Green else Neon.Amber)
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            if (scanning || scan.phase == TrackScanner.Phase.DONE || scan.phase == TrackScanner.Phase.FAILED) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusChip(
                        when (scan.phase) {
                            TrackScanner.Phase.DONE -> tr("Fertig", "Done")
                            TrackScanner.Phase.FAILED -> tr("Fehler", "Error")
                            else -> tr("Scan läuft", "Scanning")
                        },
                        when (scan.phase) {
                            TrackScanner.Phase.DONE -> Neon.Green
                            TrackScanner.Phase.FAILED -> Neon.Red
                            else -> Neon.Amber
                        }
                    )
                    Spacer(Modifier.padding(4.dp))
                    Text(scan.message, color = Neon.Text, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(10.dp))
            }

            if (ready.isEmpty()) {
                NeonButton(tr("Zur Garage", "To the garage"), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), onClick = onGarage)
            } else {
                Text(tr("SCAN-AUTO", "SCAN CAR"), style = MaterialTheme.typography.labelSmall, color = Neon.Muted)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ready.forEach { c ->
                        val sel = c.address == scanCar
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sel) carColor(c).copy(alpha = 0.2f) else Neon.Surface)
                                .border(1.dp, if (sel) carColor(c) else Neon.Stroke, RoundedCornerShape(12.dp))
                                .clickable(enabled = !scanning) { scanCar = c.address }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) { Text(c.displayName, color = Neon.Text, style = MaterialTheme.typography.labelLarge) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (scanning) {
                        NeonButton(tr("Scan abbrechen", "Cancel scan"), icon = Icons.Outlined.Stop, brush = Neon.warmGradient, modifier = Modifier.weight(1f)) { TrackScanner.cancel() }
                    } else {
                        NeonButton(if (track == null) tr("Strecke scannen", "Scan the track") else tr("Neu scannen", "Scan again"), icon = Icons.Outlined.Radar, modifier = Modifier.weight(1f)) {
                            scanCar?.let { TrackScanner.start(it) }
                        }
                        if (track != null) {
                            GhostButton(tr("Löschen", "Delete"), icon = Icons.Outlined.Delete, color = Neon.Magenta) { TrackStore.clear() }
                        }
                    }
                }
            }
        }
    }
}
