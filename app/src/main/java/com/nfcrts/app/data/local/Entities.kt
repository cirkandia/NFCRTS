package com.nfcrts.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "batches")
data class BatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Int = 1,
    val pairIndex: Int,
    val side: String, // "IZQUIERDA" o "DERECHA"
    val createdAtMillis: Long,
    val entryCount: Int,
    val emptyManualCount: Int,
    val csvExported: Boolean
)

@Entity(
    tableName = "batch_entries",
    foreignKeys = [
        ForeignKey(
            entity = BatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["batchId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("batchId"), Index("nfcId")]
)
data class BatchEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: Long,
    val side: String,
    val position: Int, // 1..6 ubicación física
    val nfcId: Int,
    val manualValue: Double?,
    val manualValueRaw: String,
    val futureField: String,
    val wasHotNumber: Boolean,
    val tagUid: String?,
    val scannedAtMillis: Long
)

@Entity(tableName = "hot_numbers")
data class HotNumberEntity(
    @PrimaryKey val nfcId: Int,
    val addedAtMillis: Long,
    val scannedInSession: Boolean = false,
    val lastScannedAtMillis: Long? = null
)

@Entity(
    tableName = "number_notes",
    indices = [Index("nfcId")]
)
data class NumberNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nfcId: Int,
    val content: String,
    val createdAtMillis: Long
)

@Entity(
    tableName = "scheduled_reminders",
    indices = [Index("nfcId")]
)
data class ScheduledReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nfcId: Int,
    val title: String,
    val message: String,
    val scheduledAtMillis: Long,
    val workRequestId: String,
    val createdAtMillis: Long,
    val completed: Boolean = false
)

@Entity(
    tableName = "app_logs",
    indices = [Index("timestampMillis"), Index("nfcId"), Index("batchId")]
)
data class AppLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val level: String, // INFO, WARN, ALERTA
    val category: String,
    val nfcId: Int? = null,
    val batchId: Long? = null,
    val side: String? = null,
    val message: String
)
