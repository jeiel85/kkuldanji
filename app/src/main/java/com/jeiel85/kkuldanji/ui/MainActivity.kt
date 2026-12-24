package com.jeiel85.kkuldanji.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.jeiel85.kkuldanji.core.Hive
import com.jeiel85.kkuldanji.core.Gathered
import com.jeiel85.kkuldanji.core.drops
import com.jeiel85.kkuldanji.core.honeyOf
import com.jeiel85.kkuldanji.core.Care
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    private lateinit var sound: Sound
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = Sound(this)
        val sp = getSharedPreferences("play", Context.MODE_PRIVATE)
        setContent {
            val hive = remember { Hive(sp.getString("log", "").orEmpty()) }
            var number by remember { mutableIntStateOf(hive.jar) }
            var album by rememberSaveable { mutableStateOf(false) }
            var on by remember { mutableStateOf(sp.getBoolean("sound", true)) }
            val hour = if (album) FIELDS[0] else fieldOf(number)
            sound.on = on
            LaunchedEffect(hour) { (if (hour.ground.luminance() < .4f) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)).let { enableEdgeToEdge(it, it) } }
            MaterialTheme(lightColorScheme(primary = hour.ink, surface = hour.ground, onSurface = hour.ink)) {
                Box(Modifier.fillMaxSize().background(hour.ground)) {
                    if (album) Album(if (hive.full) number else number - 1, hour) { album = false }
                    else key(number) {
                        Play(hive, sound, on, { on = !on; sp.edit { putBoolean("sound", on) } }, { sp.edit { putString("log", it) } }, { album = true }) {
                            if (hive.next()) { sp.edit { putString("log", hive.log) }; number = hive.jar }
                        }
                    }
                }
            }
        }
    }
    override fun onDestroy() { sound.release(); super.onDestroy() }
}

private val WORDS = listOf("벌들도 잠깐 쉬어 가요.", "한 방울씩 모여 한 단지가 됐어요.", "꽃이 있는 곳에 꿀이 있어요.", "오늘 모은 달콤함이에요.", "천천히 모아도 단지는 차요.")
private val ACCENT = Color(0xFFF4CE6A)
private val BROWN = Color(0xFF3A2A12)

/** A drop of honey flung from a shaken flower. */
private class Drop(var at: Offset, var speed: Offset, var life: Float)
private class Mote(var at: Offset, val speed: Offset, var life: Float, val size: Float, val beat: Float, val hue: Int)

private fun ease(t: Float) = t * t * (3 - 2 * t)
/** How much the bees bring a second, as it is told: with one place after the point while it is small. */
private fun pace(rate: Double) = if (rate < 100) ((rate * 10).toLong() / 10.0).toString().removeSuffix(".0") else drops(rate)

