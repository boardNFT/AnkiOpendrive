package de.schwen.openoverdrive.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.max

/** Body silhouettes, drawn side-on, nose to the right. */
enum class BodyShape { WEDGE, SUPERCAR, MUSCLE, ARMORED, TRUCK, HAULER }

/** Paint scheme on top of the body. */
enum class Pattern { NONE, CENTER_STRIPE, TWIN_STRIPES, FLAME, HAZARD, PANELS, CAMO, SPLIT, GLOW_LINES }

/**
 * Simplified paint scheme of a real car: body color plus the two signature
 * highlight colors (values from the original game's vehicle skin table),
 * a silhouette and a pattern.
 */
data class Livery(
    val base: Color,
    val hi1: Color,
    val hi2: Color,
    val shape: BodyShape,
    val pattern: Pattern,
    val lights: Color = Color(0xFFE0F7FF),
)

object Liveries {
    private fun c(hex: Long) = Color(hex)
    private val map = mapOf(
        // Anki Drive generation
        1 to Livery(c(0xFFF2C230), c(0xFF1F2328), c(0xFFFFF1A8), BodyShape.WEDGE, Pattern.CENTER_STRIPE),          // Kourai
        2 to Livery(c(0xFF9AA5B1), c(0xFF3B82F6), c(0xFFDCE7F5), BodyShape.WEDGE, Pattern.TWIN_STRIPES),           // Boson
        3 to Livery(c(0xFFFF7A1A), c(0xFF1F2937), c(0xFFFFD0A8), BodyShape.WEDGE, Pattern.PANELS),                 // Rho
        4 to Livery(c(0xFFE11D48), c(0xFF111827), c(0xFFFFC2CF), BodyShape.WEDGE, Pattern.SPLIT),                  // Katal
        5 to Livery(c(0xFF6B7280), c(0xFFF59E0B), c(0xFFE5E7EB), BodyShape.WEDGE, Pattern.CENTER_STRIPE),          // Corax
        6 to Livery(c(0xFFF97316), c(0xFF1C1917), c(0xFFFDE68A), BodyShape.WEDGE, Pattern.TWIN_STRIPES),           // Hadion
        7 to Livery(c(0xFFA855F7), c(0xFF1E1B4B), c(0xFFF0ABFC), BodyShape.WEDGE, Pattern.GLOW_LINES),             // Spektrix
        // Overdrive generation (highlight colors from the game's skin table)
        8 to Livery(c(0xFF1F5FD6), c(0xFF00F4FF), c(0xFFA7E2FF), BodyShape.MUSCLE, Pattern.TWIN_STRIPES),          // Groundshock
        9 to Livery(c(0xFF4A4A4E), c(0xFFFF2F00), c(0xFFE5E5E5), BodyShape.SUPERCAR, Pattern.CENTER_STRIPE),       // Skull
        10 to Livery(c(0xFF45454A), c(0xFFDA3B00), c(0xFFFFD800), BodyShape.SUPERCAR, Pattern.FLAME),              // Thermo
        11 to Livery(c(0xFF3A3D3F), c(0xFFA0FF00), c(0xFFA0FF00), BodyShape.MUSCLE, Pattern.HAZARD),               // Nuke
        12 to Livery(c(0xFF55585E), c(0xFF6BD4FF), c(0xFFE8F8FF), BodyShape.SUPERCAR, Pattern.PANELS),             // Guardian
        14 to Livery(c(0xFF3B5E39), c(0xFFFFF3C1), c(0xFFFFBC44), BodyShape.ARMORED, Pattern.CAMO),                // Big Bang
        15 to Livery(c(0xFF567A48), c(0xFFC7FF00), c(0xFFBCEEFF), BodyShape.TRUCK, Pattern.CENTER_STRIPE),         // Freewheel
        16 to Livery(c(0xFF5E5E62), c(0xFFEE0000), c(0xFFEEEEEE), BodyShape.HAULER, Pattern.SPLIT),                // x52
        17 to Livery(c(0xFF00548F), c(0xFFFFFFFF), c(0xFFD4D4D4), BodyShape.HAULER, Pattern.PANELS),               // x52 Ice
        18 to Livery(c(0xFF3F4146), c(0xFFD5EFFF), c(0xFF08EBF5), BodyShape.TRUCK, Pattern.GLOW_LINES),            // Mammoth
        19 to Livery(c(0xFF5A5A5E), c(0xFFC90000), c(0xFFDADADA), BodyShape.SUPERCAR, Pattern.TWIN_STRIPES),       // Dynamo
        20 to Livery(c(0xFF3C3C44), c(0xFFE676FF), c(0xFFE676FF), BodyShape.SUPERCAR, Pattern.GLOW_LINES),         // Ghost
    )

