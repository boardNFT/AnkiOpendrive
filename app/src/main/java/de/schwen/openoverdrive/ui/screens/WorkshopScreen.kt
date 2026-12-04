package de.schwen.openoverdrive.ui.screens

import de.schwen.openoverdrive.tr
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.UTurnLeft
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.schwen.openoverdrive.fleet.BatteryHistory
import de.schwen.openoverdrive.fleet.BatteryRecord
import de.schwen.openoverdrive.fleet.BatteryTest
import de.schwen.openoverdrive.fleet.ChargeTest
import de.schwen.openoverdrive.fleet.ChargeVerdict
import de.schwen.openoverdrive.fleet.RuntimeTest
import de.schwen.openoverdrive.fleet.BatteryVerdict
import de.schwen.openoverdrive.fleet.CarState
import de.schwen.openoverdrive.fleet.Fleet
import de.schwen.openoverdrive.fleet.LinkStatus
import de.schwen.openoverdrive.fleet.Sim
import de.schwen.openoverdrive.fleet.Workshop
import de.schwen.openoverdrive.ui.components.Backdrop
import de.schwen.openoverdrive.ui.components.CarGlyph
import de.schwen.openoverdrive.ui.components.GhostButton
import de.schwen.openoverdrive.ui.components.NeonButton
import de.schwen.openoverdrive.ui.components.NeonCard
import de.schwen.openoverdrive.ui.components.SectionTitle
import de.schwen.openoverdrive.ui.components.SignalBars
import de.schwen.openoverdrive.ui.components.StatusChip
import de.schwen.openoverdrive.ui.theme.Neon

private val lightPresets = listOf(
    0xFF22D3EE, 0xFFF43F7F, 0xFFFBBF24, 0xFFA3E635, 0xFF34D399, 0xFFA78BFA, 0xFFFF0000, 0xFFFFFFFF, 0xFF000000,
)

private fun volts(mv: Int?) = mv?.let { "%.2f V".format(it / 1000f) } ?: "–"

