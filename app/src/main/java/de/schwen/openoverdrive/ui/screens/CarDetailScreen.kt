package de.schwen.openoverdrive.ui.screens

import de.schwen.openoverdrive.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.schwen.openoverdrive.fleet.BatteryHistory
import de.schwen.openoverdrive.fleet.BatteryVerdict
import de.schwen.openoverdrive.fleet.CarCatalog
import de.schwen.openoverdrive.fleet.CarProfile
import de.schwen.openoverdrive.fleet.CarProfiles
import de.schwen.openoverdrive.fleet.Fleet
import de.schwen.openoverdrive.fleet.LinkStatus
import de.schwen.openoverdrive.fleet.Sim
import de.schwen.openoverdrive.fleet.Upgrade
import de.schwen.openoverdrive.fleet.VehicleClass
import de.schwen.openoverdrive.ui.components.Backdrop
import de.schwen.openoverdrive.ui.components.BatteryPill
import de.schwen.openoverdrive.ui.components.CarGlyph
import de.schwen.openoverdrive.ui.components.GhostButton
import de.schwen.openoverdrive.ui.components.NeonButton
import de.schwen.openoverdrive.ui.components.NeonCard
import de.schwen.openoverdrive.ui.components.SectionTitle
import de.schwen.openoverdrive.ui.components.StatBlock
import de.schwen.openoverdrive.ui.components.StatusChip
import de.schwen.openoverdrive.ui.theme.Neon

