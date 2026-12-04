package de.schwen.openoverdrive.ui.screens

import de.schwen.openoverdrive.tr
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.schwen.openoverdrive.fleet.Battle
import de.schwen.openoverdrive.fleet.BattleEvent
import de.schwen.openoverdrive.fleet.BotLevel
import de.schwen.openoverdrive.fleet.CarState
import de.schwen.openoverdrive.fleet.Fighter
import de.schwen.openoverdrive.fleet.Fleet
import de.schwen.openoverdrive.fleet.Weapon
import de.schwen.openoverdrive.ui.components.Backdrop
import de.schwen.openoverdrive.ui.components.CarGlyph
import de.schwen.openoverdrive.ui.components.NeonButton
import de.schwen.openoverdrive.ui.components.NeonCard
import de.schwen.openoverdrive.ui.components.SectionTitle
import de.schwen.openoverdrive.ui.components.ThrottleSlider
import de.schwen.openoverdrive.ui.theme.Neon
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.sample

@Composable
fun BattleScreen(onBack: () -> Unit, onGarage: () -> Unit) {
    val battle by Battle.state.collectAsState()
    val cars by Fleet.cars.collectAsState()
    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            ScreenHeader("Battle", when (battle.phase) {
                Battle.Phase.SETUP -> tr("Wähle deine Kämpfer", "Choose your fighters")
                Battle.Phase.COUNTDOWN -> tr("Waffen laden …", "Charging weapons …")
                Battle.Phase.RUNNING -> tr("Erster mit ${battle.koTarget} K.O.s gewinnt", "First to ${battle.koTarget} KOs wins")
                Battle.Phase.FINISHED -> tr("Kampf vorbei", "Fight over")
            }, onBack = { Battle.abort(); onBack() })
            when (battle.phase) {
                Battle.Phase.SETUP -> BattleSetup(cars, onGarage)
                Battle.Phase.COUNTDOWN, Battle.Phase.RUNNING -> BattleLive(battle, cars)
                Battle.Phase.FINISHED -> BattleResult(battle, cars)
            }
        }
    }
}

