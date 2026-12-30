package io.github.iammhador.vehicledocsdue.domain

import java.time.LocalDate
import java.time.YearMonth

/** Distances are stored in metres and amounts in thousandths (of a litre, kWh, kg or m³). Money is in hundredths. */
object Units {
    private const val METRES_PER_MILE = 1609.344
    private const val L_PER_GAL_US = 3.785411784
    private const val L_PER_GAL_UK = 4.54609

    fun toMetres(value: Double, unit: String): Long = Math.round(value * if (unit == "mi") METRES_PER_MILE else 1000.0)
    fun fromMetres(m: Long, unit: String): Double = m / if (unit == "mi") METRES_PER_MILE else 1000.0

    private fun factor(unit: String) = when (unit) { "gal_us" -> L_PER_GAL_US; "gal_uk" -> L_PER_GAL_UK; else -> 1.0 }
    fun toMilli(value: Double, unit: String): Long = Math.round(value * factor(unit) * 1000)
    fun fromMilli(milli: Long, unit: String): Double = milli / 1000.0 / factor(unit)

    /** For an odometer, "123.456" is a hundred thousand, not 123 and a bit. */
    fun parseDistance(text: String): Double? {
        val t = text.trim()
        return if (Regex("\\d{1,3}([.,]\\d{3})+").matches(t)) parse(t.filter { it != '.' && it != ',' }) else parse(t)
    }

    /** For fuel. Nobody fills in thousands, so one mark is always the decimal mark: "35,125" is 35 litres and a bit. */
    fun parseAmount(text: String): Double? = parse(if (text.count { it == '.' || it == ',' } == 1) text.replace(',', '.') else text)

    /**
     * For money. "150.000" is how many countries write a hundred and fifty thousand, so three digits after a mark are thousands,
     * except where money itself has three decimals, as in Kuwait.
     */
    fun parseMoney(text: String, threeDecimals: Boolean = false): Double? {
        // Two different marks, as in 1,250.500: the last one is the decimal mark, and parse() knows that.
        val t = text.trim(); val groups = Regex("\\p{Nd}{1,3}([.,])\\p{Nd}{3}(\\1\\p{Nd}{3})*").matches(t) && Character.digit(t[0], 10) != 0
        return if (groups && (!threeDecimals || t.count { it == '.' || it == ',' } > 1)) parse(t.filter { it != '.' && it != ',' }) else parse(t)
    }

    /** Accepts Bangla, Hindi and Arabic digits, and either decimal mark. */
    fun parse(text: String): Double? {
        val s = buildString {
            for (c in text.trim()) {
                val d = Character.digit(c, 10)
                when {
                    d >= 0 -> append(d)
                    c == '.' || c == ',' || c == '\u066B' -> append('.')
                    c == ' ' || c == '\u00A0' || c == '\u202F' || c == '\u066C' -> Unit
                    else -> return null
                }
            }
        }
        // With several marks, only the last can be a decimal mark: 1,234.5
        val last = s.lastIndexOf('.')
        val clean = if (last < 0) s else {
            val head = s.substring(0, last)
            val tail = s.substring(last + 1)
            // "1,234" with a comma and exactly three digits is a thousands mark.
            val thousands = tail.length == 3 && text.contains(',') && !text.contains('.') && head != "0"
            if (thousands) head.replace(".", "") + tail else head.replace(".", "") + "." + tail
        }
        return clean.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
    }
}

/** [at] is when it was typed in. [missed]: a fill-up before this one was never written down. */
data class Fill(val date: LocalDate, val odometer: Long?, val milli: Long, val cost: Long, val full: Boolean, val unit: String, val at: Long = 0, val missed: Boolean = false, val id: String = "")

/** What one fill-up tells: how far since the reading before it, and how far each unit went if both tanks were full. */
data class Trip(val metres: Long, val metresPerMilli: Double?)

data class FuelSummary(
    val monthCost: Long, val costPerMetre: Double?, val metresPerMilli: Double?, val economyUnit: String?, val mixed: Boolean = false,
)

object FuelMath {
    /** By date. On one day by odometer, and an entry without a reading stays behind the one typed before it. */
    private fun inOrder(fills: List<Fill>): List<Fill> {
        var day: LocalDate? = null; var far = 0L
        return fills.sortedWith(compareBy({ it.date }, { it.at })).map { f ->
            if (f.date != day) { day = f.date; far = 0L }
            f.odometer?.let { far = it }
            f to far
        }.sortedWith(compareBy({ it.first.date }, { it.second })).map { it.first }
    }

    /** A reading that does not fit between its two neighbours, although they fit each other, was mistyped. The fuel still counts. */
    private fun withoutSlips(fills: List<Fill>): List<Fill> {
        val known = fills.indices.filter { fills[it].odometer != null }
        val slips = (1 until known.size - 1).filter { k ->
            val (a, b, c) = listOf(k - 1, k, k + 1).map { fills[known[it]].odometer!! }
            a <= c && (b < a || b > c)
        }.map { known[it] }.toSet()
        return fills.mapIndexed { i, f -> if (i in slips) f.copy(odometer = null) else f }
    }

    /** One stretch of thousands of km, twenty times longer than the usual one, is a mistyped reading or a new odometer. It is left out. */
    private fun withoutLeaps(fills: List<Fill>): List<Fill> {
        val known = fills.indices.filter { fills[it].odometer != null }
        val far = known.zipWithNext { a, b -> b to fills[b].odometer!! - fills[a].odometer!! }.filter { it.second > 0 }
        if (far.size < 3) return fills
        val usual = far.map { it.second }.sorted()[(far.size - 1) / 2]
        val leaps = far.filter { it.second > maxOf(20 * usual, 2_000_000L) }.map { it.first }.toSet()
        return fills.mapIndexed { i, f -> if (i in leaps) f.copy(missed = true) else f }
    }

