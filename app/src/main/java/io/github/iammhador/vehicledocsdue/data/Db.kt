package io.github.iammhador.vehicledocsdue.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

@Entity(tableName = "vehicles")
data class Vehicle(
    @PrimaryKey val id: String = newId(),
    val type: String, val use: String, val fuel: String, val nickname: String, val plate: String,
    val country: String, val region: String? = null,
    val registered: LocalDate? = null, val manufactureYear: Int? = null,
    val odometer: Long? = null, val odometerDate: LocalDate? = null,
    /** The last reading typed in the vehicle form itself, so it is still known when a fill-up is deleted. */
    val typedOdometer: Long? = null, val typedDate: LocalDate? = null,
    val colour: Int = 0, val created: Long = System.currentTimeMillis(), val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "drivers")
data class Driver(
    @PrimaryKey val id: String = newId(),
    val name: String, val country: String, val notes: String = "",
    val created: Long = System.currentTimeMillis(), val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "papers", indices = [Index("ownerId")])
data class Paper(
    @PrimaryKey val id: String = newId(),
    val ownerType: String, val ownerId: String, val templateId: String? = null, val name: String,
    val start: LocalDate? = null, val expiry: LocalDate? = null, val cost: Long? = null, val notes: String = "",
    val optional: Boolean = false, val remind: Boolean = true, val finished: Boolean = false, val renewals: Int = 0,
    val created: Long = System.currentTimeMillis(), val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "history", indices = [Index("paperId")])
data class PaperHistory(
    @PrimaryKey val id: String = newId(),
    val paperId: String, val start: LocalDate?, val expiry: LocalDate?, val cost: Long?, val renewedOn: LocalDate,
    val updatedAt: Long = System.currentTimeMillis(),
)

/** The file itself is stored encrypted under this row's id. */
@Entity(tableName = "attachments", indices = [Index("paperId")])
data class Attachment(
    @PrimaryKey val id: String = newId(),
    val paperId: String, val mime: String, val label: String, val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "services", indices = [Index("vehicleId")])
data class ServiceJob(
    @PrimaryKey val id: String = newId(),
    val vehicleId: String, val name: String, val everyMonths: Int?, val everyMetres: Long?,
    val lastDate: LocalDate, val lastOdometer: Long?, val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "service_log", indices = [Index("serviceId")])
data class ServiceLog(
    @PrimaryKey val id: String = newId(),
    val serviceId: String, val date: LocalDate, val odometer: Long?, val cost: Long?, val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "fuel", indices = [Index("vehicleId")])
data class FuelEntry(
    @PrimaryKey val id: String = newId(),
    val vehicleId: String, val date: LocalDate, val odometer: Long?, val milli: Long, val unit: String,
    val cost: Long, val full: Boolean, @ColumnInfo(defaultValue = "0") val missed: Boolean = false, val updatedAt: Long = System.currentTimeMillis(),
)

/** Not part of a backup: it only says what this phone has already announced. */
@Entity(tableName = "reminder_log")
data class ReminderLog(@PrimaryKey val key: String, val slot: LocalDate, val shownAt: Long)

class Converters {
    @TypeConverter fun toDay(d: LocalDate?): Long? = d?.toEpochDay()
    @TypeConverter fun fromDay(d: Long?): LocalDate? = d?.let(LocalDate::ofEpochDay)
}

@Dao
interface AppDao {
    @Query("SELECT * FROM vehicles ORDER BY created") fun vehicles(): Flow<List<Vehicle>>
    @Query("SELECT * FROM drivers ORDER BY created") fun drivers(): Flow<List<Driver>>
    @Query("SELECT * FROM papers ORDER BY expiry IS NULL, expiry, created") fun papers(): Flow<List<Paper>>
    @Query("SELECT * FROM history ORDER BY renewedOn DESC, updatedAt DESC") fun history(): Flow<List<PaperHistory>>
    @Query("SELECT * FROM attachments ORDER BY updatedAt") fun attachments(): Flow<List<Attachment>>
    @Query("SELECT * FROM services ORDER BY name") fun services(): Flow<List<ServiceJob>>
    @Query("SELECT * FROM service_log ORDER BY date DESC, updatedAt DESC") fun serviceLog(): Flow<List<ServiceLog>>
    @Query("SELECT * FROM fuel ORDER BY date DESC, updatedAt DESC") fun fuel(): Flow<List<FuelEntry>>

