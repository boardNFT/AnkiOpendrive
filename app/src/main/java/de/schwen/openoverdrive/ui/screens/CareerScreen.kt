package de.schwen.openoverdrive.ui.screens

import de.schwen.openoverdrive.tr
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.schwen.openoverdrive.fleet.Career
import de.schwen.openoverdrive.fleet.CareerResult
import de.schwen.openoverdrive.fleet.CarState
import de.schwen.openoverdrive.fleet.Chapter
import de.schwen.openoverdrive.fleet.Fleet
import de.schwen.openoverdrive.fleet.Mission
import de.schwen.openoverdrive.fleet.Race
import de.schwen.openoverdrive.fleet.formatMs
import de.schwen.openoverdrive.ui.components.Backdrop
import de.schwen.openoverdrive.ui.components.CarGlyph
import de.schwen.openoverdrive.ui.components.GhostButton
import de.schwen.openoverdrive.ui.components.NeonButton
import de.schwen.openoverdrive.ui.components.NeonCard
import de.schwen.openoverdrive.ui.components.SectionTitle
import de.schwen.openoverdrive.ui.theme.Neon

@Composable
fun CareerScreen(onBack: () -> Unit, onGarage: () -> Unit) {
    val active by Career.active.collectAsState()
    val result by Career.result.collectAsState()
    val race by Race.state.collectAsState()
    val cars by Fleet.cars.collectAsState()
    val stars by Career.stars.collectAsState()
    var briefing by remember { mutableStateOf<Mission?>(null) }

    val inRace = active != null && (race.phase == Race.Phase.COUNTDOWN || race.phase == Race.Phase.RUNNING)
    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            val subtitle = when {
                inRace -> active?.let { tr("Mission ${it.id} · ${it.title}", "Mission ${it.id} · ${it.title}") }
                result != null -> tr("Auswertung", "Result")
                briefing != null -> "Briefing"
                else -> tr("${stars.values.sum()} von ${Career.maxStars} Sternen", "${stars.values.sum()} of ${Career.maxStars} stars")
            }
            ScreenHeader(tr("Karriere", "Career"), subtitle, onBack = {
                when {
                    active != null -> Career.leave()
                    briefing != null -> briefing = null
                    else -> onBack()
                }
            })
            val r = result
            val b = briefing
            when {
                inRace -> RaceLive(race, cars)
                r != null -> ResultView(r, stars,
                    onRetry = { Career.leave(); briefing = r.mission },
                    onNext = { Career.leave(); briefing = Career.next(r.mission) },
                    onMap = { Career.leave(); briefing = null })
                b != null -> Briefing(b, cars, onGarage) { me, others -> Career.start(b, me, others) }
                else -> ChapterList(stars) { briefing = it }
            }
        }
    }
}

