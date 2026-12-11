package dev.uthsob.hndr.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Bright, friendly hues; each card picks three by its story id so the same story always looks the same. */
private val FluidPalette = listOf(
    0xFFFF6B35, 0xFFFFB627, 0xFFFF3D7F, 0xFFB15CFF, 0xFF5B8CFF, 0xFF00C2D1, 0xFF2EC4B6, 0xFF7BD389,
).map(::Color)

/**
 * Soft, slowly drifting colour blobs behind a card ("fluid" gradient). Drawn in the draw phase only,
 * so animation never recomposes the card. Pair with [rememberFluidPhase].
 */
fun Modifier.fluidBackground(seed: Long, phase: () -> Float, dark: Boolean): Modifier = drawBehind {
    val rnd = Random(seed)
    val alpha = if (dark) 0.30f else 0.34f
    val t = phase() * 2f * PI.toFloat()
    repeat(3) { i ->
        val color = FluidPalette[rnd.nextInt(FluidPalette.size)]
        // Each blob orbits its own anchor point at its own speed and direction.
        val ax = rnd.nextFloat(); val ay = rnd.nextFloat()
        val dir = if (rnd.nextBoolean()) 1f else -1f
        val speed = 1 + i % 2
        val cx = size.width * (ax + 0.18f * cos(t * speed * dir + i * 2.1f))
        val cy = size.height * (ay + 0.14f * sin(t * speed * dir + i * 2.1f))
        val r = size.maxDimension * (0.55f + rnd.nextFloat() * 0.25f)
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
    }
}

/** Phase 0..1 looping every 18 s, or a fixed 0 when still. */
@Composable
fun rememberFluidPhase(animate: Boolean): () -> Float {
    if (!animate) return { 0f }
    val transition = rememberInfiniteTransition(label = "fluid")
    val p = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    return { p.value }
}

@Composable
fun isSurfaceDark(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

private class Piece(val x: Float, val vx: Float, val vy: Float, val spin: Float, val color: Color, val w: Float, val h: Float)

/** One short confetti burst from the top edge. Skip it entirely under reduced motion. */
@Composable
fun ConfettiBurst(modifier: Modifier = Modifier, pieces: Int = 70) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(2600, easing = LinearEasing)) }
    val parts = remember {
        val r = Random(System.nanoTime())
        List(pieces) {
            Piece(
                x = r.nextFloat(), vx = (r.nextFloat() - 0.5f) * 0.5f, vy = 0.2f + r.nextFloat() * 0.5f,
                spin = (r.nextFloat() - 0.5f) * 1440f, color = FluidPalette[r.nextInt(FluidPalette.size)],
                w = 6f + r.nextFloat() * 6f, h = 10f + r.nextFloat() * 8f,
            )
        }
    }
    Canvas(modifier.fillMaxSize()) {
        val t = progress.value
        if (t >= 1f) return@Canvas
        val fade = if (t > 0.75f) (1f - t) / 0.25f else 1f
        parts.forEach { p ->
            // Thrown slightly upward, then gravity takes over.
            val x = size.width * (p.x + p.vx * t)
            val y = size.height * (-0.05f - p.vy * 0.3f * t + 1.4f * t * t + p.vy * t)
            rotate(p.spin * t, Offset(x, y)) {
                drawRect(p.color.copy(alpha = fade), Offset(x - p.w / 2, y - p.h / 2), Size(p.w * density / 2.5f, p.h * density / 2.5f))
            }
        }
    }
}
