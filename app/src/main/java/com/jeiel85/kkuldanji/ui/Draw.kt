package com.jeiel85.kkuldanji.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A meadow at an hour of the day: the colour of its air, its ink, the hill far off and the grass. */
class Field(val name: String, ground: Long, ink: Long, hill: Long, grass: Long) { val ground = Color(ground); val ink = Color(ink); val hill = Color(hill); val grass = Color(grass) }
val FIELDS = listOf(Field("아침", 0xFFFDF0DC, 0xFF4A3A22, 0xFFDDE6B8, 0xFFB5D08A), Field("한낮", 0xFFE4F1F5, 0xFF27424A, 0xFFC6E2C2, 0xFF9CCB8C), Field("해질녘", 0xFFFBE4D6, 0xFF55352B, 0xFFE9CDAC, 0xFFC3C285), Field("풀밭", 0xFFEDF4DF, 0xFF30442C, 0xFFCFE4B6, 0xFFA3CC86))
fun fieldOf(jar: Int) = FIELDS[(jar - 1) % FIELDS.size]

/** A honey: the petals of the flowers it comes from, their hearts, and the honey itself. In the order of the names of the honeys. */
class Kind(petal: Long, heart: Long, honey: Long) { val petal = Color(petal); val heart = Color(heart); val honey = Color(honey) }
val KINDS = listOf(Kind(0xFFFFFBEA, 0xFFF2D36B, 0xFFF4D36A), Kind(0xFFF8DC4E, 0xFFE0A92E, 0xFFF0C23F), Kind(0xFFDC92C4, 0xFFF4E3A0, 0xFFE6AE48), Kind(0xFFF1E6B8, 0xFFCFA95A, 0xFF9E5E24),
    Kind(0xFFFFFFFF, 0xFFF3C3C9, 0xFF7C4B22), Kind(0xFFF5E9A8, 0xFFE2A84A, 0xFFD8922E), Kind(0xFFDCE38E, 0xFFF0C95A, 0xFFC47E2A), Kind(0xFFF6F0C2, 0xFFE8BD52, 0xFFEAC158),
    Kind(0xFFFACAD6, 0xFFF2E08C, 0xFFEFBF62), Kind(0xFFF8F6F0, 0xFFF0B6C6, 0xFFF2D672), Kind(0xFFEAEEC0, 0xFFD9B45A, 0xFFB46F2A), Kind(0xFFBBA4EA, 0xFFF6DC6E, 0xFFE2A93B))
fun kindOf(jar: Int) = KINDS[(jar - 1) % KINDS.size]
val GOLD = Color(0xFFE9A92C)
val STRAW = Color(0xFFE8BF62)
val WOOD = Color(0xFFB98552)

/** A jar on the shelf, for the album. */
class Pot(val number: Int) { val field get() = fieldOf(number) }

/** Where flowers grow in the meadow, in the order they come up: where each stands on the ground. */
val SPOTS = listOf(500f to 570f, 380f to 505f, 630f to 510f, 455f to 695f, 585f to 665f, 320f to 625f, 705f to 605f, 520f to 455f, 250f to 525f, 765f to 505f, 410f to 595f, 640f to 745f, 350f to 765f, 560f to 805f, 460f to 860f, 690f to 870f)
/** The way into the hive, where bees come and go, and where a jar and the hive stand. */
val DOOR = 172f to 836f
const val HIVE_X = 170f
const val JAR_X = 850f
const val FLOOR = 880f

/**
 * Where the meadow lies on the screen. It is a square of a thousand units, the largest that fits [area], at its bottom and in its middle;
 * the grass runs on to the sides of the area. A split screen can leave no room at all; the meadow is then small, never of no size.
 */
class Frame(val area: Rect) {
    val scale = (minOf(area.width, area.height) / 1000f).coerceAtLeast(.02f)
    private val left = area.center.x - 500 * scale
    private val top = area.bottom - 1000 * scale
    fun at(x: Float, y: Float) = Offset(left + x * scale, top + y * scale)
    fun at(p: Pair<Float, Float>) = at(p.first, p.second)
}

