package com.nfcrts.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import com.nfcrts.app.data.local.BatchEntity
import com.nfcrts.app.model.ColumnSide
import com.nfcrts.app.ui.theme.NfcrtsColors

@Composable
fun ConfigScreen(
    activeSide: ColumnSide,
    csvExportEnabled: Boolean,
    currentSessionId: Int,
    batches: List<BatchEntity>,
    onToggleCsvExport: (Boolean) -> Unit,
    onSimulateScan: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var simulatedId by remember { mutableStateOf("") }
    val sessionBatches = remember(batches, currentSessionId) {
        batches.filter { it.sessionId == currentSessionId }
    }
    val sessionLeft = sessionBatches.count { it.side == ColumnSide.LEFT.csvCode }
    val sessionRight = sessionBatches.count { it.side == ColumnSide.RIGHT.csvCode }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NfcrtsColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Configuración y Estado",
            color = NfcrtsColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        // Interruptor en caliente para activar/desactivar exportación CSV sin recompilar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(NfcrtsColors.Surface, RoundedCornerShape(8.dp))
                .border(1.dp, NfcrtsColors.BorderMuted, RoundedCornerShape(8.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Exportación CSV (Descargas)",
                        color = NfcrtsColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (csvExportEnabled) "ACTIVADA — usa el botón Exportar" else "DESACTIVADA — solo guarda en BD local",
                        color = NfcrtsColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = csvExportEnabled,
                    onCheckedChange = onToggleCsvExport,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = NfcrtsColors.TextPrimary,
                        checkedTrackColor = NfcrtsColors.GreenButton,
                        uncheckedThumbColor = NfcrtsColors.TextSecondary,
                        uncheckedTrackColor = NfcrtsColors.CellBackground
                    )
                )
            }
            Text(
                text = "• Destino: Descargas/NFCRTS/CSV_Final_YYYY-MM-DD_HH-mm-ss.csv",
                color = NfcrtsColors.TextSecondary,
                fontSize = 12.sp
            )
            Text(
                text = "• Sesión activa #$currentSessionId: Izq $sessionLeft tanda(s) · Der $sessionRight tanda(s) (Total histórico: ${batches.size})",
                color = NfcrtsColors.TextSecondary,
                fontSize = 12.sp
            )
        }

        InfoCard(
            title = "NFC (NTAG213 / NTAG215)",
            lines = listOf(
                "Rango de IDs válidos: ${FeatureConfig.MIN_TAG_ID} a ${FeatureConfig.MAX_TAG_ID}",
                "Duplicados entre columnas: BLOQUEADOS",
                "Escritura NFC desde app: " + if (FeatureConfig.ENABLE_NFC_TAG_WRITING) "Activa" else "Reservada para futuro (actualmente NFC Tools)"
            )
        )

        HorizontalDivider(color = NfcrtsColors.BorderMuted)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(NfcrtsColors.Surface, RoundedCornerShape(8.dp))
                .border(1.dp, NfcrtsColors.BorderMuted, RoundedCornerShape(8.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Simulador de Escaneo NFC (Pruebas)",
                color = NfcrtsColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Envía un ID simulado (0-800) hacia la columna activa actual (${activeSide.label}) para probar la cola, duplicados, tandas y exportación.",
                color = NfcrtsColors.TextSecondary,
                fontSize = 12.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = simulatedId,
                    onValueChange = { simulatedId = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("ID (0-800)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = darkFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onSimulateScan(simulatedId)
                        simulatedId = ""
                    },
                    enabled = simulatedId.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NfcrtsColors.GrayButton,
                        contentColor = NfcrtsColors.TextPrimary
                    )
                ) {
                    Text("Simular")
                }
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, lines: List<String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NfcrtsColors.Surface, RoundedCornerShape(8.dp))
            .border(1.dp, NfcrtsColors.BorderMuted, RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            color = NfcrtsColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        lines.forEach { line ->
            Text(
                text = "• $line",
                color = NfcrtsColors.TextSecondary,
                fontSize = 12.sp
            )
        }
    }
}
