package com.nfcrts.app.data.csv

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.nfcrts.app.data.local.AppLogEntity
import com.nfcrts.app.data.local.BatchEntity
import com.nfcrts.app.data.local.BatchEntryEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class CsvExportResult {
    data object DisabledByConfig : CsvExportResult()
    data object NothingToExport : CsvExportResult()
    data class Exported(
        val filePath: String,
        val fileName: String,
        val rowsWritten: Int,
        val batchesIncluded: Int
    ) : CsvExportResult()
    data class Failed(val errorMessage: String) : CsvExportResult()
}

data class CsvBatchPayload(
    val batch: BatchEntity,
    val entries: List<BatchEntryEntity>,
    val allAssignedHotNumbers: List<Int>,
    val pendingHotNumbers: List<Int>,
    val hotNumbersNotInColumn: List<Int>,
    val notesByNfcId: Map<Int, List<String>>,
    val relatedLogs: List<AppLogEntity>
)

/**
 * Exportador CSV tabular estándar (RFC-4180, UTF-8 con BOM para Excel y herramientas de datos).
 *
 * - Exporta TODAS las parejas de columnas (IZQUIERDA / DERECHA) acumuladas en la sesión
 *   dentro de un único archivo fechado: `Descargas/NFCRTS/CSV_Final_YYYY-MM-DD_HH-mm-ss.csv`.
 * - Usa `MediaStore.Downloads` en Android 10+ (sin permisos invasivos de almacenamiento).
 * - Incluye protección contra inyección de fórmulas en celdas de texto al abrirse en Excel.
 */
object CsvExporter {

    private const val SUBFOLDER = "NFCRTS"
    private val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    val HEADERS: List<String> = listOf(
        "fecha_hora",
        "sesion",
        "par_tanda",
        "id_tanda",
        "lado",
        "posicion_fisica",
        "id_nfc",
        "Litros Leche",
        "campo_futuro",
        "es_numero_caliente",
        "calientes_asignados",
        "calientes_pendientes",
        "calientes_no_en_columna",
        "notas_id",
        "logs_individuales",
        "logs_generales_alertas"
    )

