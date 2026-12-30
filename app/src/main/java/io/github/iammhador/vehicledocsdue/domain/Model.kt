package io.github.iammhador.vehicledocsdue.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Keys match docs/COUNTRY_FILES.md. [art] is the drawing used until a type has its own. */
enum class VehicleType(val key: String, val art: Art) {
    MOTORCYCLE("motorcycle", Art.MOTORCYCLE), SCOOTER("scooter", Art.SCOOTER),
    MOPED("moped", Art.SCOOTER), EBIKE("ebike", Art.SCOOTER),
    CNG("cng", Art.CNG), AUTORICKSHAW("autorickshaw", Art.CNG),
    ERICKSHAW("erickshaw", Art.CNG), CARGO3W("cargo3w", Art.CNG),
    CAR("car", Art.CAR), SUV("suv", Art.CAR), TAXI("taxi", Art.CAR),
    MICROBUS("microbus", Art.VAN), VAN("van", Art.VAN), PICKUP("pickup", Art.PICKUP),
    AMBULANCE("ambulance", Art.VAN), BUS("bus", Art.BUS), SCHOOLBUS("schoolbus", Art.BUS),
    TRUCK("truck", Art.TRUCK), TANKER("tanker", Art.TRUCK), TRAILER("trailer", Art.TRUCK),
    MOTORHOME("motorhome", Art.VAN), TRACTOR("tractor", Art.TRUCK),
    CONSTRUCTION("construction", Art.TRUCK), OTHER("other", Art.CAR);

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } ?: OTHER }
}

enum class Art { MOTORCYCLE, SCOOTER, CNG, CAR, VAN, PICKUP, BUS, TRUCK }

enum class VehicleUse(val key: String) {
    PRIVATE("private"), COMMERCIAL("commercial"), RENTAL("rental"), PUBLIC("public");
    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } ?: PRIVATE }
}

enum class Fuel(val key: String) {
    PETROL("petrol"), DIESEL("diesel"), CNG("cng"), LPG("lpg"), ELECTRIC("electric"), HYBRID("hybrid");
    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } ?: PETROL }
}

enum class PaperStatus { NONE, VALID, SOON, EXPIRED }

const val SOON_DAYS = 30

fun daysLeft(expiry: LocalDate, today: LocalDate): Int = ChronoUnit.DAYS.between(today, expiry).toInt()

/** A paper is still valid on its expiry day itself. */
fun statusOf(expiry: LocalDate?, today: LocalDate, soonDays: Int = SOON_DAYS): PaperStatus {
    if (expiry == null) return PaperStatus.NONE
    val d = daysLeft(expiry, today)
    return when {
        d < 0 -> PaperStatus.EXPIRED
        d <= soonDays -> PaperStatus.SOON
        else -> PaperStatus.VALID
    }
}

data class DatedPaper(val expiry: LocalDate?, val optional: Boolean)

/** The worst paper decides the scene. An optional paper can make it "soon", never "expired". */
fun worstStatus(papers: List<DatedPaper>, today: LocalDate): PaperStatus {
    val all = papers.map {
        val s = statusOf(it.expiry, today)
        if (it.optional && s == PaperStatus.EXPIRED) PaperStatus.SOON else s
    }
    return all.maxByOrNull { it.ordinal } ?: PaperStatus.NONE
}