    fun of(modelId: Int?): Livery? = modelId?.let { map[it] }
}

private fun DrawScope.bodyPath(shape: BodyShape): Path {
    val w = size.width; val h = size.height
    return Path().apply {
        when (shape) {
            BodyShape.WEDGE -> {
                moveTo(w * 0.04f, h * 0.70f); lineTo(w * 0.05f, h * 0.50f); lineTo(w * 0.30f, h * 0.43f)
                cubicTo(w * 0.42f, h * 0.24f, w * 0.60f, h * 0.22f, w * 0.70f, h * 0.38f)
                lineTo(w * 0.97f, h * 0.54f); lineTo(w * 0.97f, h * 0.68f); close()
            }
            BodyShape.SUPERCAR -> {
                // low and long, rear wing, sharp nose
                moveTo(w * 0.03f, h * 0.70f); lineTo(w * 0.03f, h * 0.44f); lineTo(w * 0.12f, h * 0.44f)
                lineTo(w * 0.14f, h * 0.36f); lineTo(w * 0.22f, h * 0.36f); lineTo(w * 0.24f, h * 0.46f)
                lineTo(w * 0.36f, h * 0.44f)
                cubicTo(w * 0.46f, h * 0.27f, w * 0.60f, h * 0.27f, w * 0.68f, h * 0.42f)
                lineTo(w * 0.98f, h * 0.57f); lineTo(w * 0.98f, h * 0.68f); close()
            }
            BodyShape.MUSCLE -> {
                // taller, flatter roof, blunt nose, big hips
                moveTo(w * 0.03f, h * 0.72f); lineTo(w * 0.04f, h * 0.44f); lineTo(w * 0.26f, h * 0.40f)
                lineTo(w * 0.38f, h * 0.28f); lineTo(w * 0.60f, h * 0.28f); lineTo(w * 0.72f, h * 0.40f)
                lineTo(w * 0.96f, h * 0.48f); lineTo(w * 0.97f, h * 0.70f); close()
            }
            BodyShape.ARMORED -> {
                // angular military shape
                moveTo(w * 0.03f, h * 0.72f); lineTo(w * 0.03f, h * 0.40f); lineTo(w * 0.16f, h * 0.32f)
                lineTo(w * 0.60f, h * 0.28f); lineTo(w * 0.74f, h * 0.38f); lineTo(w * 0.97f, h * 0.50f)
                lineTo(w * 0.98f, h * 0.72f); close()
            }
            BodyShape.TRUCK -> {
                moveTo(w * 0.03f, h * 0.72f); lineTo(w * 0.03f, h * 0.32f); lineTo(w * 0.60f, h * 0.32f)
                lineTo(w * 0.64f, h * 0.18f); lineTo(w * 0.86f, h * 0.18f); lineTo(w * 0.97f, h * 0.44f)
                lineTo(w * 0.97f, h * 0.72f); close()
            }
            BodyShape.HAULER -> {
                // long trailer box + raised cab
                moveTo(w * 0.02f, h * 0.70f); lineTo(w * 0.02f, h * 0.26f); lineTo(w * 0.58f, h * 0.26f)
                lineTo(w * 0.58f, h * 0.36f); lineTo(w * 0.66f, h * 0.36f); lineTo(w * 0.70f, h * 0.16f)
                lineTo(w * 0.88f, h * 0.16f); lineTo(w * 0.98f, h * 0.42f); lineTo(w * 0.98f, h * 0.70f); close()
            }
        }
    }
}

