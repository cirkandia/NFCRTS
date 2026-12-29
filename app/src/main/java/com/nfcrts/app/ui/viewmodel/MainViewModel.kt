package com.nfcrts.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nfcrts.app.data.csv.CsvExportResult
import com.nfcrts.app.data.local.AppDatabase
import com.nfcrts.app.data.local.AppLogEntity
import com.nfcrts.app.data.local.AppPreferences
import com.nfcrts.app.data.local.BatchEntity
import com.nfcrts.app.data.local.HotNumberEntity
import com.nfcrts.app.data.local.NumberNoteEntity
import com.nfcrts.app.data.local.ScheduledReminderEntity
import com.nfcrts.app.data.repository.NfcrtsRepository
import com.nfcrts.app.model.ColumnReviewSummary
import com.nfcrts.app.model.ColumnSide
import com.nfcrts.app.model.ColumnSlot
import com.nfcrts.app.model.HotMatchInfo
import com.nfcrts.app.model.LogCategory
import com.nfcrts.app.model.LogLevel
import com.nfcrts.app.model.NfcScanPayload
import com.nfcrts.app.model.QueueInsertResult
import com.nfcrts.app.model.ScanOverlayState
import com.nfcrts.app.model.ScanQueueEngine
import com.nfcrts.app.model.SessionExportPreview
import com.nfcrts.app.nfc.NfcTagParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppScreen {
    MAIN,
    HOTLIST,
    LOGS,
    CONFIG
}

enum class HapticSignal {
    SCAN_OK,
    WARNING
}

