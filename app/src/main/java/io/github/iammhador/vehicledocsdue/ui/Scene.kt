package io.github.iammhador.vehicledocsdue.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.github.iammhador.vehicledocsdue.domain.Art
import io.github.iammhador.vehicledocsdue.domain.PaperStatus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class SkyColours(val top: Color, val bottom: Color, val land: Color, val landDark: Color, val dark: Boolean)

fun sky(s: PaperStatus) = when (s) {
    PaperStatus.VALID -> SkyColours(Color(0xFF62C3F5), Color(0xFFD9F3FF), Color(0xFF57BE6B), Color(0xFF3C9E57), false)
    PaperStatus.SOON -> SkyColours(Color(0xFFF2734A), Color(0xFFFFD79A), Color(0xFF8FA850), Color(0xFF6E8B45), false)
    PaperStatus.EXPIRED -> SkyColours(Color(0xFF141A3C), Color(0xFF46407E), Color(0xFF2F5D5A), Color(0xFF234846), true)
    PaperStatus.NONE -> SkyColours(Color(0xFF9CC9F0), Color(0xFFFFE3D3), Color(0xFF7CC48A), Color(0xFF5CA873), false)
}

/** The little world. It is decoration: the sign next to it says the same thing in words. */
@Composable
fun LittleWorld(status: PaperStatus, art: Art, colour: Color, moving: Boolean, modifier: Modifier = Modifier) {
    val s = sky(status)
    val spec = tween<Color>(if (moving) 1200 else 0)
    val top by animateColorAsState(s.top, spec, label = "top")
    val bottom by animateColorAsState(s.bottom, spec, label = "bottom")
    val land by animateColorAsState(s.land, spec, label = "land")
    val landDark by animateColorAsState(s.landDark, spec, label = "landDark")
    val night by animateFloatAsState(if (s.dark) 1f else 0f, tween(if (moving) 1200 else 0), label = "night")
    val dusk by animateFloatAsState(if (status == PaperStatus.SOON) 1f else 0f, tween(if (moving) 1200 else 0), label = "dusk")
    // A short drive when the vehicle or its state changes, then rest. Endless movement would drain the battery.
    val clock = remember { Animatable(0f) }
    LaunchedEffect(status, art, colour, moving) { if (moving) clock.animateTo(clock.value + 32f, tween(7_000, easing = LinearOutSlowInEasing)) }

    Canvas(modifier.clipToBounds().clearAndSetSemantics { }) {
        val u = size.width / 400f
        drawRect(Brush.verticalGradient(listOf(top, bottom)))
        val turn = clock.value
        scale(u, u, Offset.Zero) {
            val h = size.height / u
            // The planet: big, cut off by the bottom edge.
            val r = 230f
            val centre = Offset(200f, h - 122f + r)
            heavens(night, dusk, turn, h)
            // Far hills give depth and turn more slowly.
            rotate(-turn * 0.5f, centre) {
                for (i in 0 until 14) place(centre, r + 4, i * 360f / 14) {
                    drawOval(lerp(land, bottom, 0.45f), Offset(-62f, -26f - (i % 3) * 9), Size(124f, 70f))
                }
            }
            rotate(-turn, centre) {
                scenery(centre, r + 3, night, land, landDark)
                drawCircle(landDark, r + 7, centre)
                drawCircle(land, r + 4, centre)
                drawCircle(Color(0xFF3B3E47), r - 13, centre, style = Stroke(27f))
                drawCircle(Color(0xFFEDE6D6), r, centre, style = Stroke(2f))
                drawCircle(Color(0xFFEDE6D6), r - 26, centre, style = Stroke(2f))
                drawCircle(Color(0xFFFFD35C), r - 13, centre, style = Stroke(2.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 13.3f))))
                drawCircle(landDark, r - 27, centre)
                for (i in 0 until 12) place(centre, r - 45, i * 30f) {
                    when (i % 3) {
                        0 -> drawOval(lerp(Color(0xFF43B7D9), Color(0xFF24406E), night), Offset(-34f, -8f), Size(68f, 26f))
                        1 -> for (k in 0..3) drawRoundRect(lerp(Color(0xFFF2CB57), Color(0xFF6B6A4A), night), Offset(-30f + k * 16, -8f), Size(10f, 24f), CornerRadius(3f))
                        else -> { bush(-18f, land); bush(4f, lerp(land, Color.White, 0.12f)); bush(24f, land) }
                    }
                }
            }
            translate(200f, h - 122f + 7) { scale(1.36f, 1.36f, Offset.Zero) { vehicle(art, colour, turn * 34f, night > 0.5f) } }
        }
    }
}

private fun DrawScope.place(c: Offset, r: Float, deg: Float, draw: DrawScope.() -> Unit) =
    rotate(deg, c) { translate(c.x, c.y - r) { draw() } }

private fun DrawScope.bush(x: Float, c: Color) { drawCircle(c, 8f, Offset(x, 0f)); drawCircle(c, 6f, Offset(x + 7, 3f)); drawCircle(c, 6f, Offset(x - 7, 3f)) }

