package de.schwen.openoverdrive.ui.screens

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
            ScreenHeader("Werkstatt", car?.let { "${it.displayName} prüfen" } ?: "Auto auswählen", onBack)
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
                            Text("Suche nach Autos …", color = Neon.Text, style = MaterialTheme.typography.titleLarge)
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
                    c.isReady -> c.batteryMv?.let { volts(it) } ?: c.batteryPct?.let { "$it %" } ?: "verbunden"
                    c.link == LinkStatus.FAILED -> "Fehler"
                    c.link == LinkStatus.CONNECTING || c.link == LinkStatus.RECONNECTING -> "verbinde"
                    else -> "getrennt"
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
                SectionTitle("Akku", Modifier.weight(1f))
                if (!car.isReady) StatusChip("Getrennt", Neon.Red)
                if (onCharger) StatusChip("Auf Lader", Neon.Cyan)
                if (car.lowBattery) { Spacer(Modifier.width(6.dp)); StatusChip("Meldet: schwach", Neon.Red) }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(volts(car.batteryMv), fontSize = 44.sp, fontWeight = FontWeight.Black, color = mvColor)
                Spacer(Modifier.width(12.dp))
                Text(
                    if (onCharger) "Ladespannung" else car.batteryPct?.let { "ca. $it %" } ?: "",
                    color = Neon.Muted, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Text(
                if (onCharger) "Auf dem Ladegerät zeigt das Auto die Ladespannung. Ob der Akku gut ist, sieht man erst beim Belastungstest abseits vom Lader."
                else "Voll ≈ 4,2 V · leer ≈ 3,5 V. Unter Last sinkt die Spannung etwas, bei kaputten Akkus sehr stark.",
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
                        NeonButton("Ladestation-Test (1 min)", icon = Icons.Outlined.BatteryChargingFull, brush = Neon.coolGradient, modifier = Modifier.fillMaxWidth()) { Workshop.startChargeTest(car.address) }
                        Text("Prüft, ob das Auto Ladekontakt hat und der Akku Strom annimmt.", color = Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                        Spacer(Modifier.height(10.dp))
                    }
                    NeonButton("Belastungstest (30 s)", icon = Icons.Outlined.PlayArrow, enabled = blocker == null, modifier = Modifier.fillMaxWidth()) { Workshop.startTest(car.address) }
                    Text(
                        blocker ?: "Stell das Auto auf die Strecke. Es misst im Stand, fährt 20 Sekunden und hält wieder an. Schaltet es dabei ab, wird das als Ergebnis gespeichert.",
                        color = if (blocker != null) Neon.Amber else Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp)
                    )
                    if (!onCharger) {
                        Spacer(Modifier.height(8.dp))
                        GhostButton("Laufzeit-Test (bis 30 min)", icon = Icons.Outlined.Timer, color = Neon.Violet, modifier = Modifier.fillMaxWidth()) { Workshop.startRuntimeTest(car.address) }
                        Text("Fährt gemütlich Runden, bis der Akku leer ist, und misst, wie lange er hält. Das ist der beste Test für die Akku-Kapazität.", color = Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                        Spacer(Modifier.height(8.dp))
                        GhostButton("Ladestation-Test (1 min)", icon = Icons.Outlined.BatteryChargingFull, color = Neon.Cyan, modifier = Modifier.fillMaxWidth()) { Workshop.startChargeTest(car.address) }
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
        GhostButton("Abbrechen", color = Neon.Magenta, modifier = Modifier.fillMaxWidth()) { Workshop.cancelTest() }
        return
    }
    val v = t.verdict ?: BatteryVerdict.NO_DATA
    val col = loadColor(v)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(col.copy(alpha = 0.12f)).padding(12.dp)) {
        Text(v.label.uppercase(), color = col, style = MaterialTheme.typography.titleLarge)
        Text(v.text, color = Neon.Text, style = MaterialTheme.typography.bodyMedium)
        t.shutdownAfterS?.let { Text("Abgeschaltet nach $it s Fahrt" + (t.lastMv?.let { mv -> ", zuletzt ${volts(mv)}" } ?: ""), color = col, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp)) }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Measure("Stand", volts(t.restMv), Modifier.weight(1f))
            Measure("Last Ø", volts(t.loadAvgMv), Modifier.weight(1f))
            Measure("Last min", volts(t.loadMinMv), Modifier.weight(1f))
            Measure("Danach", volts(t.recoverMv), Modifier.weight(1f))
        }
        t.sagMv?.let { Text("Einbruch unter Last: $it mV", color = Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp)) }
        if (v != BatteryVerdict.NOT_MOVING) Text("Gespeichert im Verlauf.", color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
    }
    Spacer(Modifier.height(8.dp))
    GhostButton("Schließen", color = Neon.Muted, modifier = Modifier.fillMaxWidth()) { Workshop.cancelTest() }
}

