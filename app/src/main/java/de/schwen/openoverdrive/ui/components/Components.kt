package de.schwen.openoverdrive.ui.components

import de.schwen.openoverdrive.tr
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.schwen.openoverdrive.R
import de.schwen.openoverdrive.ui.theme.Neon
import kotlin.math.max
import kotlin.math.min

/** Dark racing backdrop with soft neon glows and a faint perspective grid. */
@Composable
fun Backdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Neon.BgTop, Neon.Bg)))
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                Brush.radialGradient(listOf(Neon.Cyan.copy(alpha = 0.16f), Color.Transparent), center = Offset(size.width * 0.1f, size.height * 0.08f), radius = size.width * 0.8f),
                radius = size.width * 0.8f, center = Offset(size.width * 0.1f, size.height * 0.08f)
            )
            drawCircle(
                Brush.radialGradient(listOf(Neon.Magenta.copy(alpha = 0.12f), Color.Transparent), center = Offset(size.width * 0.95f, size.height * 0.55f), radius = size.width * 0.7f),
                radius = size.width * 0.7f, center = Offset(size.width * 0.95f, size.height * 0.55f)
            )
            // perspective floor grid in the lower third
            val horizon = size.height * 0.72f
            val grid = Neon.Cyan.copy(alpha = 0.05f)
            for (i in 0..12) {
                val t = i / 12f
                val y = horizon + (size.height - horizon) * t * t
                drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }
            for (i in -8..8) {
                val x = size.width / 2 + i * size.width / 8
                drawLine(grid, Offset(size.width / 2 + i * 12f, horizon), Offset(x, size.height), strokeWidth = 1f)
            }
        }
        content()
    }
}

@Composable
fun NeonCard(
    modifier: Modifier = Modifier,
    glow: Color = Neon.Cyan,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Neon.Surface2, Neon.Surface)))
            .border(1.dp, Brush.linearGradient(listOf(glow.copy(alpha = 0.55f), Neon.Stroke, Neon.Stroke)), shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    ) { content() }
}

@Composable
fun NeonButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    brush: Brush = Neon.heroGradient,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .height(height)
            .clip(shape)
            .background(if (enabled) brush else Brush.linearGradient(listOf(Neon.Surface2, Neon.Surface2)))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (enabled) Color(0xFF05070D) else Neon.Muted, modifier = Modifier.size(20.dp))
                Box(Modifier.width(8.dp))
            }
            Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, color = if (enabled) Color(0xFF05070D) else Neon.Muted)
        }
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = Neon.Cyan, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .border(1.dp, color.copy(alpha = 0.7f), shape)
            .clickable { onClick() }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                Box(Modifier.width(6.dp))
            }
            Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, color = color)
        }
    }
}

@Composable
fun StatusChip(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text.uppercase(), color = color, style = MaterialTheme.typography.labelSmall)
    }
}

