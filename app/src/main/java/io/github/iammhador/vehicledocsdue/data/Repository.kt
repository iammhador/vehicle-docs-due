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

data class Snapshot(
    val vehicles: List<Vehicle> = emptyList(), val drivers: List<Driver> = emptyList(), val papers: List<Paper> = emptyList(),
    val history: List<PaperHistory> = emptyList(), val attachments: List<Attachment> = emptyList(),
    val services: List<ServiceJob> = emptyList(), val serviceLog: List<ServiceLog> = emptyList(), val fuel: List<FuelEntry> = emptyList(),
    val loaded: Boolean = false,
) {
    fun papersOf(ownerId: String) = papers.filter { it.ownerId == ownerId }
    fun status(ownerId: String, today: LocalDate) = papersOf(ownerId).status(today)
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
