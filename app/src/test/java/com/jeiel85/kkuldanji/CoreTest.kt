package com.jeiel85.kkuldanji

import com.jeiel85.kkuldanji.core.Care
import com.jeiel85.kkuldanji.core.Hive
import com.jeiel85.kkuldanji.core.drops
import com.jeiel85.kkuldanji.core.honeyOf
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    private fun near(want: Double, got: Double, what: String = "") = assertTrue("$what: $got is not $want", abs(want - got) <= 1e-9 * maxOf(1.0, abs(want)))
    /** A hive with [honey] in hand and nothing else. */
    private fun rich(honey: Double, jar: Int = 1) = Hive("1;$honey;0.0.0.0;$jar;0.0;0")

    @Test fun `a new hive has one bee that brings a drop every six seconds`() {
        val h = Hive()
        assertEquals(0.0, h.honey, 0.0); assertEquals(1, h.bees); near(1.0, h.load); near(6.0, h.trip); near(1.0, h.bonus); near(1 / 6.0, h.rate); assertEquals(7200L, h.away)
        assertEquals(1, h.jar); near(200.0, h.need); assertFalse(h.full); assertEquals(0L, h.clock)
        assertEquals(listOf(10.0, 60.0, 40.0, 150.0), Care.entries.map { h.price(it) })
        // A shaken flower gives a whole drop at least, and the honey is in hand at once.
        near(1.0, h.shake); near(1.0, h.shake()); near(2.0, h.shake() + h.shake()); near(3.0, h.honey)
        assertEquals("아카시아꿀", honeyOf(1)); assertEquals("들꽃꿀", honeyOf(12)); assertEquals("아카시아꿀", honeyOf(13))
    }

    @Test fun `honey buys what it pays for, each thing does what it says, and there is an end to each`() {
        val poor = rich(9.9); assertFalse(poor.buy(Care.BEES)); near(9.9, poor.honey); assertEquals(1, poor.bees)
        val h = rich(1e30)
        assertTrue(h.buy(Care.BEES)); near(1e30 - 10, h.honey); assertEquals(2, h.bees); near(2 / 6.0, h.rate); assertEquals(13.0, h.price(Care.BEES)!!, 0.0)
        assertTrue(h.buy(Care.BLOOMS)); near(1.6, h.load); near(2 * 1.6 / 6, h.rate); assertEquals(156.0, h.price(Care.BLOOMS)!!, 0.0)
        assertTrue(h.buy(Care.WINGS)); near(6 * .93, h.trip); assertEquals(72.0, h.price(Care.WINGS)!!, 0.0)
        assertTrue(h.buy(Care.COMBS)); assertEquals(3 * 3600L, h.away); assertEquals(330.0, h.price(Care.COMBS)!!, 0.0)
        near(Math.ceil(h.rate * 1.5), h.shake)
        for (care in Care.entries) {
            var before = h.price(care)!!
            while (true) { val rate = h.rate; assertTrue(h.buy(care)); assertTrue("more of $care never brings less", h.rate >= rate); val next = h.price(care) ?: break; assertTrue("the price of $care goes up", next > before); before = next }
            assertEquals(care.most, h.level(care)); assertNull(h.price(care)); assertFalse("no more of $care to buy", h.buy(care))
        }
        assertEquals(61, h.bees); near(2.0, h.trip, "a trip never takes less than two seconds"); assertEquals(12 * 3600L, h.away); assertTrue(h.honey > 0 && h.rate.isFinite())
    }

    @Test fun `bees gather by the clock, for as long as the comb holds and no longer`() {
        val h = Hive(); val t0 = 1_700_000_000_000L
        var g = h.gather(t0); near(0.0, g.drops, "the first look only sets the clock"); assertEquals(t0, h.clock); assertEquals(0L, g.seconds)
        g = h.gather(t0 + 60_000); near(10.0, g.drops, "a minute of one bee"); assertEquals(60L, g.seconds); assertFalse(g.cut); near(10.0, h.honey); assertEquals(t0 + 60_000, h.clock)
        // Many short looks bring the same as one long one.
        val many = Hive(); many.gather(t0); for (i in 1..600) many.gather(t0 + i * 100L); near(10.0, many.honey, "six hundred tenths of a second")
        // Away for ten hours with a comb that holds two.
        g = h.gather(t0 + 60_000 + 10 * 3600_000L); near(7200 / 6.0, g.drops, "two hours of one bee"); assertTrue(g.cut); assertEquals(36000L, g.seconds); near(1210.0, h.honey)
        // Exactly as long as the comb holds is not cut short.
        g = h.gather(h.clock + 7200_000L); assertFalse(g.cut); near(1200.0, g.drops)
        // A clock set back brings nothing and takes nothing, and work is counted from there on.
        val before = h.honey; g = h.gather(t0 - 5000); near(0.0, g.drops); near(before, h.honey); assertEquals(t0 - 5000, h.clock)
        g = h.gather(t0 + 1000); near(1.0, g.drops)
        // More comb, more hours.
        val big = Hive("1;0.0;0.0.0.3;1;0.0;$t0"); g = big.gather(t0 + 10 * 3600_000L); near(5 * 3600 / 6.0, g.drops, "five hours of one bee"); assertTrue(g.cut)
    }

    @Test fun `honey is poured into the jar, and a full jar goes on the shelf and makes the bees bring more`() {
        val h = rich(150.0); assertFalse(h.next())
        near(150.0, h.pour()); near(0.0, h.honey); near(150.0, h.poured); assertFalse(h.full); near(0.0, h.pour(), "nothing in hand, nothing poured")
        repeat(80) { h.shake() }; near(50.0, h.pour(), "the jar takes what it still holds"); near(30.0, h.honey); assertTrue(h.full); near(200.0, h.poured); near(0.0, h.pour(), "a full jar takes no more")
        val rate = h.rate
        assertTrue(h.next()); assertEquals(2, h.jar); near(0.0, h.poured); assertFalse(h.full); near(440.0, h.need); near(1.15, h.bonus); near(rate * 1.15, h.rate); near(30.0, h.honey, "honey in hand stays in hand"); assertFalse(h.next())
        // Jar after jar, each larger, each making the bees bring a little more.
        var need = h.need
        for (j in 3..40) { val rich = rich(1e40, j - 1); near(rich.need, rich.pour()); assertTrue(rich.full); assertTrue(rich.next()); assertEquals(j, rich.jar); assertTrue(rich.need > need); need = rich.need; near(1 + .15 * (j - 1), rich.bonus) }
        // The shelf has an end, far off, and the numbers are still numbers there.
        val last = Hive("1;1e300;60.12.16.10;${Hive.JARS};0.0;0"); assertTrue(last.need.isFinite() && last.rate.isFinite()); last.pour(); assertFalse(last.next())
    }

    @Test fun `a hive is written down and read back as it was`() {
        val random = Random(8); val h = Hive(); var now = 1_700_000_000_000L; h.gather(now)
        repeat(4000) {
            when (random.nextInt(8)) { 0, 1, 2 -> h.shake(); 3 -> h.buy(Care.entries[random.nextInt(4)]); 4 -> h.pour(); 5 -> h.next(); else -> { now += random.nextLong(1, 400_000); h.gather(now) } }
            assertTrue(h.honey >= 0 && h.poured >= 0 && h.poured <= h.need)
        }
        assertTrue("the hive got somewhere: jar ${h.jar}, ${h.bees} bees", h.jar >= 3 && h.bees >= 5)
        val read = Hive(h.log)
        assertEquals(h.log, read.log); assertEquals(h.honey, read.honey, 0.0); assertEquals(h.poured, read.poured, 0.0); assertEquals(h.jar, read.jar); assertEquals(h.clock, read.clock); assertEquals(Care.entries.map { h.level(it) }, Care.entries.map { read.level(it) }); assertEquals(h.rate, read.rate, 0.0)
        // Read back, the bees have gone on working meanwhile.
        val g = read.gather(now + 30_000); near(h.rate * 30, g.drops)
        assertEquals("1;0.0;0.0.0.0;1;0.0;0", Hive().log)
        for (bad in listOf("", "x", "2;0.0;0.0.0.0;1;0.0;0", "1;-1.0;0.0.0.0;1;0.0;0", "1;NaN;0.0.0.0;1;0.0;0", "1;Infinity;0.0.0.0;1;0.0;0", "1;0.0;61.0.0.0;1;0.0;0", "1;0.0;0.0.0;1;0.0;0", "1;0.0;0.0.0.0;0;0.0;0", "1;0.0;0.0.0.0;401;0.0;0", "1;0.0;0.0.0.0;1;-3.0;0", "1;0.0;0.0.0.0;1;0.0;-1", "1;0.0;0.0.0.0;1;0.0;0;9", "1;0.0;a.0.0.0;1;0.0;0"))
            assertEquals("the log '$bad' is not used", "1;0.0;0.0.0.0;1;0.0;0", Hive(bad).log)
        // More in the jar than it holds is a full jar, no more.
        val over = Hive("1;5.0;0.0.0.0;1;999.0;0"); assertTrue(over.full); near(200.0, over.poured)
    }

    @Test fun `drops are told in whole numbers, never more than there are`() {
        assertEquals(listOf("0", "0", "1", "999", "1,000", "1,234", "9,999", "9,999"), listOf(0.0, .99, 1.0, 999.9, 1000.0, 1234.5, 9999.0, 9999.99).map { drops(it) })
        assertEquals(listOf("1만", "1만", "1.2만", "9999.9만", "1억", "1.5억", "9999.9억", "1조", "2.3조", "1경", "123.4경"), listOf(10000.0, 10999.0, 12999.0, 99999999.0, 1e8, 1.59e8, 999999999999.0, 1e12, 2.39e12, 1e16, 1.234e18).map { drops(it) })
        assertEquals("0", drops(-5.0)); assertEquals("0", drops(Double.NaN)); assertEquals("아주 많음", drops(1e300)); assertEquals("아주 많음", drops(Double.POSITIVE_INFINITY))
        // What is told never rounds up past a price: 59.99 drops are told as 59, and do not pay for 60.
        val h = Hive("1;59.99;0.0.0.0;1;0.0;0"); assertEquals("59", drops(h.honey)); assertFalse(h.buy(Care.BLOOMS))
    }

    @Test fun `a hive that is looked after fills jar after jar, sooner at first and slower later`() {
        val h = Hive(); var now = 1_700_000_000_000L; h.gather(now); val filled = ArrayList<Long>(); var seconds = 0L
        while (h.jar <= 8 && seconds < 6 * 3600) {
            seconds++; now += 1000; h.gather(now)
            // Two flowers a second are shaken for the first three minutes.
            if (seconds <= 180) { h.shake(); h.shake() }
            // Whatever pays for itself soonest is bought; the jar is filled when what is left of it costs no more than that.
            val best = Care.entries.filter { it != Care.COMBS && h.price(it) != null }.minByOrNull { care -> val price = h.price(care)!!; val twin = Hive(h.log.replaceBefore(';', "1").let { l -> l.split(";").toMutableList().also { p -> p[1] = "1e30" }.joinToString(";") }); val was = twin.rate; twin.buy(care); price / (twin.rate - was) }
            val price = best?.let { h.price(it)!! }
            if (best != null && h.honey >= price!! && price < (h.need - h.poured) * .8) assertTrue(h.buy(best))
            else if (h.honey >= h.need - h.poured) { h.pour(); assertTrue(h.full); filled += seconds; assertTrue(h.next()) }
        }
        assertEquals("eight jars in six hours: $filled", 8, filled.size)
        assertTrue("the first jar is full within five minutes: ${filled[0]} s", filled[0] <= 300); assertTrue("the eighth takes a while: ${filled[7]} s", filled[7] >= 600)
        assertTrue(h.honey >= 0 && h.rate > 50)
    }
}
