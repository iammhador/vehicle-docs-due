package io.github.iammhador.vehicledocsdue.ui

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import io.github.iammhador.vehicledocsdue.domain.Art

/**
 * Original layered drawings, made only of shapes. Each one faces right and stands on y = 0,
 * with negative y going up. About 150 units wide.
 */
val BodyColours = listOf(
    Color(0xFFC8402B), Color(0xFF2A66A8), Color(0xFF1E7F5C), Color(0xFFD99A1B), Color(0xFF6B4A8C), Color(0xFFECEDE8), Color(0xFF2B2F35),
)

private val Tyre = Color(0xFF1E2226)
private val Dark = Color(0xFF23282C)
private val Metal = Color(0xFFB9C1C6)
private val MetalDark = Color(0xFF7D868C)
private val Pale = Color(0xFFE9ECE8)
private val Edge = Color(0x73FFFFFF)
private val Rear = Color(0xFF9E1F1A)

private fun Color.darker(f: Float = 0.74f) = Color(red * f, green * f, blue * f, 1f)
/** Light from above: a little brighter at the top, darker toward the road. */
private fun body(c: Color, top: Float, bottom: Float) = Brush.verticalGradient(0f to lerp(c, Color.White, 0.16f), 0.45f to c, 1f to c.darker(), startY = top, endY = bottom)
private fun glass(top: Float, bottom: Float, night: Boolean) =
    if (night) Brush.verticalGradient(listOf(Color(0xFF7A7361), Color(0xFF4A4C4E)), top, bottom) else Brush.verticalGradient(listOf(Color(0xFFDCEBF0), Color(0xFF8FB3C2)), top, bottom)

private fun DrawScope.shape(c: Color, build: Path.() -> Unit) = drawPath(Path().apply(build), c)
private fun DrawScope.shape(b: Brush, build: Path.() -> Unit) = drawPath(Path().apply(build), b)
private fun DrawScope.pane(b: Brush, build: Path.() -> Unit) { val p = Path().apply(build); drawPath(p, b); drawPath(p, Dark, style = Stroke(1f, join = StrokeJoin.Round)) }
private fun DrawScope.curve(c: Color, w: Float, build: Path.() -> Unit) = drawPath(Path().apply(build), c, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
private fun DrawScope.box(c: Color, l: Float, t: Float, r: Float, b: Float, rad: Float = 2f) = drawRoundRect(c, Offset(l, t), Size(r - l, b - t), CornerRadius(rad))
private fun DrawScope.box(c: Brush, l: Float, t: Float, r: Float, b: Float, rad: Float = 2f) = drawRoundRect(c, Offset(l, t), Size(r - l, b - t), CornerRadius(rad))
private fun DrawScope.line(c: Color, w: Float, vararg p: Float) = curve(c, w) { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]) }
private fun DrawScope.lamp(x: Float, y: Float, r: Float) { drawCircle(Color(0xFFF7F8F4), r, Offset(x, y)); drawCircle(Color(0xFF9CA5AB), r, Offset(x, y), style = Stroke(1f)) }

private enum class Rim { CAR, BIKE, HEAVY }

private fun DrawScope.wheel(x: Float, r: Float, turn: Float, kind: Rim) {
    val c = Offset(x, -r)
    drawCircle(Tyre, r, c); drawCircle(Color(0xFF343A40), r * 0.88f, c, style = Stroke(1f))
    val rim = Brush.verticalGradient(listOf(Color(0xFFE4E8EA), Color(0xFF9CA5AB)), c.y - r * 0.7f, c.y + r * 0.7f)
    rotate(turn, c) {
        when (kind) {
            Rim.CAR -> {
                drawCircle(Color(0xFF2C3237), r * 0.68f, c); drawCircle(MetalDark, r * 0.44f, c); drawCircle(rim, r * 0.66f, c, style = Stroke(r * 0.09f))
                for (i in 0 until 5) rotate(i * 72f, c) { for (d in listOf(-0.09f, 0.09f)) drawLine(rim, c + Offset(d * r, 0f), c + Offset(d * r * 1.7f, -r * 0.64f), r * 0.1f) }
            }
            Rim.BIKE -> {
                drawCircle(rim, r * 0.76f, c, style = Stroke(r * 0.07f)); drawCircle(MetalDark, r * 0.3f, c, style = Stroke(r * 0.07f))
                for (i in 0 until 8) { rotate(i * 45f, c) { drawLine(Color(0xFFB4BCC1), c + Offset(-r * 0.12f, 0f), c + Offset(r * 0.1f, -r * 0.74f), 0.9f); drawLine(Color(0xFFB4BCC1), c + Offset(r * 0.12f, 0f), c + Offset(-r * 0.1f, -r * 0.74f), 0.9f) } }
            }
            Rim.HEAVY -> { drawCircle(rim, r * 0.64f, c); drawCircle(MetalDark, r * 0.64f, c, style = Stroke(1f)); for (i in 0 until 8) rotate(i * 45f, c) { drawCircle(Color(0xFF4A5258), r * 0.075f, c + Offset(0f, -r * 0.45f)) } }
        }
        drawCircle(Metal, r * 0.16f, c); drawCircle(Color(0xFF4A5258), r * 0.16f, c, style = Stroke(0.8f))
    }
}
private fun DrawScope.arch(x: Float, r: Float) { drawArc(Color(0xFF14181B), 180f, 180f, true, Offset(x - r - 2.2f, -2 * r - 2.2f), Size(2 * r + 4.4f, 2 * r + 4.4f)) }