@Composable
private fun BattleSetup(cars: Map<String, CarState>, onGarage: () -> Unit) {
    val ready = cars.values.filter { it.isReady }.sortedBy { it.displayName }
    val roles = remember { mutableStateMapOf<String, String>() }
    var minutes by remember { mutableIntStateOf(3) }
    var kos by remember { mutableIntStateOf(5) }
    ready.forEachIndexed { i, c -> if (roles[c.address] == null) roles[c.address] = if (i == 0) "me" else BotLevel.PRO.name }
    if (ready.isEmpty()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            de.schwen.openoverdrive.ui.components.NoCarsHint(tr("Für eine Battle brauchst du mindestens zwei verbundene Autos.", "A battle needs at least two connected cars."), onGarage)
        }
        return
    }
    if (ready.size < 2) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr("Für eine Battle brauchst du mindestens zwei verbundene Autos.", "A battle needs at least two connected cars."), color = Neon.Muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            NeonButton(tr("Zur Garage", "To the garage"), onClick = onGarage)
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SectionTitle(tr("Kämpfer", "Fighters"))
            Spacer(Modifier.height(8.dp))
            ready.forEach { c ->
                NeonCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), glow = carColor(c)) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(72.dp).height(36.dp)) { CarGlyph(carColor(c), c.model?.accent ?: Neon.Text, truck = c.isTruck, modelId = c.modelId, modifier = Modifier.fillMaxSize()) }
                            Spacer(Modifier.width(10.dp))
                            Text(c.displayName, style = MaterialTheme.typography.titleLarge, color = Neon.Text)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val options = listOf("off" to tr("Aus", "Off"), "me" to tr("Ich", "Me")) + BotLevel.values().map { it.name to tr("KI ${it.label}", "AI ${it.label}") }
                            options.forEach { (key, label) ->
                                val sel = roles[c.address] == key
                                val col = when (key) { "off" -> Neon.Muted; "me" -> Neon.Cyan; else -> Neon.Magenta }
                                Box(
                                    Modifier.clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) col.copy(alpha = 0.22f) else Color.Transparent)
                                        .border(1.dp, if (sel) col else Neon.Stroke, RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (key == "me") roles.keys.toList().forEach { k -> if (roles[k] == "me") roles[k] = BotLevel.PRO.name }
                                            roles[c.address] = key
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) { Text(label, color = if (sel) col else Neon.Muted, style = MaterialTheme.typography.labelLarge) }
                            }
                        }
                    }
                }
            }
            SectionTitle(tr("Dauer (Minuten)", "Duration (minutes)"))
            Spacer(Modifier.height(8.dp))
            ChoiceRow(listOf(2, 3, 5, 10), minutes) { minutes = it }
            Spacer(Modifier.height(12.dp))
            SectionTitle(tr("K.O.s zum Sieg", "KOs to win"))
            Spacer(Modifier.height(8.dp))
            ChoiceRow(listOf(3, 5, 10, 99), kos) { kos = it }
            Spacer(Modifier.height(16.dp))
            SectionTitle("Arsenal")
            Spacer(Modifier.height(8.dp))
            Weapon.values().forEach { w ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(weaponIcon(w), contentDescription = null, tint = weaponColor(w), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(tr("${w.label} · ${w.cost} Energie", "${w.label} · ${w.cost} energy"), color = Neon.Text, style = MaterialTheme.typography.titleMedium)
                        Text(w.description, color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(tr("Tipp: Mit gescannter Strecke treffen Waffen nur Autos, die wirklich vor dir fahren.", "Tip: with a scanned track, weapons only hit cars that are really ahead of you."), color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
        }
        val fighters = ready.mapNotNull { c ->
            when (val r = roles[c.address]) {
                null, "off" -> null
                "me" -> Fighter(c.address)
                else -> Fighter(c.address, BotLevel.valueOf(r))
            }
        }
        NeonButton(
            if (fighters.size < 2) tr("Mindestens zwei Kämpfer", "At least two fighters") else tr("Kampf starten!", "Start the fight!"),
            icon = Icons.Outlined.Bolt,
            brush = Brush.linearGradient(listOf(Neon.Magenta, Neon.Amber)),
            enabled = fighters.size >= 2,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            onClick = { Battle.configure(fighters, minutes * 60, kos); Battle.start() }
        )
    }
}

@Composable
private fun ChoiceRow(values: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { n ->
            val sel = n == selected
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (sel) Neon.Magenta.copy(alpha = 0.22f) else Neon.Surface)
                    .border(1.dp, if (sel) Neon.Magenta else Neon.Stroke, RoundedCornerShape(14.dp))
                    .clickable { onSelect(n) },
                contentAlignment = Alignment.Center
            ) { Text(if (n == 99) "∞" else "$n", style = MaterialTheme.typography.titleLarge, color = if (sel) Neon.Magenta else Neon.Text) }
        }
    }
}

fun weaponIcon(w: Weapon): ImageVector = when (w) {
    Weapon.PULSE -> Icons.Outlined.FlashOn
    Weapon.RAIL -> Icons.Outlined.GpsFixed
    Weapon.EMP -> Icons.Outlined.WifiTethering
    Weapon.SHIELD -> Icons.Outlined.Security
    Weapon.TURBO -> Icons.Outlined.Speed
}

fun weaponColor(w: Weapon): Color = when (w) {
    Weapon.PULSE -> Neon.Cyan
    Weapon.RAIL -> Neon.Magenta
    Weapon.EMP -> Neon.Violet
    Weapon.SHIELD -> Neon.Green
    Weapon.TURBO -> Neon.Amber
}