@Composable
private fun RuntimeView(t: RuntimeTest) {
    val mmss = "%d:%02d".format(t.elapsedS / 60, t.elapsedS % 60)
    if (!t.done) {
        // The app stops all cars when it goes to the background, so keep the screen on during the test.
        val view = androidx.compose.ui.platform.LocalView.current
        DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
        Text("Laufzeit-Test läuft: $mmss" + (t.lastMv?.let { " · ${volts(it)}" } ?: ""), color = Neon.Violet, style = MaterialTheme.typography.titleMedium)
        Text("Stoppt automatisch bei 3,55 V unter Last, wenn das Auto abschaltet, oder nach 30 Minuten. Der Bildschirm bleibt dabei an. Lass die App offen.", color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(8.dp))
        GhostButton("Abbrechen", color = Neon.Magenta, modifier = Modifier.fillMaxWidth()) { Workshop.cancelTest() }
        return
    }
    val v = t.verdict ?: BatteryVerdict.NO_DATA
    val col = loadColor(v)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(col.copy(alpha = 0.12f)).padding(12.dp)) {
        Text("LAUFZEIT $mmss", color = col, style = MaterialTheme.typography.titleLarge)
        Text(v.label + (t.endReason?.let { " · $it" } ?: ""), color = Neon.Text, style = MaterialTheme.typography.bodyMedium)
        Text("Faustregel: über 15 Minuten gut, 8 bis 15 Minuten schwach, darunter verschlissen.", color = Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Measure("Start", volts(t.startMv), Modifier.weight(1f))
            Measure("Ende", volts(t.lastMv), Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(8.dp))
    GhostButton("Schließen", color = Neon.Muted, modifier = Modifier.fillMaxWidth()) { Workshop.cancelTest() }
}

@Composable
private fun ChargeView(t: ChargeTest) {
    if (!t.done) {
        Text("Ladestation-Test läuft …" + (t.onCharger?.let { if (it) " · Ladekontakt erkannt" else " · kein Ladekontakt" } ?: ""), color = Neon.Cyan, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(progress = { t.progress }, color = Neon.Cyan, trackColor = Neon.Surface2, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
        Spacer(Modifier.height(8.dp))
        GhostButton("Abbrechen", color = Neon.Magenta, modifier = Modifier.fillMaxWidth()) { Workshop.cancelTest() }
        return
    }
    val v = t.verdict ?: ChargeVerdict.NO_DATA
    val col = chargeColor(v)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(col.copy(alpha = 0.12f)).padding(12.dp)) {
        Text(v.label.uppercase(), color = col, style = MaterialTheme.typography.titleLarge)
        Text(v.text, color = Neon.Text, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Measure("Anfang", volts(t.startMv), Modifier.weight(1f))
            Measure("Ende", volts(t.endMv), Modifier.weight(1f))
            Measure("Anstieg", t.slopeMvPerMin?.let { "$it mV/min" } ?: "–", Modifier.weight(1.3f))
        }
    }
    Spacer(Modifier.height(8.dp))
    GhostButton("Schließen", color = Neon.Muted, modifier = Modifier.fillMaxWidth()) { Workshop.cancelTest() }
}

@Composable
private fun HistoryCard(car: CarState) {
    val all by BatteryHistory.all.collectAsState()
    val list = all[car.address].orEmpty()
    val sum = BatteryHistory.summary(list)
    NeonCard(Modifier.fillMaxWidth(), glow = sum?.overall?.let { loadColor(it) } ?: Neon.Stroke) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle("Verlauf (gespeichert)")
            Spacer(Modifier.height(6.dp))
            if (sum == null) {
                Text("Noch keine Messungen. Jeder Test und jeder Verbindungsabbruch wird hier gespeichert, auch über Neuverbindungen und App-Neustarts hinweg.", color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            sum.overall?.let { o ->
                Text("Gesamturteil: ${o.label}", color = loadColor(o), style = MaterialTheme.typography.titleLarge)
            }
            DiagRow("Belastungstests", "${sum.loadTests}" + if (sum.shutdownsInTest > 0) " (${sum.shutdownsInTest}× abgeschaltet)" else "")
            sum.avgShutdownAfterS?.let { DiagRow("Hält unter Last", "Ø $it s") }
            sum.lastRuntimeMin?.let { DiagRow("Laufzeit zuletzt", "%.1f min".format(it)) }
            sum.avgSagMv?.let { DiagRow("Einbruch unter Last", "Ø $it mV") }
            DiagRow("Abbrüche beim Fahren", "${sum.drops}")
            sum.lastMv?.let { DiagRow("Zuletzt gemessen", volts(it)) }
            Spacer(Modifier.height(8.dp))
            list.asReversed().take(12).forEach { r -> HistoryRow(r) }
            Spacer(Modifier.height(8.dp))
            GhostButton("Verlauf dieses Autos löschen", color = Neon.Magenta, modifier = Modifier.fillMaxWidth()) { BatteryHistory.clear(car.address) }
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
                "Belastung: ${v.label}",
                if (v == BatteryVerdict.SHUTDOWN) "nach ${r.dropAfterS ?: "?"} s abgeschaltet" + (r.restMv?.let { ", Stand ${volts(it)}" } ?: "")
                else "Stand ${volts(r.restMv)} → Last ${volts(r.loadAvgMv)}",
                loadColor(v),
            )
        }
        "runtime" -> {
            val v = r.verdict?.let { runCatching { BatteryVerdict.valueOf(it) }.getOrNull() } ?: BatteryVerdict.NO_DATA
            val sec = r.dropAfterS ?: 0
            Triple("Laufzeit: %d:%02d min".format(sec / 60, sec % 60), "${v.label} · ${volts(r.startMv)} → ${volts(r.endMv)}", loadColor(v))
        }
        "charge" -> {
            val v = r.verdict?.let { runCatching { ChargeVerdict.valueOf(it) }.getOrNull() } ?: ChargeVerdict.NO_DATA
            Triple("Lader: ${v.label}", "${volts(r.startMv)} → ${volts(r.endMv)}" + (r.slopeMvPerMin?.let { ", $it mV/min" } ?: ""), chargeColor(v))
        }
        else -> Triple(
            "Verbindung abgerissen",
            (if (r.verdict == "ON_CHARGER") "auf dem Lader" else if ((r.speedMmps ?: 0) > 100) "während der Fahrt" else "im Stand") + (r.lastMv?.let { ", zuletzt ${volts(it)}" } ?: ""),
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
            Text("Messwerte kommen alle 2 Sekunden …", color = Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.Center))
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
        Text("4,2 V", color = Neon.Green.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp))
        Text("3,6 V", color = Neon.Red.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp))
    }
}