fun DrawScope.vehicle(art: Art, colour: Color, turn: Float, lights: Boolean) {
    drawOval(Color(0x1F000000), Offset(-79f, -5.5f), Size(158f, 11f)); drawOval(Color(0x59000000), Offset(-65f, -2.5f), Size(130f, 5f))
    if (lights) {
        val (x, y) = when (art) { Art.CAR -> 73f to -27f; Art.MOTORCYCLE -> 46f to -52f; Art.CNG -> 52f to -33f; Art.SCOOTER -> 41f to -62f; Art.VAN -> 75f to -29f; Art.PICKUP -> 75f to -30f; Art.BUS -> 78f to -24f; Art.TRUCK -> 77f to -27f }
        drawPath(Path().apply { moveTo(x, y - 2.5f); lineTo(x + 70, y - 10); lineTo(x + 70, y + 17); lineTo(x, y + 2.5f); close() }, Brush.horizontalGradient(listOf(Color(0x73FFF1C2), Color(0x00FFF1C2)), x, x + 70))
    }
    when (art) {
        Art.CAR -> car(colour, turn, lights)
        Art.MOTORCYCLE -> motorcycle(colour, turn)
        Art.SCOOTER -> scooter(colour, turn)
        Art.CNG -> cng(colour, turn, lights)
        Art.VAN -> van(colour, turn, lights)
        Art.PICKUP -> pickup(colour, turn, lights)
        Art.BUS -> bus(colour, turn, lights)
        Art.TRUCK -> truck(colour, turn, lights)
    }
}