private fun DrawScope.cockpit(shape: BodyShape): Path {
    val w = size.width; val h = size.height
    return Path().apply {
        when (shape) {
            BodyShape.WEDGE -> { moveTo(w * 0.38f, h * 0.42f); cubicTo(w * 0.46f, h * 0.29f, w * 0.58f, h * 0.28f, w * 0.64f, h * 0.40f); close() }
            BodyShape.SUPERCAR -> { moveTo(w * 0.42f, h * 0.43f); cubicTo(w * 0.49f, h * 0.31f, w * 0.58f, h * 0.31f, w * 0.64f, h * 0.43f); close() }
            BodyShape.MUSCLE -> { moveTo(w * 0.40f, h * 0.40f); lineTo(w * 0.44f, h * 0.31f); lineTo(w * 0.58f, h * 0.31f); lineTo(w * 0.66f, h * 0.40f); close() }
            BodyShape.ARMORED -> { moveTo(w * 0.50f, h * 0.34f); lineTo(w * 0.60f, h * 0.31f); lineTo(w * 0.70f, h * 0.39f); lineTo(w * 0.52f, h * 0.39f); close() }
            BodyShape.TRUCK -> { moveTo(w * 0.66f, h * 0.23f); lineTo(w * 0.84f, h * 0.23f); lineTo(w * 0.91f, h * 0.42f); lineTo(w * 0.66f, h * 0.42f); close() }
            BodyShape.HAULER -> { moveTo(w * 0.72f, h * 0.21f); lineTo(w * 0.86f, h * 0.21f); lineTo(w * 0.93f, h * 0.40f); lineTo(w * 0.72f, h * 0.40f); close() }
        }
    }
}

private fun DrawScope.drawPattern(l: Livery, body: Path) {
    val w = size.width; val h = size.height
    clipPath(body) {
        when (l.pattern) {
            Pattern.NONE -> {}
            Pattern.CENTER_STRIPE -> {
                drawLine(l.hi1, Offset(0f, h * 0.58f), Offset(w, h * 0.58f), strokeWidth = h * 0.07f)
                drawLine(l.hi2.copy(alpha = 0.8f), Offset(0f, h * 0.64f), Offset(w, h * 0.64f), strokeWidth = h * 0.02f)
            }
            Pattern.TWIN_STRIPES -> {
                drawLine(l.hi1, Offset(0f, h * 0.53f), Offset(w, h * 0.53f), strokeWidth = h * 0.04f)
                drawLine(l.hi1, Offset(0f, h * 0.61f), Offset(w, h * 0.61f), strokeWidth = h * 0.04f)
            }
            Pattern.FLAME -> {
                // hot nose fading back along the body
                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, l.hi1.copy(alpha = 0.85f), l.hi2), startX = w * 0.35f, endX = w), topLeft = Offset(0f, h * 0.48f), size = Size(w, h * 0.26f))
                for (i in 0..3) {
                    val x = w * (0.50f + i * 0.11f)
                    val p = Path().apply { moveTo(x, h * 0.74f); lineTo(x - w * 0.07f, h * 0.48f); lineTo(x + w * 0.04f, h * 0.74f); close() }
                    drawPath(p, l.hi2.copy(alpha = 0.7f))
                }
            }
            Pattern.HAZARD -> {
                drawRect(l.hi1.copy(alpha = 0.9f), topLeft = Offset(0f, h * 0.52f), size = Size(w, h * 0.12f))
                var x = -w * 0.1f
                while (x < w) {
                    val p = Path().apply { moveTo(x, h * 0.64f); lineTo(x + w * 0.05f, h * 0.52f); lineTo(x + w * 0.08f, h * 0.52f); lineTo(x + w * 0.03f, h * 0.64f); close() }
                    drawPath(p, l.base)
                    x += w * 0.09f
                }
            }
            Pattern.PANELS -> {
                drawRect(l.hi2.copy(alpha = 0.85f), topLeft = Offset(w * 0.08f, h * 0.50f), size = Size(w * 0.30f, h * 0.10f))
                drawRect(l.hi2.copy(alpha = 0.85f), topLeft = Offset(w * 0.66f, h * 0.52f), size = Size(w * 0.26f, h * 0.08f))
                drawLine(l.hi1, Offset(0f, h * 0.64f), Offset(w, h * 0.64f), strokeWidth = h * 0.025f)
            }
            Pattern.CAMO -> {
                listOf(0.14f to 0.44f, 0.34f to 0.58f, 0.52f to 0.36f, 0.70f to 0.56f, 0.86f to 0.48f).forEachIndexed { i, (fx, fy) ->
                    drawOval(if (i % 2 == 0) l.hi1.copy(alpha = 0.35f) else lerpColor(l.base, Color.Black, 0.35f), topLeft = Offset(w * fx - w * 0.08f, h * fy - h * 0.06f), size = Size(w * 0.16f, h * 0.12f))
                }
                drawLine(l.hi2, Offset(w * 0.05f, h * 0.66f), Offset(w * 0.95f, h * 0.66f), strokeWidth = h * 0.025f)
            }
            Pattern.SPLIT -> {
                drawRect(l.hi1, topLeft = Offset(w * 0.55f, 0f), size = Size(w * 0.45f, h))
                drawLine(l.hi2, Offset(w * 0.55f, 0f), Offset(w * 0.55f, h), strokeWidth = w * 0.015f)
            }
            Pattern.GLOW_LINES -> {
                drawLine(l.hi2.copy(alpha = 0.35f), Offset(0f, h * 0.57f), Offset(w, h * 0.57f), strokeWidth = h * 0.09f)
                drawLine(l.hi1, Offset(0f, h * 0.57f), Offset(w, h * 0.57f), strokeWidth = h * 0.02f)
            }
        }
    }
}

