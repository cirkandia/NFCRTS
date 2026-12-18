package com.nfcrts.app.data.repository

import android.content.Context
import com.nfcrts.app.config.FeatureConfig
import com.nfcrts.app.data.csv.CsvBatchPayload
import com.nfcrts.app.data.csv.CsvExportResult
import com.nfcrts.app.data.csv.CsvExporter
import com.nfcrts.app.data.local.AppDatabase
import com.nfcrts.app.data.local.AppLogEntity
import com.nfcrts.app.data.local.AppPreferences
import com.nfcrts.app.data.local.BatchEntity
import com.nfcrts.app.data.local.BatchEntryEntity
import com.nfcrts.app.data.local.HotNumberEntity
import com.nfcrts.app.data.local.NumberNoteEntity
import com.nfcrts.app.data.local.ScheduledReminderEntity
import com.nfcrts.app.model.ColumnSide
import com.nfcrts.app.model.ColumnSlot
import com.nfcrts.app.model.LogCategory
import com.nfcrts.app.model.LogLevel
import com.nfcrts.app.model.SessionExportPreview
import com.nfcrts.app.reminders.ReminderScheduler
import kotlinx.coroutines.flow.Flow

data class SaveBatchOutcome(
    val batchId: Long,
    val sessionId: Int,
    val pairIndex: Int
)

data class ExportSessionOutcome(
    val csvResult: CsvExportResult,
    val includedActiveLeft: Boolean,
    val includedActiveRight: Boolean,
    val newSessionId: Int
)

class NfcrtsRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val prefs: AppPreferences
) {
    val hotNumbersFlow: Flow<List<HotNumberEntity>> = db.hotNumberDao().observeAll()
    val notesFlow: Flow<List<NumberNoteEntity>> = db.noteDao().observeAll()
    val remindersFlow: Flow<List<ScheduledReminderEntity>> = db.reminderDao().observeAll()
    val logsFlow: Flow<List<AppLogEntity>> = db.logDao().observeRecentLogs()
    val batchesFlow: Flow<List<BatchEntity>> = db.batchDao().observeAllBatches()

    fun isCsvExportEnabled(): Boolean = prefs.isCsvExportEnabled()

    fun setCsvExportEnabled(enabled: Boolean) {
        prefs.setCsvExportEnabled(enabled)
    }

    fun getCurrentSessionId(): Int = prefs.getCurrentSessionId()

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

    /**
     * Guarda una tanda de 6 (0..6) de una columna en la sesión actual al presionar "Siguiente".
     * No genera archivo CSV todavía; acumula las tandas para exportarlas juntas en un solo CSV.
     */
    suspend fun saveColumnBatch(
        side: ColumnSide,
        slots: List<ColumnSlot>,
        sessionId: Int = prefs.getCurrentSessionId()
    ): SaveBatchOutcome {
        val now = System.currentTimeMillis()
        val occupied = slots.filter { it.isOccupied }.sortedBy { it.position }
        val emptyManualSlots = occupied.filter { !it.hasValidManualNumber }

        val allHot = db.hotNumberDao().getAll()
        val hotSet = allHot.map { it.nfcId }.toSet()

        val pairIndex = db.batchDao().countBatchesForSessionSide(sessionId, side.csvCode) + 1

        val batch = BatchEntity(
            sessionId = sessionId,
            pairIndex = pairIndex,
            side = side.csvCode,
            createdAtMillis = now,
            entryCount = occupied.size,
            emptyManualCount = emptyManualSlots.size,
            csvExported = false
        )
        val batchId = db.batchDao().insertBatch(batch)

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

        if (emptyManualSlots.isNotEmpty()) {
            val emptyDesc = emptyManualSlots.joinToString(", ") { "Pos.${it.position}(ID#${it.nfcId})" }
            addLog(
                level = LogLevel.ALERTA,
                category = LogCategory.VACIO,
                batchId = batchId,
                side = side,
                message = "Sesión #$sessionId Tanda #$pairIndex (${side.csvCode}) guardada con campos vacíos: $emptyDesc"
            )
        }

        val idsInColumn = occupied.mapNotNull { it.nfcId }.toSet()
        val hotInColumn = allHot.filter { it.nfcId in idsInColumn }.map { it.nfcId }
        val pendingHot = allHot.filter { !it.scannedInSession }.map { it.nfcId }

        if (hotInColumn.isNotEmpty()) {
            addLog(
                level = LogLevel.ALERTA,
                category = LogCategory.CALIENTE,
                batchId = batchId,
                side = side,
                message = "Números calientes en Sesión #$sessionId Tanda #$pairIndex (${side.csvCode}): ${hotInColumn.joinToString(", ")}"
            )
        }

        addLog(
            level = LogLevel.INFO,
            category = LogCategory.TANDA,
            batchId = batchId,
            side = side,
            message = "Sesión #$sessionId Tanda #$pairIndex (${side.csvCode}) guardada (${occupied.size} tags). Pendientes calientes: ${pendingHot.size}"
        )

        return SaveBatchOutcome(
            batchId = batchId,
            sessionId = sessionId,
            pairIndex = pairIndex
        )
    }

    suspend fun buildSessionExportPreview(
        currentLeftSlots: List<ColumnSlot>,
        currentRightSlots: List<ColumnSlot>
    ): SessionExportPreview {
        val sessionId = prefs.getCurrentSessionId()
        val savedLeft = db.batchDao().countBatchesForSessionSide(sessionId, ColumnSide.LEFT.csvCode)
        val savedRight = db.batchDao().countBatchesForSessionSide(sessionId, ColumnSide.RIGHT.csvCode)

        val occupiedLeft = currentLeftSlots.filter { it.isOccupied }
        val occupiedRight = currentRightSlots.filter { it.isOccupied }

        val activeEmpty = buildList {
            occupiedLeft.filter { !it.hasValidManualNumber }.forEach {
                add("Izq Pos.${it.position} (ID #${it.nfcId})")
            }
            occupiedRight.filter { !it.hasValidManualNumber }.forEach {
                add("Der Pos.${it.position} (ID #${it.nfcId})")
            }
        }

        val totalLeft = savedLeft + if (occupiedLeft.isNotEmpty()) 1 else 0
        val totalRight = savedRight + if (occupiedRight.isNotEmpty()) 1 else 0

        return SessionExportPreview(
            sessionId = sessionId,
            savedLeftBatches = savedLeft,
            savedRightBatches = savedRight,
            activeLeftCount = occupiedLeft.size,
            activeRightCount = occupiedRight.size,
            activeEmptyManualSummary = activeEmpty,
            totalPairsToExport = maxOf(totalLeft, totalRight),
            previewFileName = CsvExporter.buildDatedFileName()
        )
    }

    /**
     * Exporta TODAS las parejas de columnas (tandas previas de la sesión + lo actualmente en pantalla
     * si tiene tags escaneados) dentro de un único archivo CSV fechado en Descargas/NFCRTS/.
     */
    suspend fun exportFullSession(
        currentLeftSlots: List<ColumnSlot>,
        currentRightSlots: List<ColumnSlot>,
        startNewSessionAfterExport: Boolean
    ): ExportSessionOutcome {
        val sessionId = prefs.getCurrentSessionId()
        val enabled = prefs.isCsvExportEnabled()
        if (!enabled) {
            return ExportSessionOutcome(
                csvResult = CsvExportResult.DisabledByConfig,
                includedActiveLeft = false,
                includedActiveRight = false,
                newSessionId = sessionId
            )
        }

        val hasActiveLeft = currentLeftSlots.any { it.isOccupied }
        val hasActiveRight = currentRightSlots.any { it.isOccupied }

        // Incluir las columnas actualmente llenas en pantalla como la última tanda de la sesión
        if (hasActiveLeft) {
            saveColumnBatch(ColumnSide.LEFT, currentLeftSlots, sessionId)
        }
        if (hasActiveRight) {
            saveColumnBatch(ColumnSide.RIGHT, currentRightSlots, sessionId)
        }

        val sessionBatches = db.batchDao().getBatchesForSession(sessionId)
        if (sessionBatches.isEmpty()) {
            return ExportSessionOutcome(
                csvResult = CsvExportResult.NothingToExport,
                includedActiveLeft = false,
                includedActiveRight = false,
                newSessionId = sessionId
            )
        }

        val allHot = db.hotNumberDao().getAll()
        val allAssignedHotIds = allHot.map { it.nfcId }
        val pendingHotIds = allHot.filter { !it.scannedInSession }.map { it.nfcId }

        val earliestBatchMillis = sessionBatches.minOf { it.createdAtMillis } - 3_600_000L
        val sessionLogs = db.logDao().getLogsSince(earliestBatchMillis.coerceAtLeast(0L))

        val entriesByBatchId = sessionBatches.associate { batch ->
            batch.id to db.batchDao().getEntriesForBatch(batch.id)
        }
        val allIdsInSession = entriesByBatchId.values.flatten().map { it.nfcId }.distinct()
        val notesMap = getNotesForIds(allIdsInSession)

        val payloads = sessionBatches.map { batch ->
            val entries = entriesByBatchId[batch.id].orEmpty()
            val idsInThisBatch = entries.map { it.nfcId }.toSet()
            val notInColumn = allAssignedHotIds.filter { it !in idsInThisBatch }
            val batchLogs = sessionLogs.filter { log ->
                log.batchId == batch.id || (log.nfcId != null && log.nfcId in idsInThisBatch) ||
                    (log.batchId == null && (log.side == null || log.side == batch.side))
            }

            CsvBatchPayload(
                batch = batch,
                entries = entries,
                allAssignedHotNumbers = allAssignedHotIds,
                pendingHotNumbers = pendingHotIds,
                hotNumbersNotInColumn = notInColumn,
                notesByNfcId = notesMap,
                relatedLogs = batchLogs
            )
        }

        val csvResult = CsvExporter.exportSessionIfEnabled(
            context = context,
            batches = payloads,
            isEnabled = true
        )

        var nextSessionId = sessionId
        when (csvResult) {
            is CsvExportResult.Exported -> {
                db.batchDao().markSessionCsvExported(sessionId, true)
                addLog(
                    level = LogLevel.INFO,
                    category = LogCategory.CSV,
                    message = "Sesión #$sessionId exportada (${csvResult.batchesIncluded} tandas, ${csvResult.rowsWritten} filas) en ${csvResult.filePath}"
                )
                if (startNewSessionAfterExport) {
                    nextSessionId = prefs.incrementSessionId()
                }
            }
            is CsvExportResult.Failed -> {
                addLog(
                    level = LogLevel.ALERTA,
                    category = LogCategory.CSV,
                    message = "Error al exportar CSV de Sesión #$sessionId: ${csvResult.errorMessage}"
                )
            }
            else -> Unit
        }

        return ExportSessionOutcome(
            csvResult = csvResult,
            includedActiveLeft = hasActiveLeft,
            includedActiveRight = hasActiveRight,
            newSessionId = nextSessionId
        )
    }
}
