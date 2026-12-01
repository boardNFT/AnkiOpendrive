package de.schwen.openoverdrive.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.schwen.openoverdrive.fleet.Career
import de.schwen.openoverdrive.fleet.Records
import de.schwen.openoverdrive.fleet.Settings
import de.schwen.openoverdrive.fleet.TrackStore
import de.schwen.openoverdrive.ui.components.Backdrop
import de.schwen.openoverdrive.ui.components.GhostButton
import de.schwen.openoverdrive.ui.components.NeonCard
import de.schwen.openoverdrive.ui.components.SectionTitle
import de.schwen.openoverdrive.ui.theme.Neon

@Composable
fun SettingsScreen(onBack: () -> Unit, versionName: String) {
    val s by Settings.state.collectAsState()
    val records by Records.records.collectAsState()
    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            ScreenHeader("Einstellungen", "Version $versionName", onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("Fahren")
                NeonCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Höchstgeschwindigkeit: ${s.maxSpeed / 10} cm/s", color = Neon.Text, style = MaterialTheme.typography.titleMedium)
                        Text("Wie schnell Vollgas ist. Für Kinder oder enge Strecken niedriger stellen.", color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = s.maxSpeed.toFloat(),
                            onValueChange = { v -> Settings.update { it.copy(maxSpeed = (v / 50).toInt() * 50) } },
                            valueRange = 400f..1500f,
                            colors = SliderDefaults.colors(thumbColor = Neon.Cyan, activeTrackColor = Neon.Cyan)
                        )
                    }
                }
                ToggleCard("Gas federt zurück", "Loslassen = Bremsen. Sicherer, wenn mehrere fahren.", s.springThrottle) { v -> Settings.update { it.copy(springThrottle = v) } }
                ToggleCard("Neigungssteuerung", "Handy nach links oder rechts kippen wechselt die Spur.", s.tiltSteering) { v -> Settings.update { it.copy(tiltSteering = v) } }
                ToggleCard("Soundeffekte", "Startpiepen, Rundengong, Waffen- und Treffergeräusche.", s.sound) { v -> Settings.update { it.copy(sound = v) } }
                ToggleCard("Vibration", "Spürbares Feedback bei Spurwechsel und Treffern.", s.haptics) { v -> Settings.update { it.copy(haptics = v) } }
                ToggleCard("Erste-Schritte-Anleitung", "Kurze Anleitung oben auf der Startseite anzeigen.", s.showGuide) { v -> Settings.update { it.copy(showGuide = v) } }
                SectionTitle("Daten")
                NeonCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        val careerStars by Career.stars.collectAsState()
                        Text("${records.size} Rundenrekorde gespeichert", color = Neon.Text, style = MaterialTheme.typography.titleMedium)
                        Text("Karriere: ${careerStars.values.sum()} von ${Career.maxStars} Sternen", color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GhostButton("Strecke löschen", color = Neon.Magenta) { TrackStore.clear() }
                            GhostButton("Rekorde löschen", color = Neon.Magenta) { Records.clear() }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GhostButton("Karriere zurücksetzen", color = Neon.Magenta) { Career.resetProgress() }
                        }
                    }
                }
                SectionTitle("Über")
                Text(
                    "OpenDrive ist ein inoffizielles Fan-Projekt auf Basis von OpenOverdrive. Nicht verbunden mit Anki oder Digital Dream Labs. Alle Grafiken sind selbst gezeichnet.",
                    color = Neon.Muted, style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ToggleCard(title: String, text: String, value: Boolean, onChange: (Boolean) -> Unit) {
    NeonCard(Modifier.fillMaxWidth(), glow = if (value) Neon.Cyan else Neon.Stroke, onClick = { onChange(!value) }) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Neon.Text, style = MaterialTheme.typography.titleMedium)
                Text(text, color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
            }
            Switch(
                checked = value, onCheckedChange = onChange,
                colors = SwitchDefaults.colors(checkedThumbColor = Neon.Bg, checkedTrackColor = Neon.Cyan)
            )
        }
    }
}
