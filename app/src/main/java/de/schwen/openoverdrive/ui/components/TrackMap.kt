package de.schwen.openoverdrive.ui.components

import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import de.schwen.openoverdrive.fleet.PieceKind
import de.schwen.openoverdrive.fleet.Track
import de.schwen.openoverdrive.fleet.TrackLayout
import de.schwen.openoverdrive.ui.theme.Neon
import kotlin.math.min

data class MapMarker(val key: String, val index: Int, val color: Color, val label: String = "")

private val ex = floatArrayOf(1f, 0f, -1f, 0f)
private val ey = floatArrayOf(0f, 1f, 0f, -1f)

/** Draws a scanned track as a neon race circuit with live car markers. */
@Composable
fun TrackMap(track: Track, markers: List<MapMarker>, modifier: Modifier = Modifier, highlight: Int? = null) {
    val layout = remember(track) { TrackLayout.build(track) }
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val cols = layout.maxX - layout.minX + 1
        val rows = layout.maxY - layout.minY + 1
        val cell = min(wPx / (cols + 0.6f), hPx / (rows + 0.6f))
        val ox = (wPx - cols * cell) / 2f - layout.minX * cell
        val oy = (hPx - rows * cell) / 2f - layout.minY * cell

        fun center(i: Int): Offset {
            val c = layout.cells.getOrNull(i) ?: return Offset(wPx / 2, hPx / 2)
            return Offset(ox + (c.x + 0.5f) * cell, oy + (c.y + 0.5f) * cell)
        }

        val path = remember(layout, cell, ox, oy) {
            Path().apply {
                layout.cells.forEachIndexed { i, c ->
                    val cx = ox + (c.x + 0.5f) * cell
                    val cy = oy + (c.y + 0.5f) * cell
                    val inX = cx - ex[c.entry] * cell / 2
                    val inY = cy - ey[c.entry] * cell / 2
                    val outX = cx + ex[c.exit] * cell / 2
                    val outY = cy + ey[c.exit] * cell / 2
                    if (i == 0) moveTo(inX, inY) else lineTo(inX, inY)
                    if (c.entry == c.exit) lineTo(outX, outY) else quadraticBezierTo(cx, cy, outX, outY)
                }
            }
        }

        Canvas(Modifier.fillMaxSize()) {
            val roadW = cell * 0.62f
            drawPath(path, Neon.Cyan.copy(alpha = 0.10f), style = Stroke(width = roadW * 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, Color(0xFF151B2C), style = Stroke(width = roadW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, Brush.linearGradient(listOf(Neon.Cyan, Neon.Violet, Neon.Magenta)), style = Stroke(width = roadW * 0.06f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(
                path, Color.White.copy(alpha = 0.22f),
                style = Stroke(width = roadW * 0.035f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(cell * 0.12f, cell * 0.1f)))
            )
            // start line: checkered bar across the start piece
            layout.cells.firstOrNull { it.piece.kind == PieceKind.START }?.let { c ->
                val cx = ox + (c.x + 0.5f) * cell
                val cy = oy + (c.y + 0.5f) * cell
                val horizontal = c.entry % 2 == 0
                val n = 6
                val sq = roadW / n
                for (k in 0 until n) for (j in 0 until 2) {
                    val col = if ((k + j) % 2 == 0) Color.White else Color.Black
                    val tl = if (horizontal) Offset(cx - sq + j * sq, cy - roadW / 2 + k * sq) else Offset(cx - roadW / 2 + k * sq, cy - sq + j * sq)
                    drawRect(col, topLeft = tl, size = androidx.compose.ui.geometry.Size(sq, sq))
                }
            }
            highlight?.let { h ->
                val c = center(h)
                drawCircle(Neon.Amber.copy(alpha = 0.35f), radius = cell * 0.45f, center = c)
            }
        }
        markers.forEach { m ->
            Marker(m, center(m.index), cell)
        }
    }
}

@Composable
private fun Marker(m: MapMarker, target: Offset, cell: Float) {
    val pos by animateOffsetAsState(target, animationSpec = tween(350), label = "marker-${m.key}")
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(listOf(m.color.copy(alpha = 0.7f), Color.Transparent), center = pos, radius = cell * 0.5f), radius = cell * 0.5f, center = pos)
            drawCircle(m.color, radius = cell * 0.16f, center = pos)
            drawCircle(Color.White, radius = cell * 0.06f, center = pos)
        }
    }
}
