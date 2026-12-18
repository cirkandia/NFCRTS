package com.nfcrts.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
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
import com.nfcrts.app.data.local.AppLogEntity
import com.nfcrts.app.ui.theme.NfcrtsColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(
    logs: List<AppLogEntity>,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf("TODOS") }
    val filteredLogs = remember(logs, selectedFilter) {
        if (selectedFilter == "TODOS") logs else logs.filter { it.level == selectedFilter }
    }
    val sdf = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NfcrtsColors.Background)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Logs y Alertas (${filteredLogs.size})",
                color = NfcrtsColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            OutlinedButton(onClick = onClearLogs, enabled = logs.isNotEmpty()) {
                Text("Limpiar", color = NfcrtsColors.TextPrimary, fontSize = 12.sp)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("TODOS", "ALERTA", "WARN", "INFO").forEach { filter ->
                val isSelected = selectedFilter == filter
                Text(
                    text = filter,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = NfcrtsColors.TextPrimary,
                    modifier = Modifier
                        .background(
                            if (isSelected) NfcrtsColors.GrayButton else NfcrtsColors.Surface,
                            RoundedCornerShape(6.dp)
                        )
                        .border(
                            1.dp,
                            if (isSelected) NfcrtsColors.BorderActive else NfcrtsColors.BorderMuted,
                            RoundedCornerShape(6.dp)
                        )
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (filteredLogs.isEmpty()) {
            Text(
                text = "Sin registros para este filtro.",
                color = NfcrtsColors.TextMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 12.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredLogs, key = { it.id }) { log ->
                    val isHigh = log.level == "ALERTA"
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (isHigh) NfcrtsColors.SurfaceElevated else NfcrtsColors.Surface,
                                RoundedCornerShape(6.dp)
                            )
                            .border(
                                width = if (isHigh) 1.5.dp else 1.dp,
                                color = if (isHigh) NfcrtsColors.BorderActive else NfcrtsColors.BorderMuted,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "[${log.level}] ${log.category}" +
                                    (log.nfcId?.let { " · ID #$it" } ?: ""),
                                color = NfcrtsColors.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = sdf.format(Date(log.timestampMillis)),
                                color = NfcrtsColors.TextMuted,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = log.message,
                            color = NfcrtsColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}
