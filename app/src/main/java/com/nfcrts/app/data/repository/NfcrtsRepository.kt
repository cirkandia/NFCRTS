package com.nfcrts.app.data.repository

import android.content.Context
import com.nfcrts.app.config.FeatureConfig
import com.nfcrts.app.data.csv.CsvBatchPayload
import com.nfcrts.app.data.csv.CsvExportResult
import com.nfcrts.app.data.csv.CsvExporter
import com.nfcrts.app.data.local.AppDatabase
import com.nfcrts.app.data.local.AppLogEntity
import com.nfcrts.app.data.local.BatchEntity
import com.nfcrts.app.data.local.BatchEntryEntity
import com.nfcrts.app.data.local.HotNumberEntity
import com.nfcrts.app.data.local.NumberNoteEntity
import com.nfcrts.app.data.local.ScheduledReminderEntity
import com.nfcrts.app.model.ColumnSide
import com.nfcrts.app.model.ColumnSlot
import com.nfcrts.app.model.LogCategory
import com.nfcrts.app.model.LogLevel
import com.nfcrts.app.reminders.ReminderScheduler
import kotlinx.coroutines.flow.Flow

data class DispatchBatchOutcome(
    val batchId: Long,
    val pairIndex: Int,
    val csvResult: CsvExportResult
)