@Composable
private fun Play(hive: Hive, sound: Sound, soundOn: Boolean, setSound: () -> Unit, save: (String) -> Unit, album: () -> Unit, next: () -> Unit) {
    val jar = hive.jar; val field = fieldOf(jar); val kind = kindOf(jar); val name = honeyOf(jar)
    val haptic = LocalHapticFeedback.current
    var version by remember { mutableIntStateOf(0) }
    var time by remember { mutableFloatStateOf(0f) }
    var finished by remember { mutableStateOf(hive.full) }
    // The honey in hand as it is told. It is written anew only when the number told changes; what a screen reader is told changes more seldom still.
    var shown by remember { mutableStateOf(drops(hive.honey)) }
    var told by remember { mutableIntStateOf(0) }
    // Which things the honey in hand pays for, a bit each, and one more for a jar that can be poured into.
    var pays by remember { mutableIntStateOf(0) }
    // What the bees brought in while the game was away, and for how long that is still shown.
    var back by remember { mutableStateOf<Gathered?>(null) }
    val showing = remember { floatArrayOf(0f) }
    val shaken = remember { FloatArray(SPOTS.size) }
    val stream = remember { floatArrayOf(0f) }
    val flung = remember { ArrayList<Drop>() }
    val motes = remember { ArrayList<Mote>() }
    // How tall the bar at the top and what stands at the bottom really are: large type makes them taller than reckoned.
    var head by remember { mutableIntStateOf(0) }
    var foot by remember { mutableIntStateOf(0) }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val px = LocalDensity.current.density
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        // The buttons stand beside the meadow only where the window is wide enough for a column of them; a window a little wider than tall keeps them below.
        val wide = w > h && w >= 500 * px; val bar = 60 * px
        val side = if (wide) maxOf(.42f, 300 * px / w).coerceAtMost(.62f) else 1f
        val top = maxOf(bar, head.toFloat())
        val area = if (wide) Rect(0f, 0f, w * (1f - side), h) else Rect(0f, top, w, (h - foot).coerceAtLeast(top))
        val frame = remember(w, h, head, foot) { Frame(area) }
        // A touch and the loop of frames always ask for the meadow as it lies now, also after the window was turned.
        val board by androidx.compose.runtime.rememberUpdatedState(frame)
        val room by androidx.compose.runtime.rememberUpdatedState(Size(w, h))
        val tick = version
        val flowers = if (tick >= 0) minOf(4 + hive.level(Care.BLOOMS), SPOTS.size) else 0
        // Flowers farther up the meadow are drawn first, so that nearer ones stand before them.
        val order = remember(flowers) { (0 until flowers).sortedBy { SPOTS[it].second } }

        fun mask(): Int {
            var m = 0
            for (care in Care.entries) if (hive.price(care)?.let { hive.honey >= it } == true) m = m or (1 shl care.ordinal)
            return if (!hive.full && hive.honey >= 1) m or 16 else m
        }
        /** Shakes the flower nearest to [at], or any flower when no place is given: drops fall from it into the hand. */
        fun shake(at: Offset?) {
            if (finished) return
            hive.gather(System.currentTimeMillis()); hive.shake()
            val n = minOf(4 + hive.level(Care.BLOOMS), SPOTS.size)
            val k = if (at == null) Random.nextInt(n) else (0 until n).minByOrNull { (board.at(SPOTS[it]) - at).getDistanceSquared() } ?: 0
            shaken[k] = 1f
            val from = board.at(SPOTS[k].first, SPOTS[k].second - 74f)
            if (flung.size < 60) repeat(3) { flung += Drop(from, Offset((Random.nextFloat() - .5f) * 280f, -(260f + Random.nextFloat() * 200f)) * board.scale, 1f) }
            sound.tok(.12f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); version++; save(hive.log)
        }
        fun buy(care: Care) {
            hive.gather(System.currentTimeMillis())
            if (hive.buy(care)) { sound.place(hive.level(care)); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); version++; save(hive.log) }
        }
        fun pour() {
            hive.gather(System.currentTimeMillis())
            if (hive.pour() > 0) { stream[0] = 1f; sound.tok(.2f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); version++; save(hive.log) }
        }

        LaunchedEffect(Unit) {
            var last = 0L; var sinceSave = 0f; var sinceTold = 0f
            while (true) withFrameNanos { t ->
                val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(.04f); last = t
                // The bees work by the clock on the wall, not by the frames drawn: also through the time the game was not on the screen.
                val g = hive.gather(System.currentTimeMillis())
                if (g.seconds >= 60 && g.drops >= 1) { back = g; showing[0] = 14f; save(hive.log); version++ }
                sinceSave += dt; if (sinceSave >= 5f) { sinceSave = 0f; save(hive.log) }
                sinceTold += dt; if (sinceTold >= 10f) { sinceTold = 0f; told++ }
                drops(hive.honey).let { if (it != shown) shown = it }
                mask().let { if (it != pays) pays = it }
                if (showing[0] > 0f) { showing[0] -= dt; if (showing[0] <= 0f) back = null }
                for (k in shaken.indices) if (shaken[k] > 0f) shaken[k] = maxOf(0f, shaken[k] - dt / .7f)
                if (stream[0] > 0f) stream[0] = maxOf(0f, stream[0] - dt / .7f)
                val pull = Offset(0f, 950f * board.scale * dt)
                flung.removeAll { d -> d.speed += pull; d.at += d.speed * dt; d.life -= dt / .9f; d.life <= 0 }
                // A jar is told to be full once the last of the honey has run into it.
                if (!finished && hive.full && stream[0] <= .3f) { finished = true; sound.bowl(); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                motes.removeAll { m -> m.at += m.speed * dt; m.life -= dt * .14f; m.life <= 0 }
                if (finished && motes.size < 22 && Random.nextFloat() < dt * 4) motes += Mote(Offset(Random.nextFloat() * room.width, -8 * px + Random.nextFloat() * room.height * .3f), Offset((Random.nextFloat() - .5f) * 26 * px, (16 + Random.nextFloat() * 22) * px), 1f, (2.5f + Random.nextFloat() * 2.5f) * px, Random.nextFloat() * 6f, Random.nextInt(3))
                // Bees are always on the wing: every frame is drawn.
                time += dt
            }
        }

        Canvas(Modifier.fillMaxSize().pointerInput(px) {
            awaitEachGesture {
                // A touch on the meadow shakes the flower nearest to it, the moment the finger comes down.
                val down = awaitFirstDown()
                if (!finished && board.area.contains(down.position)) { down.consume(); shake(down.position) }
            }
        }) {
            time; version
            meadow(frame, field); hive(frame, field.ink)
            for (k in order) flower(frame, SPOTS[k].first, SPOTS[k].second, kind, field.ink, sin(time * 1.3f + k) * 3f + shaken[k] * sin(time * 34f) * 9f)
            jar(frame, JAR_X, FLOOR, kind, field.ink, (hive.poured / hive.need).toFloat(), stream = stream[0])
            // As many bees as the hive has are on the wing, a dozen at most: out to a flower, a moment on it, and home with a drop.
            val round = maxOf(2.6f, hive.trip.toFloat()); val door = frame.at(DOOR.first, DOOR.second - 14f)
            if (order.isNotEmpty()) for (i in 0 until minOf(hive.bees, 12)) {
                val u = (time / round + i * .618f) % 1f; val bloom = SPOTS[i % order.size].let { frame.at(it.first, it.second - 84f) }
                val along = if (u < .44f) ease(u / .44f) else if (u < .56f) 1f else 1f - ease((u - .56f) / .44f)
                val at = door + (bloom - door) * along + Offset(sin(time * 7f + i * 2.1f) * 5f, sin(time * 9f + i) * 4f - sin(3.1416f * along) * 70f) * frame.scale
                bee(frame, at, if ((u < .5f) == (bloom.x >= door.x)) 1 else -1, time * 42f + i, u >= .5f, field.ink)
            }
            for (d in flung) drawCircle(GOLD.copy(alpha = d.life.coerceIn(0f, 1f)), 7f * frame.scale, d.at)
            for (m in motes) { val a = (m.life * 3).coerceAtMost(1f); drawCircle(listOf(GOLD, kind.petal, Color.White)[m.hue].copy(alpha = .85f * a), m.size * (.8f + .2f * sin(time * 3f + m.beat)), m.at + Offset(sin(time * 1.2f + m.beat) * 6 * px, 0f)) }
        }
        // The meadow as a screen reader meets it: the jar and the honey in a sentence, where a double tap shakes a flower. It is said anew after every doing and now and then, not with every drop.
        val saying = remember(told, tick, finished) { "${jar}번째 단지 ${name}, 꿀 ${drops(hive.honey)}방울, 1초에 ${pace(hive.rate)}방울, 단지에 ${drops(hive.poured)}방울, ${drops(hive.need)}방울이면 가득" + if (finished) ", 가득 참" else "" }
        val open = !finished
        Box(Modifier.align(androidx.compose.ui.AbsoluteAlignment.TopLeft).absoluteOffset { IntOffset(area.left.roundToInt(), area.top.roundToInt()) }.size((area.width / px).dp, (area.height / px).dp).semantics {
            contentDescription = saying
            if (open) onClick("꽃 흔들기") { shake(null); true }
        })
        Column(Modifier.align(androidx.compose.ui.AbsoluteAlignment.TopLeft).absoluteOffset { IntOffset(area.left.roundToInt(), area.top.roundToInt()) }.widthIn(min = (area.width / px).dp, max = (area.width / px).dp).padding(top = 6.dp, start = 12.dp, end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // The number runs with the bees. It is read where it is written and nowhere else, so that a new drop writes the number anew and not the whole screen.
            Counter({ shown }, field.ink)
            Text(if (tick >= 0) "1초에 ${pace(hive.rate)}방울 · 벌 ${hive.bees}마리" else "", color = field.ink, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            back?.let { g ->
                Text("자리를 비운 동안\n꿀 ${drops(g.drops)}방울이 모였어요" + if (g.cut) "\n벌집이 가득 차서 ${hive.away / 3600}시간 치만 모였어요" else "",
                    Modifier.padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .85f)).padding(horizontal = 16.dp, vertical = 10.dp), color = BROWN, fontSize = 15.sp, lineHeight = 21.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        Row(Modifier.align(Alignment.TopEnd).fillMaxWidth(side).heightIn(min = 60.dp).onSizeChanged { head = it.height }.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${jar}번째 단지", fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = field.ink, maxLines = 1, softWrap = false)
                Text("$name · ${field.name}", color = field.ink, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            Tool(if (soundOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, if (soundOn) "소리 끄기" else "소리 켜기", field.ink, setSound)
            Tool(Icons.Outlined.GridView, "채운 단지 보기", field.ink, album)
        }
        if (!finished) Column(Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter).fillMaxWidth(side).heightIn(max = ((h - top) / px).coerceAtLeast(60f).dp).onSizeChanged { if (!wide) foot = it.height }.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val can = if (tick >= 0) pays else 0
            Offer("단지에 담기", "${drops(hive.poured)} / ${drops(hive.need)}방울", "단지에 담기, 단지에 ${drops(hive.poured)}방울, ${drops(hive.need)}방울이면 가득", can and 16 != 0, field, Modifier.fillMaxWidth()) { pour() }
            val cares = listOf(Triple(Care.BEES, "벌 늘리기", "${hive.bees}마리"), Triple(Care.BLOOMS, "꽃 가꾸기", "${hive.level(Care.BLOOMS) + 1}단계"), Triple(Care.WINGS, "날갯짓", "${(hive.trip * 10).toInt() / 10.0}초 걸음"), Triple(Care.COMBS, "벌집 넓히기", "${hive.away / 3600}시간"))
            for (pair in cares.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((care, title, now) in pair) {
                    val price = hive.price(care)
                    Offer(title, if (price == null) "$now · 다 키움" else "$now · 꿀 ${drops(price)}", if (price == null) "$title, 지금 $now, 다 키움" else "$title, 지금 $now, 값 꿀 ${drops(price)}방울", can and (1 shl care.ordinal) != 0, field, Modifier.weight(1f)) { buy(care) }
                }
            }
        }
        // The panel stays under the top bar, so the sound and album buttons can still be pressed; a window too low for both gives the panel all of its height.
        AnimatedVisibility(finished, Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter).padding(top = if (h / px >= 320) (top / px).dp else 0.dp).fillMaxWidth(side), enter = slideInVertically { it / 2 } + fadeIn()) {
            Column(Modifier.onSizeChanged { if (!wide) foot = it.height }.verticalScroll(rememberScrollState()).background(field.ground.copy(alpha = .94f)).padding(24.dp)) {
                Text("$name 한 단지를\n가득 채웠어요", color = field.ink, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
                Text("단지를 채울 때마다 벌들이 꿀을 15%씩 더 모아 와요. " + WORDS[jar % WORDS.size], Modifier.padding(top = 8.dp, bottom = 20.dp), color = field.ink, fontSize = 16.sp)
                Button(next, Modifier.widthIn(max = 360.dp).fillMaxWidth().height(56.dp), shape = RoundedCornerShape(28.dp), colors = ButtonDefaults.buttonColors(field.ink, field.ground)) { Text("다음 단지로", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Something honey can be spent on, or the jar it can be poured into: what it is, how things stand, and whether the honey in hand is enough for it. */
@Composable
private fun Offer(title: String, line: String, said: String, can: Boolean, field: Field, modifier: Modifier, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 58.dp).semantics { contentDescription = said }, enabled = can, shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ACCENT, contentColor = BROWN, disabledContainerColor = field.ink.copy(alpha = .07f), disabledContentColor = field.ink.copy(alpha = .62f)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
        Column(Modifier.fillMaxWidth()) {
            // Two lines each: large type or a narrow column would otherwise cut off the price at the end.
            Text(title, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(line, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }

/** The honey in hand, in large figures. A screen reader is told it in the sentence of the meadow instead, which changes far less often. */
@Composable
private fun Counter(told: () -> String, ink: Color) =
    Text("꿀 ${told()}방울", Modifier.clearAndSetSemantics { }, color = ink, fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)

@Composable
private fun Tool(icon: ImageVector, name: String, ink: Color, onClick: () -> Unit) = IconButton(onClick) { Icon(icon, name, tint = ink) }

@Composable
private fun Album(done: Int, hour: Field, back: () -> Unit) {
    BackHandler(onBack = back)
    LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = WindowInsets.safeDrawing.add(WindowInsets(16.dp, 0.dp, 16.dp, 24.dp)).asPaddingValues(), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(bottom = 8.dp)) {
                IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = hour.ink) }
                Text(if (done == 0) "아직 가득 채운 단지가\n없어요" else "가득 채운 단지\n${done}개", fontSize = 28.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, color = hour.ink)
            }
        }
        items(done) { k ->
            val i = done - k
            // Drawn once and off the main thread, so that scrolling only moves pictures.
            val card by produceState<Pair<Pot, ImageBitmap>?>(null, i) { value = withContext(Dispatchers.Default) { Pot(i).let { it to portrait(it) } } }
            val light = card?.first?.field ?: hour
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(if (card == null) hour.ink.copy(alpha = .08f) else lerpGround(light))) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "${i}번째 단지 ${honeyOf(i)}" }) {
                    card?.let { drawImage(it.second, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium) }
                }
                Text("${i}번째 · ${honeyOf(i)}", Modifier.padding(start = 14.dp, bottom = 12.dp), color = if (card == null) hour.ink else light.ink, fontSize = 14.sp)
            }
        }
    }
}

/** A card is a little apart from the page it lies on, also when both have the same light. */
private fun lerpGround(hour: Field) = androidx.compose.ui.graphics.lerp(hour.ground, hour.ink, .07f)
