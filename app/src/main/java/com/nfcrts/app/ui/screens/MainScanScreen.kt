package com.nfcrts.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nfcrts.app.model.ColumnSide
import com.nfcrts.app.model.ColumnSlot
import com.nfcrts.app.model.ScanOverlayState
import com.nfcrts.app.ui.theme.NfcrtsColors
import com.nfcrts.app.ui.viewmodel.MainUiState

@Composable
fun MainScanScreen(
    uiState: MainUiState,
    sessionBatchCount: Int,
    onSelectSide: (ColumnSide) -> Unit,
    onOpenKeypad: (ColumnSide, Int) -> Unit,
    onFutureFieldChange: (ColumnSide, Int, String) -> Unit,
    onClearSlot: (ColumnSide, Int) -> Unit,
    onPressNext: (ColumnSide) -> Unit,
    onPressNotes: (ColumnSide, Int?) -> Unit,
    onPressReminders: (ColumnSide, Int?) -> Unit,
    onPressExport: () -> Unit,
    onPressExtraFuture: () -> Unit,
    onDismissOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    var slotActionTarget by remember { mutableStateOf<Pair<ColumnSide, ColumnSlot>?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NfcrtsColors.Background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!uiState.nfcAvailable || !uiState.nfcEnabled) {
                Text(
                    text = if (!uiState.nfcAvailable) {
                        "NFC no disponible en este dispositivo (puedes usar el simulador en Config)"
                    } else {
                        "NFC desactivado — actívalo en ajustes de Android para escanear tags"
                    },
                    color = NfcrtsColors.TextSecondary,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NfcrtsColors.Surface, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }

            // Dos columnas paralelas (Izquierda y Derecha) igual al boceto
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ColumnPanel(
                    side = ColumnSide.LEFT,
                    title = "IZQUIERDA",
                    isActive = uiState.activeSide == ColumnSide.LEFT,
                    slots = uiState.leftSlots,
                    primaryGrayLabel = "Notas",
                    primaryGrayIcon = Icons.Default.EditNote,
                    secondaryGrayLabel = if (sessionBatchCount > 0) "Exportar ($sessionBatchCount)" else "Exportar",
                    secondaryGrayIcon = Icons.Default.Download,
                    onSelectColumn = { onSelectSide(ColumnSide.LEFT) },
                    onManualCellClick = { pos -> onOpenKeypad(ColumnSide.LEFT, pos) },
                    onFutureFieldChange = { pos, value -> onFutureFieldChange(ColumnSide.LEFT, pos, value) },
                    onSlotIdClick = { slot ->
                        if (slot.isOccupied) {
                            slotActionTarget = ColumnSide.LEFT to slot
                        } else {
                            onSelectSide(ColumnSide.LEFT)
                        }
                    },
                    onPressNext = { onPressNext(ColumnSide.LEFT) },
                    onPressPrimaryGray = { onPressNotes(ColumnSide.LEFT, null) },
                    onPressSecondaryGray = onPressExport,
                    modifier = Modifier.weight(1f)
                )

                ColumnPanel(
                    side = ColumnSide.RIGHT,
                    title = "DERECHA",
                    isActive = uiState.activeSide == ColumnSide.RIGHT,
                    slots = uiState.rightSlots,
                    primaryGrayLabel = "Eventos",
                    primaryGrayIcon = Icons.Default.NotificationsActive,
                    secondaryGrayLabel = "Extra",
                    secondaryGrayIcon = Icons.Default.MoreHoriz,
                    onSelectColumn = { onSelectSide(ColumnSide.RIGHT) },
                    onManualCellClick = { pos -> onOpenKeypad(ColumnSide.RIGHT, pos) },
                    onFutureFieldChange = { pos, value -> onFutureFieldChange(ColumnSide.RIGHT, pos, value) },
                    onSlotIdClick = { slot ->
                        if (slot.isOccupied) {
                            slotActionTarget = ColumnSide.RIGHT to slot
                        } else {
                            onSelectSide(ColumnSide.RIGHT)
                        }
                    },
                    onPressNext = { onPressNext(ColumnSide.RIGHT) },
                    onPressPrimaryGray = { onPressReminders(ColumnSide.RIGHT, null) },
                    onPressSecondaryGray = onPressExtraFuture,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Número en grande al momento del escaneo (letra blanca sobre fondo gris oscuro)
        AnimatedVisibility(
            visible = uiState.overlay != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            uiState.overlay?.let { overlay ->
                BigScanOverlay(
                    overlay = overlay,
                    onDismiss = onDismissOverlay
                )
            }
        }
    }

    // Menú rápido al tocar un ID ya escaneado en cualquiera de las columnas
    slotActionTarget?.let { (side, slot) ->
        val id = slot.nfcId
        if (id != null) {
            AlertDialog(
                onDismissRequest = { slotActionTarget = null },
                containerColor = NfcrtsColors.Surface,
                titleContentColor = NfcrtsColors.TextPrimary,
                textContentColor = NfcrtsColors.TextSecondary,
                title = {
                    Text("ID #$id · ${side.label} Pos.${slot.position}", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                slotActionTarget = null
                                onPressNotes(side, id)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NfcrtsColors.GrayButton,
                                contentColor = NfcrtsColors.TextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Agregar / ver notas de #$id")
                        }
                        Button(
                            onClick = {
                                slotActionTarget = null
                                onPressReminders(side, id)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NfcrtsColors.GrayButton,
                                contentColor = NfcrtsColors.TextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Agendar evento / aviso para #$id")
                        }
                        Button(
                            onClick = {
                                slotActionTarget = null
                                onClearSlot(side, slot.position)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NfcrtsColors.CellBackground,
                                contentColor = NfcrtsColors.TextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Quitar de la posición ${slot.position}")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { slotActionTarget = null }) {
                        Text("Cerrar", color = NfcrtsColors.TextPrimary)
                    }
                }
            )
        }
    }
}

@Composable
private fun ColumnPanel(
    side: ColumnSide,
    title: String,
    isActive: Boolean,
    slots: List<ColumnSlot>,
    primaryGrayLabel: String,
    primaryGrayIcon: androidx.compose.ui.graphics.vector.ImageVector,
    secondaryGrayLabel: String,
    secondaryGrayIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onSelectColumn: () -> Unit,
    onManualCellClick: (Int) -> Unit,
    onFutureFieldChange: (Int, String) -> Unit,
    onSlotIdClick: (ColumnSlot) -> Unit,
    onPressNext: () -> Unit,
    onPressPrimaryGray: () -> Unit,
    onPressSecondaryGray: () -> Unit,
    modifier: Modifier = Modifier
) {
    val occupiedCount = slots.count { it.isOccupied }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NfcrtsColors.Surface, RoundedCornerShape(8.dp))
            .border(
                width = if (isActive) 2.dp else 1.dp,
                color = if (isActive) NfcrtsColors.BorderActive else NfcrtsColors.BorderMuted,
                shape = RoundedCornerShape(8.dp)
            )
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Encabezado seleccionable para elegir columna activa
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isActive) NfcrtsColors.SurfaceElevated else NfcrtsColors.CellBackground,
                    RoundedCornerShape(6.dp)
                )
                .clickable(onClick = onSelectColumn)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = NfcrtsColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isActive) "ACTIVA $occupiedCount/6" else "$occupiedCount/6",
                color = if (isActive) NfcrtsColors.TextPrimary else NfcrtsColors.TextSecondary,
                fontSize = 10.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
            )
        }

        // Encabezado de las 3 sub-columnas (ID | Dato | Futuro)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "ID",
                color = NfcrtsColors.TextSecondary,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(0.95f)
            )
            Text(
                text = "Dato",
                color = NfcrtsColors.TextSecondary,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1.25f)
            )
            Text(
                text = "Extra",
                color = NfcrtsColors.TextMuted,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(0.75f)
            )
        }

        // Grilla fija de 6 filas x 3 espacios (orden FIFO estricto 1..6)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            slots.forEach { slot ->
                SlotRow(
                    slot = slot,
                    onIdClick = { onSlotIdClick(slot) },
                    onManualClick = { onManualCellClick(slot.position) },
                    onFutureChange = { value -> onFutureFieldChange(slot.position, value) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Botón verde: Siguiente (revisar -> guardar/CSV -> vaciar columna)
        Button(
            onClick = onPressNext,
            shape = RoundedCornerShape(6.dp),
            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = NfcrtsColors.GreenButton,
                contentColor = NfcrtsColors.TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
        ) {
            Text(
                text = "Siguiente",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }

        // Botón gris 1: Notas (izq) / Eventos (der)
        Button(
            onClick = onPressPrimaryGray,
            shape = RoundedCornerShape(6.dp),
            contentPadding = PaddingValues(vertical = 6.dp, horizontal = 6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = NfcrtsColors.GrayButton,
                contentColor = NfcrtsColors.TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
        ) {
            Icon(
                imageVector = primaryGrayIcon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(text = primaryGrayLabel, fontSize = 12.sp, maxLines = 1)
        }

        // Botón gris 2 (más pequeño): Exportar (izq) / Extra reservado (der)
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Button(
                onClick = onPressSecondaryGray,
                shape = RoundedCornerShape(6.dp),
                contentPadding = PaddingValues(vertical = 4.dp, horizontal = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NfcrtsColors.GrayButton,
                    contentColor = NfcrtsColors.TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth(0.82f)
                    .height(34.dp)
            ) {
                Icon(
                    imageVector = secondaryGrayIcon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = secondaryGrayLabel,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SlotRow(
    slot: ColumnSlot,
    onIdClick: () -> Unit,
    onManualClick: () -> Unit,
    onFutureChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Celda 1: Número NFC escaneado (0..800)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(0.95f)
                .fillMaxSize()
                .background(
                    if (slot.isOccupied) NfcrtsColors.SurfaceElevated else NfcrtsColors.CellBackground,
                    RoundedCornerShape(4.dp)
                )
                .border(
                    width = 1.dp,
                    color = if (slot.isOccupied) NfcrtsColors.TextSecondary else NfcrtsColors.BorderMuted,
                    shape = RoundedCornerShape(4.dp)
                )
                .clickable(onClick = onIdClick)
        ) {
            Text(
                text = slot.nfcId?.toString() ?: "${slot.position}",
                color = if (slot.isOccupied) NfcrtsColors.TextPrimary else NfcrtsColors.TextMuted,
                fontSize = if (slot.isOccupied) 16.sp else 11.sp,
                fontWeight = if (slot.isOccupied) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }

        // Celda 2: Dato decimal — al tocar abre la ventana numérica propia (0-9 y ,)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1.25f)
                .fillMaxSize()
                .background(NfcrtsColors.CellBackground, RoundedCornerShape(4.dp))
                .border(
                    width = 1.dp,
                    color = if (slot.isOccupied) NfcrtsColors.BorderMuted else NfcrtsColors.SurfaceElevated,
                    shape = RoundedCornerShape(4.dp)
                )
                .clickable(enabled = slot.isOccupied, onClick = onManualClick)
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = when {
                    !slot.isOccupied -> ""
                    slot.manualValue.isNotBlank() -> slot.manualValue.replace('.', ',')
                    else -> "0,0"
                },
                color = if (slot.manualValue.isNotBlank()) NfcrtsColors.TextPrimary else NfcrtsColors.TextMuted,
                fontSize = if (slot.manualValue.isNotBlank()) 14.sp else 12.sp,
                fontWeight = if (slot.manualValue.isNotBlank()) FontWeight.Medium else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }

        // Celda 3: Espacio reservado para usos futuros
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(0.75f)
                .fillMaxSize()
                .background(NfcrtsColors.CellBackground, RoundedCornerShape(4.dp))
                .border(1.dp, NfcrtsColors.SurfaceElevated, RoundedCornerShape(4.dp))
                .padding(horizontal = 3.dp)
        ) {
            BasicTextField(
                value = slot.futureField,
                onValueChange = onFutureChange,
                enabled = slot.isOccupied,
                singleLine = true,
                cursorBrush = SolidColor(NfcrtsColors.TextPrimary),
                textStyle = TextStyle(
                    color = NfcrtsColors.TextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                ),
                decorationBox = { inner ->
                    if (slot.futureField.isEmpty()) {
                        Text(
                            text = "·",
                            color = NfcrtsColors.TextMuted,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    inner()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun BigScanOverlay(
    overlay: ScanOverlayState,
    onDismiss: () -> Unit
) {
    val borderColor = if (overlay.isHotNumber) NfcrtsColors.HotAlertRed else NfcrtsColors.BorderActive
    val borderWidth = if (overlay.isHotNumber) 3.dp else 2.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .background(NfcrtsColors.OverlayBackground, RoundedCornerShape(14.dp))
            .border(borderWidth, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 24.dp, vertical = 28.dp)
    ) {
        if (overlay.isHotNumber) {
            Text(
                text = "⚠ ALERTA · NÚMERO CALIENTE",
                color = NfcrtsColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .background(NfcrtsColors.HotAlertRed, RoundedCornerShape(6.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
        Text(
            text = overlay.title,
            color = NfcrtsColors.TextPrimary,
            fontSize = if (overlay.isErrorOrWarning) 34.sp else 84.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
        overlay.subtitle?.let { sub ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = sub,
                color = NfcrtsColors.TextSecondary,
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