/** Side view of a futuristic race car, drawn in the car's colors. */
@Composable
fun CarGlyph(body: Color, accent: Color, modifier: Modifier = Modifier, truck: Boolean = false, glow: Boolean = true, modelId: Int? = null) {
    val img = CarImages.of(modelId)
    if (img != null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            if (glow) Canvas(Modifier.fillMaxSize()) {
                drawOval(
                    Brush.radialGradient(listOf(accent.copy(alpha = 0.35f), Color.Transparent), center = Offset(size.width / 2, size.height * 0.62f), radius = size.width * 0.5f),
                    topLeft = Offset(size.width * 0.04f, size.height * 0.38f), size = Size(size.width * 0.92f, size.height * 0.5f),
                )
            }
            Image(painterResource(img), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        return
    }
    val livery = Liveries.of(modelId)
    Canvas(modifier) { if (livery != null) drawLivery(livery, glow) else drawCar(body, accent, truck, glow) }
}

/** Empty state with the pink ghost car: no car is connected yet. */
@Composable
fun NoCarsHint(text: String, onGarage: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val t = rememberInfiniteTransition(label = "ghost")
        val a by t.animateFloat(0.55f, 0.95f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "a")
        Box(Modifier.fillMaxWidth(0.8f).height(150.dp).graphicsLayer { alpha = a }) {
            CarGlyph(Neon.Magenta, Neon.Magenta, modelId = GHOST_MODEL_ID, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(12.dp))
        Text(tr("Keine Autos verbunden", "No cars connected"), style = MaterialTheme.typography.titleLarge, color = Neon.Text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(text, color = Neon.Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(18.dp))
        NeonButton(tr("Zur Garage", "To the garage"), onClick = onGarage)
    }
}

const val GHOST_MODEL_ID = 20

/** Car pictures made from photos of DK's real cars (see art/cars in the private folder). */
object CarImages {
    private val map = mapOf(
        1 to R.drawable.car_kourai, 2 to R.drawable.car_boson, 3 to R.drawable.car_rho, 4 to R.drawable.car_katal,
        5 to R.drawable.car_corax, 6 to R.drawable.car_hadion, 7 to R.drawable.car_spektrix, 8 to R.drawable.car_groundshock,
        9 to R.drawable.car_skull, 10 to R.drawable.car_thermo, 11 to R.drawable.car_nuke, 12 to R.drawable.car_guardian,
        14 to R.drawable.car_bigbang, 15 to R.drawable.car_freewheel, 16 to R.drawable.car_x52, 17 to R.drawable.car_x52ice,
        18 to R.drawable.car_mammoth, 19 to R.drawable.car_dynamo, 20 to R.drawable.car_ghost,
    )
    fun of(modelId: Int?): Int? = modelId?.let { map[it] }
}

fun DrawScope.drawCar(body: Color, accent: Color, truck: Boolean, glow: Boolean) {
    val w = size.width
    val h = size.height
    if (glow) {
        drawOval(
            Brush.radialGradient(listOf(body.copy(alpha = 0.55f), Color.Transparent), center = Offset(w / 2, h * 0.82f), radius = w * 0.55f),
            topLeft = Offset(w * 0.02f, h * 0.68f), size = Size(w * 0.96f, h * 0.3f)
        )
    }
    val p = Path()
    if (!truck) {
        p.moveTo(w * 0.04f, h * 0.70f)
        p.lineTo(w * 0.06f, h * 0.52f)
        p.lineTo(w * 0.30f, h * 0.44f)
        p.cubicTo(w * 0.42f, h * 0.24f, w * 0.60f, h * 0.22f, w * 0.70f, h * 0.38f)
        p.lineTo(w * 0.96f, h * 0.52f)
        p.lineTo(w * 0.97f, h * 0.68f)
        p.close()
    } else {
        p.moveTo(w * 0.03f, h * 0.72f)
        p.lineTo(w * 0.03f, h * 0.30f)
        p.lineTo(w * 0.62f, h * 0.30f)
        p.lineTo(w * 0.66f, h * 0.20f)
        p.lineTo(w * 0.86f, h * 0.20f)
        p.lineTo(w * 0.97f, h * 0.46f)
        p.lineTo(w * 0.97f, h * 0.72f)
        p.close()
    }
    drawPath(p, Brush.verticalGradient(listOf(lerpColor(body, Color.White, 0.25f), body, lerpColor(body, Color.Black, 0.45f)), startY = h * 0.2f, endY = h * 0.75f))
    drawPath(p, accent.copy(alpha = 0.9f), style = Stroke(width = max(1.5f, w * 0.008f)))
    // cockpit / window
    val c = Path()
    if (!truck) {
        c.moveTo(w * 0.38f, h * 0.42f)
        c.cubicTo(w * 0.46f, h * 0.29f, w * 0.58f, h * 0.28f, w * 0.64f, h * 0.40f)
        c.close()
    } else {
        c.moveTo(w * 0.68f, h * 0.25f)
        c.lineTo(w * 0.84f, h * 0.25f)
        c.lineTo(w * 0.91f, h * 0.42f)
        c.lineTo(w * 0.68f, h * 0.42f)
        c.close()
    }
    drawPath(c, Brush.linearGradient(listOf(Color(0xFF0B1022), Neon.Cyan.copy(alpha = 0.6f)), start = Offset(w * 0.4f, h * 0.3f), end = Offset(w * 0.7f, h * 0.45f)))
    // racing stripe
    drawLine(accent, Offset(w * 0.08f, h * 0.60f), Offset(w * 0.93f, h * 0.60f), strokeWidth = h * 0.035f, cap = StrokeCap.Round)
    // headlight
    drawCircle(Color.White, radius = h * 0.035f, center = Offset(w * 0.93f, h * 0.56f))
    drawCircle(Neon.Cyan.copy(alpha = 0.35f), radius = h * 0.09f, center = Offset(w * 0.95f, h * 0.56f))
    // wheels
    val wheelY = h * 0.72f
    val r = h * 0.12f
    for (x in if (truck) listOf(0.18f, 0.40f, 0.80f) else listOf(0.22f, 0.78f)) {
        drawCircle(Color(0xFF0A0A0A), radius = r, center = Offset(w * x, wheelY))
        drawCircle(accent.copy(alpha = 0.8f), radius = r * 0.45f, center = Offset(w * x, wheelY))
        drawCircle(Color(0xFF0A0A0A), radius = r * 0.2f, center = Offset(w * x, wheelY))
    }
}

fun lerpColor(a: Color, b: Color, t: Float) = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = a.alpha + (b.alpha - a.alpha) * t,
)

@Composable
fun BatteryPill(percent: Int?, charging: Boolean?, modifier: Modifier = Modifier) {
    val pct = percent ?: -1
    val color = when {
        charging == true -> Neon.Cyan
        pct < 0 -> Neon.Muted
        pct < 20 -> Neon.Red
        pct < 50 -> Neon.Amber
        else -> Neon.Green
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = 30.dp, height = 14.dp)) {
            val bodyW = size.width - 3.dp.toPx()
            drawRoundRect(color, size = Size(bodyW, size.height), cornerRadius = CornerRadius(3.dp.toPx()), style = Stroke(1.5.dp.toPx()))
            drawRect(color, topLeft = Offset(bodyW, size.height * 0.3f), size = Size(3.dp.toPx(), size.height * 0.4f))
            if (pct >= 0) {
                val inner = (bodyW - 4.dp.toPx()) * (pct / 100f)
                drawRoundRect(color, topLeft = Offset(2.dp.toPx(), 2.dp.toPx()), size = Size(inner, size.height - 4.dp.toPx()), cornerRadius = CornerRadius(2.dp.toPx()))
            }
        }
        Box(Modifier.width(6.dp))
        Text(
            when {
                charging == true -> tr("Lädt", "Charging")
                pct >= 0 -> "$pct%"
                else -> "–"
            },
            color = color, style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
fun SignalBars(rssi: Int?, modifier: Modifier = Modifier) {
    val level = when {
        rssi == null -> 0
        rssi > -60 -> 4
        rssi > -70 -> 3
        rssi > -80 -> 2
        else -> 1
    }
    Canvas(modifier.size(width = 18.dp, height = 14.dp)) {
        val bw = size.width / 5
        for (i in 0 until 4) {
            val bh = size.height * (i + 1) / 4
            drawRoundRect(
                if (i < level) Neon.Cyan else Neon.Stroke,
                topLeft = Offset(i * bw * 1.3f, size.height - bh),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(1.5f)
            )
        }
    }
}

/** Arc speedometer. */
@Composable
fun SpeedGauge(speed: Int, target: Int, max: Int, modifier: Modifier = Modifier, color: Color = Neon.Cyan) {
    val anim by animateFloatAsState(targetValue = speed.toFloat(), animationSpec = tween(220), label = "speed")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.07f
            val d = size.minDimension - stroke * 2
            val tl = Offset((size.width - d) / 2, (size.height - d) / 2)
            val start = 135f
            val sweep = 270f
            drawArc(Neon.Stroke, start, sweep, false, topLeft = tl, size = Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
            val frac = (anim / max).coerceIn(0f, 1f)
            drawArc(
                Brush.sweepGradient(listOf(Neon.Cyan, Neon.Violet, Neon.Magenta, Neon.Cyan), center = Offset(size.width / 2, size.height / 2)),
                start, sweep * frac, false, topLeft = tl, size = Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round)
            )
            // target marker
            val tf = (target.toFloat() / max).coerceIn(0f, 1f)
            val ang = Math.toRadians((start + sweep * tf).toDouble())
            val rOuter = d / 2 + stroke
            val rInner = d / 2 - stroke
            val cx = size.width / 2
            val cy = size.height / 2
            drawLine(
                Neon.Amber,
                Offset(cx + (rInner * kotlin.math.cos(ang)).toFloat(), cy + (rInner * kotlin.math.sin(ang)).toFloat()),
                Offset(cx + (rOuter * kotlin.math.cos(ang)).toFloat(), cy + (rOuter * kotlin.math.sin(ang)).toFloat()),
                strokeWidth = stroke * 0.35f, cap = StrokeCap.Round
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${(anim / 10).toInt()}", style = MaterialTheme.typography.displayLarge.copy(fontSize = 52.sp), color = Neon.Text)
            Text("cm/s", style = MaterialTheme.typography.labelSmall, color = Neon.Muted)
        }
    }
}

/**
 * Big vertical throttle. Calls [onChange] with 0..1 while touched.
 * [onRelease] is called when the finger lifts (used for the spring-back "dead man" mode).
 */
@Composable
fun ThrottleSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Neon.Cyan,
    onRelease: (() -> Unit)? = null,
) {
    // Always call the latest lambdas, even though the gesture handler is installed once.
    val change by rememberUpdatedState(onChange)
    val release by rememberUpdatedState(onRelease)
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier
            .clip(shape)
            .background(Neon.Surface)
            .border(1.dp, color.copy(alpha = 0.5f), shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    change((1f - down.position.y / size.height).coerceIn(0f, 1f))
                    while (true) {
                        val event = awaitPointerEvent()
                        val c = event.changes.firstOrNull() ?: break
                        if (!c.pressed) break
                        change((1f - c.position.y / size.height).coerceIn(0f, 1f))
                        c.consume()
                    }
                    release?.invoke()
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val fillH = size.height * value
            drawRect(
                Brush.verticalGradient(listOf(Neon.Magenta, Neon.Violet, color), startY = size.height - fillH, endY = size.height),
                topLeft = Offset(0f, size.height - fillH), size = Size(size.width, fillH)
            )
            // tick marks
            for (i in 1..9) {
                val y = size.height * i / 10
                drawLine(Color.White.copy(alpha = 0.12f), Offset(size.width * 0.3f, y), Offset(size.width * 0.7f, y), strokeWidth = 2f)
            }
            // handle
            val y = (size.height - fillH).coerceIn(6f, size.height - 6f)
            drawRoundRect(Color.White, topLeft = Offset(size.width * 0.12f, y - 5f), size = Size(size.width * 0.76f, 10f), cornerRadius = CornerRadius(5f))
        }
        Text(
            "${(value * 100).toInt()}%",
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
            color = Neon.Text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center
        )
    }
}

