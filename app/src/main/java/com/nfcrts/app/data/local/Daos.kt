package com.nfcrts.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BatchDao {
    @Insert
    suspend fun insertBatch(batch: BatchEntity): Long

    @Insert
    suspend fun insertEntries(entries: List<BatchEntryEntity>)

    @Query("SELECT COUNT(*) FROM batches WHERE sessionId = :sessionId AND side = :side")
    suspend fun countBatchesForSessionSide(sessionId: Int, side: String): Int

    @Query("SELECT * FROM batches WHERE sessionId = :sessionId ORDER BY pairIndex ASC, side DESC, createdAtMillis ASC")
    suspend fun getBatchesForSession(sessionId: Int): List<BatchEntity>

    @Query("SELECT * FROM batches ORDER BY createdAtMillis DESC")
    fun observeAllBatches(): Flow<List<BatchEntity>>

    @Query("SELECT * FROM batch_entries WHERE batchId = :batchId ORDER BY position ASC")
    suspend fun getEntriesForBatch(batchId: Long): List<BatchEntryEntity>

    @Query("UPDATE batches SET csvExported = :exported WHERE sessionId = :sessionId")
    suspend fun markSessionCsvExported(sessionId: Int, exported: Boolean)
}

@Dao
interface HotNumberDao {
    @Query("SELECT * FROM hot_numbers ORDER BY nfcId ASC")
    fun observeAll(): Flow<List<HotNumberEntity>>

    @Query("SELECT * FROM hot_numbers ORDER BY nfcId ASC")
    suspend fun getAll(): List<HotNumberEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<HotNumberEntity>)

    @Query("DELETE FROM hot_numbers WHERE nfcId = :nfcId")
    suspend fun deleteById(nfcId: Int)

    @Query("DELETE FROM hot_numbers")
    suspend fun deleteAll()

    @Query("UPDATE hot_numbers SET scannedInSession = 1, lastScannedAtMillis = :timestamp WHERE nfcId = :nfcId")
    suspend fun markScanned(nfcId: Int, timestamp: Long)

    @Query("UPDATE hot_numbers SET scannedInSession = 0, lastScannedAtMillis = NULL")
    suspend fun resetSessionFlags()
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM number_notes ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<NumberNoteEntity>>

    @Query("SELECT * FROM number_notes WHERE nfcId = :nfcId ORDER BY createdAtMillis DESC")
    suspend fun getByNfcId(nfcId: Int): List<NumberNoteEntity>

    @Query("SELECT * FROM number_notes WHERE nfcId IN (:nfcIds) ORDER BY createdAtMillis DESC")
    suspend fun getByNfcIds(nfcIds: List<Int>): List<NumberNoteEntity>

    @Insert
    suspend fun insert(note: NumberNoteEntity): Long

    @Query("DELETE FROM number_notes WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM scheduled_reminders ORDER BY scheduledAtMillis ASC")
    fun observeAll(): Flow<List<ScheduledReminderEntity>>

    @Insert
    suspend fun insert(reminder: ScheduledReminderEntity): Long

    @Query("UPDATE scheduled_reminders SET completed = 1 WHERE workRequestId = :workRequestId")
    suspend fun markCompletedByWorkId(workRequestId: String)

    @Query("DELETE FROM scheduled_reminders WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface LogDao {
    @Query("SELECT * FROM app_logs ORDER BY timestampMillis DESC LIMIT 500")
    fun observeRecentLogs(): Flow<List<AppLogEntity>>

    @Query("SELECT * FROM app_logs WHERE timestampMillis >= :sinceMillis ORDER BY timestampMillis ASC")
    suspend fun getLogsSince(sinceMillis: Long): List<AppLogEntity>

    @Insert
    suspend fun insert(log: AppLogEntity): Long

    @Query("DELETE FROM app_logs")
    suspend fun clearAll()
}
