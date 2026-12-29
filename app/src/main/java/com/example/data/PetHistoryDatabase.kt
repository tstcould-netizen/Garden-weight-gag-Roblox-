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

@Entity(tableName = "pet_calculations")
data class PetCalculationEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val species: String,
    val rarity: String,
    val nickname: String,
    val mutationName: String,
    val currentWeightKg: Double,
    val currentAge: Int,
    val hatchWeightAge1Kg: Double,
    val baseWeightAge0Kg: Double,
    val weightAtAge100Kg: Double,
    val tierName: String,
    val source: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface PetCalculationDao {
    @Query("SELECT * FROM pet_calculations ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PetCalculationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PetCalculationEntity)

    @Query("DELETE FROM pet_calculations WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM pet_calculations")
    suspend fun clearAll()
}

@Database(entities = [PetCalculationEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun petCalculationDao(): PetCalculationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "garden_weight.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class PetHistoryRepository(private val dao: PetCalculationDao) {
    val allEntries: Flow<List<PetCalculationEntity>> = dao.observeAll()

    suspend fun save(entry: PetCalculationEntity) = dao.insert(entry)

    suspend fun deleteById(id: Int) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}
