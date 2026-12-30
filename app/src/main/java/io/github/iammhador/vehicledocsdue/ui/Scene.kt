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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.github.iammhador.vehicledocsdue.domain.Art
import io.github.iammhador.vehicledocsdue.domain.PaperStatus
import kotlin.math.floor
import kotlin.math.sqrt
import kotlin.math.cos
import kotlin.math.sin

class SkyColours(val top: Color, val middle: Color, val bottom: Color, val far: Color, val mid: Color, val land: Color, val landDark: Color, val dark: Boolean)

fun sky(s: PaperStatus) = when (s) {
    PaperStatus.VALID -> SkyColours(Color(0xFF6FAFD6), Color(0xFFA9D2E6), Color(0xFFE3EFEC), Color(0xFFA8C9C4), Color(0xFF7FA9A0), Color(0xFF5E9A6B), Color(0xFF47805A), false)
    PaperStatus.SOON -> SkyColours(Color(0xFFD9784F), Color(0xFFEDA872), Color(0xFFF9DDB0), Color(0xFFD59A78), Color(0xFFA8735F), Color(0xFF86885A), Color(0xFF6A6E4A), false)
    PaperStatus.EXPIRED -> SkyColours(Color(0xFF10172B), Color(0xFF1F2A48), Color(0xFF3B4668), Color(0xFF2B3756), Color(0xFF1D2743), Color(0xFF24423F), Color(0xFF1A3332), true)
    PaperStatus.NONE -> SkyColours(Color(0xFF93B6CF), Color(0xFFC4D3DA), Color(0xFFF0E6DC), Color(0xFFBAC8C9), Color(0xFF92A9AB), Color(0xFF7FA489), Color(0xFF658C73), false)
}

private const val DEG = 57.2958f
private const val VEHICLE = 1.36f

/**
 * A road at a time of day. It is decoration: the sign above it says the same thing in words.
 * [room] is the height kept free for the vehicle, so it also fits on a phone lying on its side.
 */
@Composable
fun LittleWorld(status: PaperStatus, art: Art, colour: Color, moving: Boolean, modifier: Modifier = Modifier, room: Dp = 164.dp, empty: Boolean = false) {
    val s = sky(status); val time = if (moving) 600 else 0
    val spec = tween<Color>(time, easing = LinearOutSlowInEasing)
    val top by animateColorAsState(s.top, spec, label = "top"); val middle by animateColorAsState(s.middle, spec, label = "middle"); val bottom by animateColorAsState(s.bottom, spec, label = "bottom")
    val far by animateColorAsState(s.far, spec, label = "far"); val mid by animateColorAsState(s.mid, spec, label = "mid")
    val land by animateColorAsState(s.land, spec, label = "land"); val landDark by animateColorAsState(s.landDark, spec, label = "landDark")
    val night by animateFloatAsState(if (s.dark) 1f else 0f, tween(time), label = "night")
    val dusk by animateFloatAsState(if (status == PaperStatus.SOON) 1f else 0f, tween(time), label = "dusk")
    // A short drive when the vehicle changes, then rest. Endless movement would drain the battery.
    val travelled = remember { Animatable(0f) }
    LaunchedEffect(art, colour, moving) { if (moving) travelled.animateTo(travelled.value + 220f, tween(2_400, easing = LinearOutSlowInEasing)) }

    Canvas(modifier.clipToBounds().clearAndSetSemantics { }) {
        drawRect(Brush.verticalGradient(0f to top, 0.55f to middle, 1f to bottom))
        val u = minOf(size.width / 400f, room.toPx() / 190f) // 190: the tallest vehicle, the road under its wheels, and some air below the sign
        val travel = travelled.value
        scale(u, u, Offset.Zero) {
            val w = size.width / u; val h = size.height / u
            val r = maxOf(640f, w * w / 250f) // a wide, gentle horizon on every screen
            val c = Offset(w / 2, h - 63f + r)
            heavens(night, dusk, w, h)
            ridge(far, travel * 0.15f, w, h, r)
            along(c, r + 4f, w, travel * 0.45f, 58f, 0f) { i -> silhouette(i.mod(7), mid, night) }
            drawCircle(land, r + 5f, c)
            along(c, r + 4f, w, travel, 92f, 0.35f, { it.mod(4) == 0 || it.mod(4) == 3 }) { i -> near(i.mod(4), land, landDark, night) }
            drawCircle(Color(0xFF3A4147), r, c)
            drawCircle(Color(0xFF454D54), r - 2.5f, c, style = Stroke(5f))
            drawCircle(Color(0xFFE9ECE8), r - 2.5f, c, style = Stroke(1.2f)); drawCircle(Color(0xFFE9ECE8), r - 23.5f, c, style = Stroke(1.2f))
            drawCircle(Color(0xFFE9ECE8), r - 13f, c, style = Stroke(1.8f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 18f), travel)))
            drawCircle(landDark, r - 26f, c)
            val wheel = when (art) { Art.MOTORCYCLE -> 20f; Art.SCOOTER, Art.CNG -> 13f; Art.PICKUP -> 15f; else -> 14f }
            if (!empty) translate(w / 2, h - 56f) { scale(VEHICLE, VEHICLE, Offset.Zero) { vehicle(art, colour, travel / (wheel * VEHICLE) * DEG, night > 0.5f) } }
        }
    }
}