private fun DrawScope.car(c: Color, turn: Float, night: Boolean) {
    val seam = c.darker(0.6f)
    shape(body(c, -63f, -10f)) {
        moveTo(-72f, -14f); lineTo(-73f, -27f); quadraticTo(-73f, -36f, -62f, -38f); lineTo(-48f, -40f)
        quadraticTo(-36f, -62f, -22f, -63f); lineTo(14f, -63f); quadraticTo(24f, -62f, 40f, -40f)
        lineTo(62f, -36f); quadraticTo(74f, -33f, 74f, -22f); lineTo(74f, -14f); quadraticTo(74f, -10f, 68f, -10f); lineTo(-68f, -10f); quadraticTo(-72f, -10f, -72f, -14f); close()
    }
    curve(Edge, 1.2f) { moveTo(-44f, -46f); quadraticTo(-34f, -61.6f, -21f, -62.2f); lineTo(13f, -62.2f); quadraticTo(19f, -61.6f, 25f, -56f) }
    curve(Edge, 1.2f) { moveTo(41f, -39.4f); lineTo(61f, -35.4f); quadraticTo(68f, -33.8f, 71f, -30f) }
    val g = glass(-57f, -40f, night)
    pane(g) { moveTo(-41f, -40f); quadraticTo(-32f, -57f, -22f, -57f); lineTo(-7f, -57f); lineTo(-7f, -40f); close() }
    pane(g) { moveTo(-2.5f, -40f); lineTo(-2.5f, -57f); lineTo(12f, -57f); quadraticTo(20f, -56f, 31f, -40f); close() }
    if (!night) shape(Color(0x38FFFFFF)) { moveTo(6f, -40.5f); lineTo(13f, -56.5f); lineTo(17f, -54.5f); lineTo(12f, -40.5f); close() }
    curve(seam, 0.9f) { moveTo(-4.7f, -39f); lineTo(-4.7f, -13f) }; curve(seam, 0.9f) { moveTo(33f, -38f); quadraticTo(33f, -24f, 27f, -13f) }; curve(seam, 0.9f) { moveTo(-41f, -38f); quadraticTo(-37f, -34f, -29f, -30f) }
    line(seam, 1f, -26f, -13f, 28f, -13f); curve(seam.copy(alpha = 0.5f), 0.9f) { moveTo(-70f, -30f); quadraticTo(0f, -34f, 72f, -28f) }
    line(Dark, 1.8f, -17f, -34.5f, -10f, -34.5f); line(Dark, 1.8f, 17f, -34.5f, 24f, -34.5f)
    shape(Dark) { moveTo(30f, -41f); lineTo(30f, -46f); quadraticTo(36f, -48f, 37f, -43f); lineTo(35f, -41f); close() }
    shape(Color(0xFFF7F8F4)) { moveTo(64f, -33.5f); quadraticTo(72f, -31f, 73.6f, -24f); lineTo(67f, -25f); close() }; curve(Color(0xFF9CA5AB), 0.9f) { moveTo(64f, -33.5f); lineTo(67f, -25f); lineTo(73.6f, -24f) }
    box(Rear, -73.5f, -33f, -68.5f, -25f, 1.5f)
    box(Dark, 65f, -15.5f, 75.5f, -11f, 1.5f); box(Dark, -75f, -15.5f, -65f, -11f, 1.5f)
    for (x in listOf(-43f, 45f)) { arch(x, 14f); wheel(x, 14f, turn, Rim.CAR) }
}

private fun DrawScope.motorcycle(c: Color, turn: Float) {
    val frame = Color(0xFF2E3439)
    wheel(-44f, 20f, turn, Rim.BIKE); wheel(46f, 20f, turn, Rim.BIKE)
    line(MetalDark, 4f, -44f, -20f, -12f, -24f); line(Metal, 4f, 46f, -20f, 31f, -62f); line(Edge, 1f, 45f, -20f, 30.5f, -61f)
    line(frame, 3.6f, -14f, -22f, -24f, -46f, 22f, -48f, 10f, -20f); line(MetalDark, 2.6f, -36f, -24f, -28f, -46f)
    box(Brush.verticalGradient(listOf(Color(0xFF6A737A), Color(0xFF3A4147)), -36f, -13f), -14f, -36f, 14f, -13f, 4f)
    for (i in 0..4) line(Color(0xFF9CA5AB), 1f, -10f, -33f + i * 3.2f, 10f, -33f + i * 3.2f)
    drawCircle(Metal, 6.5f, Offset(3f, -17f)); drawCircle(MetalDark, 6.5f, Offset(3f, -17f), style = Stroke(1f)); drawCircle(Color(0xFF4A5258), 2.6f, Offset(3f, -17f))
    curve(Color(0xFF3A4147), 1.4f) { moveTo(-44f, -24f); lineTo(-8f, -22f) }; curve(Color(0xFF3A4147), 1.4f) { moveTo(-44f, -16f); lineTo(-8f, -15f) }
    line(MetalDark, 3.6f, 8f, -13f, -20f, -10.5f, -58f, -14f); line(Metal, 5.4f, -36f, -11.8f, -57f, -14f); line(Dark, 2.6f, -9f, -13f, -2f, -10.5f)
    shape(body(c, -64f, -43f)) { moveTo(-16f, -49f); quadraticTo(-10f, -63f, 8f, -64f); quadraticTo(27f, -64f, 30f, -52f); quadraticTo(18f, -43f, -10f, -44f); close() }
    curve(Edge, 1.2f) { moveTo(-11f, -56f); quadraticTo(-4f, -62.6f, 8f, -63f); quadraticTo(20f, -63f, 26f, -58f) }; drawOval(Metal, Offset(5f, -65.6f), Size(8f, 3f))
    curve(c.darker(0.6f), 0.9f) { moveTo(-10f, -49f); quadraticTo(8f, -47f, 25f, -52f) }
    shape(Color(0xFF26221F)) { moveTo(-12f, -48f); quadraticTo(-30f, -56f, -52f, -58f); quadraticTo(-60f, -57f, -56f, -52f); quadraticTo(-40f, -44f, -14f, -43f); close() }
    curve(Color(0xFF6A625B), 0.9f) { moveTo(-15f, -46f); quadraticTo(-36f, -50f, -54f, -54.5f) }; curve(Color(0x4DFFFFFF), 1f) { moveTo(-20f, -51f); quadraticTo(-36f, -56f, -50f, -57f) }
    shape(body(c, -51f, -33f)) { moveTo(-22f, -44f); lineTo(-50f, -51f); lineTo(-42f, -37f); lineTo(-22f, -33f); close() }
    shape(body(c, -46f, -30f)) { moveTo(-66f, -34f); quadraticTo(-60f, -46f, -42f, -44f); quadraticTo(-24f, -41f, -22f, -30f); quadraticTo(-34f, -40f, -46f, -40.6f); quadraticTo(-58f, -40.6f, -66f, -34f); close() }
    shape(body(c, -45f, -27f)) { moveTo(26f, -34f); quadraticTo(34f, -45f, 50f, -43.5f); quadraticTo(66f, -40f, 68f, -27f); quadraticTo(58f, -39f, 46f, -40f); quadraticTo(35f, -40f, 26f, -34f); close() }
    curve(frame, 1.2f) { moveTo(27f, -68f); quadraticTo(36f, -66f, 37f, -58f) }
    drawCircle(Color(0xFF3A4147), 7.6f, Offset(37.5f, -53f)); lamp(41f, -52.6f, 5.2f)
    line(Dark, 3.2f, 31f, -62f, 25f, -71f, 15f, -70f); line(Color(0xFF14181B), 4.4f, 20f, -70.5f, 13.5f, -69.8f); line(MetalDark, 1.4f, 27f, -69f, 23.5f, -80f); drawOval(Dark, Offset(17f, -86f), Size(12f, 7.4f)); drawOval(Color(0x4DFFFFFF), Offset(19f, -85f), Size(6f, 2.4f))
    box(Rear, -61.5f, -55f, -56f, -49.5f, 1.6f); line(frame, 1.4f, -56f, -51f, -50f, -50f)
}