@OptIn(FlowPreview::class)
@Composable
private fun BattleLive(battle: Battle.State, cars: Map<String, CarState>) {
    val haptic = LocalHapticFeedback.current
    val me = battle.fighters.firstOrNull { it.bot == null }
    val maxSpeed by Fleet.maxSpeed.collectAsState()
    LaunchedEffect(me?.address) {
        Battle.hits.collect { addr -> if (addr == me?.address) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                val rem = battle.remainingSec
                Text("%d:%02d".format(rem / 60, rem % 60), style = MaterialTheme.typography.displayMedium, color = if (rem < 20) Neon.Red else Neon.Text)
                Spacer(Modifier.weight(1f))
                Text(tr("Ziel: ${if (battle.koTarget == 99) "∞" else battle.koTarget} K.O.", "Goal: ${if (battle.koTarget == 99) "∞" else battle.koTarget} KO"), color = Neon.Muted, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            // Fighter status cards
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                battle.fighters.sortedByDescending { it.kos }.forEach { f -> FighterRow(f, cars[f.address], battle.nowMs, isMe = f.address == me?.address) }
            }
            Spacer(Modifier.height(8.dp))
            // Feed
            NeonCard(Modifier.fillMaxWidth().height(86.dp), glow = Neon.Violet) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    battle.feed.take(3).forEach { e ->
                        Text(
                            e.text, maxLines = 1, style = MaterialTheme.typography.bodyMedium,
                            color = when (e.kind) {
                                BattleEvent.Kind.HIT -> Neon.Amber
                                BattleEvent.Kind.KO -> Neon.Magenta
                                BattleEvent.Kind.MISS -> Neon.Muted
                                BattleEvent.Kind.POWER -> Neon.Cyan
                                BattleEvent.Kind.INFO -> Neon.Text
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (me != null) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        // Weapon grid
                        Weapon.values().toList().chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { w ->
                                    WeaponButton(w, me, battle.nowMs, Modifier.weight(1f)) {
                                        if (Battle.fire(me.address, w)) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BigPad(Icons.AutoMirrored.Outlined.ArrowBack, tr("Links", "Left"), Neon.Cyan, Modifier.weight(1f)) { Fleet.shiftLane(me.address, -1) }
                            BigPad(Icons.AutoMirrored.Outlined.ArrowForward, tr("Rechts", "Right"), Neon.Cyan, Modifier.weight(1f)) { Fleet.shiftLane(me.address, +1) }
                        }
                        Spacer(Modifier.height(8.dp))
                        NeonButton(tr("Abbrechen", "Cancel"), icon = Icons.Outlined.Stop, brush = Neon.warmGradient, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) { Battle.abort() }
                    }
                    Spacer(Modifier.width(10.dp))
                    var throttle by remember { mutableFloatStateOf(0f) }
                    val running = battle.phase == Battle.Phase.RUNNING
                    LaunchedEffect(me.address, running) {
                        if (!running) { throttle = 0f; return@LaunchedEffect }
                        snapshotFlow { throttle }.sample(80).distinctUntilChanged().collect { v -> Fleet.setSpeed(me.address, (v * maxSpeed).toInt()) }
                    }
                    ThrottleSlider(throttle, { if (running) throttle = it }, Modifier.width(88.dp).fillMaxHeight().padding(bottom = 10.dp), color = cars[me.address]?.let { carColor(it) } ?: Neon.Cyan)
                }
            } else {
                Spacer(Modifier.weight(1f))
                Text(tr("Nur KI-Fahrer: Lehn dich zurück und schau zu.", "AI drivers only: lean back and watch."), color = Neon.Muted)
                NeonButton(tr("Abbrechen", "Cancel"), icon = Icons.Outlined.Stop, brush = Neon.warmGradient, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) { Battle.abort() }
            }
        }
        if (battle.phase == Battle.Phase.COUNTDOWN) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Text("${battle.countdown}", fontSize = 140.sp, fontWeight = FontWeight.Black, color = Neon.Magenta)
            }
        }
    }
}

@Composable
private fun FighterRow(f: Fighter, car: CarState?, now: Long, isMe: Boolean) {
    val color = car?.let { carColor(it) } ?: Neon.Muted
    val down = f.disabledUntil > now
    val shield = f.shieldUntil > now
    NeonCard(Modifier.fillMaxWidth(), glow = if (isMe) Neon.Cyan else color) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((car?.displayName ?: "?") + if (isMe) tr(" · Du", " · You") else f.bot?.let { tr(" · KI ${it.label}", " · AI ${it.label}") } ?: "", color = Neon.Text, style = MaterialTheme.typography.titleMedium)
                    if (shield) { Spacer(Modifier.width(6.dp)); Icon(Icons.Outlined.Security, contentDescription = tr("Schild", "Shield"), tint = Neon.Green, modifier = Modifier.size(16.dp)) }
                    if (down) { Spacer(Modifier.width(6.dp)); Text("K.O.", color = Neon.Red, style = MaterialTheme.typography.labelLarge) }
                }
                Bar(f.hp / 100f, if (f.hp < 30) Neon.Red else Neon.Green)
                Spacer(Modifier.height(3.dp))
                Bar(f.energy / 100f, Neon.Cyan, height = 4)
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text("${f.kos}", style = MaterialTheme.typography.headlineMedium, color = Neon.Amber)
                Text("K.O.", style = MaterialTheme.typography.labelSmall, color = Neon.Muted)
            }
        }
    }
}