/** Draws only the things that can be seen, standing on the horizon. [lean] is how much they follow the slope. */
private fun DrawScope.along(c: Offset, radius: Float, w: Float, moved: Float, gap: Float, lean: Float, upright: (Int) -> Boolean = { false }, draw: DrawScope.(Int) -> Unit) {
    val first = floor((moved - w / 2 - 80) / gap).toInt()
    for (i in first..first + ((w + 160) / gap).toInt() + 1) {
        val a = (i * gap - moved) / radius
        translate(c.x + radius * sin(a), c.y - radius * cos(a)) { rotate(if (upright(i)) 0f else a * lean * DEG, Offset.Zero) { draw(i) } }
    }
}

private fun DrawScope.heavens(night: Float, dusk: Float, w: Float, h: Float) {
    if (night > 0f) for (i in 0 until 18) drawCircle(Color.White.copy(alpha = night * 0.7f), if (i % 5 == 0) 1.4f else 0.8f, Offset((i * 83 + 17) % w, (i * 47 + 11) % (h * 0.5f)))
    val x = w - 70f
    if (night < 1f) {
        val at = Offset(x, h * (0.56f + 0.08f * dusk)); val sun = lerp(Color(0xFFFFF3C4), Color(0xFFFFE2A0), dusk)
        drawCircle(Brush.radialGradient(listOf(sun.copy(alpha = 0.7f * (1 - night)), sun.copy(alpha = 0f)), at, 60f), 60f, at)
        drawCircle(sun.copy(alpha = 1 - night), 18f, at)
    }
    if (night > 0f) {
        val at = Offset(x, h * 0.57f); val moon = Color(0xFFF1EBD6)
        drawCircle(Brush.radialGradient(listOf(moon.copy(alpha = 0.22f * night), moon.copy(alpha = 0f)), at, 60f), 60f, at)
        drawPath(Path.combine(PathOperation.Difference, Path().apply { addOval(Rect(at, 17f)) }, Path().apply { addOval(Rect(at + Offset(8f, -5f), 15f)) }), moon.copy(alpha = night))
    }
    val white = Color.White.copy(alpha = 0.7f - 0.62f * night)
    cloud(w * 0.05f, h * 0.52f, 0.9f, white); cloud(w * 0.17f, h * 0.44f, 0.55f, white)
}

private fun DrawScope.cloud(x: Float, y: Float, s: Float, c: Color) = translate(x, y) {
    scale(s, s, Offset.Zero) {
        drawPath(Path().apply { moveTo(4f, 24f); cubicTo(-6f, 24f, -4f, 11f, 7f, 12f); cubicTo(9f, 0f, 26f, -3f, 31f, 7f); cubicTo(40f, 2f, 50f, 9f, 47f, 15f); cubicTo(57f, 14f, 58f, 24f, 50f, 24f); close() }, c)
    }
}

