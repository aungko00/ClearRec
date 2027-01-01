package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "media_metadata")
data class MediaMetadataEntity(
    @PrimaryKey val uriString: String,
    val isFavorite: Boolean = false,
    val trashedAtMs: Long? = null
)

@Dao
interface MediaMetadataDao {
    @Query("SELECT * FROM media_metadata")
    fun observeAll(): Flow<List<MediaMetadataEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MediaMetadataEntity)

    @Query("DELETE FROM media_metadata WHERE uriString = :uriString")
    suspend fun deleteByUri(uriString: String)

    @Query("DELETE FROM media_metadata WHERE trashedAtMs IS NOT NULL")
    suspend fun clearAllTrash()

    @Query("SELECT * FROM media_metadata WHERE trashedAtMs IS NOT NULL AND trashedAtMs <= :cutoffMs")
    suspend fun getExpiredTrash(cutoffMs: Long): List<MediaMetadataEntity>
}

@Database(entities = [MediaMetadataEntity::class], version = 1, exportSchema = false)
abstract class ClearRecDatabase : RoomDatabase() {
    abstract fun mediaMetadataDao(): MediaMetadataDao

    companion object {
        @Volatile
        private var INSTANCE: ClearRecDatabase? = null

        fun getInstance(context: Context): ClearRecDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ClearRecDatabase::class.java,
                    "clearrec_meta.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class MediaMetadataRepository(private val dao: MediaMetadataDao) {
    val metadataFlow: Flow<List<MediaMetadataEntity>> = dao.observeAll()

    suspend fun setFavorite(uriString: String, isFavorite: Boolean, currentTrashedAt: Long?) {
        dao.upsert(MediaMetadataEntity(uriString, isFavorite, currentTrashedAt))
    }

    suspend fun moveToTrash(uriString: String, isFavorite: Boolean) {
        dao.upsert(MediaMetadataEntity(uriString, isFavorite, System.currentTimeMillis()))
    }

    suspend fun restoreFromTrash(uriString: String, isFavorite: Boolean) {
        dao.upsert(MediaMetadataEntity(uriString, isFavorite, null))
    }

    suspend fun removeMetadata(uriString: String) {
        dao.deleteByUri(uriString)
    }

    suspend fun clearTrashMetadata() {
        dao.clearAllTrash()
    }

    suspend fun getExpiredTrash(cutoffMs: Long): List<MediaMetadataEntity> {
        return dao.getExpiredTrash(cutoffMs)
    }

    companion object {
        const val TRASH_RETENTION_DAYS = 30
        const val TRASH_RETENTION_MS = TRASH_RETENTION_DAYS * 24L * 60L * 60L * 1000L
    }
}