@Composable
private fun Bar(fraction: Float, color: Color, height: Int = 7) {
    val anim by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(250), label = "bar")
    Canvas(Modifier.fillMaxWidth().height(height.dp)) {
        drawRoundRect(Neon.Stroke, size = size, cornerRadius = CornerRadius(size.height / 2))
        drawRoundRect(color, size = Size(size.width * anim, size.height), cornerRadius = CornerRadius(size.height / 2))
    }
}

@Composable
private fun WeaponButton(w: Weapon, me: Fighter, now: Long, modifier: Modifier, onClick: () -> Unit) {
    val ready = me.ready(w, now)
    val cdLeft = ((me.cooldowns[w] ?: 0L) - now).coerceAtLeast(0L)
    val color = weaponColor(w)
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .height(70.dp)
            .clip(shape)
            .background(if (ready) color.copy(alpha = 0.2f) else Neon.Surface)
            .border(1.dp, if (ready) color else Neon.Stroke, shape)
            .clickable(enabled = ready) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (!ready && cdLeft > 0) {
            Canvas(Modifier.fillMaxSize()) {
                val frac = cdLeft.toFloat() / w.cooldownMs
                drawRect(color.copy(alpha = 0.12f), topLeft = Offset(0f, size.height * (1 - frac)), size = Size(size.width, size.height * frac))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(weaponIcon(w), contentDescription = w.label, tint = if (ready) color else Neon.Muted, modifier = Modifier.size(24.dp))
            Text(w.label.uppercase(), color = if (ready) color else Neon.Muted, style = MaterialTheme.typography.labelSmall)
            Text("${w.cost}⚡", color = Neon.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun BattleResult(battle: Battle.State, cars: Map<String, CarState>) {
    val ranked = battle.fighters.sortedByDescending { it.kos * 1000 - it.downs * 10 + it.hp }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            ranked.firstOrNull()?.let { w ->
                val c = cars[w.address]
                Spacer(Modifier.height(10.dp))
                Text(tr("SIEGER", "WINNER"), style = MaterialTheme.typography.labelLarge, color = Neon.Amber)
                Box(Modifier.fillMaxWidth(0.8f).height(110.dp)) {
                    CarGlyph(c?.let { carColor(it) } ?: Neon.Amber, c?.model?.accent ?: Neon.Text, truck = c?.isTruck ?: false, modelId = c?.modelId, modifier = Modifier.fillMaxSize())
                }
                Text(c?.displayName ?: "?", style = MaterialTheme.typography.displayMedium, color = Neon.Text)
                Text(tr("${w.kos} K.O.s · ${w.downs}× ausgeschaltet", "${w.kos} KOs · knocked out ${w.downs}×"), color = Neon.Muted)
            }
            Spacer(Modifier.height(20.dp))
            ranked.forEachIndexed { i, f ->
                val c = cars[f.address]
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", style = MaterialTheme.typography.titleLarge, color = Neon.Amber, modifier = Modifier.width(32.dp))
                    Text((c?.displayName ?: "?") + (f.bot?.let { tr(" · KI ${it.label}", " · AI ${it.label}") } ?: tr(" · Du", " · You")), color = Neon.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(tr("${f.kos} K.O. / ${f.downs} Down", "${f.kos} KO / ${f.downs} down"), color = Neon.Muted)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeonButton(tr("Revanche", "Rematch"), icon = Icons.Outlined.Replay, modifier = Modifier.weight(1f)) { Battle.start() }
            NeonButton(tr("Neue Battle", "New battle"), brush = Neon.coolGradient, modifier = Modifier.weight(1f)) { Battle.abort() }
        }
    }
}