class NfcrtsRepository(
    private val context: Context,
    private val db: AppDatabase
) {
    val hotNumbersFlow: Flow<List<HotNumberEntity>> = db.hotNumberDao().observeAll()
    val notesFlow: Flow<List<NumberNoteEntity>> = db.noteDao().observeAll()
    val remindersFlow: Flow<List<ScheduledReminderEntity>> = db.reminderDao().observeAll()
    val logsFlow: Flow<List<AppLogEntity>> = db.logDao().observeRecentLogs()
    val batchesFlow: Flow<List<BatchEntity>> = db.batchDao().observeAllBatches()

    suspend fun addLog(
        level: LogLevel,
        category: LogCategory,
        message: String,
        nfcId: Int? = null,
        batchId: Long? = null,
        side: ColumnSide? = null
    ) {
        db.logDao().insert(
            AppLogEntity(
                timestampMillis = System.currentTimeMillis(),
                level = level.name,
                category = category.name,
                nfcId = nfcId,
                batchId = batchId,
                side = side?.csvCode,
                message = message
            )
        )
    }

    suspend fun clearLogs() {
        db.logDao().clearAll()
    }

    suspend fun addHotNumbers(ids: List<Int>) {
        val now = System.currentTimeMillis()
        val valid = ids.filter { it in FeatureConfig.MIN_TAG_ID..FeatureConfig.MAX_TAG_ID }.distinct()
        if (valid.isEmpty()) return
        db.hotNumberDao().insertAll(valid.map { HotNumberEntity(nfcId = it, addedAtMillis = now) })
        addLog(
            level = LogLevel.INFO,
            category = LogCategory.CALIENTE,
            message = "Agregados a lista caliente: ${valid.joinToString(", ")}"
        )
    }

    suspend fun removeHotNumber(nfcId: Int) {
        db.hotNumberDao().deleteById(nfcId)
        addLog(
            level = LogLevel.INFO,
            category = LogCategory.CALIENTE,
            nfcId = nfcId,
            message = "Eliminado ID #$nfcId de lista caliente"
        )
    }

    suspend fun resetHotSessionStatus() {
        db.hotNumberDao().resetSessionFlags()
        addLog(
            level = LogLevel.INFO,
            category = LogCategory.CALIENTE,
            message = "Estado de sesión de números calientes reiniciado a pendiente"
        )
    }

    suspend fun markHotNumberScannedIfListed(nfcId: Int): Boolean {
        val hotList = db.hotNumberDao().getAll()
        val match = hotList.any { it.nfcId == nfcId }
        if (match) {
            db.hotNumberDao().markScanned(nfcId, System.currentTimeMillis())
        }
        return match
    }

    suspend fun getAllHotNumbers(): List<HotNumberEntity> = db.hotNumberDao().getAll()

    suspend fun addNote(nfcId: Int, content: String) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        db.noteDao().insert(
            NumberNoteEntity(
                nfcId = nfcId,
                content = trimmed,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        addLog(
            level = LogLevel.INFO,
            category = LogCategory.NOTA,
            nfcId = nfcId,
            message = "Nota agregada a ID #$nfcId: $trimmed"
        )
    }

    suspend fun deleteNote(noteId: Long) {
        db.noteDao().deleteById(noteId)
    }

    suspend fun getNotesForIds(nfcIds: List<Int>): Map<Int, List<String>> {
        if (nfcIds.isEmpty()) return emptyMap()
        return db.noteDao().getByNfcIds(nfcIds)
            .groupBy { it.nfcId }
            .mapValues { (_, list) -> list.map { it.content } }
    }

    suspend fun scheduleReminder(
        nfcId: Int,
        title: String,
        message: String,
        delayMinutes: Long
    ) {
        val safeDelay = delayMinutes.coerceAtLeast(1L)
        val now = System.currentTimeMillis()
        val scheduledAt = now + safeDelay * 60_000L
        val workId = ReminderScheduler.scheduleReminder(
            context = context,
            nfcId = nfcId,
            title = title.ifBlank { "Revisión ID #$nfcId" },
            message = message.ifBlank { "Evento agendado para el número $nfcId" },
            delayMinutes = safeDelay
        )
        db.reminderDao().insert(
            ScheduledReminderEntity(
                nfcId = nfcId,
                title = title.ifBlank { "Revisión ID #$nfcId" },
                message = message.ifBlank { "Evento agendado para el número $nfcId" },
                scheduledAtMillis = scheduledAt,
                workRequestId = workId.toString(),
                createdAtMillis = now
            )
        )
        addLog(
            level = LogLevel.INFO,
            category = LogCategory.EVENTO,
            nfcId = nfcId,
            message = "Evento agendado en $safeDelay min para ID #$nfcId: $title"
        )
    }

    suspend fun deleteReminder(reminder: ScheduledReminderEntity) {
        ReminderScheduler.cancelReminder(context, reminder.workRequestId)
        db.reminderDao().deleteById(reminder.id)
    }

    suspend fun dispatchColumnBatch(
        side: ColumnSide,
        slots: List<ColumnSlot>,
        columnStartedAtMillis: Long
    ): DispatchBatchOutcome {
        val now = System.currentTimeMillis()
        val occupied = slots.filter { it.isOccupied }.sortedBy { it.position }
        val emptyManualSlots = occupied.filter { !it.hasValidManualNumber }

        val allHot = db.hotNumberDao().getAll()
        val hotSet = allHot.map { it.nfcId }.toSet()

        // Pair index incrementa por lado para emparejar Tanda #1 IZQ con Tanda #1 DER, etc.
        val pairIndex = db.batchDao().countBatchesForSide(side.csvCode) + 1

        val batch = BatchEntity(
            pairIndex = pairIndex,
            side = side.csvCode,
            createdAtMillis = now,
            entryCount = occupied.size,
            emptyManualCount = emptyManualSlots.size,
            csvExported = false
        )
        val batchId = db.batchDao().insertBatch(batch)
        val savedBatch = batch.copy(id = batchId)

        val entries = occupied.map { slot ->
            val nfcId = slot.nfcId!!
            BatchEntryEntity(
                batchId = batchId,
                side = side.csvCode,
                position = slot.position,
                nfcId = nfcId,
                manualValue = slot.parsedManualDouble(),
                manualValueRaw = slot.manualValue.trim(),
                futureField = slot.futureField.trim(),
                wasHotNumber = nfcId in hotSet,
                tagUid = slot.tagUid,
                scannedAtMillis = slot.scannedAtMillis ?: now
            )
        }
        if (entries.isNotEmpty()) {
            db.batchDao().insertEntries(entries)
        }

        // Registrar alerta de alta relevancia si quedaron campos manuales vacíos
        if (emptyManualSlots.isNotEmpty()) {
            val emptyDesc = emptyManualSlots.joinToString(", ") { "Pos.${it.position}(ID#${it.nfcId})" }
            addLog(
                level = LogLevel.ALERTA,
                category = LogCategory.VACIO,
                batchId = batchId,
                side = side,
                message = "Tanda #$pairIndex (${side.csvCode}) cerrada con campos manuales vacíos: $emptyDesc"
            )
        }

        // Registrar info de números calientes detectados y pendientes
        val idsInColumn = occupied.mapNotNull { it.nfcId }.toSet()
        val hotInColumn = allHot.filter { it.nfcId in idsInColumn }.map { it.nfcId }
        val hotNotInColumn = allHot.filter { it.nfcId !in idsInColumn }.map { it.nfcId }
        val pendingHot = allHot.filter { !it.scannedInSession }.map { it.nfcId }

        if (hotInColumn.isNotEmpty()) {
            addLog(
                level = LogLevel.ALERTA,
                category = LogCategory.CALIENTE,
                batchId = batchId,
                side = side,
                message = "Números calientes en Tanda #$pairIndex (${side.csvCode}): ${hotInColumn.joinToString(", ")}"
            )
        }

        addLog(
            level = LogLevel.INFO,
            category = LogCategory.TANDA,
            batchId = batchId,
            side = side,
            message = "Tanda #$pairIndex (${side.csvCode}) guardada (${occupied.size} tags). Calientes pendientes: ${pendingHot.size}"
        )

        val notesMap = getNotesForIds(idsInColumn.toList())
        val relatedLogs = db.logDao().getLogsSince(columnStartedAtMillis)

        val csvResult = CsvExporter.exportBatchIfEnabled(
            context = context,
            payload = CsvBatchPayload(
                batch = savedBatch,
                entries = entries,
                allAssignedHotNumbers = allHot.map { it.nfcId },
                pendingHotNumbers = pendingHot,
                hotNumbersNotInColumn = hotNotInColumn,
                notesByNfcId = notesMap,
                relatedLogs = relatedLogs
            )
        )

        when (csvResult) {
            is CsvExportResult.Exported -> {
                db.batchDao().markCsvExported(batchId, true)
                addLog(
                    level = LogLevel.INFO,
                    category = LogCategory.CSV,
                    batchId = batchId,
                    side = side,
                    message = "CSV actualizado (${csvResult.rowsWritten} filas) en ${csvResult.filePath}"
                )
            }
            is CsvExportResult.Failed -> addLog(
                level = LogLevel.ALERTA,
                category = LogCategory.CSV,
                batchId = batchId,
                side = side,
                message = "Error al exportar CSV: ${csvResult.errorMessage}"
            )
            CsvExportResult.DisabledByConfig -> {
                // Silencioso por configuración (ENABLE_CSV_EXPORT = false)
            }
        }

        return DispatchBatchOutcome(
            batchId = batchId,
            pairIndex = pairIndex,
            csvResult = csvResult
        )
    }
}
