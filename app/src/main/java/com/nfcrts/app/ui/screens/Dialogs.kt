package com.nfcrts.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nfcrts.app.config.FeatureConfig
import com.nfcrts.app.data.local.NumberNoteEntity
import com.nfcrts.app.data.local.ScheduledReminderEntity
import com.nfcrts.app.model.ColumnReviewSummary
import com.nfcrts.app.model.ColumnSide
import com.nfcrts.app.model.ColumnSlot
import com.nfcrts.app.model.SessionExportPreview
import com.nfcrts.app.ui.theme.NfcrtsColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun darkFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = NfcrtsColors.TextPrimary,
    unfocusedTextColor = NfcrtsColors.TextPrimary,
    focusedBorderColor = NfcrtsColors.BorderActive,
    unfocusedBorderColor = NfcrtsColors.BorderMuted,
    focusedLabelColor = NfcrtsColors.TextPrimary,
    unfocusedLabelColor = NfcrtsColors.TextSecondary,
    cursorColor = NfcrtsColors.TextPrimary,
    focusedContainerColor = NfcrtsColors.CellBackground,
    unfocusedContainerColor = NfcrtsColors.CellBackground
)

/**
 * Diálogo de revisión al cerrar una columna con el botón verde "Siguiente".
 * Muestra:
 * 1) Aviso obligatorio si quedaron espacios manuales vacíos (registrará ALERTA).
 * 2) Información extra de números calientes detectados en esta columna, sus notas y calientes pendientes.
 */
