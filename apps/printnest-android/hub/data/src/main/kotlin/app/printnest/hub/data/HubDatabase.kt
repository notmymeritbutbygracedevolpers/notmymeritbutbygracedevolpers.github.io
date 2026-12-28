package app.printnest.hub.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** One record of the hub, in the same words as its row in the Google Sheet. [waiting] is true until the sheet has it too. */
@Entity(tableName = "kept", indices = [Index("waiting")])
data class KeptRow(
    @PrimaryKey val id: String, @ColumnInfo(name = "sheet") val sheet: String, val changed: Long, val gone: Boolean, val cells: String, val waiting: Boolean,
)

@Dao
interface KeptDao {
    @Query("SELECT * FROM kept WHERE gone = 0")
    suspend fun all(): List<KeptRow>

    @Query("SELECT * FROM kept WHERE id = :id")
    suspend fun byId(id: String): KeptRow?

    @Query("SELECT * FROM kept WHERE waiting = 1 ORDER BY changed LIMIT :most")
    suspend fun waiting(most: Int): List<KeptRow>

    @Query("SELECT COUNT(*) FROM kept WHERE waiting = 1")
    suspend fun countWaiting(): Int

    @Upsert
    suspend fun save(rows: List<KeptRow>)

    /** A record that was changed again meanwhile has another time, and stays in the queue. */
    @Query("UPDATE kept SET waiting = 0 WHERE id = :id AND changed = :changed")
    suspend fun sent(id: String, changed: Long)

    /** A new sheet knows nothing yet. */
    @Query("UPDATE kept SET waiting = 1")
    suspend fun sendAll()
}

@Database(entities = [KeptRow::class], version = 1, exportSchema = true)
abstract class HubDatabase : RoomDatabase() {
    abstract fun kept(): KeptDao
}

@Module
@InstallIn(SingletonComponent::class)
object HubDatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): HubDatabase = Room.databaseBuilder(context, HubDatabase::class.java, "hub.db").build()

    @Provides
    fun kept(database: HubDatabase): KeptDao = database.kept()
}
