package com.mangaenglish.assistant.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mangaenglish.assistant.data.local.entity.VocabularyEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VocabularyDao {

    @Query("SELECT * FROM vocabulary ORDER BY isMastered ASC, createdAtMillis DESC LIMIT 200")
    fun observeAll(): Flow<List<VocabularyEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: VocabularyEntity): Long

    @Query("UPDATE vocabulary SET isMastered = :isMastered, reviewCount = reviewCount + 1 WHERE id = :id")
    suspend fun recordReview(id: Long, isMastered: Boolean)

    @Query("UPDATE vocabulary SET isMastered = :isMastered WHERE id = :id")
    suspend fun setMastered(id: Long, isMastered: Boolean)

    @Query("DELETE FROM vocabulary WHERE id = :id")
    suspend fun deleteById(id: Long)
}
