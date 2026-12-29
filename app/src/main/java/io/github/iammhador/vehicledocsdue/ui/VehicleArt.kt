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
    Color(0xFFE5482D), Color(0xFF1F7AE0), Color(0xFF17A673), Color(0xFFF5B301), Color(0xFF8E4EC6), Color(0xFFF4F1EA), Color(0xFF2B2F38),
)

private val Tyre = Color(0xFF23252B)
private val Metal = Color(0xFFC9CFD6)
private val Glass = Color(0xFFBFE9FA)
private val GlassDark = Color(0xFF7FC4E0)
private val Shade = Color(0x33000000)
private val Shine = Color(0x55FFFFFF)

private fun Color.darker(f: Float = 0.78f) = Color(red * f, green * f, blue * f, 1f)

private fun DrawScope.shape(c: Color, build: Path.() -> Unit) = drawPath(Path().apply(build), c)
private fun DrawScope.box(c: Color, l: Float, t: Float, r: Float, b: Float, rad: Float = 3f) =
    drawRoundRect(c, Offset(l, t), Size(r - l, b - t), CornerRadius(rad))
private fun DrawScope.line(c: Color, w: Float, vararg p: Float) {
    val path = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]) }
    drawPath(path, c, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.wheel(x: Float, r: Float, turn: Float, spokes: Int = 5, hub: Color = Metal) {
    val c = Offset(x, -r)
    drawCircle(Tyre, r, c)
    drawCircle(hub, r * 0.62f, c)
    drawCircle(hub.darker(0.7f), r * 0.62f, c, style = Stroke(r * 0.09f))
    rotate(turn, c) {
        for (i in 0 until spokes) rotate(i * 360f / spokes, c) { drawLine(hub.darker(0.6f), c, c + Offset(0f, -r * 0.56f), r * 0.13f) }
    }
    drawCircle(Tyre, r * 0.17f, c)
}

fun DrawScope.vehicle(art: Art, colour: Color, turn: Float, lights: Boolean) {
    drawOval(Color(0x40000000), Offset(-74f, -4f), Size(148f, 9f))
    when (art) {
        Art.CAR -> car(colour, turn)
        Art.MOTORCYCLE -> motorcycle(colour, turn)
        Art.CNG -> cng(colour, turn)
        Art.BUS -> bus(colour, turn)
        Art.TRUCK -> truck(colour, turn)
    }
    if (lights) {
        val (x, y) = when (art) { Art.CAR -> 72f to -25f; Art.MOTORCYCLE -> 46f to -49f; Art.CNG -> 62f to -26f; Art.BUS -> 76f to -17f; Art.TRUCK -> 76f to -18f }
        shape(Color(0x00FFFFFF)) { }
        drawPath(Path().apply { moveTo(x, y - 3); lineTo(x + 90, y - 16); lineTo(x + 90, y + 26); lineTo(x, y + 3); close() },
            Brush.horizontalGradient(listOf(Color(0xAAFFF1B0), Color(0x00FFF1B0)), x, x + 90))
        drawCircle(Color(0xFFFFF6CF), 4f, Offset(x, y))
    }
}

private fun DrawScope.car(c: Color, turn: Float) {
    shape(c) { // body
        moveTo(-72f, -14f); lineTo(-73f, -27f); quadraticTo(-73f, -36f, -62f, -38f); lineTo(-48f, -40f)
        quadraticTo(-36f, -62f, -22f, -63f); lineTo(14f, -63f); quadraticTo(24f, -62f, 40f, -40f)
        lineTo(62f, -36f); quadraticTo(74f, -33f, 74f, -22f); lineTo(74f, -14f); quadraticTo(74f, -10f, 68f, -10f); lineTo(-68f, -10f); quadraticTo(-72f, -10f, -72f, -14f); close()
    }
    shape(c.darker()) { moveTo(-73f, -20f); lineTo(74f, -20f); lineTo(74f, -14f); quadraticTo(74f, -10f, 68f, -10f); lineTo(-68f, -10f); quadraticTo(-72f, -10f, -73f, -16f); close() }
    shape(Color(0xFFFFF7E8)) { moveTo(-30f, -60f); quadraticTo(-26f, -66f, -20f, -66f); lineTo(12f, -66f); quadraticTo(18f, -66f, 22f, -60f); close() }
    shape(Glass) { moveTo(-41f, -40f); quadraticTo(-32f, -57f, -22f, -57f); lineTo(-7f, -57f); lineTo(-7f, -40f); close() }
    shape(Glass) { moveTo(-2f, -40f); lineTo(-2f, -57f); lineTo(12f, -57f); quadraticTo(20f, -56f, 31f, -40f); close() }
    shape(Shine) { moveTo(4f, -40f); lineTo(12f, -57f); lineTo(16f, -55f); lineTo(10f, -40f); close() }
    line(c.darker(), 1.3f, -4.5f, -38f, -4.5f, -14f); line(c.darker(), 1.3f, 33f, -37f, 30f, -16f)
    box(c.darker(0.6f), -18f, -33f, -10f, -31f, 1f); box(c.darker(0.6f), 16f, -33f, 24f, -31f, 1f)
    box(Color(0xFFFFE9A8), 65f, -31f, 74f, -23f, 3f); box(Color(0xFFB3261E), -74f, -32f, -68f, -24f, 2f)
    box(Metal, 64f, -15f, 77f, -10f, 2f); box(Metal, -77f, -15f, -64f, -10f, 2f)
    drawPath(Path().apply { moveTo(-60f, -36.5f); lineTo(58f, -34.5f) }, Shine, style = Stroke(1.6f))
    for (x in listOf(-43f, 45f)) { drawArc(Color(0xFF1B1C20), 180f, 180f, true, Offset(x - 17, -31f), Size(34f, 34f)); wheel(x, 14f, turn) }
}

private fun DrawScope.motorcycle(c: Color, turn: Float) {
    wheel(-44f, 20f, turn, 8, Color(0xFFDDE1E5)); wheel(46f, 20f, turn, 8, Color(0xFFDDE1E5))
    line(Metal, 5f, -44f, -20f, -12f, -24f); line(Metal, 4.5f, 46f, -20f, 31f, -62f)
    line(Color(0xFF3A3D45), 4f, -14f, -22f, -24f, -46f, 22f, -48f, 10f, -20f)
    box(Color(0xFF4A4E57), -14f, -35f, 14f, -13f, 5f)
    for (i in 0..3) line(Color(0xFF8B9099), 1.6f, -9f, -31f + i * 4, 9f, -31f + i * 4)
    drawCircle(Metal, 6.5f, Offset(2f, -17f)); drawCircle(Color(0xFF6A6F78), 3.5f, Offset(2f, -17f))
    line(Metal, 5f, 6f, -13f, -20f, -11f, -58f, -14f); line(Color(0xFF8B9099), 6.5f, -34f, -12f, -58f, -14.5f)
    shape(c) { moveTo(-16f, -49f); quadraticTo(-10f, -63f, 8f, -64f); quadraticTo(27f, -64f, 30f, -52f); quadraticTo(18f, -43f, -10f, -44f); close() }
    drawPath(Path().apply { moveTo(-8f, -54f); quadraticTo(4f, -61f, 20f, -58f) }, Shine, style = Stroke(2.5f, cap = StrokeCap.Round))
    shape(Color(0xFF2A2320)) { moveTo(-12f, -48f); quadraticTo(-30f, -56f, -52f, -58f); quadraticTo(-60f, -57f, -56f, -52f); quadraticTo(-40f, -44f, -14f, -43f); close() }
    shape(c) { moveTo(-22f, -44f); lineTo(-50f, -51f); lineTo(-42f, -36f); lineTo(-22f, -33f); close() }
    shape(c.darker()) { moveTo(-66f, -34f); quadraticTo(-60f, -46f, -42f, -44f); quadraticTo(-24f, -41f, -22f, -30f); quadraticTo(-34f, -39f, -46f, -40f); quadraticTo(-58f, -40f, -66f, -34f); close() }
    shape(c) { moveTo(26f, -34f); quadraticTo(34f, -45f, 50f, -43f); quadraticTo(66f, -40f, 68f, -27f); quadraticTo(58f, -38f, 46f, -38.5f); quadraticTo(35f, -39f, 26f, -34f); close() }
    drawCircle(Color(0xFF3A3D45), 8f, Offset(38f, -53f)); drawCircle(Color(0xFFFFF0BE), 5.5f, Offset(41f, -52.5f))
    line(Color(0xFF23252B), 4f, 31f, -62f, 24f, -72f, 14f, -71f); line(Metal, 1.8f, 27f, -70f, 23f, -82f); drawOval(Color(0xFF23252B), Offset(17f, -88f), Size(12f, 8f))
    box(Color(0xFFB3261E), -62f, -54f, -56f, -48f, 2f)
}

private fun DrawScope.cng(c: Color, turn: Float) {
    // Three-wheeler: soft roof, open side, small nose.
    shape(c) {
        moveTo(-60f, -12f); lineTo(-62f, -44f); lineTo(-56f, -46f); lineTo(20f, -46f); quadraticTo(42f, -44f, 54f, -32f)
        quadraticTo(66f, -26f, 65f, -14f); lineTo(58f, -10f); lineTo(-56f, -10f); close()
    }
    shape(c.darker()) { moveTo(-60f, -20f); lineTo(64f, -20f); quadraticTo(66f, -14f, 58f, -10f); lineTo(-56f, -10f); lineTo(-60f, -12f); close() }
    box(Color(0xFF3B2F2A), -44f, -44f, 18f, -20f, 3f)
    box(Color(0xFF8C5A3C), -42f, -50f, -34f, -24f, 3f); box(Color(0xFF8C5A3C), -42f, -30f, -16f, -22f, 3f); box(Color(0xFF7A4C32), 0f, -30f, 12f, -22f, 3f)
    shape(Glass) { moveTo(20f, -46f); lineTo(10f, -76f); lineTo(20f, -76f); quadraticTo(32f, -66f, 42f, -42f); close() }
    shape(Shine) { moveTo(26f, -46f); lineTo(17f, -74f); lineTo(21f, -74f); lineTo(33f, -45f); close() }
    line(c.darker(0.6f), 3f, 12f, -78f, 18f, -46f); line(c.darker(0.6f), 3f, -58f, -44f, -56f, -76f); line(c.darker(0.6f), 2.5f, -14f, -76f, -14f, -46f)
    shape(Color(0xFF2F3A34)) { moveTo(-63f, -70f); quadraticTo(-62f, -84f, -48f, -85f); lineTo(4f, -85f); quadraticTo(18f, -84f, 25f, -73f); lineTo(22f, -71f); lineTo(-60f, -71f); lineTo(-60f, -46f); lineTo(-64f, -46f); close() }
    drawPath(Path().apply { moveTo(-54f, -80f); lineTo(4f, -80f) }, Shine, style = Stroke(2f, cap = StrokeCap.Round))
    for (i in 0..5) box(c.darker(0.62f), -42f + i * 10, -18f, -39f + i * 10, -12f, 1f)
    drawCircle(Metal, 6f, Offset(59f, -27f)); drawCircle(Color(0xFFFFF0BE), 4.2f, Offset(61f, -27f))
    box(Color(0xFFFFC629), -63f, -40f, -58f, -32f, 1.5f); box(Color(0xFFB3261E), -63f, -31f, -58f, -24f, 1.5f)
    shape(c.darker(0.85f)) { moveTo(34f, -16f); quadraticTo(38f, -28f, 50f, -27f); quadraticTo(62f, -25f, 63f, -14f); close() }
    wheel(-38f, 13f, turn); wheel(48f, 13f, turn)
}

private fun DrawScope.bus(c: Color, turn: Float) {
    box(c, -80f, -84f, 80f, -12f, 10f)
    shape(c.darker()) { moveTo(-80f, -30f); lineTo(80f, -30f); lineTo(80f, -18f); quadraticTo(80f, -12f, 72f, -12f); lineTo(-72f, -12f); quadraticTo(-80f, -12f, -80f, -20f); close() }
    box(Color(0xFFFFF7E8), -74f, -88f, 70f, -81f, 4f)
    box(Color(0xFFFFF7E8), -80f, -40f, 80f, -34f, 0f)
    for (i in 0..4) { val x = -73f + i * 23; box(Glass, x, -74f, x + 19, -48f, 3f); shape(Shine) { moveTo(x + 4, -48f); lineTo(x + 11, -74f); lineTo(x + 15, -74f); lineTo(x + 8, -48f); close() } }
    box(GlassDark, 43f, -74f, 57f, -16f, 3f); line(c.darker(0.6f), 1.5f, 50f, -74f, 50f, -16f)
    shape(Glass) { moveTo(62f, -76f); lineTo(76f, -76f); quadraticTo(80f, -74f, 80f, -68f); lineTo(80f, -44f); lineTo(62f, -44f); close() }
    box(Color(0xFFFFE9A8), 73f, -28f, 81f, -20f, 2.5f); box(Color(0xFFB3261E), -81f, -30f, -76f, -21f, 2f)
    line(Color(0xFF23252B), 2f, 78f, -72f, 86f, -72f); box(Color(0xFF23252B), 83f, -72f, 88f, -58f, 2f)
    for (x in listOf(-48f, 28f)) { drawArc(Color(0xFF1B1C20), 180f, 180f, true, Offset(x - 17, -31f), Size(34f, 34f)); wheel(x, 14f, turn) }
}

private fun DrawScope.truck(c: Color, turn: Float) {
    box(Color(0xFF3A3D45), -80f, -22f, 74f, -14f, 2f)
    box(Color(0xFFFFF3DC), -82f, -82f, 28f, -22f, 4f)
    shape(Color(0xFFE9D6B0)) { moveTo(-82f, -34f); lineTo(28f, -34f); lineTo(28f, -24f); lineTo(-82f, -24f); close() }
    for (i in 1..5) line(Color(0xFFDCC79C), 1.4f, -82f + i * 18.3f, -80f, -82f + i * 18.3f, -25f)
    box(c, -82f, -62f, 28f, -54f, 0f); drawCircle(c, 13f, Offset(-27f, -58f)); drawCircle(Color(0xFFFFF7E8), 8.5f, Offset(-27f, -58f)); drawCircle(c, 4f, Offset(-27f, -58f))
    shape(c) { moveTo(32f, -14f); lineTo(32f, -70f); quadraticTo(32f, -76f, 40f, -76f); lineTo(56f, -76f); quadraticTo(64f, -75f, 69f, -58f); lineTo(76f, -44f); quadraticTo(79f, -40f, 79f, -32f); lineTo(79f, -14f); close() }
    shape(c.darker()) { moveTo(32f, -28f); lineTo(79f, -28f); lineTo(79f, -14f); lineTo(32f, -14f); close() }
    shape(Glass) { moveTo(40f, -46f); lineTo(40f, -69f); lineTo(54f, -69f); quadraticTo(58f, -68f, 63f, -56f); lineTo(67f, -46f); close() }
    shape(Shine) { moveTo(46f, -46f); lineTo(51f, -69f); lineTo(55f, -69f); lineTo(51f, -46f); close() }
    line(c.darker(0.6f), 1.4f, 37f, -72f, 37f, -20f); box(c.darker(0.55f), 41f, -40f, 48f, -37.5f, 1f)
    box(Color(0xFFFFE9A8), 72f, -32f, 80f, -23f, 2.5f); box(Metal, 66f, -17f, 83f, -11f, 2f); box(Color(0xFFB3261E), -84f, -30f, -80f, -23f, 1.5f)
    for (x in listOf(-58f, -28f, 54f)) { drawArc(Color(0xFF1B1C20), 180f, 180f, true, Offset(x - 16, -30f), Size(32f, 32f)); wheel(x, 13.5f, turn) }
}