/** Everything about one car: picture, level, upgrades, stats and battery state. */
@Composable
fun CarDetailScreen(address: String, onBack: () -> Unit, onWorkshop: (String) -> Unit) {
    val cars by Fleet.cars.collectAsState()
    val profiles by CarProfiles.all.collectAsState()
    val history by BatteryHistory.all.collectAsState()
    val car = cars[address]
    val profile = profiles[address] ?: CarProfile()
    val model = car?.model
    val body = model?.color ?: CarCatalog.fallbackColor(address)
    val accent = model?.accent ?: Neon.Text
    val sim = Sim.isSim(address)
    val name = profile.nickname ?: car?.displayName ?: tr("Fahrzeug ${address.takeLast(5)}", "Vehicle ${address.takeLast(5)}")
    var renaming by remember { mutableStateOf(false) }

    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
            ScreenHeader(name, model?.let { tr("${it.series} · ${if (it.vehicleClass == VehicleClass.TRUCK) "Truck" else "Auto"}", "${it.series} · ${if (it.vehicleClass == VehicleClass.TRUCK) "Truck" else "Car"}") } ?: tr("Unbekanntes Modell", "Unknown model"), onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Hero
                NeonCard(Modifier.fillMaxWidth(), glow = body) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CarGlyph(body, accent, truck = car?.isTruck == true, glow = true, modelId = car?.modelId, modifier = Modifier.fillMaxWidth().height(170.dp))
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black), color = Neon.Text, maxLines = 1)
                            if (!sim) {
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Outlined.Edit, tr("Umbenennen", "Rename"), tint = Neon.Muted, modifier = Modifier.size(22.dp).clip(CircleShape).clickable { renaming = true })
                            }
                        }
                        if (profile.nickname != null && model != null) Text(model.name, color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            when (car?.link) {
                                LinkStatus.READY -> StatusChip(tr("Verbunden", "Connected"), Neon.Green)
                                LinkStatus.CONNECTING, LinkStatus.RECONNECTING -> StatusChip(tr("Verbinde …", "Connecting …"), Neon.Amber)
                                LinkStatus.FAILED -> StatusChip(tr("Fehlgeschlagen", "Failed"), Neon.Red)
                                LinkStatus.IDLE -> StatusChip(tr("Nicht verbunden", "Not connected"), Neon.Muted)
                                null -> StatusChip(tr("Nicht in Reichweite", "Out of range"), Neon.Muted)
                            }
                            if (car?.isReady == true) BatteryPill(car.batteryPct, car.onCharger)
                        }
                    }
                }

                if (sim) {
                    NeonCard(Modifier.fillMaxWidth(), glow = Neon.Violet) {
                        Text(tr("Demo-Autos sammeln keine Erfahrung und haben keine Upgrades. Verbinde ein echtes Auto, um es aufzuleveln.", "Demo cars don't earn XP and have no upgrades. Connect a real car to level it up."), color = Neon.Muted, modifier = Modifier.padding(16.dp))
                    }
                } else {
                    LevelCard(profile)
                    UpgradeCard(address, profile)
                    StatsCard(profile)
                }

                BatteryCard(history[address], car?.firmware, onWorkshop = { onWorkshop(address) })

                if (car != null) {
                    when (car.link) {
                        LinkStatus.READY -> GhostButton(tr("Trennen", "Disconnect"), icon = Icons.Outlined.LinkOff, color = Neon.Magenta, modifier = Modifier.fillMaxWidth()) { Fleet.disconnect(address) }
                        LinkStatus.CONNECTING, LinkStatus.RECONNECTING -> {}
                        else -> NeonButton(tr("Verbinden", "Connect"), icon = Icons.Outlined.Link, modifier = Modifier.fillMaxWidth()) { Fleet.connect(address) }
                    }
                }
                Text(tr("Adresse $address", "Address $address"), style = MaterialTheme.typography.labelSmall, color = Neon.Muted)
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (renaming) {
        var text by remember { mutableStateOf(profile.nickname ?: "") }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(tr("Spitzname", "Nickname")) },
            text = {
                Column {
                    Text(tr("Leer lassen für den Modellnamen.", "Leave empty to use the model name."), color = Neon.Muted)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(text, { text = it.take(20) }, singleLine = true, placeholder = { Text(model?.name ?: "Name") })
                }
            },
            confirmButton = { TextButton({ CarProfiles.rename(address, text); renaming = false }) { Text(tr("Speichern", "Save")) } },
            dismissButton = { TextButton({ renaming = false }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}

@Composable
private fun LevelCard(p: CarProfile) {
    val lv = p.level
    val from = CarProfiles.xpFor(lv)
    val to = CarProfiles.xpFor(lv + 1)
    val max = lv >= CarProfiles.MAX_LEVEL
    val frac = if (max) 1f else ((p.xp - from).toFloat() / (to - from)).coerceIn(0f, 1f)
    NeonCard(Modifier.fillMaxWidth(), glow = Neon.Amber) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(Neon.Amber.copy(alpha = 0.12f)).border(2.dp, Neon.Amber, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("LEVEL", style = MaterialTheme.typography.labelSmall, color = Neon.Amber)
                        Text("$lv", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black), color = Neon.Amber)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("${p.xp} XP", style = MaterialTheme.typography.titleLarge, color = Neon.Text)
                    Text(if (max) tr("Höchstes Level erreicht", "Highest level reached") else tr("Noch ${to - p.xp} XP bis Level ${lv + 1}", "${to - p.xp} XP to level ${lv + 1}"), color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(Neon.Stroke)) {
                        Box(Modifier.fillMaxWidth(frac).height(10.dp).clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(Neon.Amber, Neon.Magenta))))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(tr("XP gibt es für jede Runde (10), Rennen (20 bis 100 je nach Platz), Battles (15) und jeden Treffer, der ein Auto ausschaltet (25). Jedes neue Level bringt einen Upgrade-Punkt.", "You earn XP for every lap (10), races (20 to 100 depending on place), battles (15) and every hit that knocks out a car (25). Each new level gives one upgrade point."), color = Neon.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun UpgradeCard(address: String, p: CarProfile) {
    NeonCard(Modifier.fillMaxWidth(), glow = Neon.Cyan) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Upgrades", Modifier.weight(1f))
                StatusChip(if (p.pointsFree == 1) tr("1 Punkt frei", "1 point free") else tr("${p.pointsFree} Punkte frei", "${p.pointsFree} points free"), if (p.pointsFree > 0) Neon.Magenta else Neon.Muted)
            }
            Upgrade.values().forEach { u ->
                val stage = p.stage(u)
                val canBuy = p.pointsFree > 0 && stage < CarProfiles.MAX_STAGE
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(u.label, color = Neon.Text, style = MaterialTheme.typography.titleMedium)
                        Text(tr("${u.text} · ${u.perPoint} je Stufe", "${u.text} · ${u.perPoint} per stage"), color = Neon.Muted, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(CarProfiles.MAX_STAGE) { i ->
                                Box(Modifier.width(26.dp).height(8.dp).clip(RoundedCornerShape(50)).background(if (i < stage) Neon.Cyan else Neon.Stroke))
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .background(if (canBuy) Neon.Cyan.copy(alpha = 0.18f) else Color.Transparent)
                            .border(1.5.dp, if (canBuy) Neon.Cyan else Neon.Stroke, CircleShape)
                            .clickable(enabled = canBuy) { CarProfiles.buy(address, u) },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Outlined.Add, tr("Stufe kaufen", "Buy stage"), tint = if (canBuy) Neon.Cyan else Neon.Stroke) }
                }
            }
            Text(tr("Upgrades wirken beim Fahren, in Rennen, im Karrieremodus und im Battle. Tempo wirkt nur unterhalb der Höchstgeschwindigkeit der Autos.", "Upgrades apply when driving, in races, in career mode and in battle. Speed only helps below the cars' top speed."), color = Neon.Muted, style = MaterialTheme.typography.bodySmall)
            if (p.pointsSpent > 0) GhostButton(tr("Punkte neu verteilen", "Reset points"), color = Neon.Muted, modifier = Modifier.fillMaxWidth()) { CarProfiles.resetUpgrades(address) }
        }
    }
}

