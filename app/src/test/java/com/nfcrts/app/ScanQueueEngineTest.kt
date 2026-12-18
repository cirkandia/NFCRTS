package com.nfcrts.app

import com.nfcrts.app.model.ColumnSide
import com.nfcrts.app.model.ColumnSlot
import com.nfcrts.app.model.QueueInsertResult
import com.nfcrts.app.model.ScanQueueEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanQueueEngineTest {

    @Test
    fun insertsInStrictFifoOrderWithoutSorting() {
        var left = ScanQueueEngine.emptyColumn()
        var right = ScanQueueEngine.emptyColumn()

        val sequence = listOf(500, 12, 799, 0)
        sequence.forEachIndexed { idx, id ->
            val res = ScanQueueEngine.insertScannedId(ColumnSide.LEFT, left, right, id)
            assertTrue(res is QueueInsertResult.Inserted)
            val inserted = res as QueueInsertResult.Inserted
            assertEquals(idx + 1, inserted.position)
            left = inserted.updatedLeft
            right = inserted.updatedRight
        }

        assertEquals(listOf(500, 12, 799, 0, null, null), left.map { it.nfcId })
    }

    @Test
    fun blocksDuplicateInSameAndOppositeColumn() {
        val left0 = ScanQueueEngine.emptyColumn()
        val right0 = ScanQueueEngine.emptyColumn()

        val first = ScanQueueEngine.insertScannedId(ColumnSide.LEFT, left0, right0, 77) as QueueInsertResult.Inserted

        val dupSame = ScanQueueEngine.insertScannedId(ColumnSide.LEFT, first.updatedLeft, first.updatedRight, 77)
        assertTrue(dupSame is QueueInsertResult.DuplicateBlocked)
        assertEquals(ColumnSide.LEFT, (dupSame as QueueInsertResult.DuplicateBlocked).existingSide)
        assertEquals(1, dupSame.existingPosition)

        val dupOther = ScanQueueEngine.insertScannedId(ColumnSide.RIGHT, first.updatedLeft, first.updatedRight, 77)
        assertTrue(dupOther is QueueInsertResult.DuplicateBlocked)
        assertEquals(ColumnSide.LEFT, (dupOther as QueueInsertResult.DuplicateBlocked).existingSide)
    }

    @Test
    fun fillsFirstAvailablePhysicalSlotAfterManualRemoval() {
        var left = ScanQueueEngine.emptyColumn()
        var right = ScanQueueEngine.emptyColumn()

        listOf(10, 20, 30).forEach { id ->
            val r = ScanQueueEngine.insertScannedId(ColumnSide.LEFT, left, right, id) as QueueInsertResult.Inserted
            left = r.updatedLeft
            right = r.updatedRight
        }

        // Remove Pos. 2 (ID 20)
        left = left.map { if (it.position == 2) ColumnSlot(position = 2) else it }

        val next = ScanQueueEngine.insertScannedId(ColumnSide.LEFT, left, right, 40) as QueueInsertResult.Inserted
        assertEquals(2, next.position)
        assertEquals(listOf(10, 40, 30, null, null, null), next.updatedLeft.map { it.nfcId })
    }

    @Test
    fun returnsColumnFullAfterSixItemsAndRejectsInvalidIds() {
        var left = ScanQueueEngine.emptyColumn()
        var right = ScanQueueEngine.emptyColumn()

        assertTrue(ScanQueueEngine.insertScannedId(ColumnSide.LEFT, left, right, -1) is QueueInsertResult.InvalidId)
        assertTrue(ScanQueueEngine.insertScannedId(ColumnSide.LEFT, left, right, 801) is QueueInsertResult.InvalidId)

        for (i in 1..6) {
            val res = ScanQueueEngine.insertScannedId(ColumnSide.RIGHT, left, right, i) as QueueInsertResult.Inserted
            left = res.updatedLeft
            right = res.updatedRight
        }

        val seventh = ScanQueueEngine.insertScannedId(ColumnSide.RIGHT, left, right, 99)
        assertTrue(seventh is QueueInsertResult.ColumnFull)
    }

    @Test
    fun validatesDecimalManualValuesCorrectly() {
        assertFalse(ColumnSlot(1, nfcId = 10, manualValue = "").hasValidManualNumber)
        assertFalse(ColumnSlot(1, nfcId = 10, manualValue = ".").hasValidManualNumber)
        assertFalse(ColumnSlot(1, nfcId = 10, manualValue = ",").hasValidManualNumber)
        assertFalse(ColumnSlot(1, nfcId = 10, manualValue = "-").hasValidManualNumber)
        assertNull(ColumnSlot(1, nfcId = 10, manualValue = ".").parsedManualDouble())

        assertTrue(ColumnSlot(1, nfcId = 10, manualValue = "0").hasValidManualNumber)
        assertEquals(12.5, ColumnSlot(1, nfcId = 10, manualValue = "12,5").parsedManualDouble()!!, 0.0001)
        assertEquals(-3.25, ColumnSlot(1, nfcId = 10, manualValue = "-3.25").parsedManualDouble()!!, 0.0001)
    }

    @Test
    fun parsesHotNumbersFromMultilineAndCommaText() {
        val (valid, invalid) = ScanQueueEngine.parseHotNumbersInput("10, 200\n800; 950 abc 10 0")
        assertEquals(listOf(10, 200, 800, 0), valid)
        assertEquals(listOf("950", "abc"), invalid)
    }
}