@Composable
fun ColumnReviewDialog(
    summary: ColumnReviewSummary,
    onDismiss: () -> Unit,
    onConfirmNext: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NfcrtsColors.Surface,
        titleContentColor = NfcrtsColors.TextPrimary,
        textContentColor = NfcrtsColors.TextSecondary,
        title = {
            Text(
                text = "Revisión · ${summary.side.label}",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Tags en columna: ${summary.occupiedSlots.size} / ${FeatureConfig.MAX_ROWS_PER_COLUMN}",
                    color = NfcrtsColors.TextPrimary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                )

                // Aviso de espacios manuales vacíos -> genera ALERTA de alta relevancia
                if (summary.hasEmptyManualFields) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NfcrtsColors.SurfaceElevated, RoundedCornerShape(6.dp))
                            .border(1.5.dp, NfcrtsColors.BorderActive, RoundedCornerShape(6.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "AVISO: ESPACIOS VACÍOS",
                            color = NfcrtsColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Posiciones sin dato manual: ${summary.emptyManualPositions.joinToString(", ") { "Pos.$it" }}.\nSi continúas, se generará un log ALERTA de alta relevancia.",
                            color = NfcrtsColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                if (summary.occupiedSlots.isEmpty()) {
                    Text(
                        text = "La columna está vacía (0 tags). Puedes confirmar para registrar tanda vacía o volver.",
                        color = NfcrtsColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }

                HorizontalDivider(color = NfcrtsColors.BorderMuted)

                // Información extra sobre Números Calientes (solo se muestra al revisar la columna)
                Text(
                    text = "Información de Números Calientes",
                    color = NfcrtsColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )

                if (summary.hotMatchesInColumn.isEmpty()) {
                    Text(
                        text = "Ningún número caliente detectado en esta columna.",
                        color = NfcrtsColors.TextSecondary,
                        fontSize = 12.sp
                    )
                } else {
                    summary.hotMatchesInColumn.forEach { match ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NfcrtsColors.CellBackground, RoundedCornerShape(6.dp))
                                .border(1.dp, NfcrtsColors.BorderActive, RoundedCornerShape(6.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "ID #${match.nfcId} — Ubicación Pos.${match.position}",
                                color = NfcrtsColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            if (match.notes.isNotEmpty()) {
                                match.notes.forEach { note ->
                                    Text(
                                        text = "• Nota: $note",
                                        color = NfcrtsColors.TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            } else {
                                Text(
                                    text = "Sin notas registradas para este ID.",
                                    color = NfcrtsColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                if (summary.allAssignedHotNumbers.isNotEmpty()) {
                    Text(
                        text = "Pendientes por leer (${summary.pendingHotNumbers.size}): " +
                            if (summary.pendingHotNumbers.isEmpty()) "Ninguno"
                            else summary.pendingHotNumbers.joinToString(", "),
                        color = NfcrtsColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }

                Text(
                    text = "Al confirmar se guarda esta tanda en la sesión actual y se vacía la columna. Usa \"Exportar\" para generar el CSV completo.",
                    color = NfcrtsColors.TextMuted,
                    fontSize = 11.sp
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Volver", color = NfcrtsColors.TextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmNext,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NfcrtsColors.GreenButton,
                    contentColor = NfcrtsColors.TextPrimary
                )
            ) {
                Text(
                    text = if (summary.hasEmptyManualFields) "Continuar con vacíos" else "Confirmar y Siguiente",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotesDialog(
    side: ColumnSide,
    listedIds: List<Int>,
    initialId: Int?,
    allNotes: List<NumberNoteEntity>,
    onAddNote: (Int, String) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var idInput by remember(initialId, listedIds) {
        mutableStateOf((initialId ?: listedIds.firstOrNull())?.toString().orEmpty())
    }
    var noteContent by remember { mutableStateOf("") }

    val selectedId = idInput.toIntOrNull()?.takeIf { it in FeatureConfig.MIN_TAG_ID..FeatureConfig.MAX_TAG_ID }
    val filteredNotes = remember(allNotes, selectedId) {
        if (selectedId != null) allNotes.filter { it.nfcId == selectedId } else allNotes.take(15)
    }
    val sdf = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NfcrtsColors.Surface,
        titleContentColor = NfcrtsColors.TextPrimary,
        textContentColor = NfcrtsColors.TextSecondary,
        title = {
            Text("Notas · ${side.label}", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (listedIds.isNotEmpty()) {
                    Text("IDs en esta columna:", fontSize = 12.sp, color = NfcrtsColors.TextSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listedIds.forEach { id ->
                            val isSelected = selectedId == id
                            Text(
                                text = "#$id",
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = NfcrtsColors.TextPrimary,
                                modifier = Modifier
                                    .background(
                                        if (isSelected) NfcrtsColors.GrayButton else NfcrtsColors.CellBackground,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (isSelected) NfcrtsColors.BorderActive else NfcrtsColors.BorderMuted,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .clickable { idInput = id.toString() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = idInput,
                    onValueChange = { idInput = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("Número ID (0-800)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = noteContent,
                    onValueChange = { noteContent = it },
                    label = { Text("Escribir nota...") },
                    minLines = 2,
                    maxLines = 4,
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        if (selectedId != null && noteContent.isNotBlank()) {
                            onAddNote(selectedId, noteContent)
                            noteContent = ""
                        }
                    },
                    enabled = selectedId != null && noteContent.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NfcrtsColors.GreenButton,
                        contentColor = NfcrtsColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Guardar nota")
                }

                HorizontalDivider(color = NfcrtsColors.BorderMuted)

                Text(
                    text = if (selectedId != null) "Notas de ID #$selectedId:" else "Últimas notas:",
                    color = NfcrtsColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                if (filteredNotes.isEmpty()) {
                    Text("Sin notas registradas.", fontSize = 12.sp, color = NfcrtsColors.TextMuted)
                } else {
                    filteredNotes.forEach { note ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NfcrtsColors.CellBackground, RoundedCornerShape(6.dp))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ID #${note.nfcId} · ${sdf.format(Date(note.createdAtMillis))}",
                                    color = NfcrtsColors.TextMuted,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = note.content,
                                    color = NfcrtsColors.TextPrimary,
                                    fontSize = 13.sp
                                )
                            }
                            IconButton(onClick = { onDeleteNote(note.id) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Eliminar nota",
                                    tint = NfcrtsColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = NfcrtsColors.TextPrimary)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderDialog(
    side: ColumnSide,
    listedIds: List<Int>,
    initialId: Int?,
    allReminders: List<ScheduledReminderEntity>,
    onSchedule: (Int, String, String, Long) -> Unit,
    onDeleteReminder: (ScheduledReminderEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var idInput by remember(initialId, listedIds) {
        mutableStateOf((initialId ?: listedIds.firstOrNull())?.toString().orEmpty())
    }
    var titleInput by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }
    var delayMinutesInput by remember { mutableStateOf("15") }

    val selectedId = idInput.toIntOrNull()?.takeIf { it in FeatureConfig.MIN_TAG_ID..FeatureConfig.MAX_TAG_ID }
    val delayMinutes = delayMinutesInput.toLongOrNull()?.coerceAtLeast(1L)
    val sdf = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NfcrtsColors.Surface,
        titleContentColor = NfcrtsColors.TextPrimary,
        textContentColor = NfcrtsColors.TextSecondary,
        title = {
            Text("Eventos y Avisos · ${side.label}", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (listedIds.isNotEmpty()) {
                    Text("IDs en esta columna:", fontSize = 12.sp, color = NfcrtsColors.TextSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listedIds.forEach { id ->
                            val isSelected = selectedId == id
                            Text(
                                text = "#$id",
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = NfcrtsColors.TextPrimary,
                                modifier = Modifier
                                    .background(
                                        if (isSelected) NfcrtsColors.GrayButton else NfcrtsColors.CellBackground,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (isSelected) NfcrtsColors.BorderActive else NfcrtsColors.BorderMuted,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .clickable { idInput = id.toString() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = idInput,
                        onValueChange = { idInput = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("ID (0-800)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = darkFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = delayMinutesInput,
                        onValueChange = { delayMinutesInput = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("En (min)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = darkFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Título del evento") },
                    singleLine = true,
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = messageInput,
                    onValueChange = { messageInput = it },
                    label = { Text("Detalle / notificación") },
                    minLines = 2,
                    maxLines = 3,
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        if (selectedId != null && delayMinutes != null) {
                            onSchedule(selectedId, titleInput, messageInput, delayMinutes)
                            titleInput = ""
                            messageInput = ""
                        }
                    },
                    enabled = selectedId != null && delayMinutes != null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NfcrtsColors.GreenButton,
                        contentColor = NfcrtsColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Agendar notificación")
                }

                HorizontalDivider(color = NfcrtsColors.BorderMuted)

                Text(
                    text = "Eventos programados (${allReminders.size}):",
                    color = NfcrtsColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                if (allReminders.isEmpty()) {
                    Text("No hay eventos agendados.", fontSize = 12.sp, color = NfcrtsColors.TextMuted)
                } else {
                    allReminders.forEach { reminder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NfcrtsColors.CellBackground, RoundedCornerShape(6.dp))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ID #${reminder.nfcId} · ${reminder.title}",
                                    color = NfcrtsColors.TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "${sdf.format(Date(reminder.scheduledAtMillis))} · " +
                                        if (reminder.completed) "Enviado" else "Pendiente",
                                    color = NfcrtsColors.TextMuted,
                                    fontSize = 11.sp
                                )
                                if (reminder.message.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = reminder.message,
                                        color = NfcrtsColors.TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteReminder(reminder) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Cancelar evento",
                                    tint = NfcrtsColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = NfcrtsColors.TextPrimary)
            }
        }
    )
}

/**
 * Diálogo de confirmación para el botón "Exportar".
 * Muestra todas las tandas acumuladas de la sesión + columnas activas en pantalla
 * que se empaquetarán juntas en un único CSV fechado en Descargas/NFCRTS/.
 */
@Composable
fun ExportSessionDialog(
    preview: SessionExportPreview,
    onDismiss: () -> Unit,
    onExportAndNewSession: () -> Unit,
    onExportKeepSession: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NfcrtsColors.Surface,
        titleContentColor = NfcrtsColors.TextPrimary,
        textContentColor = NfcrtsColors.TextSecondary,
        title = {
            Text(
                text = "Exportar CSV · Sesión #${preview.sessionId}",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Se exportarán ${preview.totalPairsToExport} pareja(s) de columnas en un único archivo CSV:",
                    color = NfcrtsColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "• Tandas guardadas con Siguiente: Izq ${preview.savedLeftBatches} · Der ${preview.savedRightBatches}",
                    fontSize = 12.sp
                )
                if (preview.activeLeftCount > 0 || preview.activeRightCount > 0) {
                    Text(
                        text = "• En pantalla ahora (se incluirán como última tanda): Izq ${preview.activeLeftCount} tags · Der ${preview.activeRightCount} tags",
                        color = NfcrtsColors.TextPrimary,
                        fontSize = 12.sp
                    )
                }

                if (preview.activeEmptyManualSummary.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NfcrtsColors.SurfaceElevated, RoundedCornerShape(6.dp))
                            .border(1.dp, NfcrtsColors.BorderActive, RoundedCornerShape(6.dp))
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "AVISO: Hay campos vacíos en pantalla",
                            color = NfcrtsColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        Text(
                            text = preview.activeEmptyManualSummary.joinToString(", ") +
                                ". Se registrará un log ALERTA al exportar.",
                            color = NfcrtsColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }

                HorizontalDivider(color = NfcrtsColors.BorderMuted)

                Text(
                    text = "Archivo destino:\nDescargas/NFCRTS/${preview.previewFileName}",
                    color = NfcrtsColors.TextMuted,
                    fontSize = 11.sp
                )

                Button(
                    onClick = onExportAndNewSession,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NfcrtsColors.GreenButton,
                        contentColor = NfcrtsColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Exportar y empezar nueva sesión", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onExportKeepSession,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NfcrtsColors.GrayButton,
                        contentColor = NfcrtsColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Exportar y mantener sesión actual")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = NfcrtsColors.TextSecondary)
            }
        }
    )
}

/**
 * Ventana emergente con teclado numérico propio (0-9, ',', borrar, limpiar y guardar).
 * Permite ingresar el dato decimal de cada ID rápidamente con una sola mano sin abrir
 * el teclado del sistema operativo.
 */
@Composable
fun NumericKeypadDialog(
    side: ColumnSide,
    slot: ColumnSlot,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var buffer by remember(side, slot.position) {
        mutableStateOf(slot.manualValue.replace('.', ','))
    }

    fun appendDigit(digit: String) {
        if (buffer.length >= 10) return
        buffer = when {
            buffer == "0" -> digit
            else -> buffer + digit
        }
    }

    fun appendComma() {
        if (buffer.contains(',') || buffer.length >= 9) return
        buffer = if (buffer.isEmpty()) "0," else "$buffer,"
    }

    fun backspace() {
        if (buffer.isNotEmpty()) buffer = buffer.dropLast(1)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NfcrtsColors.Surface,
        titleContentColor = NfcrtsColors.TextPrimary,
        textContentColor = NfcrtsColors.TextSecondary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ID #${slot.nfcId ?: "-"}",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = NfcrtsColors.TextPrimary
                )
                Text(
                    text = "${side.label} · Pos.${slot.position}",
                    fontSize = 12.sp,
                    color = NfcrtsColors.TextSecondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Pantalla del número en grande
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NfcrtsColors.CellBackground, RoundedCornerShape(8.dp))
                        .border(1.5.dp, NfcrtsColors.BorderActive, RoundedCornerShape(8.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (buffer.isEmpty()) "0,0" else buffer,
                        color = if (buffer.isEmpty()) NfcrtsColors.TextMuted else NfcrtsColors.TextPrimary,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    if (buffer.isNotEmpty()) {
                        Text(
                            text = "Limpiar",
                            color = NfcrtsColors.TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clickable { buffer = "" }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }

                // Teclado 0-9 y coma decimal (,)
                val rows = listOf(
                    listOf("7", "8", "9"),
                    listOf("4", "5", "6"),
                    listOf("1", "2", "3"),
                    listOf(",", "0", "⌫")
                )
                rows.forEach { rowKeys ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowKeys.forEach { key ->
                            Button(
                                onClick = {
                                    when (key) {
                                        "," -> appendComma()
                                        "⌫" -> backspace()
                                        else -> appendDigit(key)
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NfcrtsColors.SurfaceElevated,
                                    contentColor = NfcrtsColors.TextPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                            ) {
                                Text(
                                    text = key,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Button(
                    onClick = { onSave(buffer.trimEnd(',')) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NfcrtsColors.GreenButton,
                        contentColor = NfcrtsColors.TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text("Guardar", fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = NfcrtsColors.TextSecondary)
            }
        }
    )
}
