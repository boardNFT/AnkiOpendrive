package de.schwen.openoverdrive.ui.screens

import de.schwen.openoverdrive.tr
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.schwen.openoverdrive.fleet.BotLevel
import de.schwen.openoverdrive.fleet.CarState
import de.schwen.openoverdrive.fleet.Fleet
import de.schwen.openoverdrive.fleet.Race
import de.schwen.openoverdrive.fleet.Racer
import de.schwen.openoverdrive.fleet.TrackStore
import de.schwen.openoverdrive.fleet.TrackTracker
import de.schwen.openoverdrive.fleet.formatMs
import de.schwen.openoverdrive.ui.components.Backdrop
import de.schwen.openoverdrive.ui.components.CarGlyph
import de.schwen.openoverdrive.ui.components.MapMarker
import de.schwen.openoverdrive.ui.components.NeonButton
import de.schwen.openoverdrive.ui.components.NeonCard
import de.schwen.openoverdrive.ui.components.SectionTitle
import de.schwen.openoverdrive.ui.components.ThrottleSlider
import de.schwen.openoverdrive.ui.components.TrackMap
import de.schwen.openoverdrive.ui.theme.Neon
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.sample

/** Role of a car in the race setup: null = not racing, "me" = human, otherwise bot level name. */
private const val ROLE_OFF = "off"
private const val ROLE_ME = "me"

@Composable
fun RaceScreen(onBack: () -> Unit, onGarage: () -> Unit) {
    val race by Race.state.collectAsState()
    val cars by Fleet.cars.collectAsState()
    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            ScreenHeader(tr("Rennen", "Race"), when (race.phase) {
                Race.Phase.SETUP -> tr("Startaufstellung", "Starting grid")
                Race.Phase.COUNTDOWN -> tr("Gleich geht's los", "Get ready")
                Race.Phase.RUNNING -> tr("${race.laps} Runden", "${race.laps} laps")
                Race.Phase.FINISHED -> tr("Zieleinlauf", "Finish")
            }, onBack = { Race.abort(); onBack() })
            when (race.phase) {
                Race.Phase.SETUP -> RaceSetup(cars, onGarage)
                Race.Phase.COUNTDOWN, Race.Phase.RUNNING -> RaceLive(race, cars)
                Race.Phase.FINISHED -> Podium(race, cars)
            }
        }
    }
}

@Composable
private fun RaceSetup(cars: Map<String, CarState>, onGarage: () -> Unit) {
    val ready = cars.values.filter { it.isReady }.sortedBy { it.displayName }
    val roles = remember { mutableStateMapOf<String, String>() }
    var laps by remember { mutableIntStateOf(Race.state.value.laps) }
    // Default: first car is the player, all others are bots.
    ready.forEachIndexed { i, c -> if (roles[c.address] == null) roles[c.address] = if (i == 0) ROLE_ME else BotLevel.PRO.name }

    if (ready.isEmpty()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            de.schwen.openoverdrive.ui.components.NoCarsHint(tr("Für ein Rennen brauchst du mindestens ein verbundenes Auto.", "A race needs at least one connected car."), onGarage)
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SectionTitle(tr("Fahrer", "Drivers"))
            Spacer(Modifier.height(8.dp))
            ready.forEach { c ->
                NeonCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), glow = carColor(c)) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(72.dp).height(36.dp)) {
                                CarGlyph(carColor(c), c.model?.accent ?: Neon.Text, truck = c.isTruck, modelId = c.modelId, modifier = Modifier.fillMaxSize())
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(c.displayName, style = MaterialTheme.typography.titleLarge, color = Neon.Text)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val options = listOf(ROLE_OFF to tr("Aus", "Off"), ROLE_ME to tr("Ich", "Me")) + BotLevel.values().map { it.name to tr("KI ${it.label}", "AI ${it.label}") }
                            options.forEach { (key, label) ->
                                val sel = roles[c.address] == key
                                val col = when (key) { ROLE_OFF -> Neon.Muted; ROLE_ME -> Neon.Cyan; else -> Neon.Magenta }
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) col.copy(alpha = 0.22f) else Color.Transparent)
                                        .border(1.dp, if (sel) col else Neon.Stroke, RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (key == ROLE_ME) roles.keys.toList().forEach { k -> if (roles[k] == ROLE_ME) roles[k] = BotLevel.PRO.name }
                                            roles[c.address] = key
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) { Text(label, color = if (sel) col else Neon.Muted, style = MaterialTheme.typography.labelLarge) }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            SectionTitle(tr("Runden", "Laps"))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 5, 10, 20).forEach { n ->
                    val sel = laps == n
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) Neon.Amber.copy(alpha = 0.22f) else Neon.Surface)
                            .border(1.dp, if (sel) Neon.Amber else Neon.Stroke, RoundedCornerShape(14.dp))
                            .clickable { laps = n },
                        contentAlignment = Alignment.Center
                    ) { Text("$n", style = MaterialTheme.typography.titleLarge, color = if (sel) Neon.Amber else Neon.Text) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                tr("Stell alle Autos kurz hinter die Startlinie. Gezählt wird jede Überfahrt der Ziellinie. Die KI-Fahrer passen ihr Tempo an, damit es spannend bleibt.", "Put all cars just behind the start line. Every crossing of the finish line counts. The AI drivers adjust their speed to keep it exciting."),
                color = Neon.Muted, style = MaterialTheme.typography.bodyMedium
            )
        }
        val racers = ready.mapNotNull { c ->
            when (val r = roles[c.address]) {
                null, ROLE_OFF -> null
                ROLE_ME -> Racer(c.address, null)
                else -> Racer(c.address, BotLevel.valueOf(r))
            }
        }
        NeonButton(
            if (racers.isEmpty()) tr("Mindestens ein Fahrer", "At least one driver") else tr("Start! (${racers.size} Fahrer)", "Start! (${racers.size} drivers)"),
            icon = Icons.Outlined.Flag,
            enabled = racers.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            onClick = { Race.configure(racers, laps); Race.start() }
        )
    }
}