// ------------------------------------------------------------------ controls

@Composable
private fun ControlCard(car: CarState) {
    var speed by remember(car.address) { mutableFloatStateOf(0f) }
    LaunchedEffect(car.address) { speed = 0f }
    NeonCard(Modifier.fillMaxWidth(), glow = Neon.Violet) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle("Fahren & Lenken")
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${car.speedMmps / 10}", fontSize = 36.sp, fontWeight = FontWeight.Black, color = Neon.Text)
                Text(" cm/s gemessen", color = Neon.Muted, modifier = Modifier.padding(bottom = 6.dp))
                Spacer(Modifier.weight(1f))
                Text("Ziel ${(speed).toInt() / 10} cm/s", color = Neon.Violet, modifier = Modifier.padding(bottom = 6.dp))
            }
            Slider(
                value = speed,
                onValueChange = { speed = it },
                onValueChangeFinished = { Fleet.setSpeed(car.address, speed.toInt()) },
                valueRange = 0f..1200f,
                colors = SliderDefaults.colors(thumbColor = Neon.Violet, activeTrackColor = Neon.Violet)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Langsam" to 300f, "Mittel" to 600f, "Schnell" to 1000f).forEach { (label, v) ->
                    GhostButton(label, color = Neon.Violet, modifier = Modifier.weight(1f)) { speed = v; Fleet.setSpeed(car.address, v.toInt()) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigPad(Icons.AutoMirrored.Outlined.ArrowBack, "Links", Neon.Cyan, Modifier.weight(1f)) { Fleet.shiftLane(car.address, -1) }
                BigPad(Icons.Outlined.UTurnLeft, "Wenden", Neon.Amber, Modifier.weight(1f)) { Fleet.uTurn(car.address) }
                BigPad(Icons.AutoMirrored.Outlined.ArrowForward, "Rechts", Neon.Cyan, Modifier.weight(1f)) { Fleet.shiftLane(car.address, +1) }
            }
            Spacer(Modifier.height(10.dp))
            NeonButton("Stopp", icon = Icons.Outlined.Stop, brush = Neon.warmGradient, modifier = Modifier.fillMaxWidth()) { speed = 0f; Fleet.brake(car.address) }
            Text("Spurwechsel und Wenden funktionieren nur, während das Auto auf der Strecke fährt.", color = Neon.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun LightCard(car: CarState) {
    NeonCard(Modifier.fillMaxWidth(), glow = Color(car.lightColor)) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle("Licht")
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
                    ) { if (c == 0xFF000000) Text("aus", color = Neon.Muted, fontSize = 9.sp) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(if (car.headlights) "Scheinwerfer aus" else "Scheinwerfer an", icon = Icons.Outlined.Lightbulb, color = Neon.Amber, modifier = Modifier.weight(1f)) {
                    Fleet.setLights(car.address, car.lightColor, !car.headlights)
                }
                GhostButton("Blinken", icon = Icons.Outlined.FlashOn, color = Neon.Magenta, modifier = Modifier.weight(1f)) { Fleet.flash(car.address) }
            }
        }
    }
}