    @Query("SELECT * FROM vehicles") suspend fun vehiclesNow(): List<Vehicle>
    @Query("SELECT * FROM drivers") suspend fun driversNow(): List<Driver>
    @Query("SELECT * FROM papers") suspend fun papersNow(): List<Paper>
    @Query("SELECT * FROM services") suspend fun servicesNow(): List<ServiceJob>
    @Query("SELECT * FROM attachments") suspend fun attachmentsNow(): List<Attachment>
    @Query("SELECT * FROM fuel") suspend fun fuelNow(): List<FuelEntry>
    @Query("SELECT slot FROM reminder_log WHERE `key` = :key") fun told(key: String): kotlinx.coroutines.flow.Flow<LocalDate?>
    @Query("SELECT * FROM reminder_log") suspend fun logNow(): List<ReminderLog>
    @Query("SELECT id FROM attachments") fun attachmentIds(): List<String>

    @Upsert suspend fun save(v: Vehicle)
    @Upsert suspend fun save(d: Driver)
    @Upsert suspend fun save(p: Paper)
    @Upsert suspend fun savePapers(p: List<Paper>)
    @Upsert suspend fun save(h: PaperHistory)
    @Upsert suspend fun save(a: Attachment)
    @Upsert suspend fun save(s: ServiceJob)
    @Upsert suspend fun save(s: ServiceLog)
    @Upsert suspend fun save(f: FuelEntry)
    @Query("DELETE FROM reminder_log WHERE slot > :today") suspend fun forgetFuture(today: LocalDate)
    @Query("DELETE FROM reminder_log WHERE `key` IN (:keys)") suspend fun forgetLog(keys: List<String>)
    @Upsert suspend fun saveLog(l: List<ReminderLog>)

    @Query("DELETE FROM history WHERE id = :id") suspend fun deleteHistory(id: String)
    @Query("DELETE FROM service_log WHERE id = :id") suspend fun deleteLog(id: String)
    @Query("DELETE FROM history WHERE paperId = :id") suspend fun deleteHistoryOf(id: String)
    @Query("DELETE FROM attachments WHERE paperId = :id") suspend fun deleteAttachmentsOf(id: String)
    @Query("DELETE FROM attachments WHERE id = :id") suspend fun deleteAttachment(id: String)
    @Query("DELETE FROM papers WHERE id = :id") suspend fun deletePaperRow(id: String)
    @Query("SELECT count(*) FROM service_log WHERE serviceId = :id AND odometer = :far") suspend fun doneAt(id: String, far: Long): Int
    @Query("DELETE FROM fuel WHERE id = :id") suspend fun deleteFuel(id: String)
    @Query("DELETE FROM service_log WHERE serviceId = :id") suspend fun deleteServiceLogOf(id: String)
    @Query("DELETE FROM services WHERE id = :id") suspend fun deleteServiceRow(id: String)
    @Query("DELETE FROM fuel WHERE vehicleId = :id") suspend fun deleteFuelOf(id: String)
    @Query("DELETE FROM vehicles WHERE id = :id") suspend fun deleteVehicleRow(id: String)
    @Query("DELETE FROM drivers WHERE id = :id") suspend fun deleteDriverRow(id: String)
    @Query("SELECT id FROM papers WHERE ownerId = :id") suspend fun paperIdsOf(id: String): List<String>
    @Query("SELECT id FROM services WHERE vehicleId = :id") suspend fun serviceIdsOf(id: String): List<String>

