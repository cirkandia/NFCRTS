package com.nfcrts.app.model

import com.nfcrts.app.config.FeatureConfig

sealed class QueueInsertResult {
    data class Inserted(
        val side: ColumnSide,
        val position: Int,
        val updatedLeft: List<ColumnSlot>,
        val updatedRight: List<ColumnSlot>
    ) : QueueInsertResult()

    data class DuplicateBlocked(
        val nfcId: Int,
        val existingSide: ColumnSide,
        val existingPosition: Int
    ) : QueueInsertResult()

    data class ColumnFull(
        val side: ColumnSide
    ) : QueueInsertResult()

    data class InvalidId(
        val nfcId: Int
    ) : QueueInsertResult()
}

/**
 * Motor puro de la cola de 6 posiciones físicas por columna.
 * - Orden estricto FIFO (arriba -> abajo, sin reordenar por valor numérico).
 * - Un mismo ID solo puede existir una vez y en un solo lugar entre ambas columnas.
 */
object ScanQueueEngine {

    fun emptyColumn(): List<ColumnSlot> =
        (1..FeatureConfig.MAX_ROWS_PER_COLUMN).map { pos -> ColumnSlot(position = pos) }

    fun insertScannedId(
        activeSide: ColumnSide,
        leftSlots: List<ColumnSlot>,
        rightSlots: List<ColumnSlot>,
        nfcId: Int,
        tagUid: String? = null,
        scannedAtMillis: Long = System.currentTimeMillis()
    ): QueueInsertResult {
        if (nfcId !in FeatureConfig.MIN_TAG_ID..FeatureConfig.MAX_TAG_ID) {
            return QueueInsertResult.InvalidId(nfcId)
        }

        // Bloqueo global de duplicado: revisar izquierda y derecha
        leftSlots.firstOrNull { it.nfcId == nfcId }?.let { existing ->
            return QueueInsertResult.DuplicateBlocked(
                nfcId = nfcId,
                existingSide = ColumnSide.LEFT,
                existingPosition = existing.position
            )
        }
        rightSlots.firstOrNull { it.nfcId == nfcId }?.let { existing ->
            return QueueInsertResult.DuplicateBlocked(
                nfcId = nfcId,
                existingSide = ColumnSide.RIGHT,
                existingPosition = existing.position
            )
        }

        val targetSlots = if (activeSide == ColumnSide.LEFT) leftSlots else rightSlots
        val nextFreeIndex = targetSlots.indexOfFirst { !it.isOccupied }
        if (nextFreeIndex == -1) {
            return QueueInsertResult.ColumnFull(activeSide)
        }

        val updatedTarget = targetSlots.toMutableList()
        val slot = updatedTarget[nextFreeIndex]
        updatedTarget[nextFreeIndex] = slot.copy(
            nfcId = nfcId,
            tagUid = tagUid,
            scannedAtMillis = scannedAtMillis
        )

        return if (activeSide == ColumnSide.LEFT) {
            QueueInsertResult.Inserted(
                side = ColumnSide.LEFT,
                position = slot.position,
                updatedLeft = updatedTarget,
                updatedRight = rightSlots
            )
        } else {
            QueueInsertResult.Inserted(
                side = ColumnSide.RIGHT,
                position = slot.position,
                updatedLeft = leftSlots,
                updatedRight = updatedTarget
            )
        }
    }

    /**
     * Parsea texto libre de números calientes (separados por saltos de línea, comas, punto y coma o espacios).
     */
    fun parseHotNumbersInput(rawText: String): Pair<List<Int>, List<String>> {
        val tokens = rawText.split(",", ";", "\n", "\r", "\t", " ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val valid = mutableListOf<Int>()
        val invalid = mutableListOf<String>()

        for (token in tokens) {
            val number = token.toIntOrNull()
            if (number != null && number in FeatureConfig.MIN_TAG_ID..FeatureConfig.MAX_TAG_ID) {
                valid.add(number)
            } else {
                invalid.add(token)
            }
        }
        return valid.distinct() to invalid
    }
}
