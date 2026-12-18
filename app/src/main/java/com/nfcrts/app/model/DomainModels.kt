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
    val timestampMillis: Long = System.currentTimeMillis()
)