    @Transaction suspend fun deletePaper(id: String) { deleteHistoryOf(id); deleteAttachmentsOf(id); deletePaperRow(id) }
    @Transaction suspend fun deleteService(id: String) { deleteServiceLogOf(id); deleteServiceRow(id) }
    @Transaction suspend fun deleteVehicle(id: String) {
        paperIdsOf(id).forEach { deletePaper(it) }; serviceIdsOf(id).forEach { deleteService(it) }
        deleteFuelOf(id); deleteVehicleRow(id)
    }
    @Transaction suspend fun deleteDriver(id: String) { paperIdsOf(id).forEach { deletePaper(it) }; deleteDriverRow(id) }
    @Transaction suspend fun renew(old: PaperHistory, p: Paper) { save(old); save(p) }
    @Transaction suspend fun undoRenew(history: String, p: Paper) { deleteHistory(history); save(p) }
    @Transaction suspend fun undoService(log: String, s: ServiceJob, v: Vehicle?) { deleteLog(log); save(s); if (v != null) save(v) }
    @Transaction suspend fun fill(f: FuelEntry, v: Vehicle?) { save(f); if (v != null) save(v) }
    @Transaction suspend fun serviceDone(l: ServiceLog, s: ServiceJob, v: Vehicle?) { save(l); save(s); if (v != null) save(v) }
}

/**
 * By default Android deletes a damaged database without a word. Here a copy is kept and the app is told,
 * so it can offer a restore and leave the photos and older backups alone.
 */
private class KeepDamagedFile(private val context: Context, private val onDamaged: () -> Unit) : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val room = configuration.callback
        val callback = object : SupportSQLiteOpenHelper.Callback(room.version) {
            override fun onConfigure(db: SupportSQLiteDatabase) = room.onConfigure(db)
            override fun onCreate(db: SupportSQLiteDatabase) = room.onCreate(db)
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = room.onUpgrade(db, oldVersion, newVersion)
            override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = room.onDowngrade(db, oldVersion, newVersion)
            override fun onOpen(db: SupportSQLiteDatabase) = room.onOpen(db)
            override fun onCorruption(db: SupportSQLiteDatabase) {
                onDamaged()
                try {
                    val file = context.getDatabasePath(configuration.name!!)
                    for (part in listOf("", "-wal")) java.io.File(file.path + part).takeIf { it.exists() }?.copyTo(java.io.File(file.path + ".damaged" + part), overwrite = true)
                } catch (e: Exception) { /* no space: the warning still counts */ }
                super.onCorruption(db)
            }
        }
        return FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(context).name(configuration.name).callback(callback).build())
    }
}

/** Nobody knows any more which readings were typed in the form. So all are taken as typed, except one that came from a fill-up. */
class TypedReadings : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) = db.execSQL("UPDATE vehicles SET typedOdometer = odometer, typedDate = odometerDate WHERE NOT EXISTS (SELECT 1 FROM fuel WHERE fuel.vehicleId = vehicles.id AND fuel.odometer = vehicles.odometer)")
}

/*
 * Changing the tables: every new column must allow null or have @ColumnInfo(defaultValue = ...), because rows
 * from older backups do not have it. Add a migration, and raise Backups.FORMAT when an older app must not
 * open the new file.
 */
@Database(
    entities = [Vehicle::class, Driver::class, Paper::class, PaperHistory::class, Attachment::class,
        ServiceJob::class, ServiceLog::class, FuelEntry::class, ReminderLog::class],
    version = 2, exportSchema = true, autoMigrations = [AutoMigration(from = 1, to = 2, spec = TypedReadings::class)],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        const val NAME = "docs.db"
        /** Tables in a backup, parents first. */
        val BACKUP_TABLES = listOf("vehicles", "drivers", "papers", "history", "attachments", "services", "service_log", "fuel")
        fun open(c: Context, name: String = NAME, onDamaged: () -> Unit): AppDatabase =
            Room.databaseBuilder(c, AppDatabase::class.java, name).openHelperFactory(KeepDamagedFile(c, onDamaged)).build()
    }
}
