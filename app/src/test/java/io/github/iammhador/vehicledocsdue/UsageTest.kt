package io.github.iammhador.vehicledocsdue

import io.github.iammhador.vehicledocsdue.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class UsageTest {
    @Test fun odometerWithADotForThousands() {
        assertEquals(123456.0, Units.parseDistance("123.456")!!, 0.0); assertEquals(1234567.0, Units.parseDistance("1,234,567")!!, 0.0)
        assertEquals(1234.5, Units.parseDistance("1234.5")!!, 0.0); assertEquals(18400.0, Units.parseDistance("18400")!!, 0.0)
    }

    private fun d(s: String) = LocalDate.parse(s)

    @Test fun fullToFullByHand() {
        // 10,000 km full; +300 km, 5 l, not full; +200 km, 5 l, full. 500 km on 10 l = 50 km/l.
        val f = listOf(
            Fill(d("2026-11-01"), 10_000_000, 8_000, 100_000, true, "l"),
            Fill(d("2026-11-10"), 10_300_000, 5_000, 65_000, false, "l"),
            Fill(d("2026-12-02"), 10_500_000, 5_000, 66_000, true, "l"),
        )
        val s = FuelMath.summary(f, YearMonth.of(2026, 12))
        assertEquals(66_000, s.monthCost)
        assertEquals(50.0, s.metresPerMilli!!, 1e-9)
        // (1000 + 650) over 500 km = 3.30 per km
        assertEquals(3.30, s.costPerMetre!! * 1000 / 100, 1e-9)
    }

    /** Full tanks of 10 l for 1,000 each. Right: 30 km per litre and 3.33 per km. */
    private fun tanks(vararg km: Int?, missed: Int = -1) = km.mapIndexed { i, k -> Fill(d("2026-11-01").plusDays(i * 7L), k?.let { it * 1000L }, 10_000, 100_000, true, "l", i.toLong(), i == missed) }
    private fun check(what: String, f: List<Fill>, economy: Double, cost: Double) {
        val s = FuelMath.summary(f, YearMonth.of(2026, 11))
        assertEquals(what, economy, s.metresPerMilli!!, 0.01); assertEquals(what, cost, s.costPerMetre!! * 10, 0.01)
    }
    @Test fun aWrongReadingDoesNotSpoilTheAverages() {
        check("all right", tanks(10_000, 10_300, 10_600, 10_900), 30.0, 3.33)
        check("typed too low", tanks(10_000, 10_300, 1_060, 10_900), 30.0, 3.33)
        check("too low and the newest", tanks(10_000, 10_300, 10_600, 1_090), 30.0, 3.33)
        check("typed too high", tanks(10_000, 10_300, 106_000, 10_900), 30.0, 3.33)
        check("a new odometer", tanks(90_000, 90_300, 100, 400), 30.0, 3.33)
        check("the newest much too high", tanks(10_000, 10_300, 10_600, 109_000), 30.0, 3.33)
        check("the first much too low", tanks(1_000, 10_300, 10_600, 10_900), 30.0, 3.33)
        check("a new odometer that starts higher", tanks(10_000, 10_300, 120_000, 120_300), 30.0, 3.33)
        check("a long journey still counts", tanks(10_000, 10_300, 10_600, 12_600), 86.67, 1.15)
        check("one without a reading", tanks(10_000, 10_300, null, 10_900), 30.0, 3.33)
        check("one never written down", tanks(10_000, 10_600, 10_900, missed = 1), 30.0, 3.33)
    }
    @Test fun aTopUpOnTheSameDayBelongsToTheNextTank() {
        val f = tanks(10_000, 10_300).toMutableList(); f += Fill(f[1].date, null, 5_000, 50_000, false, "l", 9)
        assertEquals(30.0, FuelMath.summary(f, YearMonth.of(2026, 11)).metresPerMilli!!, 0.01)
    }
    @Test fun fuelAmountsHaveNoThousands() {
        for ((t, x) in listOf("35,125" to 35.125, "35.125" to 35.125, "35,12" to 35.12, "1,234.5" to 1234.5, "৩৫,১২৫" to 35.125, "40" to 40.0)) assertEquals(t, x, Units.parseAmount(t)!!, 0.0)
        assertNull(Units.parseAmount("a")); assertNull(Units.parseAmount(""))
    }
    @Test fun aServiceByDistanceNeedsNoReadingOnTheVehicle() {
        val t = d("2026-12-29"); fun left(far: Long?) = ServiceMath.due(t, 52_000_000, null, 3_000_000, far, t).metresLeft
        assertEquals(3_000_000L, left(null)); assertEquals(3_000_000L, left(50_000_000)); assertEquals(1_000_000L, left(54_000_000))
    }
    @Test fun aNewOdometerAsksInsteadOfWaitingForEver() {
        val s = ServiceMath.due(d("2026-06-01"), 88_000_000, null, 3_000_000, 400_000, d("2026-12-29"), d("2026-12-01"))
        assertTrue(s.ask); assertNull(s.metresLeft); assertFalse(s.overdue)
        assertFalse("an older reading is normal", ServiceMath.due(d("2026-12-01"), 52_000_000, null, 3_000_000, 50_000_000, d("2026-12-29"), d("2026-06-01")).ask)
    }
    @Test fun theBestReadingLeft() {
        val typed = 50_000L to d("2026-12-01")
        assertEquals(50_000L, OdometerMath.best(typed, emptyList())!!.first)
        assertEquals(50_300L, OdometerMath.best(typed, listOf(50_300L to d("2026-12-05"), 48_000L to d("2026-10-01")))!!.first)
        assertEquals("a mistake from before", 50_000L, OdometerMath.best(typed, listOf(500_000L to d("2026-11-20")))!!.first)
        assertEquals(48_000L, OdometerMath.best(null, listOf(48_000L to d("2026-10-01")))!!.first); assertNull(OdometerMath.best(null, emptyList()))
    }

    @Test fun milesPerGallon() {
        val g = Units.toMilli(10.0, "gal_us"); val m = Units.toMetres(300.0, "mi")
        assertEquals(37_854, g); assertEquals(482_803, m)
        assertEquals(300.0, Units.fromMetres(m, "mi"), 0.001)
        assertEquals(10.0, Units.fromMilli(g, "gal_us"), 0.001)
        assertEquals(45_461, Units.toMilli(10.0, "gal_uk"))
    }

    @Test fun litresAndUnitsOfChargeAreNotMixed() {
        val f = listOf(Fill(d("2026-11-01"), 0, 1000, 1, true, "l"), Fill(d("2026-11-02"), 1000, 1000, 1, true, "kwh"))
        assertNull(FuelMath.summary(f, YearMonth.of(2026, 11)).metresPerMilli)
    }

    @Test fun emptyAndSingle() {
        val e = FuelMath.summary(emptyList(), YearMonth.of(2026, 1))
        assertEquals(0, e.monthCost); assertNull(e.costPerMetre)
        assertEquals(6, FuelMath.monthly(emptyList(), YearMonth.of(2026, 1), 6).size)
    }

    @Test fun numbersPeopleType() {
        assertEquals(1234.5, Units.parse("1,234.5")!!, 0.0)
        assertEquals(1234.5, Units.parse("1.234,5")!!, 0.0)
        assertEquals(12.5, Units.parse("12,5")!!, 0.0)
        assertEquals(12500.0, Units.parse("12,500")!!, 0.0)
        assertEquals(0.125, Units.parse("0,125")!!, 0.0)
        assertEquals(12.345, Units.parse("12.345")!!, 0.0)
        assertEquals(125.5, Units.parse("১২৫.৫")!!, 0.0)
        assertEquals(125.0, Units.parse("١٢٥")!!, 0.0)
        assertNull(Units.parse("abc")); assertNull(Units.parse("")); assertNull(Units.parse("-5"))
    }

    @Test fun serviceWhicheverComesFirst() {
        val t = d("2026-12-29")
        val byDistance = ServiceMath.due(d("2026-10-01"), 10_000_000, 6, 3_000_000, 13_000_000, t)
        assertTrue(byDistance.overdue)
        val byDate = ServiceMath.due(d("2026-06-01"), 10_000_000, 6, 3_000_000, 10_100_000, t)
        assertTrue(byDate.overdue)
        val soon = ServiceMath.due(d("2026-12-01"), 10_000_000, 6, 3_000_000, 12_600_000, t)
        assertTrue(soon.soon && !soon.overdue)
    }

    @Test fun moneyWithThousandsMarks() {
        for ((t, x) in listOf("150.000" to 150000.0, "1.250.000" to 1250000.0, "1,250" to 1250.0, "1.250,50" to 1250.5, "1,234.5" to 1234.5, "12.50" to 12.5, "12,5" to 12.5, "0.125" to 0.125, "১৫০.০০০" to 150000.0, "1250" to 1250.0))
            assertEquals(t, x, Units.parseMoney(t)!!, 0.0)
        assertEquals("Kuwait", 12.5, Units.parseMoney("12.500", true)!!, 0.0); assertEquals(1250000.0, Units.parseMoney("1.250.000", true)!!, 0.0)
        for (t in listOf("1,250.500", "1.250,500")) assertEquals(t, 1250.5, Units.parseMoney(t, true)!!, 0.0)
        assertNull(Units.parseMoney("abc")); assertNull(Units.parseMoney(""))
    }
}
