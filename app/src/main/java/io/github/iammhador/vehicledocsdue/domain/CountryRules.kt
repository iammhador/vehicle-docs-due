package io.github.iammhador.vehicledocsdue.domain

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class LaterPeriod(val untilAgeYears: Int?, val months: Int)

data class Rule(
    val vehicles: Set<String>?, val uses: Set<String>?, val fuels: Set<String>?, val regions: Set<String>?,
    val registeredFrom: LocalDate?, val registeredBefore: LocalDate?,
    val optional: Boolean, val clock: String, val firstMonths: Int?, val later: List<LaterPeriod>,
    val endOfMonth: Boolean, val maxRenewals: Int?, val status: String,
    val grade: String?, val gradeLater: String?, val source: String?, val note: Map<String, String>,
)

data class PaperTemplate(val id: String, val names: Map<String, String>, val owner: String, val rules: List<Rule>)

data class Country(
    val code: String, val names: Map<String, String>, val currency: String, val distance: String,
    val volume: String, val checked: LocalDate, val status: String, val regions: List<String>,
    val papers: List<PaperTemplate>,
)

data class VehicleFacts(
    val type: String, val use: String, val fuel: String, val region: String?,
    val registered: LocalDate?, val manufactureYear: Int?,
)

data class SuggestedPaper(val template: PaperTemplate, val rule: Rule)

fun Map<String, String>.inLanguage(lang: String): String = this[lang] ?: this["en"] ?: values.firstOrNull().orEmpty()

object CountryRules {
    fun parse(text: String): Country {
        val o = JSONObject(text)
        return Country(
            code = o.getString("code"), names = o.getJSONObject("names").strings(),
            currency = o.getString("currency"), distance = o.getString("distance"), volume = o.getString("volume"),
            checked = LocalDate.parse(o.getString("checked")), status = o.getString("status"),
            regions = o.optJSONArray("regions").list(),
            papers = o.getJSONArray("papers").objects().map { p ->
                PaperTemplate(
                    p.getString("id"), p.getJSONObject("names").strings(), p.getString("owner"),
                    p.getJSONArray("rules").objects().map(::rule),
                )
            },
        )
    }

    private fun rule(o: JSONObject): Rule {
        val w = o.optJSONObject("when") ?: JSONObject()
        return Rule(
            vehicles = w.optJSONArray("vehicles")?.list()?.toSet(), uses = w.optJSONArray("uses")?.list()?.toSet(),
            fuels = w.optJSONArray("fuels")?.list()?.toSet(), regions = w.optJSONArray("regions")?.list()?.toSet(),
            registeredFrom = w.text("registeredFrom")?.let(LocalDate::parse),
            registeredBefore = w.text("registeredBefore")?.let(LocalDate::parse),
            optional = o.optBoolean("optional", false), clock = o.text("clock") ?: "registration",
            firstMonths = o.number("firstMonths"),
            later = o.optJSONArray("later")?.objects().orEmpty().map { LaterPeriod(it.number("untilAgeYears"), it.getInt("months")) },
            endOfMonth = o.optBoolean("endOfMonth", false), maxRenewals = o.number("maxRenewals"),
            status = o.text("status") ?: "in_force", grade = o.text("grade"), gradeLater = o.text("gradeLater"),
            source = o.text("source"), note = o.optJSONObject("note")?.strings().orEmpty(),
        )
    }

    fun matches(r: Rule, v: VehicleFacts): Boolean =
        r.vehicles.allows(v.type) && r.uses.allows(v.use) && r.fuels.allows(v.fuel) &&
            (r.regions == null || v.region in r.regions) &&
            // A rule that depends on the registration date needs that date.
            (r.registeredFrom == null || (v.registered != null && v.registered >= r.registeredFrom)) &&
            (r.registeredBefore == null || (v.registered != null && v.registered < r.registeredBefore))

    private fun Set<String>?.allows(key: String) = this == null || key in this

    fun suggestions(c: Country, v: VehicleFacts): List<SuggestedPaper> =
        c.papers.filter { it.owner == "vehicle" }.mapNotNull { p ->
            p.rules.firstOrNull { matches(it, v) }?.let { SuggestedPaper(p, it) }
        }

    fun ruleFor(c: Country, paperId: String, v: VehicleFacts): Rule? =
        c.papers.firstOrNull { it.id == paperId }?.rules?.firstOrNull { matches(it, v) }

    /**
     * The first due date, only when the clock's exact start day is known and the date is still ahead.
     * A year of manufacture alone gives no day, so no date is guessed from it.
     */
    fun firstDue(r: Rule, v: VehicleFacts, today: LocalDate): LocalDate? {
        val months = r.firstMonths ?: return null
        if (r.clock != "registration") return null
        val start = v.registered ?: return null
        return due(start, months, r.endOfMonth).takeIf { it >= today }
    }

    /** The next date after renewing a paper that ran out on [previousExpiry]. */
    fun nextDue(r: Rule, v: VehicleFacts, previousExpiry: LocalDate): LocalDate? {
        // For a fixed number of payments, nothing is suggested unless we know which one this is.
        if (r.maxRenewals != null && (paymentsDone(r, v, previousExpiry) ?: return null) + 1 >= r.maxRenewals) return null
        val months = laterMonths(r, v, previousExpiry) ?: return null
        return due(previousExpiry, months, r.endOfMonth)
    }

    fun isLastPayment(r: Rule, v: VehicleFacts, expiry: LocalDate) = r.maxRenewals != null && (paymentsDone(r, v, expiry) ?: -1) + 1 >= r.maxRenewals

    /** Worked out from the registration date, because a paper can be added to the app halfway through its life. */
    private fun paymentsDone(r: Rule, v: VehicleFacts, expiry: LocalDate): Int? {
        val start = v.registered ?: return null; val first = r.firstMonths ?: return null; val each = r.later.singleOrNull()?.months ?: return null
        return Math.round((ChronoUnit.DAYS.between(start, expiry) / 30.4369 - first) / each).toInt().coerceAtLeast(0)
    }

    fun laterMonths(r: Rule, v: VehicleFacts, at: LocalDate): Int? {
        if (r.later.isEmpty()) return null
        if (r.later.size == 1) return r.later[0].months
        val age = ageYears(r, v, at) ?: return null
        return r.later.firstOrNull { it.untilAgeYears == null || age < it.untilAgeYears }?.months
    }

    private fun ageYears(r: Rule, v: VehicleFacts, at: LocalDate): Int? =
        if (r.clock == "manufacture") v.manufactureYear?.let { at.year - it }
        else v.registered?.let { ChronoUnit.YEARS.between(it, at).toInt() }

    /** Counted from the start each time, so 29 February and month ends do not drift. */
    fun due(start: LocalDate, months: Int, endOfMonth: Boolean): LocalDate {
        val d = start.plusMonths(months.toLong())
        return if (endOfMonth) YearMonth.from(d).atEndOfMonth() else d
    }

    private fun JSONObject.strings(): Map<String, String> = keys().asSequence().associateWith { getString(it) }
    private fun JSONObject.text(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null
    private fun JSONObject.number(k: String): Int? = if (has(k) && !isNull(k)) getInt(k) else null
    private fun JSONArray?.list(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }
    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
}