/** The front mudguard of small vehicles, over a wheel of radius 13 at [x]. */
private fun DrawScope.mudguard(c: Color, x: Float) = translate(x - 44f, 0f) {
    shape(body(c, -31f, -14f)) { moveTo(28f, -17f); quadraticTo(31f, -30f, 44f, -30f); quadraticTo(57f, -30f, 60f, -17f); quadraticTo(54f, -25.5f, 44f, -25.5f); quadraticTo(34f, -25.5f, 28f, -17f); close() }
    curve(Edge, 1f) { moveTo(32f, -23f); quadraticTo(37f, -29.2f, 44f, -29.2f); quadraticTo(52f, -29.2f, 56f, -23f) }
}

private fun DrawScope.scooter(c: Color, turn: Float) {
    line(MetalDark, 5f, -40f, -13f, -20f, -15.5f); wheel(-40f, 13f, turn, Rim.CAR)
    line(Metal, 4f, 46f, -13f, 32f, -56f); wheel(46f, 13f, turn, Rim.CAR)
    shape(body(c, -46f, -14f)) {
        moveTo(-60f, -40f); quadraticTo(-40f, -47f, -8f, -44f); lineTo(-2f, -21f); lineTo(20f, -21f); lineTo(27f, -56f); lineTo(35f, -57f)
        quadraticTo(37f, -36f, 29f, -17f); quadraticTo(27f, -13f, 20f, -13f); lineTo(-18f, -13f); quadraticTo(-26f, -30f, -42f, -30f); quadraticTo(-54f, -30f, -60f, -40f); close()
    }
    curve(Edge, 1.2f) { moveTo(-56f, -40.6f); quadraticTo(-38f, -45.4f, -10f, -43f) }; curve(c.darker(0.6f), 0.9f) { moveTo(-50f, -35f); quadraticTo(-28f, -38f, -8f, -30f) }
    line(Dark, 2.8f, -0.5f, -21.4f, 20f, -21.4f)
    shape(Color(0xFF26221F)) { moveTo(-58f, -42f); quadraticTo(-56f, -51f, -44f, -50f); quadraticTo(-24f, -47f, -6f, -50f); quadraticTo(0f, -49f, -3f, -43f); quadraticTo(-30f, -47f, -58f, -42f); close() }
    curve(Color(0x4DFFFFFF), 1f) { moveTo(-52f, -48.4f); quadraticTo(-46f, -49.4f, -40f, -48.6f) }
    shape(body(c, -72f, -54f)) { moveTo(22f, -57f); quadraticTo(23f, -70f, 32f, -70f); quadraticTo(41f, -68f, 40f, -57f); close() }; curve(Edge, 1.1f) { moveTo(25.5f, -63f); quadraticTo(27f, -69f, 32f, -69.2f) }
    lamp(37.5f, -62f, 4.6f); line(MetalDark, 1.4f, 27f, -69f, 24f, -80f); line(Color(0xFF14181B), 3.6f, 27.5f, -68f, 18f, -70.2f); drawOval(Dark, Offset(17f, -86f), Size(12f, 7.4f)); drawOval(Color(0x4DFFFFFF), Offset(19f, -85f), Size(6f, 2.4f))
    box(Rear, -65f, -41.5f, -60f, -36f, 1.4f); mudguard(c, 46f)
}

