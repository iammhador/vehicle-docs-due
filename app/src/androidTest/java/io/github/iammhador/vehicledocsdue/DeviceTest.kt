package io.github.iammhador.vehicledocsdue

import android.app.NotificationManager
import android.net.Uri
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.iammhador.vehicledocsdue.backup.*
import io.github.iammhador.vehicledocsdue.data.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App
    private val dao get() = app.db.dao()
    private val pw = "correct horse"
    private val out get() = File(app.cacheDir, "test.vddbackup")

    @Before fun clean() { app.db.clearAllTables(); app.vault.dir.listFiles()?.forEach { it.delete() }
        if (Build.VERSION.SDK_INT >= 33) InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(app.packageName, "android.permission.POST_NOTIFICATIONS")
        app.getSystemService(NotificationManager::class.java).cancelAll() }

    private fun fill(photos: Int = 2): Triple<Vehicle, Paper, List<Pair<String, ByteArray>>> = runBlocking {
        val v = Vehicle(type = "car", use = "private", fuel = "petrol", nickname = "O'Neil \"X\", গাড়ি", plate = "T-1", country = "BD", odometer = 5, odometerDate = LocalDate.of(2028, 2, 29))
        val p = Paper(ownerType = "vehicle", ownerId = v.id, templateId = "fitness", name = "Fitness certificate", expiry = LocalDate.now().plusDays(10), cost = 12345)
        dao.save(v); dao.save(p); dao.save(Driver(name = "D", country = "BD"))
        dao.save(PaperHistory(paperId = p.id, start = null, expiry = LocalDate.of(2025, 1, 31), cost = null, renewedOn = LocalDate.of(2025, 1, 30)))
        dao.save(FuelEntry(vehicleId = v.id, date = LocalDate.now(), odometer = 5, milli = 1, unit = "l", cost = 1, full = true))
        val s = ServiceJob(vehicleId = v.id, name = "Oil", everyMonths = 6, everyMetres = null, lastDate = LocalDate.now(), lastOdometer = null); dao.save(s); dao.save(ServiceLog(serviceId = s.id, date = LocalDate.now(), odometer = null, cost = 7))
        val files = (0 until photos).map { i -> val a = Attachment(paperId = p.id, mime = "image/jpeg", label = ""); val b = Random(i).nextBytes(150_000 + i); app.vault.put(a.id, b); dao.save(a); a.id to b }
        Triple(v, p, files)
    }
    private fun save(): Uri { val f = out; app.backups.make(pw.toCharArray()).file.let { it.copyTo(f, true); it.delete() }; return Uri.fromFile(f) }
    private fun counts() = AppDatabase.BACKUP_TABLES.map { t -> app.db.query("SELECT COUNT(*) FROM $t", null).use { it.moveToFirst(); it.getInt(0) } }

    @Test fun backupReplaceBringsEverythingBack() {
        val (v, p, files) = fill(12); val before = counts(); val u = save()
        app.db.clearAllTables(); files.forEach { app.vault.delete(it.first) }
        runBlocking { dao.save(Driver(name = "to be replaced", country = "BD")) }
        assertEquals(12, app.backups.open(u, pw.toCharArray()).photos)
        assertEquals("opening must not change anything", 0, runBlocking { dao.papersNow().size })
        app.backups.apply(true)
        assertEquals(before, counts())
        runBlocking { assertEquals(v, dao.vehiclesNow().single()); assertEquals(p, dao.papersNow().single()) }
        files.forEach { (id, b) -> assertArrayEquals(b, app.vault.get(id)) }
    }

    @Test fun mergeKeepsTheNewerAndDeletesNothing() = runBlocking {
        val (v, p, _) = fill(1); val u = save()
        dao.save(v.copy(nickname = "newer here", updatedAt = v.updatedAt + 10_000))
        dao.save(p.copy(name = "older here", updatedAt = p.updatedAt - 10_000))
        dao.save(Driver(name = "only here", country = "BD"))
        app.backups.open(u, pw.toCharArray()); app.backups.apply(false)
        assertEquals("newer here", dao.vehiclesNow().single().nickname)
        assertEquals("Fitness certificate", dao.papersNow().single().name)
        assertEquals(2, dao.driversNow().size)
    }

    @Test fun badFilesChangeNothing() {
        fill(1); val u = save(); val before = counts(); val good = out.readBytes()
        try { app.backups.open(u, "wrong".toCharArray()); fail() } catch (e: WrongPasswordException) { }
        out.writeBytes(good.copyOf(good.size - 40)); try { app.backups.open(u, pw.toCharArray()); fail() } catch (e: DamagedBackupException) { }
        out.writeBytes(ByteArray(0)); try { app.backups.open(u, pw.toCharArray()); fail() } catch (e: DamagedBackupException) { }
        out.writeText("hello, not a backup at all, just some words in a file"); try { app.backups.open(u, pw.toCharArray()); fail() } catch (e: DamagedBackupException) { }
        assertEquals(before, counts())
    }

    @Test fun photosAreNotReadableOnDisk() {
        val id = newId(); val text = "SECRET-PLATE".repeat(50).toByteArray(); app.vault.put(id, text)
        assertFalse(String(app.vault.file(id).readBytes(), Charsets.ISO_8859_1).contains("SECRET")); assertArrayEquals(text, app.vault.get(id))
        try { app.vault.file("../settings"); fail() } catch (e: IllegalArgumentException) { }
    }

    @Test fun reminderIsShownOnceAndAlarmIsSet() = runBlocking {
        app.settings.update { it.copy(minuteOfDay = 0) }
        val (v, p, _) = fill(0)
        val m = app.getSystemService(NotificationManager::class.java)
        app.reminders.check(); Thread.sleep(700)
        val n = m.activeNotifications.single()
        assertTrue(n.notification.extras.getCharSequence("android.title").toString().let { "Fitness" in it || "ফিটনেস" in it })
        assertNotNull("lock screen version", n.notification.publicVersion)
        assertFalse(n.notification.publicVersion.extras.toString().contains(v.plate))
        assertTrue(app.settings.now.nextAlarm > System.currentTimeMillis())
        m.cancelAll(); Thread.sleep(300); app.reminders.check(); Thread.sleep(500)
        assertEquals("not repeated", 0, m.activeNotifications.size)
        // Renewing moves the alarm.
        val first = app.settings.now.nextAlarm
        val renewed = p.copy(expiry = p.expiry!!.plusYears(1)); dao.save(renewed); app.reminders.markSeen(listOf(renewed)); app.reminders.check()
        assertTrue(app.settings.now.nextAlarm > first)
        app.settings.update { it.copy(minuteOfDay = 540) }
    }

    /** A notification nobody swiped away must not keep old words, and must go once the paper is renewed. */
    @Test fun aNotificationInTheListStaysRight() = runBlocking {
        app.settings.update { it.copy(minuteOfDay = 0) }
        val (_, p, _) = fill(0); val m = app.getSystemService(NotificationManager::class.java)
        fun words() = m.activeNotifications.singleOrNull()?.notification?.extras?.getCharSequence("android.title")?.toString()
        suspend fun until(ok: () -> Boolean) { repeat(30) { if (ok()) return; kotlinx.coroutines.delay(100) }; fail("still: " + words()) }
        dao.save(p.copy(name = "First", templateId = null)); app.reminders.check(); until { words()?.contains("First") == true }
        dao.save(p.copy(name = "Second", templateId = null)); app.reminders.check(); until { words()?.contains("Second") == true }
        dao.save(p.copy(name = "Second", templateId = null, expiry = p.expiry!!.plusYears(1))); app.reminders.check(); until { m.activeNotifications.isEmpty() }
        app.settings.update { it.copy(minuteOfDay = 540) }
    }

    /** A restart empties the notification list. What nobody has seen comes back, what was swiped away does not. */
    @Test fun anUnseenReminderComesBackAfterARestart() = runBlocking {
        app.settings.update { it.copy(minuteOfDay = 0) }
        fill(0); val m = app.getSystemService(NotificationManager::class.java)
        app.reminders.check(); until("not shown") { m.activeNotifications.isNotEmpty() }
        m.cancelAll(); until("still there") { m.activeNotifications.isEmpty() } // as a restart does it: without a word to the app
        app.reminders.check(); kotlinx.coroutines.delay(400); assertEquals("only after a restart", 0, m.activeNotifications.size)
        app.reminders.check(restarted = true); until("not back") { m.activeNotifications.isNotEmpty() }
        m.activeNotifications.single().notification.deleteIntent.send(); until("not noted") { app.settings.now.listed.isEmpty() }
        m.cancelAll(); until("still there") { m.activeNotifications.isEmpty() }
        app.reminders.check(restarted = true); kotlinx.coroutines.delay(400); assertEquals("was swiped away", 0, m.activeNotifications.size)
        app.settings.update { it.copy(minuteOfDay = 540) }
    }

    @Test fun unreadablePhotoIsReportedNotHidden() {
        val (_, _, files) = fill(2); app.vault.file(files[0].first).writeBytes(ByteArray(50))
        val m = app.backups.make(pw.toCharArray()); assertEquals(1, m.missing); m.file.delete()
    }

    /** After a lost key the old file is still on the phone, but it cannot be opened. */
    @Test fun mergeReplacesAPhotoThatCannotBeOpened() {
        val (_, _, files) = fill(2); val u = save(); app.vault.file(files[0].first).writeBytes(ByteArray(50))
        app.backups.open(u, pw.toCharArray()); app.backups.apply(false)
        files.forEach { (id, b) -> assertArrayEquals(b, app.vault.get(id)) }
    }

    @Test fun aCopyByHandKeepsTheAutomaticWarning() {
        fill(0); app.settings.update { it.copy(autoError = true) }
        try { app.backups.saveTo(Uri.fromFile(out), pw.toCharArray()); assertTrue(app.settings.now.autoError); assertFalse(app.settings.now.changedSinceBackup) }
        finally { app.settings.update { it.copy(autoError = false) } }
    }

    @Test fun twoBackupsAtOnceDoNotShareAFile() {
        fill(3); val made = java.util.Collections.synchronizedList(mutableListOf<File>())
        List(2) { Thread { made += app.backups.make(pw.toCharArray()).file }.apply { start() } }.forEach { it.join() }
        assertEquals(2, made.map { it.path }.toSet().size)
        made.forEach { assertEquals(3, app.backups.open(Uri.fromFile(it), pw.toCharArray()).photos); it.delete() }
    }

    @Test fun addingACostDoesNotHideTodaysReminder() = runBlocking {
        app.settings.update { it.copy(minuteOfDay = 1439) } // the chosen time has not come yet today
        val (_, p, _) = fill(0); val due = p.copy(expiry = LocalDate.now()); dao.save(due)
        app.reminders.markSeen(listOf(due))
        val key = io.github.iammhador.vehicledocsdue.reminders.Reminders.paperItem(due).key
        assertTrue(dao.logNow().first { it.key == key }.slot < LocalDate.now())
        app.settings.update { it.copy(minuteOfDay = 540) }
    }

    @Test fun aServiceJustTypedInIsNotAnnounced() = runBlocking {
        app.settings.update { it.copy(minuteOfDay = 0) }
        val (v, _, _) = fill(0); dao.papersNow().forEach { dao.deletePaper(it.id) }; val m = app.getSystemService(NotificationManager::class.java)
        val s = ServiceJob(vehicleId = v.id, name = "Monthly", everyMonths = 1, everyMetres = null, lastDate = LocalDate.now().minusDays(10), lastOdometer = null)
        val before = app.reminders.keysOf(s.id); dao.save(s); app.reminders.markServiceSeen(s.id, before); app.reminders.check(); Thread.sleep(600)
        assertEquals(0, m.activeNotifications.size)
        // Without the mark it would have been announced.
        app.db.openHelper.writableDatabase.execSQL("DELETE FROM reminder_log"); app.reminders.check(); Thread.sleep(600)
        assertEquals(1, m.activeNotifications.size)
        app.settings.update { it.copy(minuteOfDay = 540) }
    }

    /** Late by distance: the next fill-ups must not ring again on the same day. */
    @Test fun aHigherReadingDoesNotRingAgain() = runBlocking {
        app.settings.update { it.copy(minuteOfDay = 0) }; val today = LocalDate.now(); val m = app.getSystemService(NotificationManager::class.java)
        val v = Vehicle(type = "car", use = "private", fuel = "petrol", nickname = "V", plate = "", country = "BD", odometer = 9_000_000, odometerDate = today.minusDays(3)); dao.save(v)
        dao.save(ServiceJob(vehicleId = v.id, name = "Oil", everyMonths = null, everyMetres = 5_000_000, lastDate = today.minusDays(90), lastOdometer = 1_000_000))
        app.reminders.check(); until("not shown") { m.activeNotifications.isNotEmpty() }; m.cancelAll(); until("still there") { m.activeNotifications.isEmpty() }
        dao.save(v.copy(odometer = 9_400_000, odometerDate = today)); app.reminders.check(); kotlinx.coroutines.delay(500)
        assertEquals("rang again", 0, m.activeNotifications.size); assertTrue(app.settings.now.nextAlarm > System.currentTimeMillis())
        // The readings were wrong. When the service is really late, it must ring at once.
        dao.save(v.copy(odometer = 3_000_000, odometerDate = today)); app.reminders.check()
        dao.save(v.copy(odometer = 6_100_000, odometerDate = today)); app.reminders.check(); until("silent when really late") { m.activeNotifications.isNotEmpty() }
        app.settings.update { it.copy(minuteOfDay = 540) }
    }

    @Test fun aFillUpCanBeCorrected() = runBlocking {
        val today = LocalDate.now(); val vm = onMain { screen() }
        val v = Vehicle(type = "car", use = "private", fuel = "petrol", nickname = "V", plate = "", country = "BD", odometer = 99_000_000, odometerDate = today); dao.save(v)
        dao.save(FuelEntry(vehicleId = v.id, date = today.minusDays(9), odometer = 9_000_000, milli = 9_000, unit = "l", cost = 100, full = true))
        val wrong = FuelEntry(vehicleId = v.id, date = today, odometer = 99_000_000, milli = 9_000, unit = "l", cost = 100, full = true); dao.save(wrong)
        val moved = wrong.copy(date = today.minusDays(1)); var done = false; onMain { vm.saveFuel(moved) { done = true } } // first only the day, then the reading
        until("day not moved") { done && dao.vehiclesNow().single().odometerDate == today.minusDays(1) }
        kotlinx.coroutines.delay(500) // a second tap right after a save is ignored on purpose
        onMain { vm.saveFuel(moved.copy(odometer = 9_900_000, cost = 250)) { } }
        until("not saved") { dao.fuelNow().any { it.cost == 250L } && dao.vehiclesNow().single().odometer == 9_900_000L }
        assertEquals("corrected, not added", 2, dao.fuelNow().size)
    }

    @Test fun aDeletedVehicleIsNoLongerChosen() = runBlocking {
        val (v, _, _) = fill(0); val vm = onMain { screen() }
        onMain { vm.selectVehicle(v.id); vm.deleteVehicle(v.id) { } }
        until("still chosen") { vm.vehicleId == null && dao.vehiclesNow().isEmpty() }
    }

    @Test fun damagedDataIsToldOnceFromTheBackground() = runBlocking {
        val m = app.getSystemService(NotificationManager::class.java); app.settings.update { it.copy(dataDamaged = true) }
        try {
            app.reminders.check(); Thread.sleep(600); assertEquals(androidx.core.content.ContextCompat.getContextForLanguage(app).getString(R.string.data_damaged), m.activeNotifications.single().notification.extras.getCharSequence("android.title").toString())
            m.cancelAll(); Thread.sleep(300); app.reminders.check(); Thread.sleep(600); assertEquals(0, m.activeNotifications.size)
            app.settings.update { it.copy(dataDamaged = true) }; app.db.openHelper.writableDatabase.execSQL("DELETE FROM reminder_log"); app.reminders.check(); Thread.sleep(600); assertEquals(1, m.activeNotifications.size)
            app.settings.update { it.copy(dataDamaged = false) }; app.reminders.check(); Thread.sleep(600); assertEquals("gone once the data is back", 0, m.activeNotifications.size)
        } finally { app.settings.update { it.copy(dataDamaged = false) } }
    }

    private suspend fun until(what: String, ok: suspend () -> Boolean) { repeat(50) { if (ok()) return; kotlinx.coroutines.delay(100) }; fail(what) }
    private fun screen() = io.github.iammhador.vehicledocsdue.ui.AppViewModel(app, androidx.lifecycle.SavedStateHandle())
    private suspend fun <T> onMain(work: () -> T): T = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { work() }

    private fun picture(w: Int, h: Int, colour: Int?): Uri {
        val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888); if (colour != null) b.eraseColor(colour)
        val f = File(app.cacheDir, "picture.png"); f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; return Uri.fromFile(f)
    }
    private fun stored(u: Uri) = app.vault.import(u).also { assertEquals("image/jpeg", it.first) }.second.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }

    @Test fun picturesStayReadable() {
        stored(picture(1080, 5000, -1)).let { assertTrue("long screenshot is ${it.width} wide", it.width >= 1000 && it.height > 4500) }
        stored(picture(3000, 4000, -1)).let { assertTrue("photo is ${it.width} x ${it.height}", it.width in 1400..2000 && Math.abs(it.width * 4 - it.height * 3) < 12) }
        stored(picture(800, 600, -1)).let { assertEquals(800, it.width); assertEquals(600, it.height) }
        // The viewer never asks for more than a phone can draw.
        val long = app.vault.import(picture(1080, 5000, -1)).second; assertTrue(Vault.decode(long, 4096)!!.height <= 4096)
    }
    @Test fun aSeeThroughPictureGetsAWhiteGround() { assertEquals(255, android.graphics.Color.red(stored(picture(300, 300, null)).getPixel(150, 150))) }

    @Test fun aRenewalCanBeTakenBack() = runBlocking {
        val (_, p, _) = fill(1); val before = counts(); val vm = onMain { screen() }
        var done = false; onMain { vm.renew(p, null, p.expiry!!.plusYears(1), null) { done = true } }
        until("not renewed") { done && dao.papersNow().single().renewals == 1 && vm.beforeRenewal != null }
        kotlinx.coroutines.delay(500) // a second tap right after a save is ignored on purpose
        dao.save(dao.papersNow().single().copy(notes = "written meanwhile"))
        onMain { vm.undoRenewal {} }
        until("not taken back") { dao.papersNow().single().renewals == 0 }
        assertEquals(p.copy(notes = "written meanwhile"), dao.papersNow().single().copy(updatedAt = p.updatedAt)); assertEquals(before, counts())
    }

    @Test fun aServiceDoneCanBeTakenBack() = runBlocking {
        val (v, _, _) = fill(0); val s = dao.servicesNow().single(); val before = counts(); val vm = onMain { screen() }
        onMain { vm.serviceDone(s, LocalDate.now(), 900_000, 100) {} }
        until("not done") { dao.vehiclesNow().single().odometer == 900_000L && vm.note?.undo != null }
        val undo = vm.note!!.undo!!
        dao.save(dao.servicesNow().single().copy(everyMonths = 9)) // changed meanwhile: that must stay
        onMain { vm.message = R.string.error_photo; assertNull("another message has no undo", vm.note!!.undo); undo() }
        until("not taken back") { dao.vehiclesNow().single().odometer == v.odometer }
        assertEquals(s.copy(everyMonths = 9), dao.servicesNow().single().copy(updatedAt = s.updatedAt)); assertEquals(before, counts())
    }

    @Test fun undoDoesNotBringBackADeletedService() = runBlocking {
        val (v, _, _) = fill(0); val s = dao.servicesNow().single(); val vm = onMain { screen() }
        onMain { vm.serviceDone(s, LocalDate.now(), null, null) {} }; until("not done") { vm.note?.undo != null }
        dao.deleteVehicle(v.id); onMain { vm.note!!.undo!!() }; kotlinx.coroutines.delay(800)
        assertEquals(0, dao.servicesNow().size); assertEquals(0, dao.vehiclesNow().size)
    }

    /** Someone with version 1 of the tables updates the app: nothing may be lost. */
    @Test fun oldTablesAreUpdatedWithTheirRows() = runBlocking {
        val name = "old-test.db"; app.deleteDatabase(name)
        val schema = org.json.JSONObject(InstrumentationRegistry.getInstrumentation().context.assets.open("io.github.iammhador.vehicledocsdue.data.AppDatabase/1.json").reader().readText()).getJSONObject("database")
        app.openOrCreateDatabase(name, 0, null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) { val t = tables.getJSONObject(i); val n = t.getString("tableName")
                old.execSQL(t.getString("createSql").replace("\${TABLE_NAME}", n))
                t.optJSONArray("indices")?.let { x -> for (k in 0 until x.length()) old.execSQL(x.getJSONObject(k).getString("createSql").replace("\${TABLE_NAME}", n)) } }
            val setup = schema.getJSONArray("setupQueries"); for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            for ((id, far) in listOf("typed" to 50_000, "filled" to 106_000)) old.execSQL("INSERT INTO vehicles(id,type,`use`,fuel,nickname,plate,country,odometer,odometerDate,colour,created,updatedAt) VALUES('$id','car','private','petrol','$id','','BD',$far,20000,0,1,1)")
            old.execSQL("INSERT INTO fuel(id,vehicleId,date,odometer,milli,unit,cost,`full`,updatedAt) VALUES('f','filled',20000,106000,1,'l',1,1,1)")
            old.version = 1
        }
        val db = AppDatabase.open(app, name) { fail("must not count as damaged") }
        try {
            val v = db.dao().vehiclesNow().associateBy { it.id }
            assertEquals(50_000L, v["typed"]!!.typedOdometer); assertEquals(LocalDate.ofEpochDay(20_000), v["typed"]!!.typedDate)
            assertEquals(106_000L, v["filled"]!!.odometer); assertNull("came from a fill-up", v["filled"]!!.typedOdometer)
            assertFalse(db.dao().fuelNow().single().missed)
        } finally { db.close(); app.deleteDatabase(name) }
    }

    /** An almost empty backup must not look like a good one. */
    @Test fun noBackupOfDamagedData() {
        fill(1); val f = java.io.File(app.cacheDir, "damaged.vddbackup").apply { delete() }; val before = app.settings.now.lastBackup
        app.settings.update { it.copy(dataDamaged = true) }
        try { app.backups.saveTo(android.net.Uri.fromFile(f), "secret-pass".toCharArray()); fail("must refuse") }
        catch (e: io.github.iammhador.vehicledocsdue.backup.DamagedDataException) { assertEquals(before, app.settings.now.lastBackup); assertFalse(f.exists() && f.length() > 0) }
        finally { app.settings.update { it.copy(dataDamaged = false) }; f.delete() }
    }

    @Test fun anUnfinishedRestoreIsRemovedAfterADay() {
        val dir = java.io.File(app.noBackupFilesDir, "restore").apply { mkdirs() }; java.io.File(dir, "x").writeText("x")
        app.backups.sweepRestore(); assertTrue(dir.exists())
        assertTrue(dir.setLastModified(System.currentTimeMillis() - 25 * 3_600_000L)); app.backups.sweepRestore(); assertFalse(dir.exists())
    }

    @Test fun theDailyCheckRemovesOldSharedCopies() = runBlocking {
        val dir = java.io.File(app.cacheDir, "shared").apply { mkdirs() }; val old = java.io.File(dir, "old.jpg"); val new = java.io.File(dir, "new.jpg")
        old.writeText("x"); new.writeText("x"); assertTrue(old.setLastModified(System.currentTimeMillis() - 25 * 3_600_000L))
        app.reminders.check(); assertFalse(old.exists()); assertTrue(new.exists()); new.delete(); Unit
    }

    /** The phone is full: it is shown once, not every few hours, and written down as soon as there is room. */
    @Test fun aFullPhoneDoesNotRingAgain() = runBlocking {
        val sql = app.db.openHelper.writableDatabase; val m = app.getSystemService(NotificationManager::class.java)
        app.settings.update { it.copy(minuteOfDay = 0) }; val (_, first, _) = fill(0); val p = first.copy(expiry = LocalDate.now().plusDays(3)); app.db.dao().save(p)
        sql.execSQL("CREATE TRIGGER full BEFORE INSERT ON reminder_log BEGIN SELECT RAISE(ABORT, 'full'); END")
        try {
            app.reminders.check(); Thread.sleep(600); assertEquals(1, m.activeNotifications.size)
            // Android closed the app in between: only the notification still knows. The second one must make no sound.
            fun quiet() = m.activeNotifications.single().notification.flags and android.app.Notification.FLAG_ONLY_ALERT_ONCE != 0
            assertFalse(quiet())
            val memory = app.reminders.javaClass.getDeclaredField("unwritten").apply { isAccessible = true }; val told = memory.get(app.reminders); memory.set(app.reminders, emptyMap<String, LocalDate>())
            app.reminders.check(); Thread.sleep(600); assertTrue(quiet()); memory.set(app.reminders, told)
            m.cancelAll(); Thread.sleep(300); app.reminders.check(); Thread.sleep(600); assertEquals(0, m.activeNotifications.size)
        } finally { sql.execSQL("DROP TRIGGER full") }
        app.reminders.check(); assertTrue(app.db.dao().logNow().any { it.key.startsWith("paper:${p.id}:") })
        app.settings.update { it.copy(minuteOfDay = 540) }
    }

    @Test fun aWrongClockIsForgotten() = runBlocking {
        val (_, p, _) = fill(0); val key = io.github.iammhador.vehicledocsdue.reminders.Reminders.paperItem(p).key
        dao.saveLog(listOf(ReminderLog(key, LocalDate.now().plusDays(5), 0))); app.reminders.check()
        assertTrue(dao.logNow().none { it.slot > LocalDate.now() })
    }

    @Test fun damagedDatabaseIsKeptAndReported() {
        val name = "damage-test.db"; val file = app.getDatabasePath(name)
        app.deleteDatabase(name); File(file.path + ".damaged").delete(); var told = false
        AppDatabase.open(app, name) { told = true }.let { d -> runBlocking { repeat(200) { d.dao().save(Driver(name = "n$it", country = "BD")) } }; d.close() }
        java.io.RandomAccessFile(file, "rw").use { it.setLength(it.length()); it.seek(0); it.write(ByteArray(8192) { 7 }) }
        val again = AppDatabase.open(app, name) { told = true }
        try { runBlocking { again.dao().driversNow() } } catch (e: Exception) { /* the first read may fail */ }
        assertTrue("the app must be told", told); assertTrue(File(file.path + ".damaged").exists())
        again.close(); app.deleteDatabase(name); File(file.path + ".damaged").delete()
    }

    /** A backup written by hand, as another version of the app might. */
    private fun handmade(format: Int, extra: Boolean): Uri {
        val v = org.json.JSONObject("""{"id":"${newId()}","type":"car","use":"private","fuel":"petrol","nickname":"old","plate":"","country":"BD","colour":0,"created":1,"updatedAt":1}""")
        if (extra) v.put("horn", "loud")
        val tables = org.json.JSONObject().put("vehicles", org.json.JSONArray().put(v)); if (extra) tables.put("boats", org.json.JSONArray().put(org.json.JSONObject("{\"id\":\"1\"}")))
        java.util.zip.ZipOutputStream(BackupCrypto.encrypting(out.outputStream(), pw.toCharArray())).use { z -> z.putNextEntry(java.util.zip.ZipEntry("data.json")); z.write(org.json.JSONObject().put("format", format).put("tables", tables).toString().toByteArray()); z.closeEntry() }
        return Uri.fromFile(out)
    }
    @Test fun unknownColumnsAndTablesAreIgnored() { app.backups.open(handmade(1, true), pw.toCharArray()); app.backups.apply(true); assertEquals("old", runBlocking { dao.vehiclesNow().single().nickname }) }
    @Test fun aNewerFormatIsRefused() { try { app.backups.open(handmade(99, false), pw.toCharArray()); fail() } catch (e: NewerBackupException) { } }

    @Test fun filesLostBeforeRestoringAreNoticed() {
        fill(2); val u = save(); val before = counts(); app.backups.open(u, pw.toCharArray())
        File(app.noBackupFilesDir, "restore/files").listFiles()!!.first().delete()
        try { app.backups.apply(true); fail() } catch (e: java.io.IOException) { }
        assertEquals(before, counts())
    }
    @Test fun aPartialBackupSaysWhatIsMissing() {
        val (_, _, f) = fill(3); app.vault.delete(f[0].first); val p = app.backups.open(save(), pw.toCharArray())
        assertEquals(2, p.photos); assertEquals(1, p.missing); app.backups.discard()
    }

    @Test fun aLostKeyDoesNotBlockNewPhotos() {
        val key = File(app.filesDir, "vault.key"); app.vault.put(newId(), ByteArray(9)); val good = key.readBytes()
        try {
            key.writeBytes(good.copyOf().also { it[20] = (it[20] + 1).toByte() })
            val fresh = Vault(app); val id = newId(); fresh.put(id, "new".toByteArray()); assertEquals("new", String(fresh.get(id)!!)); fresh.delete(id)
            assertTrue(File(key.path + ".old").exists())
        } finally { key.writeBytes(good); File(key.path + ".old").delete() }
    }

    @Test fun deletingAVehicleRemovesItsRows() = runBlocking { val (v, _, _) = fill(1); dao.deleteVehicle(v.id); assertEquals(listOf(0, 1, 0, 0, 0, 0, 0, 0), counts()) }

    @Test fun plainExportHoldsEveryTable() {
        fill(1); val f = File(app.cacheDir, "x.zip"); app.backups.exportPlain(Uri.fromFile(f))
        val names = java.util.zip.ZipFile(f).use { z -> z.entries().asSequence().map { it.name }.toList() }
        assertEquals(8, names.count { it.endsWith(".csv") }); assertEquals(1, names.count { it.startsWith("photos/") })
    }
}
