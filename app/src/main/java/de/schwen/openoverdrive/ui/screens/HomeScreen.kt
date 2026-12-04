package de.schwen.openoverdrive.ui.screens

import de.schwen.openoverdrive.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import de.schwen.openoverdrive.fleet.Fleet
import de.schwen.openoverdrive.fleet.Settings
import de.schwen.openoverdrive.ui.components.GhostButton
import de.schwen.openoverdrive.ui.components.Backdrop
import de.schwen.openoverdrive.ui.components.CarGlyph
import de.schwen.openoverdrive.ui.components.NeonCard
import de.schwen.openoverdrive.ui.components.SectionTitle
import de.schwen.openoverdrive.ui.components.StatusChip
import de.schwen.openoverdrive.ui.components.TrackLoopLogo
import de.schwen.openoverdrive.ui.theme.Neon

data class HomeTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
    val route: String?,
)

@Composable
fun HomeScreen(versionName: String, onNavigate: (String) -> Unit) {
    val cars by Fleet.cars.collectAsState()
    val ready = cars.values.filter { it.isReady }
    Backdrop {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            TrackLoopLogo(Modifier.fillMaxWidth().aspectRatio(2.6f))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Neon.Cyan)) { append("OPEN") }
                    append("DRIVE")
                },
                style = MaterialTheme.typography.displayLarge, color = Neon.Text
            )
            Text(tr("Deine Overdrive-Autos, neu belebt.", "Your Overdrive cars, brought back to life."), color = Neon.Muted, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(20.dp))

            // Fleet summary
            NeonCard(Modifier.fillMaxWidth(), glow = if (ready.isEmpty()) Neon.Magenta else Neon.Green, onClick = { onNavigate("garage") }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(110.dp).height(52.dp)) {
                        val first = ready.firstOrNull()
                        CarGlyph(
                            body = first?.model?.color ?: Neon.Cyan,
                            accent = first?.model?.accent ?: Neon.Magenta,
                            truck = first?.isTruck ?: false,
                            modelId = first?.modelId ?: de.schwen.openoverdrive.ui.components.GHOST_MODEL_ID,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (ready.isEmpty()) tr("Keine Autos verbunden", "No cars connected") else tr("${ready.size} ${if (ready.size == 1) "Auto" else "Autos"} startklar", "${ready.size} ${if (ready.size == 1) "car" else "cars"} ready"),
                            style = MaterialTheme.typography.titleMedium, color = Neon.Text
                        )
                        Text(
                            if (ready.isEmpty()) tr("Tippe hier: Autos suchen oder Demo-Modus", "Tap here: find cars or demo mode") else ready.joinToString(" · ") { it.displayName },
                            style = MaterialTheme.typography.bodyMedium, color = Neon.Muted
                        )
                    }
                    StatusChip(if (ready.isEmpty()) "Garage" else tr("Bereit", "Ready"), if (ready.isEmpty()) Neon.Magenta else Neon.Green)
                }
            }
            val settings by Settings.state.collectAsState()
            if (settings.showGuide) {
                Spacer(Modifier.height(16.dp))
                GuideCard(onNavigate) { Settings.update { it.copy(showGuide = false) } }
            }
            Spacer(Modifier.height(24.dp))
            SectionTitle(tr("Spielen", "Play"))
            Spacer(Modifier.height(10.dp))

            val tiles = listOf(
                HomeTile("Garage", tr("Autos verbinden", "Connect cars"), Icons.Outlined.DirectionsCar, Neon.Cyan, "garage"),
                HomeTile(tr("Fahren", "Drive"), tr("Freies Fahren, alle Autos", "Free drive, all cars"), Icons.Outlined.SportsEsports, Neon.Violet, "drive"),
                HomeTile(tr("Karriere", "Career"), tr("Ligen und Rivalen", "Leagues and rivals"), Icons.Outlined.Flag, Neon.Amber, "career"),
                HomeTile(tr("Rennen", "Race"), tr("Runden, Zeiten, Podium", "Laps, times, podium"), Icons.Outlined.EmojiEvents, Neon.Amber, "race"),
                HomeTile("Battle", tr("Virtuelle Waffen", "Virtual weapons"), Icons.Outlined.Bolt, Neon.Magenta, "battle"),
                HomeTile(tr("Zeitfahren", "Time trial"), tr("Jag deine Bestzeit", "Chase your best lap"), Icons.Outlined.Timer, Neon.Lime, "trial"),
                HomeTile(tr("Strecke", "Track"), tr("Scannen & Live-Karte", "Scan & live map"), Icons.Outlined.Map, Neon.Green, "track"),
                HomeTile(tr("Einstellungen", "Settings"), tr("Tempo, Neigung, Sprache", "Speed, tilt, language"), Icons.Outlined.Settings, Neon.Cyan, "settings"),
                HomeTile(tr("Werkstatt", "Workshop"), tr("Auto & Akku prüfen", "Check car & battery"), Icons.Outlined.Build, Neon.Lime, "workshop"),
            )
            tiles.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { tile ->
                        ModeTile(tile, Modifier.weight(1f)) { tile.route?.let(onNavigate) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(tr("Version $versionName · inoffizielles Fan-Projekt", "Version $versionName · unofficial fan project"), style = MaterialTheme.typography.labelSmall, color = Neon.Muted, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun GuideCard(onNavigate: (String) -> Unit, onDismiss: () -> Unit) {
    val steps = listOf(
        Triple("1", tr("Autos aufwecken", "Wake up the cars"), tr("Autos vom Ladegerät nehmen und auf die Strecke stellen.", "Take the cars off the charger and put them on the track.")),
        Triple("2", "Garage", tr("„Alle verbinden“ tippen. Ohne Autos: Demo-Modus einschalten.", "Tap “Connect all”. No cars? Turn on demo mode.")),
        Triple("3", tr("Strecke scannen", "Scan the track"), tr("Einmal eine Runde scannen lassen, dann gibt es Live-Karte und Rundenzeiten.", "Let a car scan one lap, then you get a live map and lap times.")),
        Triple("4", tr("Losfahren", "Drive"), tr("Freies Fahren, Rennen, Battle, Zeitfahren oder die Karriere.", "Free drive, race, battle, time trial or the career.")),
    )
    NeonCard(Modifier.fillMaxWidth(), glow = Neon.Violet) {
        Column(Modifier.padding(16.dp)) {
            Text(tr("ERSTE SCHRITTE", "FIRST STEPS"), style = MaterialTheme.typography.labelLarge, color = Neon.Violet)
            Spacer(Modifier.height(8.dp))
            steps.forEach { (n, title, text) ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier.size(24.dp).clip(CircleShape).background(Neon.Violet.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) { Text(n, color = Neon.Violet, style = MaterialTheme.typography.labelLarge) }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(title, color = Neon.Text, style = MaterialTheme.typography.titleMedium)
                        Text(text, color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(tr("Zur Garage", "To the garage"), modifier = Modifier.weight(1f)) { onNavigate("garage") }
                GhostButton(tr("Verstanden", "Got it"), color = Neon.Muted, modifier = Modifier.weight(1f), onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun ModeTile(tile: HomeTile, modifier: Modifier, onClick: () -> Unit) {
    NeonCard(modifier.height(120.dp), glow = tile.color, onClick = onClick) {
        Box(Modifier.fillMaxSize().padding(14.dp)) {
            Box(
                Modifier
                    .size(40.dp)
                    .align(Alignment.TopStart)
            ) {
                Icon(tile.icon, contentDescription = null, tint = tile.color, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.align(Alignment.BottomStart)) {
                Text(tile.title, style = MaterialTheme.typography.titleLarge, color = Neon.Text)
                Text(tile.subtitle, style = MaterialTheme.typography.labelSmall, color = Neon.Muted, maxLines = 1)
            }
        }
    }
}

@Suppress("unused")
private val tileGlow = Brush.linearGradient(listOf(Neon.Cyan, Neon.Magenta))