/** Animated logo: a figure-eight track with a glowing car dot running on it. */
@Composable
fun TrackLoopLogo(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "logo")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    val phase2 by t.animateFloat(0f, 1f, infiniteRepeatable(tween(5600, easing = LinearEasing), RepeatMode.Restart), label = "phase2")
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            // rounded rectangle "oval" track
            addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(w * 0.08f, h * 0.18f, w * 0.92f, h * 0.82f), CornerRadius(h * 0.32f)))
        }
        drawPath(path, Neon.Stroke, style = Stroke(width = h * 0.16f))
        drawPath(path, Brush.linearGradient(listOf(Neon.Cyan, Neon.Violet, Neon.Magenta)), style = Stroke(width = h * 0.02f))
        // dashed center lines
        val pm = PathMeasure().apply { setPath(path, false) }
        val len = pm.length
        var d = 0f
        while (d < len) {
            val a = pm.getPosition(d)
            val b = pm.getPosition(min(d + len * 0.012f, len))
            drawLine(Color.White.copy(alpha = 0.25f), a, b, strokeWidth = h * 0.01f)
            d += len * 0.03f
        }
        fun car(ph: Float, color: Color) {
            val pos = pm.getPosition(len * ph)
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.7f), Color.Transparent), center = pos, radius = h * 0.12f), radius = h * 0.12f, center = pos)
            drawCircle(color, radius = h * 0.035f, center = pos)
        }
        car(phase, Neon.Cyan)
        car((phase2 + 0.5f) % 1f, Neon.Magenta)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier = modifier, style = MaterialTheme.typography.labelLarge, color = Neon.Muted)
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun StatBlock(label: String, value: String, modifier: Modifier = Modifier, color: Color = Neon.Text) {
    Column(modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Neon.Muted)
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = color)
    }
}

@Composable
fun FullWidthSpacer(height: Dp) = Box(Modifier.fillMaxWidth().height(height))
