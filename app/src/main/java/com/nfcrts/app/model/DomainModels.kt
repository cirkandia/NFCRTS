package com.nfcrts.app.model

enum class ColumnSide(val label: String, val csvCode: String) {
    LEFT("Izquierda (A)", "IZQUIERDA"),
    RIGHT("Derecha (B)", "DERECHA")
}

enum class LogLevel {
    INFO,
    WARN,
    ALERTA
}

enum class LogCategory {
    SCAN,
    DUPLICADO,
    VACIO,
    CALIENTE,
    TANDA,
    CSV,
    NOTA,
    EVENTO,
    SISTEMA
}

data class ColumnSlot(
    val position: Int, // 1..6 (ubicación física real)
    val nfcId: Int? = null,
    val manualValue: String = "",
    val futureField: String = "",
    val tagUid: String? = null,
    val scannedAtMillis: Long? = null
) {
    val isOccupied: Boolean get() = nfcId != null

    val hasValidManualNumber: Boolean get() = parsedManualDouble() != null

    fun parsedManualDouble(): Double? {
        val normalized = manualValue.trim().replace(',', '.')
        if (normalized.isEmpty()) return null
        return normalized.toDoubleOrNull()
    }
}

data class NfcScanPayload(
    val nfcId: Int,
    val rawText: String,
    val uidHex: String,
    val tagType: String
)

data class HotMatchInfo(
    val nfcId: Int,
    val position: Int,
    val notes: List<String>
)

data class ColumnReviewSummary(
    val side: ColumnSide,
    val occupiedSlots: List<ColumnSlot>,
    val emptyManualPositions: List<Int>,
    val hotMatchesInColumn: List<HotMatchInfo>,
    val allAssignedHotNumbers: List<Int>,
    val hotNumbersNotInColumn: List<Int>,
    val pendingHotNumbers: List<Int>
) {
    val hasEmptyManualFields: Boolean get() = emptyManualPositions.isNotEmpty()
}

data class ScanOverlayState(
    val title: String,
    val subtitle: String? = null,
    val isErrorOrWarning: Boolean = false,
    val isHotNumber: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class SessionExportPreview(
    val sessionId: Int,
    val savedLeftBatches: Int,
    val savedRightBatches: Int,
    val activeLeftCount: Int,
    val activeRightCount: Int,
    val activeEmptyManualSummary: List<String>,
    val totalPairsToExport: Int,
    val previewFileName: String
) {
    val hasAnythingToExport: Boolean
        get() = savedLeftBatches > 0 || savedRightBatches > 0 || activeLeftCount > 0 || activeRightCount > 0
}
