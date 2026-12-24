package com.jeiel85.kkuldanji.core

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow

/** What honey can be spent on. The first of each costs [first] drops, every next one [growth] times the last, and there are [most] of each to buy. */
enum class Care(val first: Double, val growth: Double, val most: Int) {
    /** One more bee. */
    BEES(10.0, 1.35, 60),
    /** Richer flowers: a bee brings more from every trip. */
    BLOOMS(60.0, 2.6, 12),
    /** Stronger wings: a trip takes less long. */
    WINGS(40.0, 1.8, 16),
    /** More comb: the bees go on gathering for longer while nobody is looking. */
    COMBS(150.0, 2.2, 10)
}

/** What the bees brought in since they were last looked at: how many drops, in how many seconds, and whether the comb was full before the time was up. */
class Gathered(val drops: Double, val seconds: Long, val cut: Boolean)

/**
 * A hive and the jar its honey goes into. Bees gather by the clock, also while the game is closed, for as long as the comb holds.
 * Honey buys [Care], or is poured into the jar; a full jar is put on the shelf, and every jar on the shelf makes the bees bring [BONUS] more.
 * Nothing is ever lost and nothing runs out. [log] is an earlier [Hive.log].
 */
class Hive(log: String = "") {
    /** Drops of honey in hand. */
    var honey = 0.0; private set
    private val bought = IntArray(Care.entries.size)
    /** Which jar is being filled, counted from 1, and how much is in it. */
    var jar = 1; private set
    var poured = 0.0; private set
    /** The moment up to which the bees' work has been counted, in milliseconds; 0 before the first look. */
    var clock = 0L; private set

    init {
        // A log is used only when all of it is what a hive could have come to.
        val old = log.split(";")
        val read = old.size == 6 && old[0] == "1" && run {
            val h = old[1].toDoubleOrNull(); val l = old[2].split(".").map { it.toIntOrNull() }; val j = old[3].toIntOrNull(); val p = old[4].toDoubleOrNull(); val c = old[5].toLongOrNull()
            if (h == null || !h.isFinite() || h < 0 || h > 1e300 || l.size != bought.size || j == null || j !in 1..JARS || p == null || !p.isFinite() || p < 0 || c == null || c < 0) false
            else if (l.indices.any { l[it] == null || l[it]!! !in 0..Care.entries[it].most }) false
            else { honey = h; for (i in l.indices) bought[i] = l[i]!!; jar = j; poured = minOf(p, need); clock = c; true }
        }
        if (!read) reset()
    }

    fun reset() { honey = 0.0; bought.fill(0); jar = 1; poured = 0.0; clock = 0L }

    /** How many of [care] were bought. */
    fun level(care: Care) = bought[care.ordinal]
    val bees get() = 1 + level(Care.BEES)
    /** How many drops a bee brings from one trip. */
    val load get() = 1.6.pow(level(Care.BLOOMS))
    /** How long a trip to a flower and back takes, in seconds: never less than two. */
    val trip get() = maxOf(2.0, 6.0 * 0.93.pow(level(Care.WINGS)))
    /** How much more the bees bring for the jars on the shelf: 1 with none. */
    val bonus get() = 1 + BONUS * (jar - 1)
    /** Drops a second. */
    val rate get() = bees * load / trip * bonus
    /** What a shaken flower gives at once: a second and a half of the bees' work, a whole drop at least. */
    val shake get() = ceil(maxOf(1.0, rate * 1.5))
    /** For how many seconds the bees go on gathering while nobody looks. */
    val away get() = (2 + level(Care.COMBS)) * 3600L
    /** How many drops the jar holds. */
    val need get() = 200 * 2.2.pow(jar - 1)
    val full get() = poured >= need

    /** What the next of [care] costs, in whole drops. Null when there is no more of it to buy. */
    fun price(care: Care): Double? = if (level(care) >= care.most) null else floor(care.first * care.growth.pow(level(care)))

    /** Buys the next of [care]. False, and nothing changes, when the honey in hand does not pay for it or there is no more to buy. */
    fun buy(care: Care): Boolean {
        val price = price(care) ?: return false
        if (honey < price) return false
        honey -= price; bought[care.ordinal]++
        return true
    }

    /** Shakes a flower, and gives the drops that fell. */
    fun shake(): Double = shake.also { honey += it }

    /** Pours honey into the jar: all in hand, or as much as the jar still takes. Gives the drops poured. */
    fun pour(): Double {
        val into = minOf(honey, need - poured)
        if (into <= 0) return 0.0
        honey -= into; poured += into
        // Sums of fractions can stop a hair short of the brim.
        if (need - poured < 1e-6) poured = need
        return into
    }

    /** Puts the full jar on the shelf and takes the next. False, and nothing changes, while the jar is not full or the shelf is. */
    fun next(): Boolean {
        if (!full || jar >= JARS) return false
        jar++; poured = 0.0
        return true
    }

    /**
     * Counts the bees' work up to [now], in milliseconds. The first look only sets the clock, as does a clock that went backwards.
     * Work is counted for [away] seconds at most: what the comb holds.
     */
    fun gather(now: Long): Gathered {
        if (clock == 0L || now < clock) { clock = now; return Gathered(0.0, 0, false) }
        val passed = (now - clock) / 1000.0; val drops = rate * minOf(passed, away.toDouble())
        honey += drops; clock = now
        return Gathered(drops, passed.toLong(), passed > away)
    }

    /** All of the hive, to be read back by a later one. */
    val log get() = "1;$honey;${bought.joinToString(".")};$jar;$poured;$clock"

    companion object {
        /** How much more the bees bring for every jar on the shelf. */
        const val BONUS = .15
        /** How many jars the shelf holds: far more than anyone fills, and few enough for the numbers to stay numbers. */
        const val JARS = 400
    }
}

/** The honeys, jar after jar, and round again. */
val HONEYS = listOf("아카시아꿀", "유채꿀", "싸리꿀", "밤꿀", "메밀꿀", "감꽃꿀", "대추꿀", "피나무꿀", "벚꽃꿀", "토끼풀꿀", "헛개꿀", "들꽃꿀")
fun honeyOf(jar: Int) = HONEYS[(jar - 1) % HONEYS.size]

/** A number of drops as it is told: whole drops with commas up to 9,999, then in 만, 억, 조 and 경 with one place after the point. Never more than there is. */
fun drops(v: Double): String {
    if (!(v >= 0)) return "0"
    if (v < 10000) return floor(v).toLong().let { n -> if (n >= 1000) "${n / 1000},${(n % 1000).toString().padStart(3, '0')}" else "$n" }
    val (unit, name) = when { v < 1e8 -> 1e4 to "만"; v < 1e12 -> 1e8 to "억"; v < 1e16 -> 1e12 to "조"; else -> 1e16 to "경" }
    if (v / unit >= 1e9) return "아주 많음"
    val tenths = floor(v / unit * 10 + 1e-9).toLong()
    return if (tenths % 10 == 0L) "${tenths / 10}$name" else "${tenths / 10}.${tenths % 10}$name"
}
