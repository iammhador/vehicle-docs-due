package io.github.iammhador.vehicledocsdue.reminders

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import io.github.iammhador.vehicledocsdue.App
import io.github.iammhador.vehicledocsdue.MainActivity
import io.github.iammhador.vehicledocsdue.R
import io.github.iammhador.vehicledocsdue.data.*
import io.github.iammhador.vehicledocsdue.domain.*
import io.github.iammhador.vehicledocsdue.widget.NextPaperWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

data class ReminderLine(val text: String, val due: LocalDate)

/** One alarm for the next reminder, a daily safety check, and a check each time the app opens. */
class Reminders(private val app: App) {
    private val lock = Mutex()
    @Volatile private var tappedAt = -60_000L
    /** Android takes a tapped notification away a moment later. Until then the check must not put it back. */
    fun tapped() { tappedAt = SystemClock.elapsedRealtime(); gone() }
    /** Tapped or swiped away: the person has seen it. */
    fun gone() { if (app.settings.now.listed.isNotEmpty()) app.settings.update { it.copy(listed = emptyList()) } }

    private class Entry(val item: Remindable, val name: String, val owner: String, val place: String, val late: Boolean = false)

    private suspend fun entries(lang: String): List<Entry> {
        val dao = app.db.dao()
        val vehicles = dao.vehiclesNow().associateBy { it.id }
        val drivers = dao.driversNow().associateBy { it.id }
        val papers = dao.papersNow().filter { it.remind && !it.finished && it.expiry != null }.map { p ->
            val v = vehicles[p.ownerId]; val d = drivers[p.ownerId]
            Entry(paperItem(p), p.title(app.countries[v?.country ?: d?.country], lang), v?.nickname ?: d?.name.orEmpty(), "paper/${p.id}")
        }
        val today = LocalDate.now(); val log = dao.logNow().associate { it.key to it.slot }; val first = mutableListOf<ReminderLog>(); val over = mutableListOf<String>()
        val jobs = dao.servicesNow().flatMap { s ->
            val v = vehicles[s.vehicleId] ?: return@flatMap emptyList(); val due = s.dueState(v, today)
            val far = due.metresLeft != null && due.metresLeft <= 0 && (due.date == null || due.date > today)
            // Not late after all, as after a corrected reading: when it really is late, it counts from that day.
            if (!far) "distance:${s.id}:${s.lastOdometer}".let { if (SINCE + it in log) over += listOf(it, SINCE + it) }
            listOfNotNull( // one line per service, also when both limits count
                due.date?.takeIf { !far }?.let { Remindable("service:${s.id}:${it.toEpochDay()}", it) },
                // Distance has no calendar date, so the day it was first noted is used. It is kept, or every new reading would ring again.
                if (far) "distance:${s.id}:${s.lastOdometer}".let { key ->
                    Remindable(key, log[SINCE + key]?.takeIf { it <= today } ?: (v.odometerDate?.let { minOf(it, today) } ?: today).also { first += ReminderLog(SINCE + key, it, System.currentTimeMillis()) })
                } else null,
            ).map { Entry(it, s.name, v.nickname, "service/${s.vehicleId}/${s.id}", due.overdue) }
        }
        if (first.isNotEmpty()) try { dao.saveLog(first) } catch (e: android.database.sqlite.SQLiteException) { } // a full phone: next time
        if (over.isNotEmpty()) try { dao.forgetLog(over) } catch (e: android.database.sqlite.SQLiteException) { }
        return papers + jobs
    }

    /** After a date was typed in, the person already knows it: do not announce the slot that is already over. */
    suspend fun markSeen(papers: List<Paper>) = safely {
        val s = app.settings.now; val off = s.offsets
        val today = ReminderPlanner.countedDay(ZonedDateTime.now(), s.time)
        val logs = papers.filter { it.expiry != null }.mapNotNull { p ->
            ReminderPlanner.currentSlot(p.expiry!!, off, today)?.let { ReminderLog(paperItem(p).key, it, System.currentTimeMillis()) }
        }
        app.db.dao().saveLog(logs)
    }

