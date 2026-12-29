package io.github.iammhador.vehicledocsdue.backup

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import androidx.work.*
import io.github.iammhador.vehicledocsdue.App
import io.github.iammhador.vehicledocsdue.data.AppDatabase
import io.github.iammhador.vehicledocsdue.data.Vault
import io.github.iammhador.vehicledocsdue.data.Vault.Companion.readLimited
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** [missing] counts photos that could not be read on this phone. */
class MadeBackup(val file: File, val missing: Int)

data class BackupPreview(val made: Long, val vehicles: Int, val drivers: Int, val papers: Int, val photos: Int, val fuel: Int, val missing: Int)

/** The saved data was damaged, so a backup made now would be almost empty but look like a good one. */
class DamagedDataException : Exception()

class Backups(private val app: App) {
    private val work = File(app.cacheDir, "backup")
    // Not in the cache: Android may empty that at any moment.
    private val restoreDir = File(app.noBackupFilesDir, "restore")
    private var unpacked = 0

    fun fileName(): String = "vehicle-docs-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", java.util.Locale.ROOT)) + ".vddbackup"

    /** Written on the phone and read back in full before it goes anywhere, so a bad file is never handed over. */
    @Synchronized fun make(password: CharArray): MadeBackup {
        val old = System.currentTimeMillis() - 24 * 3_600_000L
        work.apply { mkdirs() }.listFiles()?.filter { it.isFile && it.lastModified() < old }?.forEach { it.delete() }
        // Its own name, so an automatic and a manual backup never share a file.
        val out = File.createTempFile("new", ".vddbackup", work)
        var missing = 0; var written = 0; var expected = 0
        try {
            val locked = BackupCrypto.encrypting(out.outputStream().buffered(), password)
            ZipOutputStream(locked).use { z ->
                val json = dump(); expected = json.getJSONObject("tables").getJSONArray("papers").length()
                z.putNextEntry(ZipEntry(DATA)); z.write(json.toString().toByteArray()); z.closeEntry()
                val rows = json.getJSONObject("tables").getJSONArray("attachments")
                for (i in 0 until rows.length()) {
                    val id = rows.getJSONObject(i).getString("id")
                    val bytes = app.vault.get(id)
                    if (bytes == null) { missing++; continue }
                    z.putNextEntry(ZipEntry("files/$id")); z.write(bytes); z.closeEntry(); written++
                }
            }
            BackupCrypto.checking(out.inputStream().buffered(), locked).use { s ->
                var papers = -1; var photos = 0
                ZipInputStream(s).let { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        if (e.name == DATA) papers = JSONObject(z.readBytes().decodeToString()).getJSONObject("tables").getJSONArray("papers").length()
                        else { z.copyTo(Sink); photos++ }
                    }
                }
                s.copyTo(Sink)
                if (papers != expected || photos != written) throw IOException("backup check failed")
            }
            return MadeBackup(out, missing)
        } catch (e: Throwable) { out.delete(); throw e }
    }

    /** Looks after making it, because reading the data may be what finds the damage. */
    private fun makeGood(password: CharArray) = make(password).also { if (app.settings.now.dataDamaged) { it.file.delete(); throw DamagedDataException() } }

    /** Returns how many photos could not be read. */
    fun saveTo(uri: Uri, password: CharArray): Int {
        val made = try { makeGood(password) } catch (e: Throwable) { removeEmpty(uri); throw e }
        val f = made.file; var opened = false
        try {
            try {
                app.contentResolver.openOutputStream(uri, "wt")!!.also { opened = true }.use { o -> f.inputStream().use { if (it.copyTo(o) != f.length()) throw IOException("short copy") } }
            } catch (e: Throwable) {
                // Do not leave a half-written file that looks like a good backup.
                // If it was never opened, it may be an older, good backup: leave it.
                if (opened) remove(uri) else removeEmpty(uri)
                throw e
            }
            saved(made.missing); return made.missing
        } finally { f.delete() }
    }

    fun shareIntent(password: CharArray): Pair<Intent, Int> {
        val made = makeGood(password); val f = made.file
        val dir = File(app.cacheDir, "shared").apply { mkdirs() }
        val named = File(dir, fileName())
        if (!f.renameTo(named)) { f.copyTo(named, true); f.delete() }
        val uri = FileProvider.getUriForFile(app, app.packageName + ".files", named)
        return Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri(null, uri) } to made.missing
    }

    /** A copy saved by hand does not repair the automatic one, so its warning stays. */
    private fun saved(missing: Int, auto: Boolean = false) = app.settings.update { it.copy(photosMissing = missing > 0, lastBackup = System.currentTimeMillis(), changedSinceBackup = false, autoError = it.autoError && !auto) }

    /** Reads and checks the whole file. Nothing on the phone changes yet. */
    @Synchronized fun open(uri: Uri, password: CharArray): BackupPreview {
        restoreDir.deleteRecursively(); File(restoreDir, "files").mkdirs()
        try {
            var data: JSONObject? = null
            val raw = app.contentResolver.openInputStream(uri) ?: throw IOException("cannot open")
            raw.buffered().use { r ->
                BackupCrypto.decrypting(r, password).let { s ->
                    val z = ZipInputStream(s)
                    while (true) {
                        val e = z.nextEntry ?: break
                        val id = e.name.removePrefix("files/")
                        when {
                            e.name == DATA -> data = JSONObject(z.readLimited(200 * 1024 * 1024).decodeToString())
                            // Only plain ids are accepted, so a file name can never point outside the folder.
                            e.name.startsWith("files/") && Vault.ID.matches(id) ->
                                File(restoreDir, "files/$id").writeBytes(app.vault.seal(z.readLimited(Vault.MAX_BYTES)))
                        }
                    }
                    s.copyTo(Sink) // reach the end, so a cut file is noticed
                }
            }
            val d = data ?: throw DamagedBackupException("no data")
            if (d.getInt("format") > FORMAT) throw NewerBackupException()
            File(restoreDir, DATA).writeBytes(app.vault.seal(d.toString().toByteArray()))
            val t = d.getJSONObject("tables")
            fun n(k: String) = t.optJSONArray(k)?.length() ?: 0
            unpacked = File(restoreDir, "files").list()?.size ?: 0
            return BackupPreview(d.optLong("made"), n("vehicles"), n("drivers"), n("papers"), unpacked, n("fuel"), (n("attachments") - unpacked).coerceAtLeast(0))
        } catch (e: Exception) {
            restoreDir.deleteRecursively()
            throw when (e) { is org.json.JSONException, is java.util.zip.ZipException -> DamagedBackupException("content"); else -> e }
        }
    }

    /** Puts an opened backup in place, in one database step: everything or nothing. */
    @Synchronized fun apply(replace: Boolean) {
        val d = JSONObject(app.vault.unseal(File(restoreDir, DATA).readBytes()).decodeToString())
        val tables = d.getJSONObject("tables")
        val before = app.db.dao().attachmentIds().toSet()
        if ((File(restoreDir, "files").list()?.size ?: 0) != unpacked) throw IOException("files are gone")
        // Photos first: an unused photo does no harm, a missing one does.
        File(restoreDir, "files").listFiles()?.forEach { f ->
            // After a lost key the old file is still there, but nobody can open it.
            if (replace || app.vault.get(f.name) == null) app.vault.putSealed(f.name, f)
        }
        app.db.runInTransaction {
            val db = app.db.openHelper.writableDatabase
            if (replace) (AppDatabase.BACKUP_TABLES.reversed() + "reminder_log").forEach { db.execSQL("DELETE FROM `$it`") }
            for (table in AppDatabase.BACKUP_TABLES) {
                val rows = tables.optJSONArray(table) ?: continue
                val columns = db.query("PRAGMA table_info(`$table`)").use { c -> buildSet { while (c.moveToNext()) add(c.getString(1)) } }
                for (i in 0 until rows.length()) {
                    val o = rows.getJSONObject(i)
                    if (!replace) {
                        val mine = db.query("SELECT updatedAt FROM `$table` WHERE id = ?", arrayOf(o.getString("id"))).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
                        if (mine != null && mine >= o.getLong("updatedAt")) continue // the newer one wins
                    }
                    val v = ContentValues()
                    for (k in o.keys()) if (k in columns) when (val x = o.get(k)) {
                        JSONObject.NULL -> v.putNull(k)
                        is Int -> v.put(k, x); is Long -> v.put(k, x); is Double -> v.put(k, x); else -> v.put(k, x.toString())
                    }
                    // A backup from before this was kept apart, see TypedReadings.
                    if (table == "vehicles" && !o.has("typedOdometer") && !filled(tables, o)) for ((to, from) in listOf("typedOdometer" to "odometer", "typedDate" to "odometerDate")) if (!o.isNull(from)) v.put(to, o.getLong(from))
                    if (db.insert(table, SQLiteDatabase.CONFLICT_REPLACE, v) == -1L) throw IOException("row refused")
                }
            }
        }
        app.db.invalidationTracker.refreshVersionsAsync()
        val now = app.db.dao().attachmentIds().toSet()
        (before - now).forEach(app.vault::delete)
        if (replace) d.optJSONObject("settings")?.let(app.settings::import)
        app.settings.update { it.copy(onboarded = true, changedSinceBackup = !replace, dataDamaged = false) }
        if (!replace) changed()
        discard()
    }

    /** Whether the reading of this vehicle came from one of its fill-ups. */
    private fun filled(tables: JSONObject, vehicle: JSONObject): Boolean {
        val fuel = tables.optJSONArray("fuel") ?: return false
        return (0 until fuel.length()).map(fuel::getJSONObject).any { it.optString("vehicleId") == vehicle.getString("id") && !it.isNull("odometer") && it.optLong("odometer") == vehicle.optLong("odometer", -1) }
    }

    @Synchronized fun discard() { restoreDir.deleteRecursively() }
    /** A backup that was opened but never restored takes as much room as all its photos. */
    @Synchronized fun sweepRestore() { if (restoreDir.exists() && restoreDir.lastModified() < System.currentTimeMillis() - 24 * 3_600_000L) discard() }

    private fun dump(): JSONObject {
        val tables = JSONObject()
        app.db.runInTransaction {
            val db = app.db.openHelper.writableDatabase
            for (t in AppDatabase.BACKUP_TABLES) db.query("SELECT * FROM `$t`").use { c ->
                val rows = JSONArray()
                while (c.moveToNext()) {
                    val o = JSONObject()
                    for (i in 0 until c.columnCount) o.put(c.getColumnName(i), when (c.getType(i)) {
                        Cursor.FIELD_TYPE_NULL -> JSONObject.NULL; Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                        Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i); else -> c.getString(i) })
                    rows.put(o)
                }
                tables.put(t, rows)
            }
        }
        return JSONObject().put("format", FORMAT).put("made", System.currentTimeMillis()).put("tables", tables).put("settings", app.settings.export())
    }

    /** Open files for people who want to leave the app: one CSV per table, plus the photos. Not encrypted. */
    fun exportPlain(uri: Uri): Int {
        var opened = false
        // Half an export looks like a whole one, and it is not encrypted.
        return try { writePlain(uri) { opened = true } } catch (e: Throwable) { if (opened) remove(uri) else removeEmpty(uri); throw e }
    }

    private fun remove(uri: Uri) { try { DocumentsContract.deleteDocument(app.contentResolver, uri) } catch (e: Exception) { } }
    /** The file picker makes an empty file first. Anything with contents was there before and stays. */
    fun removeEmpty(uri: Uri) {
        val size = try { app.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null } } catch (e: Exception) { null }
        if (size == 0L) remove(uri)
    }

    private fun writePlain(uri: Uri, opened: () -> Unit): Int {
        var missing = 0
        val d = dump().getJSONObject("tables")
        val metres = setOf("odometer", "typedOdometer", "lastOdometer", "everyMetres")
        val dates = setOf("registered", "odometerDate", "typedDate", "start", "expiry", "renewedOn", "lastDate", "date")
        ZipOutputStream(app.contentResolver.openOutputStream(uri, "wt")!!.also { opened() }.buffered()).use { z ->
            for (t in AppDatabase.BACKUP_TABLES) {
                val rows = d.getJSONArray(t)
                val columns = app.db.query("PRAGMA table_info(`$t`)", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }
                z.putNextEntry(ZipEntry("$t.csv"))
                val s = StringBuilder("\uFEFF").append(columns.joinToString(",") { when (it) { in metres -> it + "_km"; "milli" -> "amount"; else -> it } }).append("\r\n")
                for (i in 0 until rows.length()) {
                    val o = rows.getJSONObject(i)
                    s.append(columns.joinToString(",") { k ->
                        val x = o.get(k)
                        csv(if (x == JSONObject.NULL) "" else if (k == "cost") java.math.BigDecimal.valueOf((x as Number).toLong(), 2).toPlainString() else if (k in metres) java.math.BigDecimal.valueOf((x as Number).toLong(), 3).toPlainString()
                            else if (k == "milli") java.lang.String.format(java.util.Locale.ROOT, "%.3f", io.github.iammhador.vehicledocsdue.domain.Units.fromMilli((x as Number).toLong(), o.getString("unit"))) else if (k in dates) java.time.LocalDate.ofEpochDay((x as Number).toLong()).toString() else x.toString())
                    }).append("\r\n")
                }
                z.write(s.toString().toByteArray()); z.closeEntry()
            }
            val a = d.getJSONArray("attachments")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i); val b = app.vault.get(o.getString("id"))
                if (b == null) { missing++; continue }
                z.putNextEntry(ZipEntry("photos/" + o.getString("id") + if (o.getString("mime") == "application/pdf") ".pdf" else ".jpg")); z.write(b); z.closeEntry()
            }
        }
        return missing
    }

    // ---- Automatic backup to a folder the person chose ----

    private val secret = File(app.filesDir, "auto.pw")
    fun setAuto(folder: Uri?, password: CharArray?): Int? {
        app.settings.now.autoFolder?.let {
            try { app.contentResolver.releasePersistableUriPermission(Uri.parse(it), RW) } catch (e: Exception) { }
        }
        if (folder == null || password == null) { secret.delete(); app.settings.update { it.copy(autoFolder = null, autoError = false) }; return null }
        app.contentResolver.takePersistableUriPermission(folder, RW)
        secret.writeBytes(app.vault.seal(String(password).toByteArray()))
        app.settings.update { it.copy(autoFolder = folder.toString(), autoError = false) }
        return runAuto()
    }

    /** Makes a new file, checks its size, and only then removes older ones. See [toDelete].
     * Gives null when nothing was saved.
     * Only files made by this installation are ever removed: the folder may hold another phone's backups. */
    fun runAuto(): Int? {
        val tree = Uri.parse(app.settings.now.autoFolder ?: return 0)
        val r = app.contentResolver
        val made = make(app.vault.unseal(secret.readBytes()).decodeToString().toCharArray()); val f = made.file
        val mark = AUTO + app.settings.installId + "-"
        try {
            // Reading the data may be what finds the damage. An almost empty copy must not push out a good one.
            if (app.settings.now.dataDamaged) return null
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val part = made.missing > 0
            val name = mark + (if (part) PART else "") + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", java.util.Locale.ROOT)) + ".vddbackup"
            val doc = DocumentsContract.createDocument(r, parent, "application/octet-stream", name) ?: throw IOException("cannot create")
            try {
                r.openOutputStream(doc, "w")!!.use { o -> f.inputStream().use { it.copyTo(o) } }
                val back = r.openInputStream(doc)!!.use { i -> i.copyTo(Sink) }
                if (back != f.length()) throw IOException("short copy")
            } catch (e: Throwable) { try { DocumentsContract.deleteDocument(r, doc) } catch (x: Exception) { }; throw e }
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val mine = mutableListOf<Pair<String, String>>()
            r.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                while (c.moveToNext()) c.getString(1)?.takeIf { it.startsWith(mark) && it.removePrefix(mark).startsWith(PART) == part }?.let { mine += it to c.getString(0) }
            }
            // Copies with missing photos are counted apart, so they never push out a complete one.
            val old = toDelete(mine.map { it.first }, java.time.LocalDate.now()).toSet()
            val fresh = DocumentsContract.getDocumentId(doc) // never remove the one just made, also after a wrong clock
            // A folder that refuses a delete does not make the new backup a bad one.
            mine.filter { it.first in old && it.second != fresh }.forEach { try { DocumentsContract.deleteDocument(r, DocumentsContract.buildDocumentUriUsingTree(tree, it.second)) } catch (e: Exception) { } }
            saved(made.missing, true); return made.missing
        } finally { f.delete() }
    }

    fun changed() {
        app.settings.update { it.copy(changedSinceBackup = true) }
        // After damage the good copies are in that folder: add nothing until the person has decided.
        if (app.settings.now.autoFolder != null && !app.settings.now.dataDamaged) WorkManager.getInstance(app).enqueueUniqueWork("auto-backup", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<AutoBackup>().setInitialDelay(5, TimeUnit.MINUTES).build())
    }

    private object Sink : java.io.OutputStream() { override fun write(b: Int) {}; override fun write(b: ByteArray, off: Int, len: Int) {} }

    companion object {
        private const val FORMAT = 1
        private const val DATA = "data.json"
        private const val AUTO = "auto-"
        private const val PART = "partial-"
        private const val RW = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        /**
         * Keeps the newest two, and an older one for mistakes that are noticed late: the newest that is over a week
         * old, plus the oldest of this week, which will take its place.
         */
        fun toDelete(names: List<String>, today: java.time.LocalDate): List<String> {
            fun day(n: String) = Regex("(\\d{4}-\\d{2}-\\d{2})-\\d{6}").find(n)?.groupValues?.get(1)?.let { try { java.time.LocalDate.parse(it) } catch (e: Exception) { null } }
            val rest = names.filter { day(it) != null }.sortedDescending().drop(2)
            val (old, recent) = rest.partition { day(it)!! <= today.minusDays(7) }
            return rest - setOfNotNull(old.firstOrNull(), recent.lastOrNull())
        }
        /** Quotes, and a leading ' so a spreadsheet never runs a cell as a formula. */
        fun csv(s: String): String {
            val safe = if (s.isNotEmpty() && s[0] in "=+-@\t\r" && s.toDoubleOrNull() == null) "'$s" else s
            return if (safe.any { it in ",\"\r\n" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
        }
    }
}

class AutoBackup(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        val app = applicationContext as App
        return try { app.backups.runAuto(); Result.success() } catch (e: Throwable) { // also when memory runs out
            if (runAttemptCount < 3) Result.retry() else { app.settings.update { it.copy(autoError = true) }; Result.failure() }
        }
    }
}