private fun DrawScope.ridge(c: Color, moved: Float, w: Float, h: Float, r: Float) = drawPath(Path().apply {
    moveTo(-10f, h); var x = -10f
    while (x <= w + 10f) {
        val d = x - w / 2; val drop = r - sqrt(r * r - d * d)
        lineTo(x, h - 63f + drop - 26f - 13f * sin((x + moved) / 62f) - 6f * sin((x + moved) / 27f)); x += 8f
    }
    lineTo(w + 10f, h); close()
}, c)

private fun DrawScope.silhouette(kind: Int, c: Color, night: Float) {
    fun block(width: Float, height: Float) {
        drawRect(c, Offset(-width / 2, -height), Size(width, height + 8f))
        if (night > 0f) for (k in 0..1) drawRect(Color(0xFFF2C879).copy(alpha = night), Offset(-width / 2 + 4f + k * 8f, -height + 7f + k * 9f), Size(3f, 4f))
    }
    when (kind) {
        0 -> block(22f, 26f); 2 -> block(18f, 38f); 4 -> block(28f, 30f)
        1 -> { drawCircle(c, 11f, Offset(-7f, -14f)); drawCircle(c, 8f, Offset(8f, -10f)); drawRect(c, Offset(-8.5f, -12f), Size(3f, 20f)); drawRect(c, Offset(6.5f, -8f), Size(3f, 16f)) }
        3 -> { drawRoundRect(c, Offset(-9f, -40f), Size(18f, 13f), CornerRadius(3f)); for (x in listOf(-7f, 5f)) drawRect(c, Offset(x, -28f), Size(2f, 36f)) }
        5 -> drawPath(Path().apply { moveTo(-24f, 8f); lineTo(-24f, -12f); lineTo(0f, -19f); lineTo(24f, -12f); lineTo(24f, 8f); close() }, c)
        else -> { drawLine(c, Offset(-5f, 8f), Offset(0f, -48f), 1.6f); drawLine(c, Offset(5f, 8f), Offset(0f, -48f), 1.6f); for (k in 1..3) drawLine(c, Offset(-4f + k, -k * 11f), Offset(4f - k, -k * 11f), 1.2f) }
    }
}

private fun DrawScope.near(kind: Int, land: Color, dark: Color, night: Float) {
    fun dim(x: Color) = lerp(x, Color(0xFF1D2743), night * 0.6f)
    val leaf = lerp(land, dark, 0.7f)
    when (kind) {
        0 -> { // street lamp
            val post = dim(Color(0xFF5C686D)); drawLine(post, Offset(0f, 8f), Offset(0f, -46f), 2f); drawLine(post, Offset(0f, -46f), Offset(11f, -48f), 2f)
            if (night > 0f) drawCircle(Brush.radialGradient(listOf(Color(0xFFF2C879).copy(alpha = 0.5f * night), Color(0x00F2C879)), Offset(11f, -46f), 16f), 16f, Offset(11f, -46f))
            drawRoundRect(lerp(Color(0xFFDDE2DC), Color(0xFFF7DDA0), night), Offset(7f, -48.5f), Size(8f, 2.6f), CornerRadius(1.3f))
        }
        1 -> { drawRect(dim(Color(0xFF6B5646)), Offset(-1.5f, -14f), Size(3f, 22f)); drawCircle(leaf, 15f, Offset(0f, -25f)); drawCircle(Color.White.copy(alpha = 0.12f * (1 - night * 0.7f)), 9f, Offset(4f, -29f)) }
        2 -> { drawOval(leaf, Offset(-16f, -7f), Size(20f, 16f)); drawOval(lerp(leaf, land, 0.35f), Offset(-3f, -5f), Size(18f, 14f)) }
        else -> { // kilometre stone
            drawPath(Path().apply { addRoundRect(RoundRect(Rect(-5f, -10f, 5f, 8f), CornerRadius(5f), CornerRadius(5f), CornerRadius(0f), CornerRadius(0f))) }, dim(Color(0xFFF1F3EF)))
            drawPath(Path().apply { moveTo(-5f, -4f); lineTo(-5f, -5f); cubicTo(-5f, -11.7f, 5f, -11.7f, 5f, -5f); lineTo(5f, -4f); close() }, dim(Color(0xFFE2B33C)))
        }
    }
}
