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
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val originalPath: String,
    val processedPath: String? = null,
    val durationMs: Long,
    val sampleRate: Int,
    val bitDepth: Int,
    val channels: Int,
    val presetId: String? = null,
    val aiSummary: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RecordingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RecordingEntity): Long

    @Update
    suspend fun update(entity: RecordingEntity)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(entities = [RecordingEntity::class], version = 1, exportSchema = false)
abstract class StudioDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao

    companion object {
        @Volatile
        private var instance: StudioDatabase? = null

        fun getInstance(context: Context): StudioDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioDatabase::class.java,
                    "kobir_studio.db"
                ).build().also { instance = it }
            }
    }
}

class StudioRepository(private val dao: RecordingDao) {
    val recordings: Flow<List<RecordingEntity>> = dao.observeAll()

    suspend fun getById(id: Long): RecordingEntity? = dao.getById(id)

    suspend fun saveRecording(entity: RecordingEntity): Long = dao.insert(entity)

    suspend fun updateRecording(entity: RecordingEntity) = dao.update(entity)

    suspend fun deleteRecording(entity: RecordingEntity) {
        dao.deleteById(entity.id)
    }
}
