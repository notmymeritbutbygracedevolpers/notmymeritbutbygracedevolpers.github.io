package app.printnest.core.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "printers")
data class PrinterEntity(
    @PrimaryKey val id: String,
    val name: String,
    val nickname: String,
    val endpoint: String,
    val capabilities: String,
    @ColumnInfo(name = "is_default") val isDefault: Boolean,
    @ColumnInfo(name = "last_settings") val lastSettings: String?,
    val certificate: String?,
    val location: String,
    @ColumnInfo(name = "scanner_url") val scannerUrl: String?,
    @ColumnInfo(name = "added_at") val addedAt: Long,
)

@Entity(tableName = "jobs")
data class JobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    @ColumnInfo(name = "printer_id") val printerId: String,
    @ColumnInfo(name = "printer_name") val printerName: String,
    @ColumnInfo(name = "document_path") val documentPath: String,
    @ColumnInfo(name = "page_count") val pageCount: Int,
    val settings: String,
    val state: String,
    @ColumnInfo(name = "sheets_done") val sheetsDone: Int = 0,
    @ColumnInfo(name = "sheets_total") val sheetsTotal: Int = 0,
    @ColumnInfo(name = "error_title") val errorTitle: String = "",
    @ColumnInfo(name = "error_message") val errorMessage: String = "",
    @ColumnInfo(name = "error_next_step") val errorNextStep: String = "",
    @ColumnInfo(name = "can_retry", defaultValue = "1") val canRetry: Boolean = true,
    val format: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "finished_at") val finishedAt: Long = 0,
)

@Entity(tableName = "recents")
data class RecentEntity(
    @PrimaryKey @ColumnInfo(name = "document_id") val documentId: String,
    val title: String,
    val kind: String,
    val pages: Int,
    @ColumnInfo(name = "opened_at") val openedAt: Long,
)

@Dao
interface PrinterDao {
    @Query("SELECT * FROM printers ORDER BY is_default DESC, added_at")
    fun all(): Flow<List<PrinterEntity>>

    @Query("SELECT * FROM printers WHERE id = :id")
    suspend fun byId(id: String): PrinterEntity?

    @Query("SELECT * FROM printers")
    suspend fun list(): List<PrinterEntity>

    @Upsert
    suspend fun save(printer: PrinterEntity)

    @Query("DELETE FROM printers WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE printers SET is_default = (id = :id)")
    suspend fun setDefault(id: String)

    @Query("UPDATE printers SET last_settings = :settings WHERE id = :id")
    suspend fun setSettings(id: String, settings: String)

    @Query("UPDATE printers SET certificate = :certificate WHERE id = :id")
    suspend fun setCertificate(id: String, certificate: String?)

    @Query("UPDATE printers SET capabilities = :capabilities WHERE id = :id")
    suspend fun setCapabilities(id: String, capabilities: String)

    @Query("SELECT COUNT(*) FROM printers WHERE is_default = 1")
    suspend fun defaultCount(): Int

    /** Deletes a printer and keeps one default as long as any printer is left. */
    @Transaction
    suspend fun remove(id: String) {
        delete(id)
        if (defaultCount() == 0) list().firstOrNull()?.let { setDefault(it.id) }
    }
}

@Dao
interface JobDao {
    @Query("SELECT * FROM jobs ORDER BY created_at DESC, id DESC")
    fun all(): Flow<List<JobEntity>>

    @Query("SELECT * FROM jobs WHERE id = :id")
    fun watch(id: Long): Flow<JobEntity?>

    @Query("SELECT * FROM jobs WHERE id = :id")
    suspend fun byId(id: Long): JobEntity?

    @Query("SELECT * FROM jobs WHERE state IN (:states) ORDER BY created_at, id")
    suspend fun inStates(states: List<String>): List<JobEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(job: JobEntity): Long

    @Upsert
    suspend fun save(job: JobEntity)

    @Query("UPDATE jobs SET sheets_done = :done, sheets_total = :total WHERE id = :id")
    suspend fun setProgress(id: Long, done: Int, total: Int)

    @Query("DELETE FROM jobs WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM jobs WHERE state IN (:finished)")
    suspend fun clear(finished: List<String>)
}

@Dao
interface RecentDao {
    @Query("SELECT * FROM recents ORDER BY opened_at DESC LIMIT 100")
    fun latest(): Flow<List<RecentEntity>>

    @Upsert
    suspend fun save(recent: RecentEntity)

    @Query("DELETE FROM recents WHERE document_id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM recents")
    suspend fun clear()
}

@Database(entities = [PrinterEntity::class, JobEntity::class, RecentEntity::class], version = 2, exportSchema = true)
abstract class PrintNestDatabase : RoomDatabase() {
    abstract fun printers(): PrinterDao
    abstract fun jobs(): JobDao
    abstract fun recents(): RecentDao

    companion object {
        /** Version 1.0.21 and older. Printers, jobs and recent files stay as they are. */
        val FROM_1_TO_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE jobs ADD COLUMN can_retry INTEGER NOT NULL DEFAULT 1")
        }
    }
}
