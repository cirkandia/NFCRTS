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
    fun buildsDatedFilenameWithExpectedPattern() {
        val name = CsvExporter.buildDatedFileName(1_766_000_000_000L)
        assertTrue(name.matches(Regex("""CSV_Final_\d{4}-\d{2}-\d{2}_\d{2}-\d{2}-\d{2}\.csv""")))
    }

    @Test
    fun formatsFourPairsOfSixColumnsIntoSingleOrderedSessionCsv() {
        val payloads = mutableListOf<CsvBatchPayload>()
        var batchIdCounter = 1L

        // Simula 4 parejas de Izquierda + Derecha (3 "Siguiente" + 4a tanda al exportar), en orden mezclado
        for (pair in listOf(3, 1, 4, 2)) {
            for (side in listOf("DERECHA", "IZQUIERDA")) {
                val bId = batchIdCounter++
                val batch = BatchEntity(
                    id = bId,
                    sessionId = 1,
                    pairIndex = pair,
                    side = side,
                    createdAtMillis = 1_766_000_000_000L + pair * 1000L,
                    entryCount = 6,
                    emptyManualCount = 0,
                    csvExported = false
                )
                val entries = (1..6).map { pos ->
                    val nfcId = pair * 100 + (if (side == "IZQUIERDA") 0 else 50) + pos
                    BatchEntryEntity(
                        id = bId * 10 + pos,
                        batchId = bId,
                        side = side,
                        position = pos,
                        nfcId = nfcId,
                        manualValue = pos * 1.5,
                        manualValueRaw = "${pos * 1.5}",
                        futureField = "",
                        wasHotNumber = false,
                        tagUid = "UID-$nfcId",
                        scannedAtMillis = batch.createdAtMillis
                    )
                }
                payloads.add(
                    CsvBatchPayload(
                        batch = batch,
                        entries = entries,
                        allAssignedHotNumbers = emptyList(),
                        pendingHotNumbers = emptyList(),
                        hotNumbersNotInColumn = emptyList(),
                        notesByNfcId = emptyMap(),
                        relatedLogs = emptyList()
                    )
                )
            }
        }

        val rows = CsvExporter.formatSessionRows(payloads)
        // 4 parejas * 2 columnas * 6 filas = 48 filas en un solo CSV
        assertEquals(48, rows.size)

        // Verificar orden: Pareja 1 IZQUIERDA (0..5), Pareja 1 DERECHA (6..11), ..., Pareja 4 DERECHA (42..47)
        assertTrue(rows[0].contains(",1,1,") && rows[0].contains(",IZQUIERDA,1,101,\"1,5\","))
        assertTrue(rows[6].contains(",1,1,") && rows[6].contains(",DERECHA,1,151,\"1,5\","))
        assertTrue(rows[47].contains(",1,4,") && rows[47].contains(",DERECHA,6,456,\"9,0\","))
        val parsedFirstRow = parseCsvRow(rows[0])
        assertEquals(CsvExporter.HEADERS.size, parsedFirstRow.size)
        assertEquals("1,5", parsedFirstRow[7])
    }

    @Test
    fun formatsTabularRowsWithLeftRightPairAndLogs() {
        val batch = BatchEntity(
            id = 5L,
            sessionId = 2,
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
        assertTrue(rows[0].contains(",2,2,5,IZQUIERDA,1,42,\"12,75\",,SI,42;300,300,300,\"Revisar, prioritario\","))
        assertTrue(rows[0].contains("[INFO/SCAN] Escaneado ID #42"))
        assertTrue(rows[1].contains(",2,2,5,IZQUIERDA,2,108,,obs,NO,42;300,300,300,"))
        assertTrue(rows[1].contains("[ALERTA/VACIO] Campo vacío en Pos.2"))
        assertEquals(CsvExporter.HEADERS.size, parseCsvRow(rows[0]).size)
        assertEquals("12,75", parseCsvRow(rows[0])[7])
    }

    @Test
    fun normalizesManualDecimalDotToCommaAndQuotesForCsv() {
        val batch = BatchEntity(
            id = 12L,
            sessionId = 1,
            pairIndex = 1,
            side = "IZQUIERDA",
            createdAtMillis = 1_766_000_000_000L,
            entryCount = 2,
            emptyManualCount = 0,
            csvExported = false
        )
        val entries = listOf(
            BatchEntryEntity(
                id = 1L,
                batchId = 12L,
                side = "IZQUIERDA",
                position = 1,
                nfcId = 10,
                manualValue = 9.0,
                manualValueRaw = "9.0",
                futureField = "",
                wasHotNumber = false,
                tagUid = "UID-10",
                scannedAtMillis = 1_766_000_000_000L
            ),
            BatchEntryEntity(
                id = 2L,
                batchId = 12L,
                side = "IZQUIERDA",
                position = 2,
                nfcId = 11,
                manualValue = 9.0,
                manualValueRaw = "9,0",
                futureField = "",
                wasHotNumber = false,
                tagUid = "UID-11",
                scannedAtMillis = 1_766_000_000_000L
            )
        )
        val rows = CsvExporter.formatBatchRows(
            CsvBatchPayload(
                batch = batch,
                entries = entries,
                allAssignedHotNumbers = emptyList(),
                pendingHotNumbers = emptyList(),
                hotNumbersNotInColumn = emptyList(),
                notesByNfcId = emptyMap(),
                relatedLogs = emptyList()
            )
        )
        assertEquals(2, rows.size)
        assertEquals("Litros Leche", CsvExporter.HEADERS[7])
        rows.forEach { row ->
            val cols = parseCsvRow(row)
            assertEquals(CsvExporter.HEADERS.size, cols.size)
            assertEquals("9,0", cols[7])
            assertTrue(row.contains(",\"9,0\","))
        }
    }

    @Test
    fun emptyBatchEmitsSingleTraceabilityRowWithMatchingHeaderCount() {
        val batch = BatchEntity(
            id = 9L,
            sessionId = 1,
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
        assertTrue(rows[0].contains(",1,3,9,DERECHA,0,,,,NO,15,15,15,"))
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

    private fun parseCsvRow(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                inQuotes && ch == '"' -> {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                }
                !inQuotes && ch == '"' -> inQuotes = true
                !inQuotes && ch == ',' -> {
                    result.add(current.toString())
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }
}