    /** What could be announced about one service job right now. */
    suspend fun keysOf(service: String): Set<String> = try { serviceItems(service).map { it.key }.toSet() } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; emptySet() }
    private suspend fun serviceItems(id: String) = entries("en").map { it.item }.filter { it.key.startsWith("service:$id:") || it.key.startsWith("distance:$id:") }
    suspend fun markServiceSeen(id: String, before: Set<String>) = safely {
        val s = app.settings.now; val today = ReminderPlanner.countedDay(ZonedDateTime.now(), s.time)
        app.db.dao().saveLog(serviceItems(id).filter { it.key !in before }.mapNotNull { i -> ReminderPlanner.currentSlot(i.due, s.offsets, today)?.let { ReminderLog(i.key, it, System.currentTimeMillis()) } })
    }

    /** Shown, but the phone was too full to write it down. Kept in memory, so it does not ring again every few hours. */
    private var unwritten = mapOf<String, LocalDate>()
    private suspend fun writeDown(shown: Map<String, LocalDate>) {
        unwritten = unwritten + shown
        if (unwritten.isEmpty()) return
        app.db.dao().saveLog(unwritten.map { (key, slot) -> ReminderLog(key, slot, System.currentTimeMillis()) })
        unwritten = emptyMap() // only reached when it was really saved
    }

    /** Recalculate everything, announce what is due, set the next alarm. Safe to call at any time: it never throws. */
    suspend fun check(restarted: Boolean = false, clockMoved: Boolean = false) = lock.withLock { app.vault.sweepShared(); safely { checkNow(restarted, clockMoved) } }

    /** A full phone must not crash the app or make a finished save look failed. Try again in some hours. */
    private suspend fun safely(work: suspend () -> Unit) = try { work() } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        android.util.Log.w("Reminders", "check failed: " + e.javaClass.simpleName)
        val now = System.currentTimeMillis(); val planned = app.settings.now.nextAlarm.takeIf { it > now } ?: Long.MAX_VALUE
        app.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, minOf(now + 4 * 3_600_000L, planned), alarmIntent(app, REMIND, 1))
    }

    private suspend fun checkNow(restarted: Boolean, clockMoved: Boolean) {
        val context = ContextCompat.getContextForLanguage(app)
        val s = app.settings.now
        val now = ZonedDateTime.now()
        val all = entries(context.resources.configuration.locales[0].language)
        val items = all.map { it.item }
        val today = now.toLocalDate()
        // Noted while the phone's clock was wrong. On a full phone the delete may fail, so they are also left out below.
        try { app.db.dao().forgetFuture(today) } catch (e: android.database.sqlite.SQLiteException) { }
        val saved = app.db.dao().logNow().associate { it.key to it.slot }.filterValues { it <= today }
        fun Map<String, LocalDate>.news() = filter { (key, slot) -> slot <= today && saved[key].let { it == null || it < slot } }
        // A notification still in the list also knows what it told, even if the phone was full and Android closed the app since.
        val active = app.getSystemService(NotificationManager::class.java).activeNotifications
        val onScreen = active.firstOrNull { it.id == ID_DUE }?.notification?.extras
        val told = onScreen?.getStringArray(SLOTS).orEmpty().mapNotNull { t -> t.substringBefore(' ').toLongOrNull()?.let { t.substringAfter(' ') to LocalDate.ofEpochDay(it) } }.toMap()
        unwritten = (told + unwritten).news()
        val log = saved + unwritten
        val due = ReminderPlanner.dueNow(items, s.offsets, log, now, s.time)
        // The alarm comes first, so it is set even if showing or noting something fails.
        val next = ReminderPlanner.nextFire(items, s.offsets, now, s.time, log)?.toEpochMilli() ?: 0L
        val clock = System.currentTimeMillis(); val late = !clockMoved && ReminderPlanner.cameLate(s.nextAlarm, clock - SystemClock.elapsedRealtime(), clock, s.lastCheck, restarted)
        val alarms = app.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(app, REMIND, 1)
        if (next == 0L) alarms.cancel(pi) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
        app.settings.update { it.copy(lastCheck = System.currentTimeMillis(), nextAlarm = next, cameLate = it.cameLate || late) }
        // When notifications are off, nothing is marked as shown, so it is caught up once they are on.
        val fresh = due.map { it.item.key }.toSet()
        val shown = mutableMapOf<String, LocalDate>()
        val slots = log + due.associate { it.item.key to it.slot }
        fun tell(list: List<Entry>, quiet: Boolean) = show(context, list.map { ReminderLine(line(context, it, today), it.item.due) }, list.singleOrNull()?.place ?: "wallet", list.map { it.item.key }, slots, quiet, restarted && due.isEmpty() && onScreen == null) // Android 15 also says "restarted" after a force stop: a loud one must stay loud
        // What a notification still in the list is about. A renewed paper has a new key, so it drops out.
        val listed = if (SystemClock.elapsedRealtime() - tappedAt < 5_000) null else onScreen?.getStringArray(KEYS)?.toSet() ?: s.listed.toSet().takeIf { restarted && it.isNotEmpty() && canNotify(app) }
        if (due.isNotEmpty() && canNotify(app)) {
            val keys = fresh + listed.orEmpty()
            // One notification replaces the last one, so it always lists everything that needs attention.
            val list = all.filter { it.item.key in keys || daysLeft(it.item.due, today) <= SOON_DAYS }
            tell(list.sortedWith(compareBy({ it.item.key !in fresh }, { it.item.due })), false) // the new ones first: only a few lines fit
            due.forEach { shown[it.item.key] = it.slot }
        } else if (listed != null) {
            // Nothing new, but the days changed or something was done: no sound, only the right words, in the same order.
            val left = listed.mapNotNull { key -> all.firstOrNull { it.item.key == key } }
            if (left.isEmpty()) { NotificationManagerCompat.from(app).cancel(ID_DUE); gone() } else tell(left, true)
        }
        // The background check may be the first to meet damaged data. Someone who seldom opens the app must hear of it.
        if (!app.settings.now.dataDamaged) NotificationManagerCompat.from(app).cancel(ID_DAMAGED)
        else if (DAMAGED !in log && active.none { it.id == ID_DAMAGED } && canNotify(app)) {
            val more = context.getString(R.string.data_damaged_detail)
            post(context, ID_DAMAGED, context.getString(R.string.data_damaged), more, NotificationCompat.BigTextStyle().bigText(more), "home")
            shown[DAMAGED] = today
        }
        // Last, because it fails on a full phone, and nothing above may be lost for that.
        try { writeDown(shown) } finally { NextPaperWidget.refresh(app) }
    }

    private fun line(c: Context, e: Entry, today: LocalDate): String {
        val name = if (e.owner.isBlank()) e.name else c.getString(R.string.notify_name_owner, e.name, e.owner)
        if (e.late) return c.getString(R.string.notify_line, name, c.getString(R.string.service_overdue))
        return c.getString(R.string.notify_line, name, daysText(c, daysLeft(e.item.due, today)))
    }

    private fun show(c: Context, lines: List<ReminderLine>, place: String, keys: List<String>, slots: Map<String, LocalDate>, quiet: Boolean, silent: Boolean) {
        val first = lines.first().text
        val title = if (lines.size == 1) first else c.resources.getQuantityString(R.plurals.notify_many, lines.size, lines.size)
        val text = if (lines.size == 1) c.getString(R.string.notify_open) else first
        val style = NotificationCompat.InboxStyle()
        lines.take(6).forEach { style.addLine(it.text) }
        if (lines.size > 6) style.setSummaryText(c.getString(R.string.notify_more, lines.size - 6))
        post(c, ID_DUE, title, text, if (lines.size > 1) style else null, place, keys, slots, quiet, silent)
        if (app.settings.now.listed != keys) app.settings.update { it.copy(listed = keys) }
    }

    fun sendTest() {
        app.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 60_000, alarmIntent(app, TEST, 2))
    }

    fun showTest() {
        val c = ContextCompat.getContextForLanguage(app)
        post(c, ID_TEST, c.getString(R.string.notify_test_title), c.getString(R.string.notify_test_text), null)
    }

    private fun post(c: Context, id: Int, title: String, text: String, style: NotificationCompat.Style?, place: String? = null, keys: List<String> = emptyList(), slots: Map<String, LocalDate> = emptyMap(), quiet: Boolean = false, silent: Boolean = false) {
        if (!canNotify(app)) return
        channel(c)
        val open = PendingIntent.getActivity(app, id + 20, Intent(app, MainActivity::class.java).putExtra(PLACE, place).apply { if (id == ID_DUE) putExtra(TAPPED, true) }.addFlags(OPEN),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val hidden = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(c.getString(R.string.app_name)).setContentText(if (id == ID_DUE) c.getString(R.string.notify_private) else title).build()
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notify).setColor(0xFFE8500F.toInt())
            .setContentTitle(title).setContentText(text).setStyle(style).setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(quiet).setSilent(silent)
            .setDeleteIntent(if (id == ID_DUE) alarmIntent(app, GONE, 5) else null)
            .addExtras(Bundle().apply { putStringArray(KEYS, keys.toTypedArray()); putStringArray(SLOTS, keys.mapNotNull { k -> slots[k]?.let { "${it.toEpochDay()} $k" } }.toTypedArray()) })
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(hidden).build()
        try { NotificationManagerCompat.from(app).notify(id, n) } catch (e: SecurityException) { /* permission was taken away just now */ }
    }

    companion object {
        const val CHANNEL = "due"
        const val REMIND = "io.github.iammhador.vehicledocsdue.REMIND"
        const val TEST = "io.github.iammhador.vehicledocsdue.TEST"
        const val GONE = "io.github.iammhador.vehicledocsdue.GONE"
        private const val WIDGET = "io.github.iammhador.vehicledocsdue.WIDGET"
        const val PLACE = "place"
        const val TAPPED = "tapped"
        private const val KEYS = "keys"
        private const val SLOTS = "slots"
        private const val ID_DUE = 1
        private const val ID_TEST = 2
        private const val ID_DAMAGED = 3
        private const val DAMAGED = "damaged"
        private const val SINCE = "since:"
        /** Always the one app that is already open, also when the camera or the file picker is on top of it. */
        const val OPEN = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP

        /** Android 9 and newer: the person or the phone set battery use to "Restricted". Then alarms wait until the app is opened. */
        fun isHeldBack(c: Context) = Build.VERSION.SDK_INT >= 28 && c.getSystemService(ActivityManager::class.java).isBackgroundRestricted

        fun paperItem(p: Paper) = Remindable("paper:${p.id}:${p.expiry!!.toEpochDay()}", p.expiry)

        fun daysText(c: Context, d: Int): String = when {
            d == 0 -> c.getString(R.string.due_today)
            d > 0 -> c.resources.getQuantityString(R.plurals.due_in_days, d, d)
            else -> c.resources.getQuantityString(R.plurals.expired_days_ago, -d, -d)
        }

        fun channel(c: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val ch = NotificationChannel(CHANNEL, c.getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH)
            ch.description = c.getString(R.string.channel_text)
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }

        fun canNotify(c: Context): Boolean {
            val m = NotificationManagerCompat.from(c)
            if (!m.areNotificationsEnabled()) return false
            return Build.VERSION.SDK_INT < 26 || m.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        }

        /** Reminders were set to "Silent": they come, but nobody hears them. */
        fun isSilent(c: Context) = Build.VERSION.SDK_INT >= 26 && NotificationManagerCompat.from(c).getNotificationChannel(CHANNEL)?.importance.let { it != null && it != NotificationManager.IMPORTANCE_NONE && it < NotificationManager.IMPORTANCE_DEFAULT }

        private fun alarmIntent(c: Context, action: String, code: Int) = PendingIntent.getBroadcast(
            c, code, Intent(c, ReminderReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        /** The widget counts days, so it needs a new number after midnight. It does not wake the phone. */
        fun refreshWidgetAtMidnight(c: Context) {
            val at = LocalDate.now().plusDays(1).atTime(0, 1).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            c.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, at, alarmIntent(c, WIDGET, 4))
        }

        suspend fun handle(app: App, action: String?) = when (action) {
            TEST -> app.reminders.showTest()
            WIDGET -> NextPaperWidget.refresh(app)
            GONE -> app.reminders.gone()
            else -> app.reminders.check(restarted = action == Intent.ACTION_BOOT_COMPLETED, clockMoved = action == Intent.ACTION_TIME_CHANGED)
        }

        fun startDailyCheck(c: Context) = WorkManager.getInstance(c).enqueueUniquePeriodicWork(
            "daily-check", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<DailyCheck>(1, TimeUnit.DAYS).build())
    }
}

/** Our own alarms, plus restart, app update, clock change and time zone change. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        val done = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                Reminders.handle(app, intent.action)
            } finally { done.finish() }
        }
    }
}

class DailyCheck(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result { val app = applicationContext as App; app.reminders.check(); app.backups.sweepRestore(); return Result.success() }
}
