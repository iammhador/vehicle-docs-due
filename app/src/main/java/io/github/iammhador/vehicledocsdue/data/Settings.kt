package io.github.iammhador.vehicledocsdue.data

import android.content.Context
import android.content.SharedPreferences
import io.github.iammhador.vehicledocsdue.domain.ReminderPlanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.time.LocalTime

data class Prefs(
    val onboarded: Boolean = false, val country: String = "BD", val currency: String = "BDT",
    val distance: String = "km", val volume: String = "l",
    val offsets: List<Int> = ReminderPlanner.DEFAULT_OFFSETS, val minuteOfDay: Int = 9 * 60,
    val appLock: Boolean = false, val simpleScene: Boolean = false,
    val lastBackup: Long = 0, val changedSinceBackup: Boolean = false,
    val autoFolder: String? = null, val autoError: Boolean = false,
    val lastCheck: Long = 0, val nextAlarm: Long = 0, val photosMissing: Boolean = false,
    /** The database was damaged. Until the person decides, nothing old is cleaned up. */
    val dataDamaged: Boolean = false, val seenCheck: Boolean = false,
    /** A reminder came more than a day late, because the phone had stopped the app. Stays until the person has seen it. */
    val cameLate: Boolean = false,
    /** What the reminder in the notification list is about. A restart empties that list, so it can be shown again. */
    val listed: List<String> = emptyList(),
) {
    val time: LocalTime get() = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
}

/** SharedPreferences, because receivers need the values at once. */
class Settings(context: Context) {
    private val p: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    /** Marks this installation's own backup files. Random, and never copied to another phone. */
    val installId: String by lazy { p.getString("installId", null) ?: java.util.UUID.randomUUID().toString().take(8).also { p.edit().putString("installId", it).apply() } }
    val flow: StateFlow<Prefs> get() = state
    val now: Prefs get() = state.value

    private fun read(): Prefs {
        val d = Prefs()
        return Prefs(
            p.getBoolean("onboarded", false), p.getString("country", d.country)!!, p.getString("currency", d.currency)!!,
            p.getString("distance", d.distance)!!, p.getString("volume", d.volume)!!,
            p.getString("offsets", null)?.let(::parseOffsets)?.ifEmpty { listOf(0) } ?: d.offsets, p.getInt("minuteOfDay", d.minuteOfDay),
            p.getBoolean("appLock", false), p.getBoolean("simpleScene", false),
            p.getLong("lastBackup", 0), p.getBoolean("changedSinceBackup", false),
            p.getString("autoFolder", null), p.getBoolean("autoError", false),
            p.getLong("lastCheck", 0), p.getLong("nextAlarm", 0), p.getBoolean("photosMissing", false),
            p.getBoolean("dataDamaged", false), p.getBoolean("seenCheck", false),
            p.getBoolean("cameLate", false), p.getString("listed", null)?.split("\n")?.filter { it.isNotEmpty() }.orEmpty(),
        )
    }

    @Synchronized fun update(change: (Prefs) -> Prefs) {
        val n = change(state.value)
        p.edit().putBoolean("onboarded", n.onboarded).putString("country", n.country).putString("currency", n.currency)
            .putString("distance", n.distance).putString("volume", n.volume)
            .putString("offsets", n.offsets.joinToString(",")).putInt("minuteOfDay", n.minuteOfDay)
            .putBoolean("appLock", n.appLock).putBoolean("simpleScene", n.simpleScene)
            .putLong("lastBackup", n.lastBackup).putBoolean("changedSinceBackup", n.changedSinceBackup)
            .putString("autoFolder", n.autoFolder).putBoolean("autoError", n.autoError)
            .putLong("lastCheck", n.lastCheck).putLong("nextAlarm", n.nextAlarm).putBoolean("photosMissing", n.photosMissing)
            .putBoolean("dataDamaged", n.dataDamaged).putBoolean("seenCheck", n.seenCheck)
            .putBoolean("cameLate", n.cameLate).putString("listed", n.listed.joinToString("\n")).apply()
        state.value = n
    }

    /** Only choices that make sense on another phone. */
    fun export(): JSONObject = now.let {
        JSONObject().put("country", it.country).put("currency", it.currency).put("distance", it.distance)
            .put("volume", it.volume).put("offsets", it.offsets.joinToString(",")).put("minuteOfDay", it.minuteOfDay)
    }

    fun import(o: JSONObject) = update { s ->
        s.copy(
            country = o.optString("country").takeIf { it.matches(Regex("[A-Z]{2}")) } ?: s.country,
            currency = o.optString("currency").takeIf { it.matches(Regex("[A-Z]{3}")) } ?: s.currency,
            distance = o.optString("distance").takeIf { it in setOf("km", "mi") } ?: s.distance,
            volume = o.optString("volume").takeIf { it in setOf("l", "gal_us", "gal_uk") } ?: s.volume,
            offsets = if (o.has("offsets")) parseOffsets(o.getString("offsets")).ifEmpty { listOf(0) } else s.offsets,
            minuteOfDay = o.optInt("minuteOfDay", s.minuteOfDay).coerceIn(0, 1439),
        )
    }

    private fun parseOffsets(s: String) = s.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 0..365 }.distinct().sortedDescending()
}
