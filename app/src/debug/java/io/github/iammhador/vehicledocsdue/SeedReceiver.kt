package io.github.iammhador.vehicledocsdue

import android.content.*
import io.github.iammhador.vehicledocsdue.data.*
import kotlinx.coroutines.*
import java.time.LocalDate

/** Debug builds only: fills the app with invented vehicles. adb shell am broadcast -n <id>/<class> --es state valid|soon|expired|many */
class SeedReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as App; val done = goAsync()
        val shift = when (i.getStringExtra("state")) { "soon" -> 12L; "expired" -> -3L; else -> 84L }
        CoroutineScope(Dispatchers.Default).launch {
            app.db.clearAllTables()
            val d = app.db.dao(); val t = LocalDate.now()
            val a = Vehicle(type = "motorcycle", use = "private", fuel = "petrol", nickname = "Red Falcon", plate = "DHAKA METRO LA 00-0000", country = "BD", registered = t.minusYears(3), odometer = 18_400_000, odometerDate = t)
            val b = Vehicle(type = "cng", use = "public", fuel = "cng", nickname = "Green Runner", plate = "TEST 1234", country = "BD", colour = 2, created = a.created + 1)
            val e = Vehicle(type = "car", use = "private", fuel = "petrol", nickname = "Family car", plate = "AB00 TST", country = "GB", region = "GB", colour = 1, registered = t.minusYears(5), created = a.created + 2)
            val f = Vehicle(type = "bus", use = "commercial", fuel = "diesel", nickname = "City bus", plate = "KA 00 X 0000", country = "IN", colour = 3, created = a.created + 3)
            val g = Vehicle(type = "truck", use = "commercial", fuel = "diesel", nickname = "Long hauler", plate = "TRK 000", country = "ZA", colour = 4, created = a.created + 4)
            listOf(a, b, e, f, g).forEach { d.save(it) }
            val r = Driver(name = "Karim (example)", country = "BD"); d.save(r)
            d.save(Paper(ownerType = "vehicle", ownerId = a.id, templateId = "taxtoken", name = "Tax token", expiry = t.plusDays(shift), cost = 230_000, renewals = 1))
            d.save(Paper(ownerType = "vehicle", ownerId = a.id, templateId = "insurance", name = "Insurance", expiry = t.plusDays(200), optional = true))
            d.save(Paper(ownerType = "vehicle", ownerId = b.id, templateId = "fitness", name = "Fitness certificate", expiry = t.plusDays(12)))
            d.save(Paper(ownerType = "vehicle", ownerId = e.id, templateId = "mot", name = "MOT", expiry = t.minusDays(3)))
            d.save(Paper(ownerType = "driver", ownerId = r.id, templateId = "licence", name = "Driving licence", expiry = t.plusDays(400)))
            for (k in 0..11) d.save(FuelEntry(vehicleId = a.id, date = t.minusDays(k * 14L), odometer = 18_400_000L - k * 410_000, milli = 9_000L + k * 100, unit = "l", cost = 117_000L + k * 1_300, full = true))
            d.save(ServiceJob(vehicleId = a.id, name = "Engine oil", everyMonths = 6, everyMetres = 3_000_000, lastDate = t.minusMonths(2), lastOdometer = 15_700_000))
            // A long list, to see whether the app stays quick: 15 more vehicles, 100 more papers and two years of fuel.
            if (i.getStringExtra("state") == "many") {
                val types = listOf("car", "bus", "truck", "motorcycle", "cng")
                for (n in 1..15) { val v = Vehicle(type = types[n % 5], use = "commercial", fuel = "diesel", nickname = "Vehicle number $n", plate = "TEST $n", country = "BD", colour = n % 7, created = a.created + 10 + n); d.save(v)
                    for (k in 0..6) d.save(Paper(ownerType = "vehicle", ownerId = v.id, templateId = null, name = "Paper $k of $n", expiry = t.plusDays((n * 13L + k * 29L) % 300 - 20))) }
                for (k in 12..300) d.save(FuelEntry(vehicleId = a.id, date = t.minusDays(k * 2L + 160), odometer = 13_000_000L - k * 30_000, milli = 9_000, unit = "l", cost = 117_000, full = true))
            }
            app.settings.update { it.copy(onboarded = true, country = "BD", currency = "BDT", distance = "km", volume = "l") }
            app.reminders.check(); done.finish()
        }
    }
}
