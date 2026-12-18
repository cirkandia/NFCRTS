package com.nfcrts.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nfcrts.app.data.local.HotNumberEntity
import com.nfcrts.app.ui.theme.NfcrtsColors

@Composable
fun HotlistScreen(
    hotNumbers: List<HotNumberEntity>,
    onAddFromText: (String) -> Unit,
    onRemove: (Int) -> Unit,
    onResetSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    var rawText by remember { mutableStateOf("") }
    val scannedCount = hotNumbers.count { it.scannedInSession }
    val pendingCount = hotNumbers.size - scannedCount

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NfcrtsColors.Background)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Lista de Números Calientes (Revisión)",
            color = NfcrtsColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Anota los IDs (0-800) separados por salto de línea, coma o espacio. La alerta y detalles aparecerán al revisar la columna.",
            color = NfcrtsColors.TextSecondary,
            fontSize = 12.sp
        )

        OutlinedTextField(
            value = rawText,
            onValueChange = { rawText = it },
            label = { Text("Ej: 15, 42, 128, 604") },
            minLines = 2,
            maxLines = 4,
            colors = darkFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    onAddFromText(rawText)
                    rawText = ""
                },
                enabled = rawText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NfcrtsColors.GreenButton,
                    contentColor = NfcrtsColors.TextPrimary
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("Agregar a lista")
            }

            OutlinedButton(
                onClick = onResetSession,
                enabled = hotNumbers.isNotEmpty()
            ) {
                Text("Reiniciar sesión", color = NfcrtsColors.TextPrimary, fontSize = 12.sp)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NfcrtsColors.Surface, RoundedCornerShape(6.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Total: ${hotNumbers.size}", color = NfcrtsColors.TextPrimary, fontSize = 13.sp)
            Text("Leídos: $scannedCount", color = NfcrtsColors.TextSecondary, fontSize = 13.sp)
            Text("Pendientes: $pendingCount", color = NfcrtsColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }

        if (hotNumbers.isEmpty()) {
            Text(
                text = "No hay números calientes registrados todavía.",
                color = NfcrtsColors.TextMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 12.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(hotNumbers, key = { it.nfcId }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NfcrtsColors.Surface, RoundedCornerShape(6.dp))
                            .border(1.dp, NfcrtsColors.BorderMuted, RoundedCornerShape(6.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "ID #${item.nfcId}",
                                color = NfcrtsColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (item.scannedInSession) "Estado: Escaneado" else "Estado: Pendiente de lectura",
                                color = if (item.scannedInSession) NfcrtsColors.TextSecondary else NfcrtsColors.TextPrimary,
                                fontSize = 12.sp
                            )
                        }
                        IconButton(onClick = { onRemove(item.nfcId) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Quitar",
                                tint = NfcrtsColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
