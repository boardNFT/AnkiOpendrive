package de.schwen.openoverdrive.ui.screens

import de.schwen.openoverdrive.tr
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import de.schwen.openoverdrive.Lang

@Composable
fun SettingsScreen(onBack: () -> Unit, versionName: String) {
    val s by Settings.state.collectAsState()
    val records by Records.records.collectAsState()
    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            ScreenHeader(tr("Einstellungen", "Settings"), "Version $versionName", onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(tr("Sprache", "Language"))
                NeonCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                Lang.Mode.AUTO to tr("Automatisch", "Automatic"),
                                Lang.Mode.DE to "Deutsch",
                                Lang.Mode.EN to "English",
                            ).forEach { (mode, label) ->
                                val sel = s.language == mode
                                Box(
                                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                        .background(if (sel) Neon.Cyan.copy(alpha = 0.18f) else Color.Transparent)
                                        .border(1.dp, if (sel) Neon.Cyan else Neon.Stroke, RoundedCornerShape(12.dp))
                                        .clickable { Settings.update { it.copy(language = mode) } }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text(label, color = if (sel) Neon.Cyan else Neon.Text, style = MaterialTheme.typography.labelLarge) }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            tr("Automatisch: Deutsch in Deutschland, Österreich und der Schweiz, sonst Englisch.", "Automatic: German in Germany, Austria and Switzerland, English everywhere else."),
                            color = Neon.Muted, style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                SectionTitle(tr("Fahren", "Drive"))
                NeonCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(tr("Höchstgeschwindigkeit: ${s.maxSpeed / 10} cm/s", "Top speed: ${s.maxSpeed / 10} cm/s"), color = Neon.Text, style = MaterialTheme.typography.titleMedium)
                        Text(tr("Wie schnell Vollgas ist. Für Kinder oder enge Strecken niedriger stellen.", "How fast full throttle is. Set it lower for kids or tight tracks."), color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = s.maxSpeed.toFloat(),
                            onValueChange = { v -> Settings.update { it.copy(maxSpeed = (v / 50).toInt() * 50) } },
                            valueRange = 400f..1500f,
                            colors = SliderDefaults.colors(thumbColor = Neon.Cyan, activeTrackColor = Neon.Cyan)
                        )
                    }
                }
                ToggleCard(tr("Gas federt zurück", "Spring-back throttle"), tr("Loslassen = Bremsen. Sicherer, wenn mehrere fahren.", "Let go = brake. Safer when several people drive."), s.springThrottle) { v -> Settings.update { it.copy(springThrottle = v) } }
                ToggleCard(tr("Neigungssteuerung", "Tilt steering"), tr("Handy nach links oder rechts kippen wechselt die Spur.", "Tilt the phone left or right to change lanes."), s.tiltSteering) { v -> Settings.update { it.copy(tiltSteering = v) } }
                ToggleCard(tr("Soundeffekte", "Sound effects"), tr("Startpiepen, Rundengong, Waffen- und Treffergeräusche.", "Start beeps, lap gong, weapon and hit sounds."), s.sound) { v -> Settings.update { it.copy(sound = v) } }
                ToggleCard(tr("Vibration", "Vibration"), tr("Spürbares Feedback bei Spurwechsel und Treffern.", "Haptic feedback on lane changes and hits."), s.haptics) { v -> Settings.update { it.copy(haptics = v) } }
                ToggleCard(tr("Erste-Schritte-Anleitung", "First steps guide"), tr("Kurze Anleitung oben auf der Startseite anzeigen.", "Show a short guide at the top of the home screen."), s.showGuide) { v -> Settings.update { it.copy(showGuide = v) } }
                SectionTitle(tr("Daten", "Data"))
                NeonCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        val careerStars by Career.stars.collectAsState()
                        Text(tr("${records.size} Rundenrekorde gespeichert", "${records.size} lap records saved"), color = Neon.Text, style = MaterialTheme.typography.titleMedium)
                        Text(tr("Karriere: ${careerStars.values.sum()} von ${Career.maxStars} Sternen", "Career: ${careerStars.values.sum()} of ${Career.maxStars} stars"), color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GhostButton(tr("Strecke löschen", "Delete track"), color = Neon.Magenta) { TrackStore.clear() }
                            GhostButton(tr("Rekorde löschen", "Delete records"), color = Neon.Magenta) { Records.clear() }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GhostButton(tr("Karriere zurücksetzen", "Reset career"), color = Neon.Magenta) { Career.resetProgress() }
                        }
                    }
                }
                SectionTitle(tr("Über", "About"))
                Text(
                    tr("OpenDrive ist ein inoffizielles Fan-Projekt auf Basis von OpenOverdrive. Nicht verbunden mit Anki oder Digital Dream Labs. Alle Grafiken sind selbst gezeichnet.", "OpenDrive is an unofficial fan project based on OpenOverdrive. Not affiliated with Anki or Digital Dream Labs. All graphics are our own."),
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