// --------------------------------------------------------------- diagnosis

@Composable
private fun OfflineCard(car: CarState) {
    NeonCard(Modifier.fillMaxWidth(), glow = statusColor(car)) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle("Nicht verbunden")
            Spacer(Modifier.height(6.dp))
            Text(
                when (car.link) {
                    LinkStatus.CONNECTING, LinkStatus.RECONNECTING -> "Verbinde gerade …"
                    LinkStatus.FAILED -> car.lastError ?: "Verbindung fehlgeschlagen."
                    else -> "Verbinde das Auto, um Akku, Fahren und Licht zu testen. Akku-Hinweise aus dem Funksignal siehst du unten auch ohne Verbindung."
                },
                color = Neon.Text, style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(10.dp))
            NeonButton(
                if (car.link == LinkStatus.FAILED) "Nochmal verbinden" else "Verbinden", icon = Icons.Outlined.Link,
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
            SectionTitle("Diagnose")
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Signal", color = Neon.Muted, modifier = Modifier.width(150.dp))
                SignalBars(car.rssi)
                Spacer(Modifier.width(6.dp))
                Text(car.rssi?.let { "$it dBm" } ?: "–", color = Neon.Text)
            }
            DiagRow("Zuletzt gesehen", ageS?.let { if (it < 3) "gerade eben" else "vor $it s" } ?: "–")
            DiagRow("Funk meldet Akku", when {
                car.advLowBattery == true -> "schwach"
                car.advFullBattery == true -> "voll"
                car.advLowBattery == false -> "normal"
                else -> "–"
            })
            DiagRow("Funk meldet Lader", when (car.advOnCharger) { true -> "steht auf Lader"; false -> "nein"; null -> "–" })
            DiagRow("Verbindungsversuche", "${car.connectAttempts} (davon ${car.connectFailures} fehlgeschlagen)")
            DiagRow("Abbrüche", "${car.drops}")
            DiagRow("Verbindungsdauer", car.lastConnectMs?.let { "%.1f s".format(it / 1000f) } ?: "–")
            car.lastError?.let { DiagRow("Letzter Fehler", it) }
            DiagRow("Firmware", (car.firmware ?: car.advVersion)?.let { "0x" + it.toString(16) } ?: "–")
            DiagRow("Modell", car.model?.let { "${it.name} (${car.modelId})" } ?: car.modelId?.toString() ?: "unbekannt")
            DiagRow("Adresse", if (Sim.isSim(car.address)) "Demo-Auto" else car.address)
            DiagRow("Empfangene Nachrichten", "${car.packets}")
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
            SectionTitle("Ein Auto taucht gar nicht auf?")
            Spacer(Modifier.height(6.dp))
            listOf(
                "Auto vom Ladegerät nehmen. Erst ohne Lader wacht es richtig auf und sendet.",
                "Kurz wieder auf den Lader stellen und herunternehmen. Das startet das Auto neu.",
                "Leuchtet am Auto beim Laden nichts, ist der Akku oft tief entladen. Kontakte unten am Auto und am Lader mit einem Wattestäbchen und etwas Alkohol reinigen und mehrere Stunden laden.",
                "Bleibt das Auto trotzdem stumm oder fällt nach wenigen Sekunden aus, ist der Akku meist verschlissen. Dann hilft ein neuer Akku.",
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
            DiagRow("Version im Auto", fw?.let { "0x" + it.toString(16) + " ($it)" } ?: "– (erst nach Verbinden)")
            Spacer(Modifier.height(6.dp))
            Text(
                "Firmware-Updates kann OpenDrive nicht selbst aufspielen. Das Update-Verfahren der Original-App ist nicht offengelegt, und ein abgebrochenes oder falsches Update kann ein Auto dauerhaft unbrauchbar machen. " +
                    "Updates macht die offizielle App „Overdrive“ automatisch beim Verbinden. Danach funktioniert das Auto ganz normal wieder mit OpenDrive.",
                color = Neon.Muted, style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun CareCard() {
    NeonCard(Modifier.fillMaxWidth(), glow = Neon.Stroke) {
        Column(Modifier.padding(14.dp)) {
            SectionTitle("Akku-Pflege")
            Spacer(Modifier.height(6.dp))
            listOf(
                "In den Autos stecken Lithium-Polymer-Akkus. Die haben keinen Memory-Effekt. Mehrmaliges Laden und Leerfahren „trainiert“ sie nicht, sondern nutzt sie zusätzlich ab.",
                "Am meisten schadet Tiefentladung: ein Auto wochenlang leer liegen lassen. Dann fällt die Spannung so weit, dass der Akku keine Ladung mehr annimmt.",
                "Für die Lagerung: halb voll laden (etwa 3,8 V) und nicht auf dem Ladegerät stehen lassen. Alle paar Monate kurz nachladen.",
                "Ein Laufzeit-Test pro Auto reicht, um die Kapazität zu sehen. Hält ein Auto nur noch wenige Minuten, hilft nur ein neuer Akku.",
            ).forEach { t ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text("•", color = Neon.Violet, modifier = Modifier.width(14.dp))
                    Text(t, color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