/** The air, the sun, a hill far off and the grass, as far as [frame]'s area goes. */
fun DrawScope.meadow(frame: Frame, field: Field) {
    val a = frame.area; val s = frame.scale
    clipRect(a.left, a.top, a.right, a.bottom) {
        drawCircle(Color.White.copy(alpha = .6f), 70 * s, frame.at(790f, 150f))
        drawOval(field.hill, Offset(a.center.x - a.width * .9f, frame.at(0f, 330f).y), Size(a.width * 1.25f, 700 * s))
        drawOval(field.hill.copy(alpha = .7f), Offset(a.center.x - a.width * .1f, frame.at(0f, 370f).y), Size(a.width * 1.1f, 700 * s))
        drawOval(field.grass, Offset(a.center.x - a.width, frame.at(0f, 420f).y), Size(a.width * 2f, 1500 * s))
        drawOval(Color.White.copy(alpha = .13f), Offset(a.center.x - a.width * .75f, frame.at(0f, 432f).y), Size(a.width * 1.5f, 420 * s))
    }
}

/** A flower standing at ([x], [y]), [k] times the usual size. [lean] bends it to a side, in units at its head. */
fun DrawScope.flower(frame: Frame, x: Float, y: Float, kind: Kind, ink: Color, lean: Float = 0f, k: Float = 1f) {
    val s = frame.scale * k; val foot = frame.at(x, y); val head = foot + Offset(lean * s, -74 * s); val green = Color(0xFF5E9A55)
    drawLine(green, foot, head, 5f * s, StrokeCap.Round)
    drawOval(green, foot + Offset(2 * s, -40 * s), Size(26 * s, 12 * s)); drawOval(green, foot + Offset(-28 * s, -30 * s), Size(26 * s, 12 * s))
    for (i in 0 until 5) {
        val a = 2 * PI * i / 5 - PI / 2 + lean * .02; val c = head + Offset(cos(a).toFloat() * 17 * s, sin(a).toFloat() * 17 * s)
        drawCircle(kind.petal, 14.5f * s, c); drawCircle(ink.copy(alpha = .18f), 14.5f * s, c, style = Stroke(1.4f * s))
    }
    drawCircle(kind.heart, 10.5f * s, head); drawCircle(ink.copy(alpha = .2f), 10.5f * s, head, style = Stroke(1.2f * s))
}

/** The hive: a dome of straw on a stool, with its way in at the foot. */
fun DrawScope.hive(frame: Frame, ink: Color) {
    val s = frame.scale
    drawRoundRect(WOOD, frame.at(HIVE_X - 96, FLOOR - 26), Size(192 * s, 18 * s), CornerRadius(7 * s)); drawRect(WOOD, frame.at(HIVE_X - 70, FLOOR - 10), Size(14 * s, 22 * s)); drawRect(WOOD, frame.at(HIVE_X + 56, FLOOR - 10), Size(14 * s, 22 * s))
    // Five coils of straw, each a little narrower than the one under it.
    for ((i, wide) in listOf(214f, 204f, 178f, 138f, 86f).withIndex()) {
        val top = FLOOR - 26 - 44 * (i + 1) + 4 * i
        drawRoundRect(if (i % 2 == 0) STRAW else lerp(STRAW, WOOD, .22f), frame.at(HIVE_X - wide / 2, top), Size(wide * s, 46 * s), CornerRadius(23 * s))
        drawRoundRect(ink.copy(alpha = .14f), frame.at(HIVE_X - wide / 2, top), Size(wide * s, 46 * s), CornerRadius(23 * s), style = Stroke(1.6f * s))
    }
    drawArc(lerp(ink, Color.Black, .2f).copy(alpha = .8f), 180f, 180f, true, frame.at(DOOR.first - 22, DOOR.second - 26), Size(44 * s, 56 * s))
}

