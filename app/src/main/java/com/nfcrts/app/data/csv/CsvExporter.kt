package com.nfcrts.app.data.csv

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.nfcrts.app.config.FeatureConfig
import com.nfcrts.app.data.local.AppLogEntity
import com.nfcrts.app.data.local.BatchEntity
import com.nfcrts.app.data.local.BatchEntryEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class CsvExportResult {
    data object DisabledByConfig : CsvExportResult()
    data class Exported(val filePath: String, val rowsWritten: Int) : CsvExportResult()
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
 * - Guarda en la carpeta pública **Descargas/NFCRTS/nfcrts_registros.csv** usando
 *   `MediaStore.Downloads` en Android 10+ (sin permisos invasivos de almacenamiento),
 *   para poder moverlo o compartirlo fácilmente como documento.
 * - Incluye protección contra inyección de fórmulas en celdas de texto al abrirse en Excel.
 * - La escritura a disco está protegida por `FeatureConfig.ENABLE_CSV_EXPORT`.
 */
object CsvExporter {

    private const val SUBFOLDER = "NFCRTS"
    private val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    val HEADERS: List<String> = listOf(
        "fecha_hora",
        "id_tanda",
        "par_tanda",
        "lado",
        "posicion_fisica",
        "id_nfc",
        "valor_manual",
        "campo_futuro",
        "es_numero_caliente",
        "calientes_asignados",
        "calientes_pendientes",
        "calientes_no_en_columna",
        "notas_id",
        "logs_individuales",
        "logs_generales_alertas"
    )

    fun exportBatchIfEnabled(
        context: Context,
        payload: CsvBatchPayload,
        isEnabled: Boolean = FeatureConfig.ENABLE_CSV_EXPORT
    ): CsvExportResult {
        if (!isEnabled) {
            return CsvExportResult.DisabledByConfig
        }

        return try {
            val lines = formatBatchRows(payload)
            val savedLocation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appendToDownloadsMediaStore(context, lines)
            } else {
                appendToLegacyDownloadsFolder(context, lines)
            }

            CsvExportResult.Exported(
                filePath = savedLocation,
                rowsWritten = lines.size
            )
        } catch (e: Exception) {
            CsvExportResult.Failed(e.message ?: "Error al escribir archivo CSV")
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun appendToDownloadsMediaStore(context: Context, lines: List<String>): String {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$SUBFOLDER/"
        val displayName = FeatureConfig.CSV_FILENAME

        // Buscar si el archivo ya existe en Descargas/NFCRTS/
        var existingUri: android.net.Uri? = null
        var existingSize = 0L

        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.SIZE
        )
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        val selectionArgs = arrayOf(displayName, relativePath)

        resolver.query(collection, projection, selection, selectionArgs, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                existingUri = ContentUris.withAppendedId(collection, cursor.getLong(idCol))
                existingSize = cursor.getLong(sizeCol)
            }
        }

        val targetUri = existingUri ?: run {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            }
            resolver.insert(collection, values)
                ?: throw IllegalStateException("No se pudo crear archivo CSV en Descargas")
        }

        val needsHeader = existingUri == null || existingSize == 0L
        val openMode = if (needsHeader) "w" else "wa"

        resolver.openOutputStream(targetUri, openMode)?.use { out ->
            if (needsHeader) {
                out.write(UTF8_BOM)
                out.write((HEADERS.joinToString(",") + "\r\n").toByteArray(Charsets.UTF_8))
            }
            lines.forEach { line ->
                out.write((line + "\r\n").toByteArray(Charsets.UTF_8))
            }
            out.flush()
        } ?: throw IllegalStateException("No se pudo abrir flujo de escritura en Descargas")

        return "Descargas/$SUBFOLDER/$displayName"
    }

    private fun appendToLegacyDownloadsFolder(context: Context, lines: List<String>): String {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: context.filesDir
        val exportDir = File(baseDir, SUBFOLDER).apply { mkdirs() }
        val csvFile = File(exportDir, FeatureConfig.CSV_FILENAME)

        val fileExists = csvFile.exists() && csvFile.length() > 0L
        if (!fileExists) {
            csvFile.writeBytes(UTF8_BOM)
            csvFile.appendText(HEADERS.joinToString(",") + "\r\n", Charsets.UTF_8)
        }
        lines.forEach { line ->
            csvFile.appendText(line + "\r\n", Charsets.UTF_8)
        }
        return csvFile.absolutePath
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

        // Si la tanda se despacha con 0 elementos, igual dejamos 1 fila resumen con trazabilidad
        if (payload.entries.isEmpty()) {
            val emptyRow = listOf(
                escapeCsv(batchTimestamp),
                escapeCsv(payload.batch.id.toString()),
                escapeCsv(payload.batch.pairIndex.toString()),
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

        return payload.entries.map { entry ->
            val individualLogsStr = payload.relatedLogs
                .filter { it.nfcId == entry.nfcId }
                .joinToString(" | ") { "[${it.level}/${it.category}] ${it.message}" }

            val notesStr = payload.notesByNfcId[entry.nfcId].orEmpty().joinToString(" | ")
            val normalizedManual = entry.manualValueRaw.trim().replace(',', '.')

            val row = listOf(
                escapeCsv(batchTimestamp),
                escapeCsv(payload.batch.id.toString()),
                escapeCsv(payload.batch.pairIndex.toString()),
                escapeCsv(payload.batch.side),
                escapeCsv(entry.position.toString()),
                escapeCsv(entry.nfcId.toString()),
                // valor_manual permite decimales negativos legítimos (-3.25), ya validados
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