private fun DrawScope.heavens(night: Float, dusk: Float, turn: Float, h: Float) {
    if (night > 0f) for (i in 0 until 34) {
        val x = (i * 83 + 17) % 400f; val y = (i * 47 + 11) % (h * 0.62f)
        val tw = 0.55f + 0.45f * sin((turn * 8 + i * 40) * PI.toFloat() / 180f)
        drawCircle(Color.White.copy(alpha = night * tw), if (i % 5 == 0) 1.9f else 1.1f, Offset(x, y))
    }
    val sunY = 52f + dusk * (h * 0.30f)
    val sun = lerp(Color(0xFFFFE07A), Color(0xFFFFF0C9), dusk)
    if (night < 1f) for (k in 3 downTo 0) drawCircle(sun.copy(alpha = (1 - night) * if (k == 0) 1f else 0.16f), 24f + k * 13, Offset(326f, sunY))
    if (night > 0f) {
        drawCircle(Color(0xFFF7F0D8).copy(alpha = night * 0.12f), 42f, Offset(326f, 58f))
        drawPath(Path.combine(PathOperation.Difference, Path().apply { addOval(Rect(Offset(326f, 58f), 24f)) }, Path().apply { addOval(Rect(Offset(337f, 51f), 21f)) }), Color(0xFFF7F0D8).copy(alpha = night))
    }
    for (i in 0..3) {
        val x = ((i * 135f + turn * (1.6f + i * 0.35f)) % 520f) - 60f
        val y = 34f + (i * 37) % 90
        cloud(x, y, 0.75f + (i % 2) * 0.35f, Color.White.copy(alpha = 0.88f - 0.72f * night))
    }
}

private fun DrawScope.cloud(x: Float, y: Float, s: Float, c: Color) = translate(x, y) {
    scale(s, s, Offset.Zero) {
        drawPath(Path().apply {
            addOval(Rect(0f, 4f, 26f, 26f)); addOval(Rect(13f, -8f, 45f, 24f)); addOval(Rect(33f, 2f, 60f, 26f)); addRoundRect(RoundRect(6f, 12f, 54f, 26f, CornerRadius(7f)))
        }.let { p -> Path.combine(PathOperation.Union, p, Path()) }, c)
    }
}

private fun DrawScope.scenery(c: Offset, r: Float, night: Float, land: Color, dark: Color) {
    val window = lerp(Color(0xFF8FD3EE), Color(0xFFFFD97A), night)
    fun dim(x: Color) = lerp(x, Color(0xFF1E2447), night * 0.55f)
    val n = 36
    for (i in 0 until n) place(c, r, i * 360f / n) {
        when ((i * 7) % 12) {
            0, 5 -> { // house
                drawRect(dim(Color(0xFFFFF1DC)), Offset(-14f, -24f), Size(28f, 26f))
                drawPath(Path().apply { moveTo(-19f, -23f); lineTo(0f, -40f); lineTo(19f, -23f); close() }, dim(if (i % 2 == 0) Color(0xFFE2603F) else Color(0xFF3F7FC4)))
                drawRect(window, Offset(-9f, -18f), Size(7f, 7f)); drawRect(dim(Color(0xFF8A5A3B)), Offset(3f, -14f), Size(7f, 14f))
            }
            2 -> { // flats
                drawRoundRect(dim(Color(0xFFF0B48A)), Offset(-13f, -58f), Size(26f, 60f), CornerRadius(3f))
                for (a in 0..3) for (b in 0..1) drawRect(if ((a + b + i) % 3 == 0) dim(Color(0xFF8FD3EE)) else window, Offset(-8f + b * 10, -52f + a * 12), Size(6f, 7f))
            }
            8 -> { // street lamp
                drawLine(dim(Color(0xFF5B6070)), Offset(0f, 2f), Offset(0f, -40f), 2.4f); drawLine(dim(Color(0xFF5B6070)), Offset(0f, -40f), Offset(10f, -42f), 2.4f)
                if (night > 0f) drawCircle(Color(0xFFFFE9A0).copy(alpha = 0.3f * night), 13f, Offset(11f, -38f))
                drawCircle(lerp(Color(0xFFE9EDF2), Color(0xFFFFE9A0), night), 3.4f, Offset(11f, -40f))
            }
            3, 10 -> { // palm
                drawPath(Path().apply { moveTo(-2f, 2f); quadraticTo(4f, -22f, 0f, -42f) }, dim(Color(0xFF9A6B42)), style = Stroke(4f))
                for (k in 0..5) { val a = (k * 36 + 180) * PI.toFloat() / 180f
                    drawPath(Path().apply { moveTo(0f, -42f); quadraticTo(cos(a) * 12, -42 + sin(a) * 12 - 6, cos(a) * 21, -40 + sin(a) * 9 + 3) }, lerp(Color(0xFF2E9E5B), dark, night), style = Stroke(4.4f, cap = StrokeCap.Round)) }
            }
            6 -> { // pine
                drawRect(dim(Color(0xFF7D5535)), Offset(-2.5f, -8f), Size(5f, 10f))
                for (k in 0..2) drawPath(Path().apply { moveTo(-15f + k * 3, -6f - k * 12); lineTo(0f, -26f - k * 12); lineTo(15f - k * 3, -6f - k * 12); close() }, lerp(lerp(Color(0xFF1F7A4D), Color(0xFF3AA36B), k / 2f), dark, night))
            }
            else -> { // round tree
                drawRect(dim(Color(0xFF7D5535)), Offset(-2.5f, -14f), Size(5f, 16f))
                val g = lerp(if (i % 2 == 0) Color(0xFF3FA95B) else Color(0xFF6DBE4B), dark, night)
                drawCircle(g, 13f, Offset(0f, -24f)); drawCircle(lerp(g, Color.White, 0.16f), 7f, Offset(-3f, -28f))
            }
        }
    }
}