    fun buildDatedFileName(timestampMillis: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US)
        return "CSV_Final_${fmt.format(Date(timestampMillis))}.csv"
    }

    fun exportSessionIfEnabled(
        context: Context,
        batches: List<CsvBatchPayload>,
        isEnabled: Boolean,
        timestampMillis: Long = System.currentTimeMillis()
    ): CsvExportResult {
        if (!isEnabled) {
            return CsvExportResult.DisabledByConfig
        }
        if (batches.isEmpty()) {
            return CsvExportResult.NothingToExport
        }

        return try {
            val fileName = buildDatedFileName(timestampMillis)
            val lines = formatSessionRows(batches)
            val savedLocation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                writeNewFileToDownloadsMediaStore(context, fileName, lines)
            } else {
                writeNewFileToLegacyDownloads(context, fileName, lines)
            }

            CsvExportResult.Exported(
                filePath = savedLocation,
                fileName = fileName,
                rowsWritten = lines.size,
                batchesIncluded = batches.size
            )
        } catch (e: Exception) {
            CsvExportResult.Failed(e.message ?: "Error al escribir archivo CSV")
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeNewFileToDownloadsMediaStore(
        context: Context,
        fileName: String,
        lines: List<String>
    ): String {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$SUBFOLDER/"

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
        }

        val targetUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("No se pudo crear $fileName en Descargas")

        resolver.openOutputStream(targetUri, "w")?.use { out ->
            out.write(UTF8_BOM)
            out.write((HEADERS.joinToString(",") + "\r\n").toByteArray(Charsets.UTF_8))
            lines.forEach { line ->
                out.write((line + "\r\n").toByteArray(Charsets.UTF_8))
            }
            out.flush()
        } ?: throw IllegalStateException("No se pudo abrir flujo de escritura en Descargas")

        return "Descargas/$SUBFOLDER/$fileName"
    }

    private fun writeNewFileToLegacyDownloads(
        context: Context,
        fileName: String,
        lines: List<String>
    ): String {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: context.filesDir
        val exportDir = File(baseDir, SUBFOLDER).apply { mkdirs() }
        val csvFile = File(exportDir, fileName)

        csvFile.writeBytes(UTF8_BOM)
        csvFile.appendText(HEADERS.joinToString(",") + "\r\n", Charsets.UTF_8)
        lines.forEach { line ->
            csvFile.appendText(line + "\r\n", Charsets.UTF_8)
        }
        return csvFile.absolutePath
    }

    /**
     * Ordena todas las tandas de la sesión por pareja (par_tanda 1, 2, 3, 4...),
     * colocando IZQUIERDA antes de DERECHA en cada pareja, y concatena todas sus filas.
     */
    fun formatSessionRows(batches: List<CsvBatchPayload>): List<String> {
        val ordered = batches.sortedWith(
            compareBy<CsvBatchPayload>(
                { it.batch.pairIndex },
                { if (it.batch.side == "IZQUIERDA") 0 else 1 },
                { it.batch.createdAtMillis }
            )
        )
        return ordered.flatMap { formatBatchRows(it) }
    }

    fun formatBatchRows(payload: CsvBatchPayload): List<String> {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val batchTimestamp = dateFormat.format(Date(payload.batch.createdAtMillis))

        val assignedHotStr = payload.allAssignedHotNumbers.joinToString(";")
        val pendingHotStr = payload.pendingHotNumbers.joinToString(";")
        val notInColumnHotStr = payload.hotNumbersNotInColumn.joinToString(";")

        val generalLogsStr = payload.relatedLogs
            .filter { it.nfcId == null || it.level == "ALERTA" || it.category == "DUPLICADO" }
            .joinToString(" | ") { "[${it.level}/${it.category}] ${it.message}" }

        // Si la tanda se despacha con 0 elementos, dejamos 1 fila resumen con trazabilidad
        if (payload.entries.isEmpty()) {
            val emptyRow = listOf(
                escapeCsv(batchTimestamp),
                escapeCsv(payload.batch.sessionId.toString()),
                escapeCsv(payload.batch.pairIndex.toString()),
                escapeCsv(payload.batch.id.toString()),
                escapeCsv(payload.batch.side),
                "0",
                "",
                "",
                "",
                "NO",
                escapeCsv(assignedHotStr),
                escapeCsv(pendingHotStr),
                escapeCsv(notInColumnHotStr),
                "",
                "",
                escapeCsvText(generalLogsStr)
            )
            return listOf(emptyRow.joinToString(","))
        }

        return payload.entries.sortedBy { it.position }.map { entry ->
            val individualLogsStr = payload.relatedLogs
                .filter { it.nfcId == entry.nfcId }
                .joinToString(" | ") { "[${it.level}/${it.category}] ${it.message}" }

            val notesStr = payload.notesByNfcId[entry.nfcId].orEmpty().joinToString(" | ")
            val normalizedManual = entry.manualValueRaw.trim().replace('.', ',')

            val row = listOf(
                escapeCsv(batchTimestamp),
                escapeCsv(payload.batch.sessionId.toString()),
                escapeCsv(payload.batch.pairIndex.toString()),
                escapeCsv(payload.batch.id.toString()),
                escapeCsv(entry.side),
                escapeCsv(entry.position.toString()),
                escapeCsv(entry.nfcId.toString()),
                // Litros Leche usa coma decimal (9,0 / -3,25) y se entrecomilla según RFC-4180
                escapeCsv(normalizedManual),
                escapeCsvText(entry.futureField),
                if (entry.wasHotNumber) "SI" else "NO",
                escapeCsv(assignedHotStr),
                escapeCsv(pendingHotStr),
                escapeCsv(notInColumnHotStr),
                escapeCsvText(notesStr),
                escapeCsvText(individualLogsStr),
                escapeCsvText(generalLogsStr)
            )
            row.joinToString(",")
        }
    }

    /**
     * Escapa celdas de texto libre previniendo inyección de fórmulas en Excel/Sheets
     * cuando el texto comienza con '=', '+', '-', '@' o caracteres de control.
     */
    fun escapeCsvText(value: String): String {
        if (value.isEmpty()) return ""
        val firstChar = value.first()
        val safeValue = if (firstChar == '=' || firstChar == '+' || firstChar == '-' || firstChar == '@' || firstChar == '\t' || firstChar == '\r') {
            "'$value"
        } else {
            value
        }
        return escapeCsv(safeValue)
    }

    fun escapeCsv(value: String): String {
        val needsQuoting = value.contains(',') || value.contains('"') ||
            value.contains('\n') || value.contains('\r')
        if (!needsQuoting) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }
}