/** A jar standing at [x] with its foot at [y], [k] times the usual size, [fill] of it full of the honey of [kind]. [stream] of 1 fading to 0 is honey being poured in. */
fun DrawScope.jar(frame: Frame, x: Float, y: Float, kind: Kind, ink: Color, fill: Float, k: Float = 1f, stream: Float = 0f) {
    val s = frame.scale * k; val o = frame.at(x, y); val body = Rect(o.x - 86 * s, o.y - 190 * s, o.x + 86 * s, o.y)
    val glass = Path().apply { addRoundRect(RoundRect(body, CornerRadius(36 * s))) }
    drawPath(glass, Color.White.copy(alpha = .55f))
    val level = body.bottom - body.height * fill.coerceIn(0f, 1f)
    if (stream > 0f) drawLine(kind.honey.copy(alpha = stream.coerceAtMost(1f)), Offset(o.x, body.top - 150 * s), Offset(o.x, level + 4 * s), 13f * s, StrokeCap.Round)
    clipPath(glass) {
        drawRect(kind.honey, Offset(body.left, level), Size(body.width, body.bottom - level))
        if (fill > 0f) drawOval(lerp(kind.honey, Color.White, .35f), Offset(body.left + 6 * s, level - 7 * s), Size(body.width - 12 * s, 14 * s))
    }
    drawPath(glass, ink.copy(alpha = .32f), style = Stroke(3.2f * s))
    drawLine(Color.White.copy(alpha = .6f), Offset(body.left + 20 * s, body.top + 40 * s), Offset(body.left + 20 * s, body.bottom - 46 * s), 7f * s, StrokeCap.Round)
    // A cloth tied over the mouth, and a label with a flower of the honey on it.
    drawRoundRect(WOOD, Offset(o.x - 64 * s, body.top - 26 * s), Size(128 * s, 36 * s), CornerRadius(12 * s)); drawLine(lerp(WOOD, ink, .4f), Offset(o.x - 60 * s, body.top + 3 * s), Offset(o.x + 60 * s, body.top + 3 * s), 3.4f * s, StrokeCap.Round)
    drawOval(Color.White.copy(alpha = .93f), Offset(o.x - 38 * s, o.y - 118 * s), Size(76 * s, 52 * s)); drawOval(ink.copy(alpha = .2f), Offset(o.x - 38 * s, o.y - 118 * s), Size(76 * s, 52 * s), style = Stroke(1.4f * s))
    for (i in 0 until 5) { val a = 2 * PI * i / 5 - PI / 2; drawCircle(lerp(kind.petal, ink, .1f), 6.5f * s, Offset(o.x + cos(a).toFloat() * 8 * s, o.y - 92 * s + sin(a).toFloat() * 8 * s)) }
    drawCircle(kind.heart, 5f * s, Offset(o.x, o.y - 92 * s))
}

/** A bee at [at], flying to the right or, with [facing] below zero, to the left. [flap] turns as its wings beat; a [laden] bee carries a drop. */
fun DrawScope.bee(frame: Frame, at: Offset, facing: Int, flap: Float, laden: Boolean, ink: Color) {
    val s = frame.scale; val f = if (facing < 0) -1f else 1f; val dark = lerp(ink, Color.Black, .35f)
    val beat = .35f + .65f * abs(sin(flap))
    for (dx in listOf(-5f, 6f)) rotate(f * (dx * 2.4f - 8f), at + Offset(f * dx * s, -8 * s)) { drawOval(Color.White.copy(alpha = .8f), at + Offset((f * dx - 7) * s, (-8 - 17 * beat) * s), Size(14 * s, 17 * beat * s)); drawOval(ink.copy(alpha = .2f), at + Offset((f * dx - 7) * s, (-8 - 17 * beat) * s), Size(14 * s, 17 * beat * s), style = Stroke(1f * s)) }
    drawOval(Color(0xFFF6C940), at - Offset(15 * s, 10 * s), Size(30 * s, 20 * s))
    for (dx in listOf(-5f, 3f)) drawLine(dark, at + Offset(f * dx * s, -8.5f * s), at + Offset(f * dx * s, 8.5f * s), 4f * s, StrokeCap.Round)
    drawCircle(dark, 8f * s, at + Offset(f * 15 * s, -1 * s)); drawCircle(Color.White, 2.2f * s, at + Offset(f * 18 * s, -3 * s))
    if (laden) drawCircle(GOLD, 4.5f * s, at + Offset(-f * 2 * s, 13 * s))
}

/** A full jar on a shelf, for the album, with a flower of its honey on either side. */
fun portrait(pot: Pot, side: Int = 420) = ImageBitmap(side, side).also {
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(side.toFloat(), side.toFloat())) {
        val field = pot.field; val kind = kindOf(pot.number); val frame = Frame(Rect(0f, 0f, side.toFloat(), side.toFloat())); val s = frame.scale
        drawRect(field.ground)
        drawCircle(Color.White.copy(alpha = .5f), 250 * s, frame.at(500f, 470f))
        drawRoundRect(WOOD, frame.at(60f, 800f), Size(880 * s, 40 * s), CornerRadius(14 * s)); drawRoundRect(lerp(WOOD, field.ink, .3f), frame.at(60f, 826f), Size(880 * s, 14 * s), CornerRadius(7 * s))
        flower(frame, 175f, 800f, kind, field.ink, -6f, 2.1f); flower(frame, 835f, 800f, kind, field.ink, 7f, 1.7f)
        jar(frame, 500f, 800f, kind, field.ink, .9f, 2.5f)
    }
}