/** Draws [l] in the app's flat neon style. */
fun DrawScope.drawLivery(l: Livery, glow: Boolean) {
    val w = size.width; val h = size.height
    val truck = l.shape == BodyShape.TRUCK || l.shape == BodyShape.HAULER
    if (glow) {
        drawOval(
            Brush.radialGradient(listOf(l.hi1.copy(alpha = 0.5f), Color.Transparent), center = Offset(w / 2, h * 0.82f), radius = w * 0.55f),
            topLeft = Offset(w * 0.02f, h * 0.68f), size = Size(w * 0.96f, h * 0.3f)
        )
    }
    val body = bodyPath(l.shape)
    drawPath(body, Brush.verticalGradient(listOf(lerpColor(l.base, Color.White, 0.30f), l.base, lerpColor(l.base, Color.Black, 0.5f)), startY = h * 0.16f, endY = h * 0.75f))
    drawPattern(l, body)
    // shading at the bottom
    clipPath(body) { drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f)), startY = h * 0.6f, endY = h * 0.74f)) }
    drawPath(body, l.hi1.copy(alpha = 0.85f), style = Stroke(width = max(1.5f, w * 0.008f)))
    drawPath(cockpit(l.shape), Brush.linearGradient(listOf(Color(0xFF0B1022), l.hi2.copy(alpha = 0.55f)), start = Offset(w * 0.4f, h * 0.25f), end = Offset(w * 0.75f, h * 0.45f)))
    // headlight + tail light
    val noseY = when (l.shape) { BodyShape.MUSCLE, BodyShape.ARMORED -> h * 0.50f; BodyShape.TRUCK, BodyShape.HAULER -> h * 0.52f; else -> h * 0.60f }
    drawLine(l.lights, Offset(w * 0.93f, noseY), Offset(w * 0.975f, noseY), strokeWidth = h * 0.045f, cap = StrokeCap.Round)
    drawCircle(l.lights.copy(alpha = 0.3f), radius = h * 0.10f, center = Offset(w * 0.97f, noseY))
    drawLine(Color(0xFFFF3B3B), Offset(w * 0.03f, h * 0.52f), Offset(w * 0.055f, h * 0.52f), strokeWidth = h * 0.045f, cap = StrokeCap.Round)
    // wheels
    val wheelY = h * 0.72f
    val r = if (truck) h * 0.13f else h * 0.12f
    val xs = when (l.shape) {
        BodyShape.HAULER -> listOf(0.12f, 0.28f, 0.62f, 0.84f)
        BodyShape.TRUCK -> listOf(0.18f, 0.40f, 0.80f)
        BodyShape.MUSCLE, BodyShape.ARMORED -> listOf(0.20f, 0.80f)
        else -> listOf(0.22f, 0.80f)
    }
    for (x in xs) {
        drawCircle(Color(0xFF0A0A0A), radius = r, center = Offset(w * x, wheelY))
        drawCircle(l.hi1.copy(alpha = 0.85f), radius = r * 0.5f, center = Offset(w * x, wheelY), style = Stroke(width = r * 0.18f))
        drawCircle(lerpColor(l.base, Color.White, 0.4f), radius = r * 0.18f, center = Offset(w * x, wheelY))
    }
}