@OptIn(FlowPreview::class)
@Composable
internal fun RaceLive(race: Race.State, cars: Map<String, CarState>) {
    val progress by TrackTracker.progress.collectAsState()
    val track by TrackStore.track.collectAsState()
    val haptic = LocalHapticFeedback.current
    val me = race.humans.firstOrNull()?.address
    val maxSpeed by Fleet.maxSpeed.collectAsState()
    val elapsed = race.goMs?.let { race.nowMs - it }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Timer
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(formatMs(elapsed ?: 0L), style = MaterialTheme.typography.displayMedium, color = Neon.Text)
                Spacer(Modifier.weight(1f))
                me?.let { Text(tr("Runde ${(Race.lapsOf(it) + 1).coerceAtMost(race.laps)}/${race.laps}", "Lap ${(Race.lapsOf(it) + 1).coerceAtMost(race.laps)}/${race.laps}"), style = MaterialTheme.typography.titleLarge, color = Neon.Amber) }
            }
            Spacer(Modifier.height(8.dp))
            // Standings
            val standings = race.racers.sortedWith(
                compareBy<Racer> { it.place ?: Int.MAX_VALUE }
                    .thenByDescending { progress[it.address]?.totalPieces ?: 0 }
            )
            NeonCard(Modifier.fillMaxWidth(), glow = Neon.Amber) {
                Column(Modifier.padding(10.dp)) {
                    standings.forEachIndexed { i, r ->
                        val c = cars[r.address]
                        val p = progress[r.address]
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}", style = MaterialTheme.typography.titleLarge, color = placeColor(i + 1), modifier = Modifier.width(28.dp))
                            Box(Modifier.size(12.dp).clip(CircleShape).background(c?.let { carColor(it) } ?: Neon.Muted))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    (c?.displayName ?: r.address) + if (r.bot != null) tr("  · KI ${r.bot.label}", "  · AI ${r.bot.label}") else tr("  · Du", "  · You"),
                                    color = Neon.Text, style = MaterialTheme.typography.titleMedium
                                )
                                Text(tr("Letzte ${formatMs(p?.lastLapMs)} · Beste ${formatMs(p?.bestLapMs)}", "Last ${formatMs(p?.lastLapMs)} · Best ${formatMs(p?.bestLapMs)}"), color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
                            }
                            Text(
                                if (r.finishedAtMs != null) tr("ZIEL", "FINISH") else "${Race.lapsOf(r.address)}/${race.laps}",
                                color = if (r.finishedAtMs != null) Neon.Green else Neon.Text, style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    track?.let { t ->
                        val markers = race.racers.mapNotNull { r ->
                            val c = cars[r.address] ?: return@mapNotNull null
                            progress[r.address]?.index?.let { MapMarker(r.address, it, carColor(c)) }
                        }
                        NeonCard(Modifier.fillMaxWidth().weight(1f), glow = Neon.Green) {
                            TrackMap(t, markers, Modifier.fillMaxSize().padding(8.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                    } ?: Spacer(Modifier.weight(1f))
                    if (me != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BigPad(Icons.AutoMirrored.Outlined.ArrowBack, tr("Links", "Left"), Neon.Cyan, Modifier.weight(1f)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); Fleet.shiftLane(me, -1)
                            }
                            BigPad(Icons.AutoMirrored.Outlined.ArrowForward, tr("Rechts", "Right"), Neon.Cyan, Modifier.weight(1f)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); Fleet.shiftLane(me, +1)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    NeonButton(tr("Abbrechen", "Cancel"), icon = Icons.Outlined.Stop, brush = Neon.warmGradient, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) { Race.abort() }
                }
                if (me != null) {
                    Spacer(Modifier.width(12.dp))
                    var throttle by remember { mutableFloatStateOf(0f) }
                    val running = race.phase == Race.Phase.RUNNING
                    val myDone = race.racers.firstOrNull { it.address == me }?.finishedAtMs != null
                    LaunchedEffect(me, running, myDone) {
                        if (!running || myDone) { throttle = 0f; return@LaunchedEffect }
                        snapshotFlow { throttle }.sample(80).distinctUntilChanged().collect { v ->
                            Fleet.setSpeed(me, (v * maxSpeed).toInt())
                        }
                    }
                    ThrottleSlider(throttle, { if (running && !myDone) throttle = it }, Modifier.width(92.dp).fillMaxHeight().padding(bottom = 10.dp), color = cars[me]?.let { carColor(it) } ?: Neon.Cyan)
                }
            }
        }
        if (race.phase == Race.Phase.COUNTDOWN) CountdownOverlay(race.countdown)
    }
}

