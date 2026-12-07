package com.example.callerid.cache

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CallerCacheDao {
    @Query("SELECT * FROM caller_cache WHERE e164Number = :e164Number LIMIT 1")
    suspend fun getByNumber(e164Number: String): CallerCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: CallerCacheEntity)

    @Query("DELETE FROM caller_cache WHERE e164Number = :e164Number")
    suspend fun deleteByNumber(e164Number: String)

    @Query("DELETE FROM caller_cache WHERE cachedAtMillis < :cutoffMillis")
    suspend fun deleteExpired(cutoffMillis: Long)
}

@Dao
interface BlockedNumberDao {
    @Query("SELECT EXISTS(SELECT 1 FROM blocked_numbers WHERE e164Number = :e164Number)")
    suspend fun isBlocked(e164Number: String): Boolean

    @Query("SELECT * FROM blocked_numbers ORDER BY blockedAtMillis DESC")
    fun observeAllBlocked(): Flow<List<BlockedNumberEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun block(entry: BlockedNumberEntity)

    @Query("DELETE FROM blocked_numbers WHERE e164Number = :e164Number")
    suspend fun unblock(e164Number: String)
}
