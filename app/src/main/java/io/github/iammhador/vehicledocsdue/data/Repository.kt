package io.github.iammhador.vehicledocsdue.data

import android.content.Context
import io.github.iammhador.vehicledocsdue.domain.*
import java.time.LocalDate

/** Country files are read once, from the app itself. */
class Countries(private val context: Context) {
    val all: Map<String, Country> by lazy {
        context.assets.list("countries").orEmpty().filter { it.endsWith(".json") }.map {
            CountryRules.parse(context.assets.open("countries/$it").bufferedReader().use { r -> r.readText() })
        }.associateBy { it.code }
    }
    operator fun get(code: String?): Country? = all[code]
}

fun Vehicle.facts() = VehicleFacts(type, use, fuel, region, registered, manufactureYear)

/** A suggested paper follows the app language until the person changes its name. */
fun Paper.title(country: Country?, lang: String): String {
    val names = country?.papers?.firstOrNull { it.id == templateId }?.names ?: return name
    return if (name in names.values) names.inLanguage(lang) else name
}

/** For lists inside the app, so two buses are never mixed up. Reminders use the name alone: a plate must not show on a locked phone. */
val Vehicle.label get() = if (plate.isBlank() || nickname.contains(plate.trim(), true)) nickname else "$nickname · ${plate.trim()}"

data class Snapshot(
    val vehicles: List<Vehicle> = emptyList(), val drivers: List<Driver> = emptyList(), val papers: List<Paper> = emptyList(),
    val history: List<PaperHistory> = emptyList(), val attachments: List<Attachment> = emptyList(),
    val services: List<ServiceJob> = emptyList(), val serviceLog: List<ServiceLog> = emptyList(), val fuel: List<FuelEntry> = emptyList(),
    val loaded: Boolean = false,
) {
    fun papersOf(ownerId: String) = papers.filter { it.ownerId == ownerId }
    fun status(ownerId: String, today: LocalDate) = papersOf(ownerId).status(today)
    /** Services of all vehicles that need attention, the late ones first. [ahead]: also those due within this many days. */
    fun dueServices(today: LocalDate, ahead: Int = 0): List<Pair<ServiceJob, Vehicle>> { val by = vehicles.associateBy { it.id }
        return services.mapNotNull { s -> by[s.vehicleId]?.let { v -> Triple(s, v, s.dueState(v, today)) } }.filter { it.third.overdue || it.third.soon || it.third.ask || (it.third.date != null && daysLeft(it.third.date!!, today) <= ahead) }.sortedWith(compareBy({ !it.third.overdue }, { !it.third.soon && !it.third.ask }, { it.third.date ?: today })).map { it.first to it.second } }
    /** The worst of a vehicle's papers and services: for the marks on the names and for the note about other vehicles. */
    fun attention(today: LocalDate): Map<String, PaperStatus> { val jobs = dueServices(today).groupBy({ it.second.id }) { (s, v) -> if (s.dueState(v, today).overdue) PaperStatus.EXPIRED else PaperStatus.SOON }
        return vehicles.associate { v -> v.id to maxOf(status(v.id, today), jobs[v.id]?.maxOrNull() ?: PaperStatus.NONE) } }
    /** The vehicle that needs attention most, or the first one. */
    fun firstVehicle(today: LocalDate) = vehicles.maxByOrNull { status(it.id, today).ordinal }
}

fun List<Paper>.status(today: LocalDate) = worstStatus(filter { !it.finished }.map { DatedPaper(it.expiry, it.optional) }, today)

/** The paper behind [status]: the sign, the scene and the widget must all speak of the same one. */
fun List<Paper>.mostUrgent(today: LocalDate): Paper? {
    val worst = status(today)
    return filter { !it.finished && it.expiry != null && listOf(it).status(today) == worst }
        .minWithOrNull(compareBy({ it.optional && it.expiry!! < today }, { it.expiry }))
}

fun ServiceJob.dueState(v: Vehicle?, today: LocalDate) =
    ServiceMath.due(lastDate, lastOdometer, everyMonths, everyMetres, v?.odometer, today, v?.odometerDate)