@Composable
private fun CountdownOverlay(n: Int) {
    val scale by animateFloatAsState(if (n % 2 == 0) 1.15f else 1f, tween(300), label = "cd")
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (i in 3 downTo 1) {
                    val on = n <= i
                    val col = if (i == 1) Neon.Amber else Neon.Red
                    Box(Modifier.size(34.dp).clip(CircleShape).background(if (on) col else Neon.Surface2).border(2.dp, col, CircleShape))
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("$n", fontSize = 140.sp, fontWeight = FontWeight.Black, color = Neon.Text, modifier = Modifier.scale(scale))
        }
    }
}

internal fun placeColor(place: Int): Color = when (place) {
    1 -> Color(0xFFFFD54A)
    2 -> Color(0xFFCBD5E1)
    3 -> Color(0xFFE59E6B)
    else -> Neon.Muted
}

@Composable
private fun Podium(race: Race.State, cars: Map<String, CarState>) {
    val progress by TrackTracker.progress.collectAsState()
    val ranked = race.racers.sortedBy { it.place ?: Int.MAX_VALUE }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().height(230.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                val order = listOf(1, 0, 2) // silver, gold, bronze
                order.forEach { idx ->
                    val r = ranked.getOrNull(idx)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (r != null) {
                            val c = cars[r.address]
                            Box(Modifier.fillMaxWidth().height(44.dp)) {
                                CarGlyph(c?.let { carColor(it) } ?: Neon.Muted, c?.model?.accent ?: Neon.Text, truck = c?.isTruck ?: false, modelId = c?.modelId, modifier = Modifier.fillMaxSize())
                            }
                            Text(c?.displayName ?: "?", color = Neon.Text, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text(formatMs(r.finishedAtMs?.let { f -> race.goMs?.let { f - it } }), color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(6.dp))
                        }
                        val h: Dp = when (idx) { 0 -> 120.dp; 1 -> 88.dp; else -> 64.dp }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(h)
                                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                                .background(Brush.verticalGradient(listOf(placeColor(idx + 1), placeColor(idx + 1).copy(alpha = 0.25f)))),
                            contentAlignment = Alignment.TopCenter
                        ) { Text("${idx + 1}", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Color(0xFF0B1022)) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            SectionTitle(tr("Ergebnis", "Result"))
            Spacer(Modifier.height(8.dp))
            ranked.forEach { r ->
                val c = cars[r.address]
                val p = progress[r.address]
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.place ?: "-"}", style = MaterialTheme.typography.titleLarge, color = placeColor(r.place ?: 9), modifier = Modifier.width(32.dp))
                    Column(Modifier.weight(1f)) {
                        Text((c?.displayName ?: "?") + if (r.bot != null) tr(" · KI ${r.bot.label}", " · AI ${r.bot.label}") else tr(" · Du", " · You"), color = Neon.Text, style = MaterialTheme.typography.titleMedium)
                        Text(tr("Beste Runde ${formatMs(p?.bestLapMs)} · ${p?.lapTimes?.size ?: 0} Runden", "Best lap ${formatMs(p?.bestLapMs)} · ${p?.lapTimes?.size ?: 0} laps"), color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Text(formatMs(r.finishedAtMs?.let { f -> race.goMs?.let { f - it } }), color = Neon.Text, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeonButton(tr("Revanche", "Rematch"), icon = Icons.Outlined.Replay, modifier = Modifier.weight(1f)) { Race.start() }
            NeonButton(tr("Neues Rennen", "New race"), brush = Neon.coolGradient, modifier = Modifier.weight(1f)) { Race.reset() }
        }
    }
}
