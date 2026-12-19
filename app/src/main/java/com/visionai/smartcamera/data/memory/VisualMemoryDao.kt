package com.visionai.smartcamera.data.memory

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VisualMemoryDao {

    @Query("SELECT * FROM visual_memory_records ORDER BY timestampMs DESC, id DESC")
    fun observeAllNewest(): Flow<List<VisualMemoryRecord>>

    @Query("SELECT * FROM visual_memory_records ORDER BY timestampMs ASC, id ASC")
    fun observeAllOldest(): Flow<List<VisualMemoryRecord>>

    @Query("SELECT * FROM visual_memory_records ORDER BY timestampMs DESC, id DESC")
    suspend fun getAllSnapshot(): List<VisualMemoryRecord>

    @Query("SELECT * FROM visual_memory_records WHERE timestampMs < :cutoffMs")
    suspend fun getRecordsOlderThan(cutoffMs: Long): List<VisualMemoryRecord>

    @Query("SELECT * FROM visual_memory_records WHERE id IN (:ids)")
    suspend fun getRecordsByIds(ids: List<Long>): List<VisualMemoryRecord>

    @Query("SELECT * FROM visual_memory_records WHERE id = :id LIMIT 1")
    suspend fun getRecordById(id: Long): VisualMemoryRecord?

    @Query("SELECT COUNT(*) FROM visual_memory_records")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: VisualMemoryRecord): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<VisualMemoryRecord>): List<Long>

    @Query("DELETE FROM visual_memory_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM visual_memory_records WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM visual_memory_records WHERE timestampMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int
}
