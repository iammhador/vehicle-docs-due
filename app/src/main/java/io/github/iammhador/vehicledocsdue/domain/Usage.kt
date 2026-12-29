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

data class Fill(val date: LocalDate, val odometer: Long?, val milli: Long, val cost: Long, val full: Boolean, val unit: String)

data class FuelSummary(
    val monthCost: Long, val costPerMetre: Double?, val metresPerMilli: Double?, val economyUnit: String?,
)

object FuelMath {
    /**
     * Full-to-full method: fuel added after one full tank, up to and including the next full tank,
     * was used over the distance between them. Fills of different kinds (litres and kWh) are never mixed.
     */
    fun summary(fills: List<Fill>, month: YearMonth): FuelSummary {
        val monthCost = fills.filter { YearMonth.from(it.date) == month }.sumOf { it.cost }
        val kind = fills.groupingBy { it.unit }.eachCount().maxByOrNull { it.value }?.key
        val mixed = fills.map { it.unit }.distinct().size > 1
        val known = fills.filter { it.odometer != null }.sortedBy { it.odometer }
        val costPerMetre = if (known.size >= 2) {
            val metres = known.last().odometer!! - known.first().odometer!!
            // The first fill was for driving that came later, the last fill is not used yet.
            val lastDate = known.last().date
            val money = fills.filter { it !== known.last() && it.date >= known.first().date && it.date <= lastDate }.sumOf { it.cost }
            if (metres > 0) money.toDouble() / metres else null
        } else null

        val ordered = fills.filter { it.unit == kind }.sortedWith(compareBy({ it.date }, { it.odometer ?: 0L }))
        var metres = 0L; var milli = 0L; var start: Long? = null; var pending = 0L
        for (f in ordered) {
            if (start != null) pending += f.milli
            if (f.full && f.odometer != null) {
                start?.let { if (f.odometer > it) { metres += f.odometer - it; milli += pending } }
                start = f.odometer; pending = 0
            }
        }
        val economy = if (!mixed && metres > 0 && milli > 0) metres.toDouble() / milli else null
        return FuelSummary(monthCost, costPerMetre, economy, kind)
    }

    fun monthly(fills: List<Fill>, last: YearMonth, count: Int): List<Pair<YearMonth, Long>> {
        val by = fills.groupBy { YearMonth.from(it.date) }
        return (count - 1 downTo 0).map { last.minusMonths(it.toLong()) }.map { m -> m to (by[m]?.sumOf { it.cost } ?: 0L) }
    }
}

data class ServiceDue(val date: LocalDate?, val metresLeft: Long?, val overdue: Boolean, val soon: Boolean)

object ServiceMath {
    private const val SOON_METRES = 500_000L

    /** Due by date or distance, whichever comes first. */
    fun due(lastDate: LocalDate, lastOdometer: Long?, everyMonths: Int?, everyMetres: Long?,
            odometer: Long?, today: LocalDate): ServiceDue {
        val date = everyMonths?.let { lastDate.plusMonths(it.toLong()) }
        val left = if (everyMetres != null && lastOdometer != null && odometer != null) lastOdometer + everyMetres - odometer else null
        val overdue = (date != null && date < today) || (left != null && left <= 0)
        val soon = !overdue && ((date != null && daysLeft(date, today) <= SOON_DAYS) || (left != null && left <= SOON_METRES))
        return ServiceDue(date, left, overdue, soon)
    }
}