@Composable
private fun StatsCard(p: CarProfile) {
    NeonCard(Modifier.fillMaxWidth(), glow = Neon.Violet) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle(tr("Statistik", "Stats"))
            Row(Modifier.fillMaxWidth()) {
                StatBlock(tr("Runden", "Laps"), "${p.laps}", Modifier.weight(1f))
                StatBlock(tr("Strecke", "Distance"), formatDistance(p.distanceCm), Modifier.weight(1f))
                StatBlock(tr("Bestzeit", "Best lap"), p.bestLapMs?.let { formatLap(it) } ?: "–", Modifier.weight(1f), color = Neon.Cyan)
            }
            Row(Modifier.fillMaxWidth()) {
                StatBlock(tr("Rennen", "Races"), "${p.races}", Modifier.weight(1f))
                StatBlock(tr("Siege", "Wins"), "${p.wins}", Modifier.weight(1f), color = Neon.Amber)
                StatBlock(tr("Podium", "Podium"), "${p.podiums}", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth()) {
                StatBlock("Battles", "${p.battles}", Modifier.weight(1f))
                StatBlock("K.O.", "${p.kos}", Modifier.weight(1f), color = Neon.Magenta)
                StatBlock(tr("Dabei seit", "Since"), if (p.firstSeenMs > 0) java.text.SimpleDateFormat("dd.MM.yy", java.util.Locale.GERMANY).format(java.util.Date(p.firstSeenMs)) else "–", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BatteryCard(records: List<de.schwen.openoverdrive.fleet.BatteryRecord>?, firmware: Int?, onWorkshop: () -> Unit) {
    val s = BatteryHistory.summary(records)
    val color = when (s?.overall) {
        BatteryVerdict.GOOD -> Neon.Green
        BatteryVerdict.WEAK, BatteryVerdict.EMPTY -> Neon.Amber
        BatteryVerdict.WORN, BatteryVerdict.SHUTDOWN -> Neon.Red
        else -> Neon.Muted
    }
    NeonCard(Modifier.fillMaxWidth(), glow = color) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle(tr("Akku und Technik", "Battery and tech"))
            Text(s?.overall?.label ?: tr("Noch nicht getestet", "Not tested yet"), color = color, style = MaterialTheme.typography.titleMedium)
            if (s != null) {
                Row(Modifier.fillMaxWidth()) {
                    StatBlock("Tests", "${s.tests}", Modifier.weight(1f))
                    StatBlock(tr("Abbrüche", "Drops"), "${s.drops}", Modifier.weight(1f), color = if (s.drops > 0) Neon.Amber else Neon.Text)
                    StatBlock(tr("Zuletzt", "Last"), s.lastMv?.let { "%.2f V".format(it / 1000f) } ?: "–", Modifier.weight(1f))
                }
                s.lastRuntimeMin?.let { Text(tr("Letzte Laufzeit: %.0f min", "Last runtime: %.0f min").format(it), color = Neon.Muted) }
            }
            firmware?.let { Text("Firmware 0x%04X".format(it), color = Neon.Muted, style = MaterialTheme.typography.bodySmall) }
            GhostButton(tr("In der Werkstatt prüfen", "Check in the workshop"), icon = Icons.Outlined.Build, color = Neon.Cyan, modifier = Modifier.fillMaxWidth(), onClick = onWorkshop)
        }
    }
}

private fun formatDistance(cm: Long): String = if (cm >= 100_000) "%.1f km".format(cm / 100_000f) else "${cm / 100} m"

private fun formatLap(ms: Long): String = "%d.%02d s".format(ms / 1000, (ms % 1000) / 10)