@Composable
private fun ChapterList(stars: Map<String, Int>, onPick: (Mission) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text(
            tr("Drei Ligen, drei Rivalen. Jeder Sieg schaltet die nächste Mission frei.", "Three leagues, three rivals. Every win unlocks the next mission."),
            color = Neon.Muted, style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(16.dp))
        Career.chapters.forEach { ch ->
            ChapterCard(ch, stars, onPick)
            Spacer(Modifier.height(16.dp))
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ChapterCard(ch: Chapter, stars: Map<String, Int>, onPick: (Mission) -> Unit) {
    val rivalColor = Color(ch.rival.colorArgb)
    val unlocked = Career.isUnlocked(ch.missions.first())
    NeonCard(Modifier.fillMaxWidth(), glow = if (unlocked) rivalColor else Neon.Stroke) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RivalBadge(ch.rival.name, rivalColor, 52)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("KAPITEL ${ch.id}", "CHAPTER ${ch.id}"), style = MaterialTheme.typography.labelSmall, color = rivalColor)
                    Text(ch.name, style = MaterialTheme.typography.titleLarge, color = Neon.Text)
                    Text(tr("Rivale: ${ch.rival.name} · ${ch.rival.title}", "Rival: ${ch.rival.name} · ${ch.rival.title}"), style = MaterialTheme.typography.labelSmall, color = Neon.Muted)
                }
                Text("${ch.missions.sumOf { stars[it.id] ?: 0 }}/${ch.missions.size * 3}", color = Neon.Amber, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(12.dp))
            ch.missions.forEach { m ->
                val open = Career.isUnlocked(m)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Neon.Surface2.copy(alpha = if (open) 1f else 0.4f))
                        .clickable(enabled = open) { onPick(m) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(m.id, color = if (open) rivalColor else Neon.Muted, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(40.dp))
                    Column(Modifier.weight(1f)) {
                        Text(m.title, color = if (open) Neon.Text else Neon.Muted, style = MaterialTheme.typography.titleMedium)
                        Text(tr("${m.laps} Runden · ${m.bots.size} Gegner", "${m.laps} laps · ${m.bots.size} opponents"), color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    if (open) StarRow(stars[m.id] ?: 0, 18) else Icon(Icons.Outlined.Lock, null, tint = Neon.Muted, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun RivalBadge(name: String, color: Color, sizeDp: Int) {
    Box(
        Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Neon.Surface)))
            .border(2.dp, color, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(name.take(1), fontSize = (sizeDp * 0.45f).sp, fontWeight = FontWeight.Black, color = Neon.Text)
    }
}

@Composable
private fun StarRow(n: Int, sizeDp: Int) {
    Row {
        repeat(3) { i ->
            Icon(
                if (i < n) Icons.Rounded.Star else Icons.Rounded.StarOutline, null,
                tint = if (i < n) Neon.Amber else Neon.Stroke, modifier = Modifier.size(sizeDp.dp)
            )
        }
    }
}

private fun goalText(m: Mission) = if (m.goalPlace == 1) tr("Gewinne das Rennen", "Win the race") else tr("Komm unter die ersten ${m.goalPlace}", "Finish in the top ${m.goalPlace}")

@Composable
private fun Briefing(m: Mission, cars: Map<String, CarState>, onGarage: () -> Unit, onStart: (String, List<String>) -> Unit) {
    val ch = Career.chapterOf(m)
    val rivalColor = Color(ch.rival.colorArgb)
    val ready = cars.values.filter { it.isReady }.sortedBy { it.displayName }
    var me by remember(ready.size) { mutableStateOf(ready.firstOrNull()?.address) }
    val others = ready.map { it.address }.filter { it != me }
    val bots = Career.botsFor(m, ready.size)

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            NeonCard(Modifier.fillMaxWidth(), glow = rivalColor) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    RivalBadge(ch.rival.name, rivalColor, 64)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ch.rival.name, style = MaterialTheme.typography.titleLarge, color = rivalColor)
                        Text(ch.rival.intro, style = MaterialTheme.typography.bodyMedium, color = Neon.Text, fontStyle = FontStyle.Italic)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("${m.id}  ${m.title}".uppercase(), style = MaterialTheme.typography.headlineMedium, color = Neon.Text)
            Spacer(Modifier.height(6.dp))
            Text(m.text, color = Neon.Muted, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(14.dp))
            NeonCard(Modifier.fillMaxWidth(), glow = Neon.Amber) {
                Column(Modifier.padding(14.dp)) {
                    Info(tr("Runden", "Laps"), "${m.laps}")
                    Info(tr("Gegner", "Opponents"), m.bots.joinToString(", ") { tr("KI ${it.label}", "AI ${it.label}") })
                    Spacer(Modifier.height(8.dp))
                    StarGoal(1, goalText(m))
                    StarGoal(2, tr("Gewinne das Rennen", "Win the race"))
                    StarGoal(3, tr("Gewinne mit mindestens ${Career.DOMINANT_LEAD_MS / 1000} s Vorsprung", "Win with a lead of at least ${Career.DOMINANT_LEAD_MS / 1000} s"))
                }
            }
            Spacer(Modifier.height(16.dp))
            SectionTitle(tr("Dein Auto", "Your car"))
            Spacer(Modifier.height(8.dp))
            if (ready.isEmpty()) {
                Text(tr("Noch kein Auto verbunden. In der Garage kannst du Autos verbinden oder den Demo-Modus starten.", "No car connected yet. In the garage you can connect cars or start demo mode."), color = Neon.Muted)
                Spacer(Modifier.height(10.dp))
                GhostButton(tr("Zur Garage", "To the garage"), modifier = Modifier.fillMaxWidth(), onClick = onGarage)
            } else {
                ready.forEach { c ->
                    val sel = c.address == me
                    NeonCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), glow = if (sel) carColor(c) else Neon.Stroke, onClick = { me = c.address }) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(64.dp).height(32.dp)) {
                                CarGlyph(carColor(c), c.model?.accent ?: Neon.Text, truck = c.isTruck, glow = sel, modelId = c.modelId, modifier = Modifier.fillMaxSize())
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(c.displayName, color = Neon.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(if (sel) tr("DU", "YOU") else tr("KI", "AI"), color = if (sel) Neon.Green else Neon.Muted, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (bots.size < m.bots.size) {
                    Text(
                        if (bots.isEmpty()) tr("Du brauchst mindestens ein zweites Auto als Gegner. Verbinde mehr Autos oder nutze den Demo-Modus in der Garage.", "You need at least a second car as an opponent. Connect more cars or use demo mode in the garage.")
                        else tr("Nur ${bots.size} von ${m.bots.size} Gegnern verfügbar. Die Mission läuft trotzdem, ist aber leichter.", "Only ${bots.size} of ${m.bots.size} opponents available. The mission still runs, but it is easier."),
                        color = Neon.Amber, style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    GhostButton(tr("Mehr Autos in der Garage", "More cars in the garage"), modifier = Modifier.fillMaxWidth(), onClick = onGarage)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        val myCar = me
        NeonButton(
            tr("Mission starten", "Start mission"), icon = Icons.Outlined.Flag,
            enabled = myCar != null && others.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        ) { if (myCar != null) onStart(myCar, others) }
    }
}

@Composable
private fun Info(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, color = Neon.Muted, modifier = Modifier.width(80.dp))
        Text(value, color = Neon.Text)
    }
}

@Composable
private fun StarGoal(n: Int, text: String) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        StarRow(n, 14)
        Spacer(Modifier.width(10.dp))
        Text(text, color = Neon.Text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ResultView(r: CareerResult, stars: Map<String, Int>, onRetry: () -> Unit, onNext: () -> Unit, onMap: () -> Unit) {
    val ch = Career.chapterOf(r.mission)
    val rivalColor = Color(ch.rival.colorArgb)
    val won = r.stars > 0
    val next = Career.next(r.mission)
    val nextOpen = next != null && (stars[r.mission.id] ?: 0) > 0
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(20.dp))
            Text(if (won) tr("MISSION GESCHAFFT", "MISSION COMPLETE") else tr("NICHT GESCHAFFT", "NOT COMPLETED"), style = MaterialTheme.typography.headlineMedium, color = if (won) Neon.Green else Neon.Red)
            Spacer(Modifier.height(6.dp))
            Text(tr("Platz ${r.place}", "Place ${r.place}"), fontSize = 64.sp, fontWeight = FontWeight.Black, color = placeColor(r.place))
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(3) { i -> PopStar(i < r.stars, delayMs = 250L * i) }
            }
            if (r.newBest) {
                Spacer(Modifier.height(8.dp))
                Text(tr("Neuer Bestwert für diese Mission!", "New best for this mission!"), color = Neon.Amber, style = MaterialTheme.typography.titleMedium)
            }
            r.leadMs?.let {
                Spacer(Modifier.height(4.dp))
                Text(tr("Vorsprung: ${formatMs(it)}", "Lead: ${formatMs(it)}"), color = Neon.Muted)
            }
            Spacer(Modifier.height(24.dp))
            NeonCard(Modifier.fillMaxWidth(), glow = rivalColor) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    RivalBadge(ch.rival.name, rivalColor, 52)
                    Spacer(Modifier.width(12.dp))
                    Text(if (won) ch.rival.onWin else ch.rival.onLose, color = Neon.Text, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (won && next == null) {
                Spacer(Modifier.height(20.dp))
                Text(tr("Karriere abgeschlossen. Hol dir jetzt alle ${Career.maxStars} Sterne!", "Career complete. Now go for all ${Career.maxStars} stars!"), color = Neon.Violet, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeonButton(tr("Nochmal", "Retry"), icon = Icons.Outlined.Replay, brush = Neon.warmGradient, modifier = Modifier.weight(1f), onClick = onRetry)
            NeonButton(tr("Weiter", "Next"), brush = Neon.coolGradient, enabled = nextOpen, modifier = Modifier.weight(1f), onClick = onNext)
        }
        GhostButton(tr("Zur Übersicht", "Overview"), modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), onClick = onMap)
    }
}

@Composable
private fun PopStar(filled: Boolean, delayMs: Long) {
    val s = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(delayMs)
        s.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    Icon(
        if (filled) Icons.Rounded.Star else Icons.Rounded.StarOutline, null,
        tint = if (filled) Neon.Amber else Neon.Stroke,
        modifier = Modifier.size(64.dp).scale(s.value)
    )
}