private fun DrawScope.cng(c: Color, turn: Float, night: Boolean) {
    val seam = c.darker(0.6f)
    shape(body(c, -46f, -10f)) {
        moveTo(-60f, -12f); lineTo(-62f, -44f); lineTo(-56f, -46f); lineTo(34f, -46f); quadraticTo(46f, -45f, 49f, -36f)
        lineTo(53f, -20f); quadraticTo(53f, -14f, 46f, -10f); lineTo(-56f, -10f); close()
    }
    box(Color(0xFF2B2624), -46f, -71f, 12f, -20f, 2f); box(Color(0xFF3A322E), -46f, -24f, 18f, -19f, 1f)
    box(Color(0xFF7A5038), -43f, -52f, -36f, -25f, 2.5f); box(Color(0xFF8A5E43), -43f, -31f, -18f, -24f, 2.5f); box(Color(0xFF7A5038), 0f, -31f, 12f, -24f, 2.5f)
    for (i in 0..3) line(Color(0x80A9B3B8), 0.9f, -43f + i * 8.5f, -70f, -43f + i * 8.5f, -21f)
    line(Color(0x80A9B3B8), 0.9f, -46f, -46f, -14f, -46f)
    pane(glass(-76f, -44f, night)) { moveTo(20f, -45f); lineTo(15f, -75f); lineTo(21f, -75f); quadraticTo(33f, -63f, 38f, -45f); close() }
    if (!night) shape(Color(0x38FFFFFF)) { moveTo(26f, -45.5f); lineTo(20f, -74.5f); lineTo(23f, -74.5f); lineTo(31f, -45.5f); close() }
    line(seam, 2.4f, 15f, -76f, 19.5f, -46f); line(seam, 2.4f, -58f, -46f, -57f, -74f); line(seam, 2f, -13f, -74f, -13f, -21f)
    shape(Brush.verticalGradient(listOf(Color(0xFF4A5650), Color(0xFF28302C)), -85f, -46f)) { moveTo(-63f, -70f); quadraticTo(-62f, -84f, -48f, -85f); lineTo(4f, -85f); quadraticTo(18f, -84f, 25f, -73f); lineTo(22f, -71f); lineTo(-56f, -71f); lineTo(-57f, -46f); lineTo(-64f, -46f); close() }
    curve(Edge, 1.2f) { moveTo(-60f, -76f); quadraticTo(-57f, -83.6f, -47f, -84.2f); lineTo(4f, -84.2f); quadraticTo(13f, -83.6f, 19f, -78f) }
    for (x in listOf(-34f, -8f)) line(Color(0xFF1C2320), 0.9f, x, -84f, x, -72f)
    curve(Edge, 1.2f) { moveTo(36f, -45.2f); quadraticTo(45f, -44f, 48.4f, -35f) }
    curve(seam, 0.9f) { moveTo(-60f, -19f); lineTo(30f, -19f) }; curve(seam, 0.9f) { moveTo(20f, -44f); quadraticTo(24f, -28f, 22f, -12f) }; line(seam, 1f, -56f, -12.5f, 30f, -12.5f)
    lamp(48.5f, -33f, 4.6f)
    box(Color(0xFFE2A32A), -62.5f, -41f, -58.5f, -34f, 1.2f); box(Rear, -62f, -32f, -58f, -25f, 1.2f)
    arch(-38f, 13f); wheel(-38f, 13f, turn, Rim.CAR); wheel(44f, 13f, turn, Rim.CAR)
    mudguard(c, 44f)
}

