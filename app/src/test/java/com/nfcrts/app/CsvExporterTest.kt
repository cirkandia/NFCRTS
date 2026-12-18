package com.nfcrts.app

import com.nfcrts.app.config.FeatureConfig
import com.nfcrts.app.data.csv.CsvBatchPayload
import com.nfcrts.app.data.csv.CsvExporter
import com.nfcrts.app.data.local.AppLogEntity
import com.nfcrts.app.data.local.BatchEntity
import com.nfcrts.app.data.local.BatchEntryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvExporterTest {

    @Test
    fun csvFeatureFlagIsDisabledByDefault() {
        assertFalse(FeatureConfig.ENABLE_CSV_EXPORT)
    }

    @Test
    fun formatsTabularRowsWithLeftRightPairAndLogs() {
        val batch = BatchEntity(
            id = 5L,
            pairIndex = 2,
            side = "IZQUIERDA",
            createdAtMillis = 1_766_000_000_000L,
            entryCount = 2,
            emptyManualCount = 1,
            csvExported = true
        )
        val entries = listOf(
            BatchEntryEntity(
                id = 1L,
                batchId = 5L,
                side = "IZQUIERDA",
                position = 1,
                nfcId = 42,
                manualValue = 12.75,
                manualValueRaw = "12,75",
                futureField = "",
                wasHotNumber = true,
                tagUid = "04:AA:BB",
                scannedAtMillis = 1_766_000_000_000L
            ),
            BatchEntryEntity(
                id = 2L,
                batchId = 5L,
                side = "IZQUIERDA",
                position = 2,
                nfcId = 108,
                manualValue = null,
                manualValueRaw = "",
                futureField = "obs",
                wasHotNumber = false,
                tagUid = "04:CC:DD",
                scannedAtMillis = 1_766_000_000_000L
            )
        )
        val logs = listOf(
            AppLogEntity(
                id = 1L,
                timestampMillis = 1_766_000_000_000L,
                level = "ALERTA",
                category = "VACIO",
                nfcId = null,
                batchId = 5L,
                side = "IZQUIERDA",
                message = "Campo vacío en Pos.2"
            ),
            AppLogEntity(
                id = 2L,
                timestampMillis = 1_766_000_000_000L,
                level = "INFO",
                category = "SCAN",
                nfcId = 42,
                batchId = 5L,
                side = "IZQUIERDA",
                message = "Escaneado ID #42"
            )
        )

        val rows = CsvExporter.formatBatchRows(
            CsvBatchPayload(
                batch = batch,
                entries = entries,
                allAssignedHotNumbers = listOf(42, 300),
                pendingHotNumbers = listOf(300),
                hotNumbersNotInColumn = listOf(300),
                notesByNfcId = mapOf(42 to listOf("Revisar, prioritario")),
                relatedLogs = logs
            )
        )

        assertEquals(2, rows.size)
        assertTrue(rows[0].contains(",2,IZQUIERDA,1,42,12.75,,SI,42;300,300,300,\"Revisar, prioritario\","))
        assertTrue(rows[0].contains("[INFO/SCAN] Escaneado ID #42"))
        assertTrue(rows[1].contains(",2,IZQUIERDA,2,108,,obs,NO,42;300,300,300,"))
        assertTrue(rows[1].contains("[ALERTA/VACIO] Campo vacío en Pos.2"))
    }

    @Test
    fun emptyBatchEmitsSingleTraceabilityRowWithMatchingHeaderCount() {
        val batch = BatchEntity(
            id = 9L,
            pairIndex = 3,
            side = "DERECHA",
            createdAtMillis = 1_766_000_000_000L,
            entryCount = 0,
            emptyManualCount = 0,
            csvExported = false
        )
        val rows = CsvExporter.formatBatchRows(
            CsvBatchPayload(
                batch = batch,
                entries = emptyList(),
                allAssignedHotNumbers = listOf(15),
                pendingHotNumbers = listOf(15),
                hotNumbersNotInColumn = listOf(15),
                notesByNfcId = emptyMap(),
                relatedLogs = emptyList()
            )
        )
        assertEquals(1, rows.size)
        assertEquals(CsvExporter.HEADERS.size, rows[0].split(",").size)
        assertTrue(rows[0].contains(",3,DERECHA,0,,,,NO,15,15,15,"))
    }

    @Test
    fun escapesQuotesCommasAndNewlinesPerRfc4180() {
        assertEquals("\"hola, \"\"mundo\"\"\"", CsvExporter.escapeCsv("hola, \"mundo\""))
        assertEquals("\"linea1\nlinea2\"", CsvExporter.escapeCsv("linea1\nlinea2"))
        assertEquals("simple", CsvExporter.escapeCsv("simple"))
    }

    @Test
    fun preventsCsvFormulaInjectionInTextCells() {
        assertEquals("'=SUM(A1:A5)", CsvExporter.escapeCsvText("=SUM(A1:A5)"))
        assertEquals("'+cmd", CsvExporter.escapeCsvText("+cmd"))
        assertEquals("'-nota", CsvExporter.escapeCsvText("-nota"))
        assertEquals("'@formula", CsvExporter.escapeCsvText("@formula"))
        assertEquals("texto normal", CsvExporter.escapeCsvText("texto normal"))
    }
}
