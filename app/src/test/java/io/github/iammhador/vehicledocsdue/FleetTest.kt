package io.github.iammhador.vehicledocsdue

import io.github.iammhador.vehicledocsdue.data.*
import io.github.iammhador.vehicledocsdue.domain.PaperStatus
import io.github.iammhador.vehicledocsdue.ui.freeName
import io.github.iammhador.vehicledocsdue.ui.isAutoName
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Many vehicles in one app: nothing that is late may hide behind another vehicle. */
class FleetTest {
    private val today = LocalDate.of(2026, 12, 30)
    private fun bus(id: String, name: String = id, plate: String = "") = Vehicle(id = id, type = "bus", use = "commercial", fuel = "diesel", nickname = name, plate = plate, country = "BD")
    private fun paper(owner: String, days: Long, optional: Boolean = false) = Paper(ownerType = "vehicle", ownerId = owner, name = "p", expiry = today.plusDays(days), optional = optional)
    private fun job(owner: String, dueIn: Long, name: String) = ServiceJob(vehicleId = owner, name = name, everyMonths = 12, everyMetres = null, lastDate = today.plusDays(dueIn).minusMonths(12), lastOdometer = null)

    @Test fun marksCountPapersAndServices() {
        val s = Snapshot(vehicles = listOf(bus("a"), bus("b"), bus("c"), bus("d")), papers = listOf(paper("a", 100), paper("b", -1), paper("c", 200)), services = listOf(job("a", -5, "late"), job("c", 10, "soon")))
        val m = s.attention(today)
        assertEquals(PaperStatus.EXPIRED, m["a"]); assertEquals(PaperStatus.EXPIRED, m["b"]); assertEquals(PaperStatus.SOON, m["c"]); assertEquals(PaperStatus.NONE, m["d"])
    }

    @Test fun lateServicesComeFirstAndFarOnesOnlyWhenAsked() {
        val far = ServiceJob(vehicleId = "a", name = "far", everyMonths = 3, everyMetres = null, lastDate = today.minusMonths(1), lastOdometer = null)
        val s = Snapshot(vehicles = listOf(bus("a")), services = listOf(far, job("a", 10, "soon"), job("a", -5, "late"), job("a", -90, "very late"), job("gone", -5, "no vehicle")))
        assertEquals(listOf("very late", "late", "soon"), s.dueServices(today).map { it.first.name })
        assertEquals(listOf("very late", "late", "soon", "far"), s.dueServices(today, 90).map { it.first.name })
    }

    @Test fun theLabelTellsTwoBusesApart() {
        assertEquals("Bus · DHA-1", bus("a", "Bus", " DHA-1 ").label); assertEquals("Bus", bus("a", "Bus").label); assertEquals("My dha-1", bus("a", "My dha-1", "DHA-1").label)
    }

    @Test fun automaticNames() {
        assertEquals("Bus", freeName("", "Bus", emptyList())); assertEquals("Bus 3", freeName(" ", "Bus", listOf(bus("a", "Bus"), bus("b", "Bus 2")))); assertEquals("Mine", freeName(" Mine ", "Bus", emptyList()))
        assertTrue(isAutoName("Bus", "Bus")); assertTrue(isAutoName("Bus 12", "Bus")); assertFalse(isAutoName("Bus of Karim", "Bus")); assertFalse(isAutoName("Busy", "Bus")); assertFalse(isAutoName("", "Bus"))
    }
}