private fun DrawScope.van(c: Color, turn: Float, night: Boolean) {
    val seam = c.darker(0.6f)
    shape(body(c, -74f, -10f)) {
        moveTo(-76f, -15f); lineTo(-77f, -60f); quadraticTo(-77f, -73f, -65f, -74f); lineTo(24f, -74f); quadraticTo(35f, -73f, 43f, -62f)
        lineTo(56f, -44f); lineTo(69f, -38.5f); quadraticTo(77f, -35f, 77f, -24f); lineTo(77f, -15f); quadraticTo(77f, -10f, 71f, -10f); lineTo(-71f, -10f); quadraticTo(-76f, -10f, -76f, -15f); close()
    }
    curve(Edge, 1.2f) { moveTo(-74f, -67f); quadraticTo(-72f, -73f, -64f, -73.2f); lineTo(24f, -73.2f); quadraticTo(32f, -72.6f, 38f, -66f) }; curve(Edge, 1.1f) { moveTo(57f, -43f); lineTo(68f, -38f); quadraticTo(72f, -36f, 74f, -32f) }
    val g = glass(-67f, -45f, night)
    pane(g) { addRoundRect(RoundRect(-70f, -66f, -43f, -45f, CornerRadius(2.5f))) }; pane(g) { addRoundRect(RoundRect(-38f, -66f, -9f, -45f, CornerRadius(2.5f))) }
    pane(g) { moveTo(-3f, -45f); lineTo(-3f, -66f); lineTo(23f, -66f); quadraticTo(31f, -65f, 37f, -57f); lineTo(46f, -45f); close() }
    if (!night) shape(Color(0x38FFFFFF)) { moveTo(14f, -45.5f); lineTo(21f, -65.5f); lineTo(26f, -65f); lineTo(21f, -45.5f); close() }
    curve(seam, 0.9f) { moveTo(-6f, -70f); lineTo(-6f, -14f) }; curve(seam, 0.9f) { moveTo(-40.5f, -70f); lineTo(-40.5f, -30f) }; curve(seam, 0.9f) { moveTo(48f, -43f); quadraticTo(46f, -28f, 32f, -14f) }
    line(seam, 1f, -28f, -13f, 30f, -13f); curve(seam.copy(alpha = 0.5f), 0.9f) { moveTo(-75f, -35f); lineTo(74f, -32f) }; line(seam, 1.2f, -72f, -40f, -9f, -40f)
    line(Dark, 1.8f, 0f, -38.5f, 7f, -38.5f); line(Dark, 1.8f, -17f, -38f, -10f, -38f)
    shape(Dark) { moveTo(39f, -44f); lineTo(39f, -51f); quadraticTo(46f, -53f, 47f, -47f); lineTo(45f, -44f); close() }
    shape(Color(0xFFF7F8F4)) { moveTo(66f, -36f); quadraticTo(75f, -33f, 76.6f, -25f); lineTo(69f, -26f); close() }; box(Color(0xFFE2A32A), -77.2f, -54f, -73.6f, -47f, 1.2f); box(Rear, -77.2f, -45f, -73.4f, -33f, 1.2f)
    box(Dark, 67f, -16f, 78.5f, -11f, 1.5f); box(Dark, -78f, -16f, -68f, -11f, 1.5f)
    for (x in listOf(-46f, 47f)) { arch(x, 14f); wheel(x, 14f, turn, Rim.CAR) }
}