@Composable
fun WorkshopScreen(onBack: () -> Unit, initialCar: String? = null) {
    val cars by Fleet.cars.collectAsState()
    var selected by rememberSaveable { mutableStateOf(initialCar) }
    val list = cars.values.sortedWith(compareByDescending<CarState> { it.isReady }.thenBy { it.displayName })
    if (selected == null || cars[selected] == null) selected = list.firstOrNull { it.isReady }?.address ?: list.firstOrNull()?.address
    val car = selected?.let { cars[it] }

    DisposableEffect(selected) {
        Workshop.watch(selected)
        onDispose { Workshop.stopWatching() }
    }
    DisposableEffect(Unit) {
        onDispose { Workshop.cancelTest(); selected?.let { Fleet.brake(it) } }
    }

    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            ScreenHeader(tr("Werkstatt", "Workshop"), car?.let { tr("${it.displayName} prüfen", "Check ${it.displayName}") } ?: tr("Auto auswählen", "Choose a car"), onBack)
            BlePermissionGate {
                DisposableEffect(Unit) {
                    Fleet.startScan()
                    onDispose { Fleet.stopScan() }
                }
                Column(Modifier.fillMaxSize()) {
                    if (list.isEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            RadarPulse(true, Modifier.size(120.dp))
                            Spacer(Modifier.height(12.dp))
                            Text(tr("Suche nach Autos …", "Searching for cars …"), color = Neon.Text, style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(16.dp))
                            NotFoundTips()
                        }
                        return@Column
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(list, key = { it.address }) { c ->
                            CarChip(c, c.address == selected) { if (c.address != selected) { selected?.let { Fleet.brake(it) }; Workshop.cancelTest(); selected = c.address } }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (car != null) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val t by Workshop.test.collectAsState()
                            val ch by Workshop.charge.collectAsState()
                            val rt by Workshop.runtime.collectAsState()
                            val hasResult = t?.address == car.address || ch?.address == car.address || rt?.address == car.address
                            if (!car.isReady) OfflineCard(car)
                            if (car.isReady || hasResult) BatteryCard(car)
                            HistoryCard(car)
                            if (car.isReady) {
                                ControlCard(car)
                                LightCard(car)
                            }
                            DiagnosisCard(car)
                            FirmwareCard(car)
                            CareCard()
                            NotFoundTips()
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CarChip(c: CarState, sel: Boolean, onClick: () -> Unit) {
    val color = carColor(c)
    Column(
        Modifier
            .width(108.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (sel) color.copy(alpha = 0.18f) else Neon.Surface)
            .border(if (sel) 2.dp else 1.dp, if (sel) color else Neon.Stroke, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.width(72.dp).height(34.dp)) {
            CarGlyph(color, c.model?.accent ?: Neon.Text, truck = c.isTruck, glow = c.isReady, modelId = c.modelId, modifier = Modifier.fillMaxSize())
        }
        Text(c.displayName, color = Neon.Text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        val hist by BatteryHistory.all.collectAsState()
        BatteryHistory.summary(hist[c.address])?.overall?.let { o ->
            Text(o.label, color = loadColor(o), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor(c)))
            Spacer(Modifier.width(4.dp))
            Text(
                when {
                    c.isReady -> c.batteryMv?.let { volts(it) } ?: c.batteryPct?.let { "$it %" } ?: tr("verbunden", "connected")
                    c.link == LinkStatus.FAILED -> tr("Fehler", "Error")
                    c.link == LinkStatus.CONNECTING || c.link == LinkStatus.RECONNECTING -> tr("verbinde", "connecting")
                    else -> tr("getrennt", "disconnected")
                },
                color = Neon.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1
            )
        }
    }
}

private fun statusColor(c: CarState): Color = when (c.link) {
    LinkStatus.READY -> Neon.Green
    LinkStatus.FAILED -> Neon.Red
    LinkStatus.CONNECTING, LinkStatus.RECONNECTING -> Neon.Amber
    LinkStatus.IDLE -> Neon.Muted
}

// ------------------------------------------------------------------ battery

@Composable
private fun BatteryCard(car: CarState) {
    val test by Workshop.test.collectAsState()
    val charge by Workshop.charge.collectAsState()
    val myTest = test?.takeIf { it.address == car.address }
    val myCharge = charge?.takeIf { it.address == car.address }
    val runtime by Workshop.runtime.collectAsState()
    val myRun = runtime?.takeIf { it.address == car.address }
    val onCharger = car.onCharger == true
    val mvColor = when {
        car.batteryMv == null -> Neon.Text
        onCharger -> Neon.Cyan
        car.batteryMv < 3600 -> Neon.Red
        car.batteryMv < 3800 -> Neon.Amber
        else -> Neon.Green
    }
    NeonCard(Modifier.fillMaxWidth(), glow = mvColor) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(tr("Akku", "Battery"), Modifier.weight(1f))
                if (!car.isReady) StatusChip(tr("Getrennt", "Disconnected"), Neon.Red)
                if (onCharger) StatusChip(tr("Auf Lader", "On charger"), Neon.Cyan)
                if (car.lowBattery) { Spacer(Modifier.width(6.dp)); StatusChip(tr("Meldet: schwach", "Reports: low"), Neon.Red) }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(volts(car.batteryMv), fontSize = 44.sp, fontWeight = FontWeight.Black, color = mvColor)
                Spacer(Modifier.width(12.dp))
                Text(
                    if (onCharger) tr("Ladespannung", "Charging voltage") else car.batteryPct?.let { tr("ca. $it %", "approx. $it %") } ?: "",
                    color = Neon.Muted, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Text(
                if (onCharger) tr("Auf dem Ladegerät zeigt das Auto die Ladespannung. Ob der Akku gut ist, sieht man erst beim Belastungstest abseits vom Lader.", "On the charger the car shows the charging voltage. Whether the battery is good only shows in a load test off the charger.")
                else tr("Voll ≈ 4,2 V · leer ≈ 3,5 V. Unter Last sinkt die Spannung etwas, bei kaputten Akkus sehr stark.", "Full ≈ 4.2 V · empty ≈ 3.5 V. Under load the voltage drops a little, with broken batteries a lot."),
                color = Neon.Muted, style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(10.dp))
            BatteryChart(car.batteryLog, Modifier.fillMaxWidth().height(110.dp))
            Spacer(Modifier.height(10.dp))
            when {
                myTest != null -> TestView(myTest)
                myCharge != null -> ChargeView(myCharge)
                myRun != null -> RuntimeView(myRun)
                !car.isReady -> {}
                else -> {
                    val blocker = Workshop.loadTestBlocker(car)
                    if (onCharger) {
                        NeonButton(tr("Ladestation-Test (1 min)", "Charger test (1 min)"), icon = Icons.Outlined.BatteryChargingFull, brush = Neon.coolGradient, modifier = Modifier.fillMaxWidth()) { Workshop.startChargeTest(car.address) }
                        Text(tr("Prüft, ob das Auto Ladekontakt hat und der Akku Strom annimmt.", "Checks whether the car has charger contact and the battery takes charge."), color = Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                        Spacer(Modifier.height(10.dp))
                    }
                    NeonButton(tr("Belastungstest (30 s)", "Load test (30 s)"), icon = Icons.Outlined.PlayArrow, enabled = blocker == null, modifier = Modifier.fillMaxWidth()) { Workshop.startTest(car.address) }
                    Text(
                        blocker ?: tr("Stell das Auto auf die Strecke. Es misst im Stand, fährt 20 Sekunden und hält wieder an. Schaltet es dabei ab, wird das als Ergebnis gespeichert.", "Put the car on the track. It measures at rest, drives for 20 seconds and stops again. If it switches off, that is saved as the result."),
                        color = if (blocker != null) Neon.Amber else Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp)
                    )
                    if (!onCharger) {
                        Spacer(Modifier.height(8.dp))
                        GhostButton(tr("Laufzeit-Test (bis 30 min)", "Runtime test (up to 30 min)"), icon = Icons.Outlined.Timer, color = Neon.Violet, modifier = Modifier.fillMaxWidth()) { Workshop.startRuntimeTest(car.address) }
                        Text(tr("Fährt gemütlich Runden, bis der Akku leer ist, und misst, wie lange er hält. Das ist der beste Test für die Akku-Kapazität.", "Drives easy laps until the battery is empty and measures how long it lasts. This is the best test of battery capacity."), color = Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                        Spacer(Modifier.height(8.dp))
                        GhostButton(tr("Ladestation-Test (1 min)", "Charger test (1 min)"), icon = Icons.Outlined.BatteryChargingFull, color = Neon.Cyan, modifier = Modifier.fillMaxWidth()) { Workshop.startChargeTest(car.address) }
                    }
                }
            }
        }
    }
}

private fun loadColor(v: BatteryVerdict) = when (v) {
    BatteryVerdict.GOOD -> Neon.Green
    BatteryVerdict.WEAK -> Neon.Amber
    BatteryVerdict.WORN, BatteryVerdict.EMPTY, BatteryVerdict.SHUTDOWN -> Neon.Red
    BatteryVerdict.NOT_MOVING, BatteryVerdict.NO_DATA -> Neon.Muted
}

private fun chargeColor(v: ChargeVerdict) = when (v) {
    ChargeVerdict.FULL, ChargeVerdict.CHARGING -> Neon.Green
    ChargeVerdict.NOT_CHARGING, ChargeVerdict.NO_CONTACT -> Neon.Red
    ChargeVerdict.NO_DATA -> Neon.Muted
}

@Composable
private fun TestView(t: BatteryTest) {
    if (t.phase != BatteryTest.Phase.DONE) {
        Text(t.phase.label + (t.lastMv?.let { " · ${volts(it)}" } ?: ""), color = Neon.Amber, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(progress = { t.progress }, color = Neon.Amber, trackColor = Neon.Surface2, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
        Spacer(Modifier.height(8.dp))
        GhostButton(tr("Abbrechen", "Cancel"), color = Neon.Magenta, modifier = Modifier.fillMaxWidth()) { Workshop.cancelTest() }
        return
    }
    val v = t.verdict ?: BatteryVerdict.NO_DATA
    val col = loadColor(v)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(col.copy(alpha = 0.12f)).padding(12.dp)) {
        Text(v.label.uppercase(), color = col, style = MaterialTheme.typography.titleLarge)
        Text(v.text, color = Neon.Text, style = MaterialTheme.typography.bodyMedium)
        t.shutdownAfterS?.let { Text(tr("Abgeschaltet nach $it s Fahrt", "Switched off after $it s of driving") + (t.lastMv?.let { mv -> tr(", zuletzt ${volts(mv)}", ", last ${volts(mv)}") } ?: ""), color = col, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp)) }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Measure(tr("Stand", "Rest"), volts(t.restMv), Modifier.weight(1f))
            Measure(tr("Last Ø", "Load avg"), volts(t.loadAvgMv), Modifier.weight(1f))
            Measure(tr("Last min", "Load min"), volts(t.loadMinMv), Modifier.weight(1f))
            Measure(tr("Danach", "After"), volts(t.recoverMv), Modifier.weight(1f))
        }
        t.sagMv?.let { Text(tr("Einbruch unter Last: $it mV", "Drop under load: $it mV"), color = Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp)) }
        if (v != BatteryVerdict.NOT_MOVING) Text(tr("Gespeichert im Verlauf.", "Saved in the history."), color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
    }
    Spacer(Modifier.height(8.dp))
    GhostButton(tr("Schließen", "Close"), color = Neon.Muted, modifier = Modifier.fillMaxWidth()) { Workshop.cancelTest() }
}

@Composable
private fun RuntimeView(t: RuntimeTest) {
    val mmss = "%d:%02d".format(t.elapsedS / 60, t.elapsedS % 60)
    if (!t.done) {
        // The app stops all cars when it goes to the background, so keep the screen on during the test.
        val view = androidx.compose.ui.platform.LocalView.current
        DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
        Text(tr("Laufzeit-Test läuft: $mmss", "Runtime test running: $mmss") + (t.lastMv?.let { " · ${volts(it)}" } ?: ""), color = Neon.Violet, style = MaterialTheme.typography.titleMedium)
        Text(tr("Stoppt automatisch bei 3,55 V unter Last, wenn das Auto abschaltet, oder nach 30 Minuten. Der Bildschirm bleibt dabei an. Lass die App offen.", "Stops automatically at 3.55 V under load, when the car switches off, or after 30 minutes. The screen stays on. Keep the app open."), color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(8.dp))
        GhostButton(tr("Abbrechen", "Cancel"), color = Neon.Magenta, modifier = Modifier.fillMaxWidth()) { Workshop.cancelTest() }
        return
    }
    val v = t.verdict ?: BatteryVerdict.NO_DATA
    val col = loadColor(v)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(col.copy(alpha = 0.12f)).padding(12.dp)) {
        Text(tr("LAUFZEIT $mmss", "RUNTIME $mmss"), color = col, style = MaterialTheme.typography.titleLarge)
        Text(v.label + (t.endReason?.let { " · $it" } ?: ""), color = Neon.Text, style = MaterialTheme.typography.bodyMedium)
        Text(tr("Faustregel: über 15 Minuten gut, 8 bis 15 Minuten schwach, darunter verschlissen.", "Rule of thumb: over 15 minutes is good, 8 to 15 minutes is weak, below that it's worn out."), color = Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Measure(tr("Start", "Start"), volts(t.startMv), Modifier.weight(1f))
            Measure(tr("Ende", "End"), volts(t.lastMv), Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(8.dp))
    GhostButton(tr("Schließen", "Close"), color = Neon.Muted, modifier = Modifier.fillMaxWidth()) { Workshop.cancelTest() }
}

@Composable
private fun ChargeView(t: ChargeTest) {
    if (!t.done) {
        Text(tr("Ladestation-Test läuft …", "Charger test running …") + (t.onCharger?.let { if (it) tr(" · Ladekontakt erkannt", " · charger contact detected") else tr(" · kein Ladekontakt", " · no charger contact") } ?: ""), color = Neon.Cyan, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(progress = { t.progress }, color = Neon.Cyan, trackColor = Neon.Surface2, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
        Spacer(Modifier.height(8.dp))
        GhostButton(tr("Abbrechen", "Cancel"), color = Neon.Magenta, modifier = Modifier.fillMaxWidth()) { Workshop.cancelTest() }
        return
    }
    val v = t.verdict ?: ChargeVerdict.NO_DATA
    val col = chargeColor(v)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(col.copy(alpha = 0.12f)).padding(12.dp)) {
        Text(v.label.uppercase(), color = col, style = MaterialTheme.typography.titleLarge)
        Text(v.text, color = Neon.Text, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Measure(tr("Anfang", "Start"), volts(t.startMv), Modifier.weight(1f))
            Measure(tr("Ende", "End"), volts(t.endMv), Modifier.weight(1f))
            Measure(tr("Anstieg", "Rise"), t.slopeMvPerMin?.let { "$it mV/min" } ?: "–", Modifier.weight(1.3f))
        }
    }
    Spacer(Modifier.height(8.dp))
    GhostButton(tr("Schließen", "Close"), color = Neon.Muted, modifier = Modifier.fillMaxWidth()) { Workshop.cancelTest() }
}

@Composable
private fun HistoryCard(car: CarState) {
    val all by BatteryHistory.all.collectAsState()
    val list = all[car.address].orEmpty()
    val sum = BatteryHistory.summary(list)
    NeonCard(Modifier.fillMaxWidth(), glow = sum?.overall?.let { loadColor(it) } ?: Neon.Stroke) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle(tr("Verlauf (gespeichert)", "History (saved)"))
            Spacer(Modifier.height(6.dp))
            if (sum == null) {
                Text(tr("Noch keine Messungen. Jeder Test und jeder Verbindungsabbruch wird hier gespeichert, auch über Neuverbindungen und App-Neustarts hinweg.", "No measurements yet. Every test and every dropped connection is saved here, across reconnects and app restarts."), color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            sum.overall?.let { o ->
                Text(tr("Gesamturteil: ${o.label}", "Overall: ${o.label}"), color = loadColor(o), style = MaterialTheme.typography.titleLarge)
            }
            DiagRow(tr("Belastungstests", "Load tests"), "${sum.loadTests}" + if (sum.shutdownsInTest > 0) tr(" (${sum.shutdownsInTest}× abgeschaltet)", " (switched off ${sum.shutdownsInTest}×)") else "")
            sum.avgShutdownAfterS?.let { DiagRow(tr("Hält unter Last", "Lasts under load"), tr("Ø $it s", "avg $it s")) }
            sum.lastRuntimeMin?.let { DiagRow(tr("Laufzeit zuletzt", "Last runtime"), "%.1f min".format(it)) }
            sum.avgSagMv?.let { DiagRow(tr("Einbruch unter Last", "Drop under load"), tr("Ø $it mV", "avg $it mV")) }
            DiagRow(tr("Abbrüche beim Fahren", "Drops while driving"), "${sum.drops}")
            sum.lastMv?.let { DiagRow(tr("Zuletzt gemessen", "Last measured"), volts(it)) }
            Spacer(Modifier.height(8.dp))
            list.asReversed().take(12).forEach { r -> HistoryRow(r) }
            Spacer(Modifier.height(8.dp))
            GhostButton(tr("Verlauf dieses Autos löschen", "Delete this car's history"), color = Neon.Magenta, modifier = Modifier.fillMaxWidth()) { BatteryHistory.clear(car.address) }
        }
    }
}

private val timeFmt = java.text.SimpleDateFormat("dd.MM. HH:mm", java.util.Locale.GERMANY)

@Composable
private fun HistoryRow(r: BatteryRecord) {
    val (title, detail, color) = when (r.kind) {
        "load" -> {
            val v = r.verdict?.let { runCatching { BatteryVerdict.valueOf(it) }.getOrNull() } ?: BatteryVerdict.NO_DATA
            Triple(
                tr("Belastung: ${v.label}", "Load: ${v.label}"),
                if (v == BatteryVerdict.SHUTDOWN) tr("nach ${r.dropAfterS ?: "?"} s abgeschaltet", "switched off after ${r.dropAfterS ?: "?"} s") + (r.restMv?.let { tr(", Stand ${volts(it)}", ", rest ${volts(it)}") } ?: "")
                else tr("Stand ${volts(r.restMv)} → Last ${volts(r.loadAvgMv)}", "Rest ${volts(r.restMv)} → load ${volts(r.loadAvgMv)}"),
                loadColor(v),
            )
        }
        "runtime" -> {
            val v = r.verdict?.let { runCatching { BatteryVerdict.valueOf(it) }.getOrNull() } ?: BatteryVerdict.NO_DATA
            val sec = r.dropAfterS ?: 0
            Triple(tr("Laufzeit: %d:%02d min", "Runtime: %d:%02d min").format(sec / 60, sec % 60), "${v.label} · ${volts(r.startMv)} → ${volts(r.endMv)}", loadColor(v))
        }
        "charge" -> {
            val v = r.verdict?.let { runCatching { ChargeVerdict.valueOf(it) }.getOrNull() } ?: ChargeVerdict.NO_DATA
            Triple(tr("Lader: ${v.label}", "Charger: ${v.label}"), "${volts(r.startMv)} → ${volts(r.endMv)}" + (r.slopeMvPerMin?.let { ", $it mV/min" } ?: ""), chargeColor(v))
        }
        else -> Triple(
            tr("Verbindung abgerissen", "Connection dropped"),
            (if (r.verdict == "ON_CHARGER") tr("auf dem Lader", "on the charger") else if ((r.speedMmps ?: 0) > 100) tr("während der Fahrt", "while driving") else tr("im Stand", "at rest")) + (r.lastMv?.let { tr(", zuletzt ${volts(it)}", ", last ${volts(it)}") } ?: ""),
            Neon.Amber,
        )
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Neon.Text, style = MaterialTheme.typography.bodyMedium)
            Text(detail, color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
        }
        Text(timeFmt.format(java.util.Date(r.atMs)), color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Measure(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
        Text(value, color = Neon.Text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun BatteryChart(log: List<Pair<Long, Int>>, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Neon.Bg.copy(alpha = 0.6f))) {
        if (log.size < 2) {
            Text(tr("Messwerte kommen alle 2 Sekunden …", "Readings arrive every 2 seconds …"), color = Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.Center))
            return@Box
        }
        Canvas(Modifier.fillMaxSize().padding(8.dp)) {
            val lo = 3300f; val hi = 4300f
            fun y(mv: Int) = size.height * (1f - ((mv - lo) / (hi - lo)).coerceIn(0f, 1f))
            // guide lines: 4.2 full, 3.6 low
            listOf(4200 to Neon.Green, 3600 to Neon.Red).forEach { (mv, c) ->
                drawLine(c.copy(alpha = 0.35f), Offset(0f, y(mv)), Offset(size.width, y(mv)), strokeWidth = 1.dp.toPx())
            }
            val t0 = log.first().first
            val span = (log.last().first - t0).coerceAtLeast(1L).toFloat()
            val path = Path()
            log.forEachIndexed { i, (t, mv) ->
                val x = size.width * (t - t0) / span
                if (i == 0) path.moveTo(x, y(mv)) else path.lineTo(x, y(mv))
            }
            drawPath(path, Neon.Cyan, style = Stroke(width = 2.5.dp.toPx()))
        }
        Text(tr("4,2 V", "4.2 V"), color = Neon.Green.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp))
        Text(tr("3,6 V", "3.6 V"), color = Neon.Red.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp))
    }
}

// ------------------------------------------------------------------ controls

@Composable
private fun ControlCard(car: CarState) {
    var speed by remember(car.address) { mutableFloatStateOf(0f) }
    LaunchedEffect(car.address) { speed = 0f }
    NeonCard(Modifier.fillMaxWidth(), glow = Neon.Violet) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle(tr("Fahren & Lenken", "Drive & steer"))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${car.speedMmps / 10}", fontSize = 36.sp, fontWeight = FontWeight.Black, color = Neon.Text)
                Text(tr(" cm/s gemessen", " cm/s measured"), color = Neon.Muted, modifier = Modifier.padding(bottom = 6.dp))
                Spacer(Modifier.weight(1f))
                Text(tr("Ziel ${(speed).toInt() / 10} cm/s", "Target ${(speed).toInt() / 10} cm/s"), color = Neon.Violet, modifier = Modifier.padding(bottom = 6.dp))
            }
            Slider(
                value = speed,
                onValueChange = { speed = it },
                onValueChangeFinished = { Fleet.setSpeed(car.address, speed.toInt()) },
                valueRange = 0f..1200f,
                colors = SliderDefaults.colors(thumbColor = Neon.Violet, activeTrackColor = Neon.Violet)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(tr("Langsam", "Slow") to 300f, tr("Mittel", "Medium") to 600f, tr("Schnell", "Fast") to 1000f).forEach { (label, v) ->
                    GhostButton(label, color = Neon.Violet, modifier = Modifier.weight(1f)) { speed = v; Fleet.setSpeed(car.address, v.toInt()) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigPad(Icons.AutoMirrored.Outlined.ArrowBack, tr("Links", "Left"), Neon.Cyan, Modifier.weight(1f)) { Fleet.shiftLane(car.address, -1) }
                BigPad(Icons.Outlined.UTurnLeft, tr("Wenden", "U-turn"), Neon.Amber, Modifier.weight(1f)) { Fleet.uTurn(car.address) }
                BigPad(Icons.AutoMirrored.Outlined.ArrowForward, tr("Rechts", "Right"), Neon.Cyan, Modifier.weight(1f)) { Fleet.shiftLane(car.address, +1) }
            }
            Spacer(Modifier.height(10.dp))
            NeonButton(tr("Stopp", "Stop"), icon = Icons.Outlined.Stop, brush = Neon.warmGradient, modifier = Modifier.fillMaxWidth()) { speed = 0f; Fleet.brake(car.address) }
            Text(tr("Spurwechsel und Wenden funktionieren nur, während das Auto auf der Strecke fährt.", "Lane changes and U-turns only work while the car is driving on the track."), color = Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun LightCard(car: CarState) {
    NeonCard(Modifier.fillMaxWidth(), glow = Color(car.lightColor)) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle(tr("Licht", "Lights"))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                lightPresets.forEach { c ->
                    val sel = car.lightColor == c
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (c == 0xFF000000) Neon.Surface2 else Color(c))
                            .border(if (sel) 3.dp else 1.dp, if (sel) Neon.Text else Neon.Stroke, CircleShape)
                            .clickable { Fleet.setLights(car.address, c, car.headlights) },
                        contentAlignment = Alignment.Center
                    ) { if (c == 0xFF000000) Text(tr("aus", "off"), color = Neon.Muted, fontSize = 9.sp) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(if (car.headlights) tr("Scheinwerfer aus", "Headlights off") else tr("Scheinwerfer an", "Headlights on"), icon = Icons.Outlined.Lightbulb, color = Neon.Amber, modifier = Modifier.weight(1f)) {
                    Fleet.setLights(car.address, car.lightColor, !car.headlights)
                }
                GhostButton(tr("Blinken", "Flash"), icon = Icons.Outlined.FlashOn, color = Neon.Magenta, modifier = Modifier.weight(1f)) { Fleet.flash(car.address) }
            }
        }
    }
}

// --------------------------------------------------------------- diagnosis

@Composable
private fun OfflineCard(car: CarState) {
    NeonCard(Modifier.fillMaxWidth(), glow = statusColor(car)) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle(tr("Nicht verbunden", "Not connected"))
            Spacer(Modifier.height(6.dp))
            Text(
                when (car.link) {
                    LinkStatus.CONNECTING, LinkStatus.RECONNECTING -> tr("Verbinde gerade …", "Connecting …")
                    LinkStatus.FAILED -> car.lastError ?: tr("Verbindung fehlgeschlagen.", "Connection failed.")
                    else -> tr("Verbinde das Auto, um Akku, Fahren und Licht zu testen. Akku-Hinweise aus dem Funksignal siehst du unten auch ohne Verbindung.", "Connect the car to test battery, driving and lights. Battery hints from the radio signal show below even without a connection.")
                },
                color = Neon.Text, style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(10.dp))
            NeonButton(
                if (car.link == LinkStatus.FAILED) tr("Nochmal verbinden", "Connect again") else tr("Verbinden", "Connect"), icon = Icons.Outlined.Link,
                enabled = car.link != LinkStatus.CONNECTING && car.link != LinkStatus.RECONNECTING,
                modifier = Modifier.fillMaxWidth()
            ) { Fleet.connect(car.address) }
        }
    }
}

@Composable
private fun DiagnosisCard(car: CarState) {
    val ageS = ((System.currentTimeMillis() - car.lastSeenMs) / 1000).takeIf { car.lastSeenMs > 0 }
    NeonCard(Modifier.fillMaxWidth(), glow = Neon.Stroke) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle(tr("Diagnose", "Diagnosis"))
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Signal", "Signal"), color = Neon.Muted, modifier = Modifier.width(150.dp))
                SignalBars(car.rssi)
                Spacer(Modifier.width(6.dp))
                Text(car.rssi?.let { "$it dBm" } ?: "–", color = Neon.Text)
            }
            DiagRow(tr("Zuletzt gesehen", "Last seen"), ageS?.let { if (it < 3) tr("gerade eben", "just now") else tr("vor $it s", "$it s ago") } ?: "–")
            DiagRow(tr("Funk meldet Akku", "Radio reports battery"), when {
                car.advLowBattery == true -> tr("schwach", "low")
                car.advFullBattery == true -> tr("voll", "full")
                car.advLowBattery == false -> "normal"
                else -> "–"
            })
            DiagRow(tr("Funk meldet Lader", "Radio reports charger"), when (car.advOnCharger) { true -> tr("steht auf Lader", "on charger"); false -> tr("nein", "no"); null -> "–" })
            DiagRow(tr("Verbindungsversuche", "Connection attempts"), tr("${car.connectAttempts} (davon ${car.connectFailures} fehlgeschlagen)", "${car.connectAttempts} (${car.connectFailures} failed)"))
            DiagRow(tr("Abbrüche", "Drops"), "${car.drops}")
            DiagRow(tr("Verbindungsdauer", "Connect time"), car.lastConnectMs?.let { "%.1f s".format(it / 1000f) } ?: "–")
            car.lastError?.let { DiagRow(tr("Letzter Fehler", "Last error"), it) }
            DiagRow("Firmware", (car.firmware ?: car.advVersion)?.let { "0x" + it.toString(16) } ?: "–")
            DiagRow(tr("Modell", "Model"), car.model?.let { "${it.name} (${car.modelId})" } ?: car.modelId?.toString() ?: tr("unbekannt", "unknown"))
            DiagRow(tr("Adresse", "Address"), if (Sim.isSim(car.address)) tr("Demo-Auto", "Demo car") else car.address)
            DiagRow(tr("Empfangene Nachrichten", "Messages received"), "${car.packets}")
            val hints = Workshop.hints(car)
            if (hints.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                hints.forEach { h ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text("•", color = Neon.Amber, modifier = Modifier.width(14.dp))
                        Text(h, color = Neon.Text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, color = Neon.Muted, modifier = Modifier.width(150.dp))
        Text(value, color = Neon.Text)
    }
}

@Composable
private fun NotFoundTips() {
    NeonCard(Modifier.fillMaxWidth(), glow = Neon.Stroke) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle(tr("Ein Auto taucht gar nicht auf?", "A car doesn't show up at all?"))
            Spacer(Modifier.height(6.dp))
            listOf(
                tr("Auto vom Ladegerät nehmen. Erst ohne Lader wacht es richtig auf und sendet.", "Take the car off the charger. Only off the charger does it fully wake up and transmit."),
                tr("Kurz wieder auf den Lader stellen und herunternehmen. Das startet das Auto neu.", "Put it back on the charger briefly and take it off. That restarts the car."),
                tr("Leuchtet am Auto beim Laden nichts, ist der Akku oft tief entladen. Kontakte unten am Auto und am Lader mit einem Wattestäbchen und etwas Alkohol reinigen und mehrere Stunden laden.", "If nothing lights up on the car while charging, the battery is often deeply discharged. Clean the contacts under the car and on the charger with a cotton swab and a little alcohol, then charge for several hours."),
                tr("Bleibt das Auto trotzdem stumm oder fällt nach wenigen Sekunden aus, ist der Akku meist verschlissen. Dann hilft ein neuer Akku.", "If the car still stays silent or dies after a few seconds, the battery is usually worn out. Then a new battery helps."),
            ).forEach { t ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text("•", color = Neon.Cyan, modifier = Modifier.width(14.dp))
                    Text(t, color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun FirmwareCard(car: CarState) {
    val fw = car.firmware ?: car.advVersion
    NeonCard(Modifier.fillMaxWidth(), glow = Neon.Stroke) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle("Firmware")
            Spacer(Modifier.height(6.dp))
            DiagRow(tr("Version im Auto", "Version in the car"), fw?.let { "0x" + it.toString(16) + " ($it)" } ?: tr("– (erst nach Verbinden)", "– (after connecting)"))
            Spacer(Modifier.height(6.dp))
            Text(
                tr("Firmware-Updates kann OpenDrive nicht selbst aufspielen. Das Update-Verfahren der Original-App ist nicht offengelegt, und ein abgebrochenes oder falsches Update kann ein Auto dauerhaft unbrauchbar machen. ", "OpenDrive cannot install firmware updates itself. The original app's update method is not documented, and an interrupted or wrong update can permanently brick a car. ") +
                    tr("Updates macht die offizielle App „Overdrive“ automatisch beim Verbinden. Danach funktioniert das Auto ganz normal wieder mit OpenDrive.", "The official “Overdrive” app installs updates automatically when it connects. Afterwards the car works with OpenDrive as usual."),
                color = Neon.Muted, style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun CareCard() {
    NeonCard(Modifier.fillMaxWidth(), glow = Neon.Stroke) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle(tr("Akku-Pflege", "Battery care"))
            Spacer(Modifier.height(6.dp))
            listOf(
                tr("In den Autos stecken Lithium-Polymer-Akkus. Die haben keinen Memory-Effekt. Mehrmaliges Laden und Leerfahren „trainiert“ sie nicht, sondern nutzt sie zusätzlich ab.", "The cars use lithium polymer batteries. They have no memory effect. Charging and running them down repeatedly does not “train” them, it only wears them out more."),
                tr("Am meisten schadet Tiefentladung: ein Auto wochenlang leer liegen lassen. Dann fällt die Spannung so weit, dass der Akku keine Ladung mehr annimmt.", "Deep discharge does the most harm: leaving a car empty for weeks. The voltage then falls so far that the battery no longer takes a charge."),
                tr("Für die Lagerung: halb voll laden (etwa 3,8 V) und nicht auf dem Ladegerät stehen lassen. Alle paar Monate kurz nachladen.", "For storage: charge to about half (around 3.8 V) and don't leave it on the charger. Top up briefly every few months."),
                tr("Ein Laufzeit-Test pro Auto reicht, um die Kapazität zu sehen. Hält ein Auto nur noch wenige Minuten, hilft nur ein neuer Akku.", "One runtime test per car is enough to see its capacity. If a car lasts only a few minutes, only a new battery helps."),
            ).forEach { t ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text("•", color = Neon.Violet, modifier = Modifier.width(14.dp))
                    Text(t, color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