data class MainUiState(
    val currentScreen: AppScreen = AppScreen.MAIN,
    val activeSide: ColumnSide = ColumnSide.LEFT,
    val leftSlots: List<ColumnSlot> = ScanQueueEngine.emptyColumn(),
    val rightSlots: List<ColumnSlot> = ScanQueueEngine.emptyColumn(),
    val overlay: ScanOverlayState? = null,
    val reviewDialog: ColumnReviewSummary? = null,
    val exportDialog: SessionExportPreview? = null,
    val keypadTarget: Pair<ColumnSide, Int>? = null,
    val notesDialogSide: ColumnSide? = null,
    val notesDialogInitialId: Int? = null,
    val reminderDialogSide: ColumnSide? = null,
    val reminderDialogInitialId: Int? = null,
    val statusMessage: String? = null,
    val nfcAvailable: Boolean = true,
    val nfcEnabled: Boolean = true,
    val csvExportEnabled: Boolean = false,
    val currentSessionId: Int = 1
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AppPreferences(application.applicationContext)
    private val repository = NfcrtsRepository(
        context = application.applicationContext,
        db = AppDatabase.getInstance(application.applicationContext),
        prefs = prefs
    )

    private val _uiState = MutableStateFlow(
        MainUiState(
            csvExportEnabled = repository.isCsvExportEnabled(),
            currentSessionId = repository.getCurrentSessionId()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _hapticEvents = MutableSharedFlow<HapticSignal>(extraBufferCapacity = 4)
    val hapticEvents: SharedFlow<HapticSignal> = _hapticEvents.asSharedFlow()

    val hotNumbers: StateFlow<List<HotNumberEntity>> = repository.hotNumbersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val notes: StateFlow<List<NumberNoteEntity>> = repository.notesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reminders: StateFlow<List<ScheduledReminderEntity>> = repository.remindersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val logs: StateFlow<List<AppLogEntity>> = repository.logsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val batches: StateFlow<List<BatchEntity>> = repository.batchesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var overlayDismissJob: Job? = null
    private var lastPhysicalUid: String? = null
    private var lastPhysicalScanMillis: Long = 0L

    fun setNfcStatus(available: Boolean, enabled: Boolean) {
        _uiState.update { it.copy(nfcAvailable = available, nfcEnabled = enabled) }
    }

    fun setCsvExportEnabled(enabled: Boolean) {
        repository.setCsvExportEnabled(enabled)
        _uiState.update {
            it.copy(
                csvExportEnabled = enabled,
                statusMessage = if (enabled) "Exportación CSV activada" else "Exportación CSV desactivada"
            )
        }
        viewModelScope.launch {
            repository.addLog(
                level = LogLevel.INFO,
                category = LogCategory.SISTEMA,
                message = "Exportación CSV cambiada en Config a: ${if (enabled) "ACTIVADA" else "DESACTIVADA"}"
            )
        }
    }

    fun navigateTo(screen: AppScreen) {
        _uiState.update { it.copy(currentScreen = screen) }
    }

    fun selectActiveSide(side: ColumnSide) {
        _uiState.update { it.copy(activeSide = side) }
    }

    fun slotsFor(side: ColumnSide): List<ColumnSlot> {
        val state = _uiState.value
        return if (side == ColumnSide.LEFT) state.leftSlots else state.rightSlots
    }

    fun allActiveOccupiedIds(prioritizeSide: ColumnSide): List<Int> {
        val state = _uiState.value
        val first = if (prioritizeSide == ColumnSide.LEFT) state.leftSlots else state.rightSlots
        val second = if (prioritizeSide == ColumnSide.LEFT) state.rightSlots else state.leftSlots
        return (first.mapNotNull { it.nfcId } + second.mapNotNull { it.nfcId }).distinct()
    }

    fun onNfcTagScanned(payload: NfcScanPayload) {
        val now = System.currentTimeMillis()
        if (payload.uidHex.isNotBlank() && payload.uidHex != "SIMULADO") {
            if (payload.uidHex == lastPhysicalUid && (now - lastPhysicalScanMillis) < 800L) {
                return
            }
            lastPhysicalUid = payload.uidHex
            lastPhysicalScanMillis = now
        }

        val state = _uiState.value
        val result = ScanQueueEngine.insertScannedId(
            activeSide = state.activeSide,
            leftSlots = state.leftSlots,
            rightSlots = state.rightSlots,
            nfcId = payload.nfcId,
            tagUid = payload.uidHex
        )

        when (result) {
            is QueueInsertResult.Inserted -> {
                _uiState.update {
                    it.copy(
                        leftSlots = result.updatedLeft,
                        rightSlots = result.updatedRight
                    )
                }
                val isHotNow = hotNumbers.value.any { it.nfcId == payload.nfcId }
                val positionSubtitle = "${result.side.label} · Posición ${result.position}"
                showOverlay(
                    title = payload.nfcId.toString(),
                    subtitle = positionSubtitle,
                    isWarning = false,
                    isHotNumber = isHotNow
                )
                _hapticEvents.tryEmit(if (isHotNow) HapticSignal.WARNING else HapticSignal.SCAN_OK)

                viewModelScope.launch {
                    val isHot = repository.markHotNumberScannedIfListed(payload.nfcId)
                    if (isHot && !isHotNow) {
                        showOverlay(
                            title = payload.nfcId.toString(),
                            subtitle = positionSubtitle,
                            isWarning = false,
                            isHotNumber = true
                        )
                        _hapticEvents.tryEmit(HapticSignal.WARNING)
                    }
                    repository.addLog(
                        level = if (isHot) LogLevel.ALERTA else LogLevel.INFO,
                        category = LogCategory.SCAN,
                        nfcId = payload.nfcId,
                        side = result.side,
                        message = "Escaneado ID #${payload.nfcId} (${payload.tagType}) en ${result.side.csvCode} Pos.${result.position}" +
                            if (isHot) " [ALERTA: Número caliente]" else ""
                    )
                }
            }

            is QueueInsertResult.DuplicateBlocked -> {
                val msg = "ID #${result.nfcId} ya está en ${result.existingSide.label} Pos.${result.existingPosition}"
                showOverlay(
                    title = "DUPLICADO",
                    subtitle = msg,
                    isWarning = true
                )
                _hapticEvents.tryEmit(HapticSignal.WARNING)
                _uiState.update { it.copy(statusMessage = "Duplicado bloqueado: $msg") }

                viewModelScope.launch {
                    repository.addLog(
                        level = LogLevel.WARN,
                        category = LogCategory.DUPLICADO,
                        nfcId = result.nfcId,
                        side = state.activeSide,
                        message = "Lectura duplicada bloqueada: $msg"
                    )
                }
            }

            is QueueInsertResult.ColumnFull -> {
                val msg = "${result.side.label} llena (6/6). Pulsa Siguiente o cambia de columna."
                showOverlay(
                    title = "LLENA (6/6)",
                    subtitle = result.side.label,
                    isWarning = true
                )
                _hapticEvents.tryEmit(HapticSignal.WARNING)
                _uiState.update { it.copy(statusMessage = msg) }

                viewModelScope.launch {
                    repository.addLog(
                        level = LogLevel.WARN,
                        category = LogCategory.SCAN,
                        nfcId = payload.nfcId,
                        side = result.side,
                        message = "Intento de escaneo con columna llena (${result.side.csvCode}) para ID #${payload.nfcId}"
                    )
                }
            }

            is QueueInsertResult.InvalidId -> {
                onNfcReadError("ID ${result.nfcId} fuera de rango (0-800)", payload.uidHex)
            }
        }
    }

    fun onNfcReadError(reason: String, uidHex: String) {
        showOverlay(
            title = "ERROR NFC",
            subtitle = reason,
            isWarning = true
        )
        _hapticEvents.tryEmit(HapticSignal.WARNING)
        _uiState.update { it.copy(statusMessage = reason) }

        viewModelScope.launch {
            repository.addLog(
                level = LogLevel.WARN,
                category = LogCategory.SCAN,
                side = _uiState.value.activeSide,
                message = "Lectura inválida${if (uidHex.isNotBlank()) " [UID $uidHex]" else ""}: $reason"
            )
        }
    }

    fun simulateScan(rawText: String) {
        val parsed = NfcTagParser.parseIdFromText(rawText)
        parsed.fold(
            onSuccess = { id ->
                onNfcTagScanned(
                    NfcScanPayload(
                        nfcId = id,
                        rawText = rawText.trim(),
                        uidHex = "SIMULADO",
                        tagType = "SIMULADOR"
                    )
                )
            },
            onFailure = { err ->
                onNfcReadError(err.message ?: "ID inválido", "SIMULADO")
            }
        )
    }

    fun openKeypad(side: ColumnSide, position: Int) {
        val slot = slotsFor(side).firstOrNull { it.position == position } ?: return
        if (!slot.isOccupied) {
            selectActiveSide(side)
            return
        }
        _uiState.update { it.copy(activeSide = side, keypadTarget = side to position) }
    }

    fun dismissKeypad() {
        _uiState.update { it.copy(keypadTarget = null) }
    }

    fun saveKeypadValue(value: String) {
        val (side, position) = _uiState.value.keypadTarget ?: return
        updateManualValue(side, position, value)
        _uiState.update { it.copy(keypadTarget = null) }
    }

    fun updateManualValue(side: ColumnSide, position: Int, rawInput: String) {
        val filtered = sanitizeDecimalInput(rawInput)
        updateSlot(side, position) { it.copy(manualValue = filtered) }
    }

    fun updateFutureField(side: ColumnSide, position: Int, value: String) {
        updateSlot(side, position) { it.copy(futureField = value.take(24)) }
    }

    fun clearSingleSlot(side: ColumnSide, position: Int) {
        val removedId = slotsFor(side).firstOrNull { it.position == position }?.nfcId
        updateSlot(side, position) { ColumnSlot(position = position) }
        if (removedId != null) {
            viewModelScope.launch {
                repository.addLog(
                    level = LogLevel.INFO,
                    category = LogCategory.SCAN,
                    nfcId = removedId,
                    side = side,
                    message = "Removido manualmente ID #$removedId de ${side.csvCode} Pos.$position"
                )
            }
        }
    }

    fun dismissOverlay() {
        overlayDismissJob?.cancel()
        _uiState.update { it.copy(overlay = null) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun showStatusMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    /**
     * Botón verde "Siguiente": abre revisión de columna (vacíos + info de números calientes)
     * para guardar esa tanda de 6 en la sesión actual y vaciar la columna.
     */
    fun requestColumnNext(side: ColumnSide) {
        viewModelScope.launch {
            val slots = slotsFor(side)
            val occupied = slots.filter { it.isOccupied }.sortedBy { it.position }
            val emptyManualPositions = occupied
                .filter { !it.hasValidManualNumber }
                .map { it.position }

            val allHot = repository.getAllHotNumbers()
            val hotIds = allHot.map { it.nfcId }.toSet()
            val idsInColumn = occupied.mapNotNull { it.nfcId }
            val notesMap = repository.getNotesForIds(idsInColumn)

            val hotMatches = occupied
                .filter { it.nfcId != null && it.nfcId in hotIds }
                .map { slot ->
                    val id = slot.nfcId!!
                    HotMatchInfo(
                        nfcId = id,
                        position = slot.position,
                        notes = notesMap[id].orEmpty()
                    )
                }

            val hotNotInColumn = allHot
                .map { it.nfcId }
                .filter { it !in idsInColumn }

            val pendingHot = allHot
                .filter { !it.scannedInSession }
                .map { it.nfcId }

            _uiState.update {
                it.copy(
                    reviewDialog = ColumnReviewSummary(
                        side = side,
                        occupiedSlots = occupied,
                        emptyManualPositions = emptyManualPositions,
                        hotMatchesInColumn = hotMatches,
                        allAssignedHotNumbers = allHot.map { h -> h.nfcId },
                        hotNumbersNotInColumn = hotNotInColumn,
                        pendingHotNumbers = pendingHot
                    )
                )
            }
        }
    }

    fun dismissReviewDialog() {
        _uiState.update { it.copy(reviewDialog = null) }
    }

    fun confirmColumnNext() {
        val summary = _uiState.value.reviewDialog ?: return
        val side = summary.side
        val currentSlots = slotsFor(side)

        _uiState.update { it.copy(reviewDialog = null) }

        viewModelScope.launch {
            val outcome = repository.saveColumnBatch(
                side = side,
                slots = currentSlots
            )

            if (side == ColumnSide.LEFT) {
                _uiState.update { it.copy(leftSlots = ScanQueueEngine.emptyColumn()) }
            } else {
                _uiState.update { it.copy(rightSlots = ScanQueueEngine.emptyColumn()) }
            }

            _uiState.update {
                it.copy(
                    statusMessage = "Tanda #${outcome.pairIndex} (${side.label}) guardada en Sesión #${outcome.sessionId}"
                )
            }
        }
    }

    /**
     * Botón gris pequeño "Exportar": revisa el toggle de Config y abre resumen
     * con TODAS las parejas de columnas acumuladas en la sesión actual + las activas en pantalla.
     */
    fun requestExportSession() {
        if (!_uiState.value.csvExportEnabled) {
            _uiState.update {
                it.copy(statusMessage = "Exportación CSV desactivada. Actívala en la pestaña Config.")
            }
            return
        }

        viewModelScope.launch {
            val state = _uiState.value
            val preview = repository.buildSessionExportPreview(
                currentLeftSlots = state.leftSlots,
                currentRightSlots = state.rightSlots
            )
            if (!preview.hasAnythingToExport) {
                _uiState.update {
                    it.copy(statusMessage = "No hay tandas ni tags escaneados en la sesión actual para exportar.")
                }
                return@launch
            }
            _uiState.update { it.copy(exportDialog = preview) }
        }
    }

    fun dismissExportDialog() {
        _uiState.update { it.copy(exportDialog = null) }
    }

    fun confirmExportSession(startNewSessionAfterExport: Boolean) {
        val state = _uiState.value
        _uiState.update { it.copy(exportDialog = null) }

        viewModelScope.launch {
            val outcome = repository.exportFullSession(
                currentLeftSlots = state.leftSlots,
                currentRightSlots = state.rightSlots,
                startNewSessionAfterExport = startNewSessionAfterExport
            )

            when (val res = outcome.csvResult) {
                is CsvExportResult.Exported -> {
                    _uiState.update { current ->
                        current.copy(
                            leftSlots = if (outcome.includedActiveLeft || startNewSessionAfterExport) {
                                ScanQueueEngine.emptyColumn()
                            } else current.leftSlots,
                            rightSlots = if (outcome.includedActiveRight || startNewSessionAfterExport) {
                                ScanQueueEngine.emptyColumn()
                            } else current.rightSlots,
                            currentSessionId = outcome.newSessionId,
                            statusMessage = "Exportado (${res.batchesIncluded} tandas): ${res.filePath}"
                        )
                    }
                }
                is CsvExportResult.Failed -> {
                    _uiState.update {
                        it.copy(statusMessage = "Error al exportar CSV: ${res.errorMessage}")
                    }
                }
                CsvExportResult.DisabledByConfig -> {
                    _uiState.update {
                        it.copy(statusMessage = "Exportación CSV desactivada en Config.")
                    }
                }
                CsvExportResult.NothingToExport -> {
                    _uiState.update {
                        it.copy(statusMessage = "Sin datos en la sesión actual para exportar.")
                    }
                }
            }
        }
    }

    fun openNotesDialog(side: ColumnSide, initialId: Int? = null) {
        _uiState.update {
            it.copy(notesDialogSide = side, notesDialogInitialId = initialId)
        }
    }

    fun dismissNotesDialog() {
        _uiState.update { it.copy(notesDialogSide = null, notesDialogInitialId = null) }
    }

    fun addNote(nfcId: Int, content: String) {
        viewModelScope.launch {
            repository.addNote(nfcId, content)
            _uiState.update { it.copy(statusMessage = "Nota guardada para ID #$nfcId") }
        }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch {
            repository.deleteNote(noteId)
        }
    }

    fun openReminderDialog(side: ColumnSide, initialId: Int? = null) {
        _uiState.update {
            it.copy(reminderDialogSide = side, reminderDialogInitialId = initialId)
        }
    }

    fun dismissReminderDialog() {
        _uiState.update { it.copy(reminderDialogSide = null, reminderDialogInitialId = null) }
    }

    fun scheduleReminder(nfcId: Int, title: String, message: String, delayMinutes: Long) {
        viewModelScope.launch {
            repository.scheduleReminder(nfcId, title, message, delayMinutes)
            _uiState.update {
                it.copy(statusMessage = "Evento programado en ${delayMinutes.coerceAtLeast(1)} min para ID #$nfcId")
            }
        }
    }

    fun deleteReminder(reminder: ScheduledReminderEntity) {
        viewModelScope.launch {
            repository.deleteReminder(reminder)
            _uiState.update { it.copy(statusMessage = "Evento cancelado") }
        }
    }

    fun addHotNumbersFromText(rawText: String) {
        val (valid, invalid) = ScanQueueEngine.parseHotNumbersInput(rawText)
        viewModelScope.launch {
            if (valid.isNotEmpty()) {
                repository.addHotNumbers(valid)
            }
            val msg = buildString {
                if (valid.isNotEmpty()) append("Agregados ${valid.size} número(s)")
                if (invalid.isNotEmpty()) {
                    if (isNotEmpty()) append(" · ")
                    append("Ignorados inválidos: ${invalid.take(4).joinToString(", ")}")
                }
                if (isEmpty()) append("No se encontraron números válidos (0-800)")
            }
            _uiState.update { it.copy(statusMessage = msg) }
        }
    }

    fun removeHotNumber(nfcId: Int) {
        viewModelScope.launch {
            repository.removeHotNumber(nfcId)
        }
    }

    fun resetHotSession() {
        viewModelScope.launch {
            repository.resetHotSessionStatus()
            _uiState.update { it.copy(statusMessage = "Lista caliente reiniciada a pendientes") }
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            repository.clearLogs()
            _uiState.update { it.copy(statusMessage = "Logs limpiados") }
        }
    }

    private fun updateSlot(
        side: ColumnSide,
        position: Int,
        transform: (ColumnSlot) -> ColumnSlot
    ) {
        _uiState.update { state ->
            if (side == ColumnSide.LEFT) {
                state.copy(
                    leftSlots = state.leftSlots.map { if (it.position == position) transform(it) else it }
                )
            } else {
                state.copy(
                    rightSlots = state.rightSlots.map { if (it.position == position) transform(it) else it }
                )
            }
        }
    }

    private fun showOverlay(
        title: String,
        subtitle: String?,
        isWarning: Boolean,
        isHotNumber: Boolean = false
    ) {
        overlayDismissJob?.cancel()
        _uiState.update {
            it.copy(
                overlay = ScanOverlayState(
                    title = title,
                    subtitle = subtitle,
                    isErrorOrWarning = isWarning,
                    isHotNumber = isHotNumber
                )
            )
        }
        overlayDismissJob = viewModelScope.launch {
            val durationMs = when {
                isHotNumber -> 2_800L
                isWarning -> 2_600L
                else -> 1_900L
            }
            delay(durationMs)
            _uiState.update { it.copy(overlay = null) }
        }
    }

    private fun sanitizeDecimalInput(input: String): String {
        val sb = StringBuilder()
        var hasSeparator = false
        for ((index, ch) in input.withIndex()) {
            when {
                ch.isDigit() -> sb.append(ch)
                (ch == '.' || ch == ',') && !hasSeparator -> {
                    hasSeparator = true
                    sb.append(',')
                }
                ch == '-' && index == 0 -> sb.append(ch)
            }
        }
        return sb.toString().take(10).trimEnd(',')
    }
}