private fun DrawScope.pickup(c: Color, turn: Float, night: Boolean) {
    val seam = c.darker(0.6f)
    shape(body(c, -67f, -12f)) {
        moveTo(-76f, -16f); lineTo(-77f, -41f); lineTo(-17f, -42f); lineTo(-14f, -63f); quadraticTo(-13f, -68f, -7f, -68f); lineTo(18f, -68f); quadraticTo(27f, -67f, 33f, -58f)
        lineTo(42f, -44f); lineTo(64f, -40f); quadraticTo(77f, -37f, 77f, -25f); lineTo(77f, -16f); quadraticTo(77f, -12f, 71f, -12f); lineTo(-71f, -12f); quadraticTo(-76f, -12f, -76f, -16f); close()
    }
    line(Dark, 2.6f, -77f, -41.6f, -17.5f, -42.4f); curve(Edge, 1.1f) { moveTo(-75f, -39.4f); lineTo(-18f, -40f) }
    curve(Edge, 1.2f) { moveTo(-12.6f, -63f); quadraticTo(-12f, -67.2f, -7f, -67.2f); lineTo(18f, -67.2f); quadraticTo(24f, -66.6f, 29f, -61f) }; curve(Edge, 1.1f) { moveTo(43f, -43.4f); lineTo(64f, -39.4f); quadraticTo(71f, -37.6f, 74f, -33f) }
    val g = glass(-62f, -44f, night)
    pane(g) { moveTo(-10f, -44f); lineTo(-8.4f, -62f); lineTo(5f, -62f); lineTo(5f, -44f); close() }; pane(g) { moveTo(9f, -44f); lineTo(9f, -62f); lineTo(17f, -62f); quadraticTo(24f, -61f, 28f, -54f); lineTo(34f, -44f); close() }
    if (!night) shape(Color(0x38FFFFFF)) { moveTo(13f, -44.5f); lineTo(17f, -61.5f); lineTo(21f, -60.4f); lineTo(18f, -44.5f); close() }
    curve(seam, 0.9f) { moveTo(-17f, -41f); lineTo(-17f, -15f); moveTo(7f, -42f); lineTo(7f, -15f) }; curve(seam, 0.9f) { moveTo(36f, -42f); quadraticTo(35f, -28f, 28f, -16f) }
    line(seam, 1f, -28f, -15f, 28f, -15f); curve(seam.copy(alpha = 0.5f), 0.9f) { moveTo(-75f, -32f); lineTo(74f, -31f) }; line(Dark, 1.8f, -4f, -38f, 3f, -38f); line(Dark, 1.8f, 11f, -38f, 18f, -38f)
    shape(Dark) { moveTo(30f, -45f); lineTo(30f, -51f); quadraticTo(37f, -53f, 38f, -47f); lineTo(36f, -45f); close() }
    shape(Color(0xFFF7F8F4)) { moveTo(65f, -37.5f); quadraticTo(74.6f, -35f, 76.6f, -27f); lineTo(68f, -28f); close() }; box(Rear, -77.4f, -38f, -73.4f, -27f, 1.2f)
    box(Dark, 67f, -18f, 78.5f, -12.6f, 1.5f); box(Dark, -78.5f, -18f, -68f, -13f, 1.5f)
    for (x in listOf(-47f, 47f)) { arch(x, 15f); wheel(x, 15f, turn, Rim.CAR) }
}

private fun DrawScope.bus(c: Color, turn: Float, night: Boolean) {
    val seam = c.darker(0.6f)
    box(Pale, -70f, -87.5f, 30f, -82f, 2.5f); box(body(c, -84f, -12f), -80f, -84f, 80f, -12f, 8f)
    curve(Edge, 1.2f) { moveTo(-76f, -82.6f); lineTo(74f, -82.6f); quadraticTo(78f, -82f, 78.8f, -77f) }
    box(Pale, -79.4f, -41f, 79.4f, -37f, 0f); line(seam, 0.9f, -79f, -36f, 79f, -36f); line(seam, 1f, -76f, -15f, 76f, -15f)
    val g = glass(-74f, -47f, night)
    for (i in 0..4) { val x = -73f + i * 23; pane(g) { addRoundRect(RoundRect(x, -74f, x + 20, -47f, CornerRadius(2f))) }; line(Dark, 0.8f, x, -65f, x + 20, -65f) }
    pane(glass(-74f, -18f, night)) { addRoundRect(RoundRect(43f, -74f, 58f, -17f, CornerRadius(1.5f))) }; line(Dark, 1.2f, 50.5f, -74f, 50.5f, -17f); line(Metal, 0.9f, 48f, -44f, 48f, -34f); line(Metal, 0.9f, 53f, -44f, 53f, -34f)
    pane(g) { moveTo(62f, -74f); lineTo(75f, -74f); quadraticTo(79f, -73f, 79.4f, -67f); lineTo(79.8f, -45f); lineTo(62f, -45f); close() }
    if (!night) shape(Color(0x38FFFFFF)) { moveTo(65f, -45.5f); lineTo(71f, -73.5f); lineTo(75f, -73.5f); lineTo(70f, -45.5f); close() }
    box(Dark, 56f, -82f, 78f, -76f, 1.2f); for (i in 0..3) box(Color(0xFFE2A32A), 59f + i * 4.4f, -80.4f, 61.6f + i * 4.4f, -77.6f, 0.6f)
    box(Color(0xFFF7F8F4), 75f, -29f, 80.4f, -21f, 1.6f); box(Color(0xFFE2A32A), 75.6f, -33f, 80.2f, -30f, 1f); box(Rear, -80.4f, -32f, -77f, -22f, 1.2f)
    line(Dark, 1.6f, 77f, -72f, 85f, -71f); box(Dark, 82.6f, -71.5f, 86.4f, -59f, 1.4f); box(Dark, 70f, -14.6f, 81f, -10.6f, 1.4f)
    for (x in listOf(-48f, 28f)) { arch(x, 14f); wheel(x, 14f, turn, Rim.HEAVY) }
}

