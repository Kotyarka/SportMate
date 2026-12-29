package ru.sportsnearby

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert

@Entity(tableName = "events", primaryKeys = ["id"])
internal data class StoredEvent(@Embedded val event: SportEvent, val position: Int)

@Entity(tableName = "catalog")
internal data class StoredCatalog(val filtersJson: String, @PrimaryKey val id: Int = 1)

internal data class CatalogSnapshot(val filtersJson: String, val events: List<SportEvent>)

@Dao
internal abstract class EventDao {
    @Query("SELECT filtersJson FROM catalog WHERE id = 1")
    protected abstract suspend fun filters(): String?

    @Query("SELECT * FROM events ORDER BY position")
    protected abstract suspend fun events(): List<StoredEvent>

    @Query("DELETE FROM events")
    protected abstract suspend fun clearEvents()

    @Insert
    protected abstract suspend fun insertEvents(rows: List<StoredEvent>)

    @Upsert
    protected abstract suspend fun saveCatalog(catalog: StoredCatalog)

    @Transaction
    open suspend fun replace(snapshot: CatalogSnapshot) {
        clearEvents()
        insertEvents(snapshot.events.mapIndexed { index, event -> StoredEvent(event, index) })
        saveCatalog(StoredCatalog(snapshot.filtersJson))
    }

    @Transaction
    open suspend fun read(): CatalogSnapshot? {
        val metadata = filters() ?: return null
        return CatalogSnapshot(metadata, events().map { it.event })
    }
}

@Database(entities = [StoredEvent::class, StoredCatalog::class], version = 1, exportSchema = false)
internal abstract class EventDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao

    companion object {
        @Volatile private var instance: EventDatabase? = null

        fun get(context: Context): EventDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, EventDatabase::class.java, "sportmate.db"
            ).build().also { instance = it }
        }
    }
}