    /**
     * Full-to-full method: fuel added after one full tank, up to and including the next full tank,
     * was used over the distance between them. Fills of different kinds (litres and kWh) are never mixed.
     * Only stretches where the reading rises count, so a new odometer starts a new stretch.
     */
    fun summary(fills: List<Fill>, month: YearMonth): FuelSummary {
        val monthCost = fills.filter { YearMonth.from(it.date) == month }.sumOf { it.cost }
        val mixed = fills.map { it.unit }.distinct().size > 1
        val ordered = withoutLeaps(withoutSlips(inOrder(fills)))
        // The fuel of today: a car changed to gas must not wait for its old petrol entries, and one petrol fill-up must not hide the mileage for good.
        val kind = ordered.lastOrNull()?.unit

        // The money of one fill is for the driving that comes after it.
        var far = 0L; var money = 0L; var from: Long? = null; var since = 0L
        for (f in ordered) {
            if (f.missed) from = null
            if (f.odometer != null) {
                from?.let { if (f.odometer >= it) { far += f.odometer - it; money += since } }
                from = f.odometer; since = 0
            }
            since += f.cost
        }

        var metres = 0L; var milli = 0L; var start: Long? = null; var pending = 0L
        var pure = false // only stretches driven on one fuel count, from the first full tank to the last
        for (f in ordered) {
            if (f.missed) start = null
            if (start != null) { pending += f.milli; if (f.unit != kind) pure = false }
            if (f.full && f.odometer != null && f.odometer != start) {
                start?.let { if (f.odometer > it && pure) { metres += f.odometer - it; milli += pending } }
                start = f.odometer; pending = 0; pure = f.unit == kind
            }
        }
        return FuelSummary(monthCost, if (far > 0) money.toDouble() / far else null, if (metres > 0 && milli > 0) metres.toDouble() / milli else null, kind, mixed)
    }

    /** By [Fill.id]. The same rules as [summary], so a single line never disagrees with the average. */
    fun trips(fills: List<Fill>): Map<String, Trip> {
        val out = mutableMapOf<String, Trip>()
        var from: Long? = null; var start: Long? = null; var used = 0L; var unit = ""; var pure = true
        for (f in withoutLeaps(withoutSlips(inOrder(fills)))) {
            if (f.missed) { from = null; start = null }
            if (start != null) { used += f.milli; if (f.unit != unit) pure = false }
            val far = f.odometer ?: continue
            val whole = start?.takeIf { f.full && pure && used > 0 && far > it }?.let { (far - it).toDouble() / used }
            from?.let { if (far > it) out[f.id] = Trip(far - it, whole) }
            from = far
            if (f.full && far != start) { start = far; used = 0; unit = f.unit; pure = true }
        }
        return out
    }

    fun monthly(fills: List<Fill>, last: YearMonth, count: Int): List<Pair<YearMonth, Long>> {
        val by = fills.groupBy { YearMonth.from(it.date) }
        return (count - 1 downTo 0).map { last.minusMonths(it.toLong()) }.map { m -> m to (by[m]?.sumOf { it.cost } ?: 0L) }
    }
}

/** [ask]: the vehicle shows less than at the last service, as after a new odometer, so nobody can count the distance. */
data class ServiceDue(val date: LocalDate?, val metresLeft: Long?, val overdue: Boolean, val soon: Boolean, val ask: Boolean = false)

object ServiceMath {
    private const val SOON_METRES = 500_000L
    // At most a fifth of the interval, or a monthly service would be "due soon" on the day after it was done.
    private fun soonMetres(every: Long) = minOf(SOON_METRES, every / 5)
    private fun soonDays(months: Int) = minOf(SOON_DAYS, months * 6)

    /** Due by date or distance, whichever comes first. */
    fun due(lastDate: LocalDate, lastOdometer: Long?, everyMonths: Int?, everyMetres: Long?,
            odometer: Long?, today: LocalDate, odometerDate: LocalDate? = null): ServiceDue {
        val date = everyMonths?.let { lastDate.plusMonths(it.toLong()) }
        val ask = everyMetres != null && lastOdometer != null && odometer != null && odometer < lastOdometer && odometerDate != null && odometerDate > lastDate
        val left = if (!ask && everyMetres != null && lastOdometer != null) lastOdometer + everyMetres - maxOf(odometer ?: 0L, lastOdometer) else null // the service itself is a reading too
        val overdue = (date != null && date < today) || (left != null && left <= 0)
        val soon = !overdue && ((date != null && daysLeft(date, today) <= soonDays(everyMonths)) || (left != null && left <= soonMetres(everyMetres!!)))
        return ServiceDue(date, left, overdue, soon, ask)
    }
}

object OdometerMath {
    /**
     * The best reading left after one was deleted or corrected. A reading typed in the vehicle form is the person's own word:
     * a higher one from an earlier day was a mistake.
     */
    fun best(typed: Pair<Long, LocalDate?>?, others: List<Pair<Long, LocalDate>>): Pair<Long, LocalDate?>? {
        val ok = others.filter { (far, day) -> typed == null || far <= typed.first || typed.second.let { it == null || day >= it } }
        return (listOfNotNull(typed) + ok).maxByOrNull { it.first }
    }
}