private fun DrawScope.truck(c: Color, turn: Float, night: Boolean) {
    val seam = c.darker(0.6f)
    box(Color(0xFF343A40), -80f, -22f, 74f, -15f, 1.5f)
    // The load bed: a tarpaulin over side rails.
    shape(Brush.verticalGradient(listOf(Color(0xFFF1F3EF), Color(0xFFC5CCC5)), -84f, -46f)) { moveTo(-82f, -44f); lineTo(-82f, -76f); quadraticTo(-81f, -83f, -74f, -83f); lineTo(20f, -83f); quadraticTo(27f, -83f, 28f, -76f); lineTo(28f, -44f); close() }
    for (i in 1..4) line(Color(0xFFAAB3AC), 0.9f, -82f + i * 22f, -82f, -82f + i * 22f, -46f)
    curve(Color(0xFF9AA49D), 1f) { moveTo(-82f, -48f); for (i in 0 until 10) quadraticTo(-76.5f + i * 11f, -44.5f, -71f + i * 11f, -48f) }
    box(body(c, -45f, -22f), -83f, -45f, 29f, -22f, 1.5f); for (y in listOf(-37.5f, -30f)) line(seam, 0.9f, -83f, y, 29f, y); for (i in 1..4) line(seam, 1.4f, -83f + i * 22.4f, -45f, -83f + i * 22.4f, -22f); line(Edge, 1.1f, -82f, -44.2f, 28f, -44.2f)
    shape(body(c, -76f, -14f)) { moveTo(32f, -14f); lineTo(32f, -70f); quadraticTo(32f, -76f, 40f, -76f); lineTo(56f, -76f); quadraticTo(64f, -75f, 69f, -58f); lineTo(76f, -44f); quadraticTo(79f, -40f, 79f, -32f); lineTo(79f, -14f); close() }
    curve(Edge, 1.2f) { moveTo(34f, -72f); quadraticTo(35f, -75.2f, 41f, -75.2f); lineTo(55f, -75.2f); quadraticTo(60f, -74.6f, 63f, -69f) }
    pane(glass(-69f, -46f, night)) { moveTo(40f, -46f); lineTo(40f, -69f); lineTo(54f, -69f); quadraticTo(58f, -68f, 63f, -56f); lineTo(67f, -46f); close() }
    if (!night) shape(Color(0x38FFFFFF)) { moveTo(50f, -46.5f); lineTo(53.5f, -68.5f); lineTo(56f, -67.5f); lineTo(56f, -46.5f); close() }
    curve(seam, 0.9f) { moveTo(37f, -72f); lineTo(37f, -26f); moveTo(68f, -46f); lineTo(68f, -30f) }; line(seam, 1f, 33f, -17f, 78f, -17f); line(Dark, 1.8f, 41f, -39.5f, 48f, -39.5f)
    line(Dark, 1.4f, 66f, -62f, 71f, -63f); box(Dark, 69.5f, -65f, 73f, -52f, 1.3f)
    box(Color(0xFFF7F8F4), 73.6f, -32f, 79.4f, -24f, 1.6f); box(Color(0xFFE2A32A), 74f, -36f, 79f, -33.4f, 0.8f); box(Dark, 66f, -16.5f, 81f, -11.5f, 1.4f); box(Rear, -84.4f, -30f, -81.6f, -24f, 0.9f)
    for (x in listOf(-58f, -28f, 54f)) { if (x > 0) arch(x, 13.5f); wheel(x, 13.5f, turn, Rim.HEAVY) }
}
