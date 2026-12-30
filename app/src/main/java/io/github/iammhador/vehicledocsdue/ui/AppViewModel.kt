package io.github.iammhador.vehicledocsdue.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.*
import io.github.iammhador.vehicledocsdue.App
import io.github.iammhador.vehicledocsdue.R
import io.github.iammhador.vehicledocsdue.backup.*
import io.github.iammhador.vehicledocsdue.data.*
import io.github.iammhador.vehicledocsdue.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.LocalDate

/** Places in the app. Kept as text so Android can restore them after it closes the app. */
object Go {
    const val HOME = "home"; const val WALLET = "wallet"; const val FUEL = "fuel"; const val MORE = "more"
    const val CHECK = "check"; const val BACKUP = "backup"; const val RESTORE = "restore"; const val ABOUT = "about"; const val RULES = "rules"
    val TABS = listOf(HOME, WALLET, FUEL, MORE)
    fun paper(id: String) = "paper/$id"
    fun editPaper(id: String) = "edit/$id"
    fun newPaper(owner: String, template: String? = null) = "new/$owner/${template ?: ""}"
    fun renew(id: String) = "renew/$id"
    fun photo(id: String) = "photo/$id"
    fun vehicle(id: String?) = "vehicle/${id ?: ""}"
    fun driver(id: String?) = "driver/${id ?: ""}"
    fun fill(vehicle: String, id: String? = null) = "fill/$vehicle/${id ?: ""}"
    fun service(vehicle: String, id: String?) = "service/$vehicle/${id ?: ""}"
}

/** A short message at the bottom. Each has its own [undo] or none, so a button can never take back something else. */
class Note(val text: Int, val undo: (() -> Unit)? = null)

sealed interface RestoreState {
    data object Idle : RestoreState
    data object Working : RestoreState
    data class Ready(val preview: BackupPreview) : RestoreState
    data class Failed(val message: Int) : RestoreState
    data object Done : RestoreState
}

class AppViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    val app = application as App
    private val dao = app.db.dao()
    val prefs = app.settings.flow

    private val a = combine(dao.vehicles(), dao.drivers(), dao.papers(), dao.history()) { v, d, p, h -> Snapshot(v, d, p, h) }
    private val b = combine(dao.attachments(), dao.services(), dao.serviceLog(), dao.fuel()) { x, s, l, f -> Snapshot(attachments = x, services = s, serviceLog = l, fuel = f) }
    val data: StateFlow<Snapshot> = combine(a, b) { p, q ->
        p.copy(attachments = q.attachments, services = q.services, serviceLog = q.serviceLog, fuel = q.fuel, loaded = true)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Snapshot())

    var today by mutableStateOf(LocalDate.now()); private set
    var locked by mutableStateOf(prefs.value.appLock)
    /** The phone's own PIN screen is open. Kept here, so turning the phone does not open a second one. */
    var asking = false
    private var leftAt = 0L
    var note by mutableStateOf<Note?>(null)
    var message: Int? get() = note?.text; set(v) { note = v?.let { Note(it) } }
    var busy by mutableStateOf(false); private set
    /** The paper as it was before the last renewal, and its new line in the history. */
    var beforeRenewal by mutableStateOf<Pair<Paper, String>?>(null); private set
    var restore by mutableStateOf<RestoreState>(RestoreState.Idle)

    /** After a renewal: the page of this paper opens the photo choice at once. */
    var askPhoto by mutableStateOf<String?>(null)

    /** Passwords being typed, or waiting for the file picker. In memory only: they outlive turning the phone, and are never written down. */
    val secrets = mutableStateMapOf<String, String>()

    // ---- Moving around ----
    val stack = mutableStateListOf<String>().apply { addAll(saved.get<ArrayList<String>>("stack") ?: arrayListOf(Go.HOME)) }
    var vehicleId by mutableStateOf(saved.get<String>("vehicle")); private set
    private fun keep() { saved["stack"] = ArrayList(stack) }
    private fun isForm(place: String) = place.substringBefore('/') in FORMS
    fun open(place: String) {
        if (stack.last() == place) return
        // The same form twice would share its contents, and could save the same paper twice: go back to the first one.
        val at = if (isForm(place)) stack.lastIndexOf(place) else -1
        if (at >= 0 && stack.drop(at + 1).none(::isForm)) while (stack.size > at + 1) stack.removeAt(stack.lastIndex) else stack.add(place)
        keep()
    }
    /** From the bar at the bottom. A form waiting below stays there: Back returns to it. */
    fun pick(place: String) { if (stack.none(::isForm)) tab(place) else if (stack.last() != place) { if (stack.last() in Go.TABS && stack.size > 1) stack.removeAt(stack.lastIndex); if (stack.last() != place) stack.add(place); keep() } }
    /** A page whose subject is gone closes itself, but only if it is still the one on the screen. */
    fun close(place: String?) { if (place == null || stack.last() == place) back() }
    /** After a delete, no page about it may be left below. */
    private fun forget(ids: Collection<String>) { if (stack.removeAll { p -> p.split("/").any { it in ids } }) keep() }
    fun back() {
        if (stack.last() == Go.RESTORE) {
            if (restore is RestoreState.Working) return // leaving now would remove files that are still being used
            restore = RestoreState.Idle; secrets.clear(); viewModelScope.launch(Dispatchers.IO) { app.backups.discard() }
        }
        if (stack.size > 1) { stack.removeAt(stack.lastIndex); keep() }
    }
    /** From a notification or the widget. */
    fun openFrom(place: String?) { if (place != null && prefs.value.onboarded && FROM.matches(place)) {
        if (place == Go.WALLET) showAll = true
        // A form may be half filled in: put the new page on top, so that going back returns to the form.
        if (stack.any(::isForm)) open(place) else { tab(Go.HOME); if (place in Go.TABS) tab(place) else open(place) }
        // So that going back shows the vehicle this is about.
        val (kind, id) = place.split("/") + ""
        viewModelScope.launch {
            val v = if (kind == "service") id else dao.papersNow().firstOrNull { it.id == id }?.ownerId
            if (dao.vehiclesNow().any { it.id == v }) selectVehicle(v)
        }
    } }
    /** After a renewal: someone who works through the list of papers goes straight back to it. */
    fun renewed(id: String) { back(); if (stack.last() == Go.paper(id) && stack.getOrNull(stack.size - 2) == Go.WALLET) back() }
    /** Set when Papers must show everything: an old filter or search must not hide what a reminder is about. */
    var showAll by mutableStateOf(false)
    fun allPapers() { showAll = true; pick(Go.WALLET) }
    fun tab(place: String) { secrets.clear(); stack.clear(); stack.add(Go.HOME); if (place != Go.HOME) stack.add(place); keep() }
    fun selectVehicle(id: String?) { vehicleId = id; saved["vehicle"] = id }

    fun opened() {
        today = LocalDate.now()
        if (prefs.value.appLock && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 30_000) locked = true
        leftAt = 0
        viewModelScope.launch(Dispatchers.Default) {
            app.reminders.check()
            // With no rows at all, something may be wrong with the data: leave the photos alone.
            // After damage, photos newer than the backup have no row any more, but they are not rubbish.
            try { val ids = dao.attachmentIds().toSet(); if (ids.isNotEmpty() && !prefs.value.dataDamaged && !app.getDatabasePath("docs.db.damaged").exists()) app.vault.sweep(ids) } catch (e: Exception) { }
        }
    }
    /** Midnight passed, or the clock or time zone was changed, while the app is open. */
    fun newDay() { today = LocalDate.now() }
    fun wentAway() { leftAt = SystemClock.elapsedRealtime() }

    private var saving = false
    /** For deletes and similar, where a repeat does no harm but a lost tap would. */
    private fun always(then: () -> Unit = {}, work: suspend () -> Unit) { viewModelScope.launch { save(then, work) } }
    private fun change(then: () -> Unit = {}, work: suspend () -> Unit) {
        // A second quick tap must not save the same thing twice.
        if (saving) return
        saving = true
        viewModelScope.launch { save(then, work); delay(350); saving = false }
    }
    private suspend fun save(then: () -> Unit, work: suspend () -> Unit) {
        try {
            withContext(Dispatchers.Default + NonCancellable) { work(); app.reminders.check(); app.backups.changed() }
            then()
        } catch (e: Exception) { if (e is CancellationException) throw e; message = if (full(e)) R.string.error_storage else R.string.error_save }
    }

    // ---- Vehicles and drivers ----
    fun saveVehicle(v: Vehicle, papers: List<Paper> = emptyList(), then: () -> Unit = {}) = change(then) {
        val typed = v.odometer != dao.vehiclesNow().firstOrNull { it.id == v.id }?.odometer
        dao.save((if (typed) v.copy(typedOdometer = v.odometer, typedDate = v.odometerDate) else v).copy(updatedAt = System.currentTimeMillis())); dao.savePapers(papers); app.reminders.markSeen(papers)
        withContext(Dispatchers.Main) { selectVehicle(v.id) }
    }
    fun deleteVehicle(id: String, then: () -> Unit) { val gone = mutableListOf(id); always({ forget(gone); then() }) { gone += dao.paperIdsOf(id); val f = filesOf(id); dao.deleteVehicle(id); f.forEach(app.vault::delete)
        withContext(Dispatchers.Main) { if (vehicleId == id) selectVehicle(null) } } }
    fun saveDriver(d: Driver, then: () -> Unit) = change(then) {
        dao.save(d.copy(updatedAt = System.currentTimeMillis()))
        withTimeoutOrNull(3_000) { data.first { s -> s.drivers.any { it.id == d.id } } } // the driver's page opens next and needs it
    }
    fun deleteDriver(id: String, then: () -> Unit) { val gone = mutableListOf(id); always({ forget(gone); then() }) { gone += dao.paperIdsOf(id); val f = filesOf(id); dao.deleteDriver(id); f.forEach(app.vault::delete) } }
    private suspend fun filesOf(owner: String): List<String> { val p = dao.paperIdsOf(owner).toSet(); return dao.attachmentsNow().filter { it.paperId in p }.map { it.id } }

    // ---- Papers ----
    fun savePaper(p: Paper, then: () -> Unit = {}) = change(then) {
        val old = dao.papersNow().firstOrNull { it.id == p.id }
        dao.save(p.copy(updatedAt = System.currentTimeMillis()))
        if (old?.expiry != p.expiry) app.reminders.markSeen(listOf(p))
        withTimeoutOrNull(3_000) { data.first { s -> s.papers.any { it.id == p.id } } } // its page opens next and needs it
    }
    fun deletePaper(id: String, then: () -> Unit) = always({ forget(listOf(id)); then() }) {
        val f = dao.attachmentsNow().filter { it.paperId == id }.map { it.id }; dao.deletePaper(id); f.forEach(app.vault::delete)
    }
    fun renew(p: Paper, start: LocalDate?, expiry: LocalDate?, cost: Long?, then: () -> Unit) = change(then) {
        val now = System.currentTimeMillis()
        val next = p.copy(start = start, expiry = expiry, cost = cost, finished = expiry == null, renewals = p.renewals + 1, updatedAt = now)
        val line = PaperHistory(paperId = p.id, start = p.start, expiry = p.expiry, cost = p.cost, renewedOn = LocalDate.now())
        dao.renew(line, next)
        app.reminders.markSeen(listOf(next)); beforeRenewal = p to line.id
    }
    fun undoRenewal(then: () -> Unit) { val (p, line) = beforeRenewal ?: return
        change(then) {
            beforeRenewal = null
            // Only what the renewal changed goes back. Notes and the like may have been edited since.
            val now = dao.papersNow().firstOrNull { it.id == p.id }
            if (now != null && now.renewals == p.renewals + 1) dao.undoRenew(line, now.copy(start = p.start, expiry = p.expiry, cost = p.cost, finished = p.finished, renewals = p.renewals, updatedAt = System.currentTimeMillis()))
        } }
    fun addFile(paperId: String, uri: Uri, temp: java.io.File? = null) = viewModelScope.launch {
        busy = true
        try {
            withContext(Dispatchers.IO + NonCancellable) {
                val (mime, bytes) = app.vault.import(uri)
                val a = Attachment(paperId = paperId, mime = mime, label = "")
                app.vault.put(a.id, bytes); dao.save(a); app.backups.changed()
            }
        } catch (e: FileTooLargeException) { message = R.string.error_too_large }
        catch (e: OutOfMemoryError) { message = R.string.error_too_large }
        catch (e: Exception) { if (e is CancellationException) throw e; message = if (full(e)) R.string.error_storage else R.string.error_photo }
        finally { temp?.delete(); busy = false }
    }
    fun deleteFile(id: String) = always { dao.deleteAttachment(id); app.vault.delete(id) }

    // ---- Fuel and servicing ----
    private suspend fun withOdometer(vehicleId: String, metres: Long?, date: LocalDate): Vehicle? {
        val v = dao.vehiclesNow().firstOrNull { it.id == vehicleId } ?: return null
        val now = LocalDate.now()
        val newer = metres != null && (v.odometer == null || (metres > v.odometer && (v.odometerDate == null || date >= minOf(v.odometerDate, now))))
        // A date in the future is a mistake, and it would hold back later readings and reminders.
        return if (newer) v.copy(odometer = metres, odometerDate = minOf(date, now), updatedAt = System.currentTimeMillis()) else null
    }
    fun saveFuel(f: FuelEntry, then: () -> Unit) = change(then) {
        val was = dao.fuelNow().firstOrNull { it.id == f.id }; val v = dao.vehiclesNow().firstOrNull { it.id == f.vehicleId }
        // A corrected reading must not stay on the vehicle, just as when its entry is deleted.
        if (was?.odometer != null && (was.odometer != f.odometer || was.date != f.date) && v?.odometer == was.odometer && (v.odometerDate == null || v.odometerDate <= was.date)) { dao.save(f); readAgain(v) }
        else dao.fill(f, withOdometer(f.vehicleId, f.odometer, f.date))
    }
    fun deleteFuel(id: String) = always {
        val f = dao.fuelNow().firstOrNull { it.id == id }; dao.deleteFuel(id)
        // A mistyped reading must not stay on the vehicle after its entry is gone.
        val v = dao.vehiclesNow().firstOrNull { it.id == f?.vehicleId }
        if (f?.odometer != null && v?.odometer == f.odometer && (v.odometerDate == null || v.odometerDate <= f.date)) readAgain(v)
    }
    private suspend fun readAgain(v: Vehicle) {
        val jobs = dao.servicesNow().filter { it.vehicleId == v.id }
        val top = OdometerMath.best(v.typedOdometer?.let { it to v.typedDate }, dao.fuelNow().filter { it.vehicleId == v.id }.mapNotNull { f -> f.odometer?.let { it to f.date } } + jobs.mapNotNull { s -> s.lastOdometer?.let { it to s.lastDate } })
        dao.save(v.copy(odometer = top?.first, odometerDate = top?.second?.let { minOf(it, LocalDate.now()) }, updatedAt = System.currentTimeMillis()))
    }
    fun saveService(s: ServiceJob, then: () -> Unit) = change(then) { quietly(s.id) {
        val was = dao.servicesNow().firstOrNull { it.id == s.id }?.lastOdometer
        dao.save(s.copy(updatedAt = System.currentTimeMillis()))
        // The reading typed here is news about the vehicle too. If it corrects a wrong one, that one must go.
        if (s.lastOdometer != was) {
            val v = dao.vehiclesNow().firstOrNull { it.id == s.vehicleId }
            if (v != null && was != null && v.odometer == was && (s.lastOdometer ?: 0L) < was) readAgain(v) else withOdometer(s.vehicleId, s.lastOdometer, s.lastDate)?.let { dao.save(it) }
        }
    } }
    /** The person typed these dates just now, so a reminder about them a second later would only be noise. */
    private suspend fun quietly(service: String, work: suspend () -> Unit) { val before = app.reminders.keysOf(service); work(); app.reminders.markServiceSeen(service, before) }
    fun deleteService(id: String, then: () -> Unit) = always({ forget(listOf(id)); then() }) {
        val s = dao.servicesNow().firstOrNull { it.id == id }; val far = s?.lastOdometer
        val done = far != null && dao.doneAt(id, far) > 0 // noted with "Service done", so it was really read
        dao.deleteService(id)
        val v = dao.vehiclesNow().firstOrNull { it.id == s?.vehicleId }
        if (far != null && !done && v?.odometer == far) readAgain(v)
    }
    fun serviceDone(s: ServiceJob, date: LocalDate, metres: Long?, cost: Long?, then: () -> Unit) = always(then) {
        val now = System.currentTimeMillis()
        val was = dao.vehiclesNow().firstOrNull { it.id == s.vehicleId }
        val far = metres ?: was?.odometer // left empty: count on from the last known reading
        val line = ServiceLog(serviceId = s.id, date = date, odometer = metres, cost = cost); val v = withOdometer(s.vehicleId, metres, date)
        val next = s.copy(lastDate = date, lastOdometer = far ?: s.lastOdometer, updatedAt = now)
        quietly(s.id) { dao.serviceDone(line, next, v) }
        withContext(Dispatchers.Main) { note = Note(R.string.service_done) { always {
            val t = System.currentTimeMillis(); val job = dao.servicesNow().firstOrNull { it.id == s.id }; val car = dao.vehiclesNow().firstOrNull { it.id == s.vehicleId }
            // Deleted or corrected since: then there is nothing to take back. Other changes to the service stay.
            if (job != null && car != null && job.lastDate == next.lastDate && job.lastOdometer == next.lastOdometer)
                dao.undoService(line.id, job.copy(lastDate = s.lastDate, lastOdometer = s.lastOdometer, updatedAt = t), if (v != null && car.updatedAt == v.updatedAt) was?.copy(updatedAt = t) else null)
        } } }
    }

    // ---- Settings ----
    fun settings(change: (Prefs) -> Prefs) { app.settings.update(change); viewModelScope.launch(Dispatchers.Default) { app.reminders.check() } }

    // ---- Backup ----
    private fun backupWork(work: () -> Int?) = viewModelScope.launch {
        busy = true
        try { withContext(Dispatchers.IO + NonCancellable) { work() }?.let { message = it } }
        catch (e: Exception) { if (e is CancellationException) throw e; message = backupError(e) }
        catch (e: OutOfMemoryError) { message = R.string.error_backup }
        finally { busy = false }
    }
    private fun backupError(e: Exception) = if (e is io.github.iammhador.vehicledocsdue.backup.DamagedDataException) R.string.data_damaged_detail else if (full(e)) R.string.error_storage else R.string.error_backup
    private fun full(e: Exception) = generateSequence<Throwable>(e) { it.cause }.take(5).any { it is android.database.sqlite.SQLiteFullException || it.message?.contains("ENOSPC") == true }
    /** Android closed the app while the file picker was open, so the password is gone. */
    fun backupLost(uri: Uri) = backupWork { app.backups.removeEmpty(uri); R.string.error_backup }
    fun saveBackup(uri: Uri, pw: String) = backupWork { result(app.backups.saveTo(uri, pw.toCharArray())) }
    private fun result(missing: Int) = if (missing > 0) R.string.backup_missing else R.string.backup_saved
    fun shareBackup(pw: String, start: (Intent) -> Unit) = viewModelScope.launch {
        busy = true
        try { val (i, missing) = withContext(Dispatchers.IO) { app.backups.shareIntent(pw.toCharArray()) }; if (missing > 0) message = R.string.backup_missing; start(i) }
        catch (e: Exception) { if (e is CancellationException) throw e; message = backupError(e) }
        catch (e: OutOfMemoryError) { message = R.string.error_backup } finally { busy = false }
    }
    fun setAuto(folder: Uri?, pw: String?) = backupWork { app.backups.setAuto(folder, pw?.toCharArray())?.let(::result) ?: if (folder != null && prefs.value.dataDamaged) R.string.data_damaged else null }
    fun export(uri: Uri) = backupWork { if (app.backups.exportPlain(uri) > 0) R.string.export_missing else R.string.export_done }
    fun openBackup(uri: Uri, pw: String) = viewModelScope.launch {
        restore = RestoreState.Working
        restore = try { RestoreState.Ready(withContext(Dispatchers.IO) { app.backups.open(uri, pw.toCharArray()) }) }
        catch (e: WrongPasswordException) { RestoreState.Failed(R.string.error_password) }
        catch (e: DamagedBackupException) { RestoreState.Failed(R.string.error_damaged) }
        catch (e: NewerBackupException) { RestoreState.Failed(R.string.error_newer) }
        catch (e: Exception) { if (e is CancellationException) throw e; RestoreState.Failed(if (full(e)) R.string.error_storage else R.string.error_open) }
        catch (e: OutOfMemoryError) { RestoreState.Failed(R.string.error_open) }
    }
    fun applyBackup(replace: Boolean) = viewModelScope.launch {
        restore = RestoreState.Working
        restore = try {
            withContext(Dispatchers.IO + NonCancellable) { app.backups.apply(replace); app.reminders.check() }
            // A form still waiting below holds what was there before, and could be saved over the restored paper.
            if (replace) { if (stack.last() == Go.RESTORE) { stack.clear(); stack.add(Go.HOME); stack.add(Go.RESTORE) } else stack.removeAll { isForm(it) && it != Go.RESTORE }; keep() }
            selectVehicle(null); secrets.clear(); RestoreState.Done
        } catch (e: Exception) { if (e is CancellationException) throw e; RestoreState.Failed(if (full(e)) R.string.error_storage else R.string.error_open) }
        catch (e: OutOfMemoryError) { RestoreState.Failed(R.string.error_open) }
    }

    private companion object { val FORMS = setOf("edit", "new", "renew", "vehicle", "driver", "fill", "service", Go.BACKUP, Go.RESTORE)
        val FROM = "[0-9a-fA-F-]{36}".let { Regex("home|wallet|paper/$it|service/$it/$it") } }
}
