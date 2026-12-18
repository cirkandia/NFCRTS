package com.nfcrts.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nfcrts.app.ui.screens.ColumnReviewDialog
import com.nfcrts.app.ui.screens.ConfigScreen
import com.nfcrts.app.ui.screens.HotlistScreen
import com.nfcrts.app.ui.screens.LogsScreen
import com.nfcrts.app.ui.screens.MainScanScreen
import com.nfcrts.app.ui.screens.NotesDialog
import com.nfcrts.app.ui.screens.ReminderDialog
import com.nfcrts.app.ui.theme.NfcrtsColors
import com.nfcrts.app.ui.viewmodel.AppScreen
import com.nfcrts.app.ui.viewmodel.MainViewModel

@Composable
fun NfcrtsApp(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val hotNumbers by viewModel.hotNumbers.collectAsState()
    val notes by viewModel.notes.collectAsState()
    val reminders by viewModel.reminders.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val batches by viewModel.batches.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        containerColor = NfcrtsColors.Background,
        topBar = {
            TopNavBar(
                currentScreen = uiState.currentScreen,
                pendingHotCount = hotNumbers.count { !it.scannedInSession },
                onNavigate = viewModel::navigateTo
            )
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = NfcrtsColors.SurfaceElevated,
                    contentColor = NfcrtsColors.TextPrimary
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (uiState.currentScreen) {
                AppScreen.MAIN -> MainScanScreen(
                    uiState = uiState,
                    onSelectSide = viewModel::selectActiveSide,
                    onManualValueChange = viewModel::updateManualValue,
                    onFutureFieldChange = viewModel::updateFutureField,
                    onClearSlot = viewModel::clearSingleSlot,
                    onPressNext = viewModel::requestColumnNext,
                    onPressNotes = viewModel::openNotesDialog,
                    onPressReminders = viewModel::openReminderDialog,
                    onDismissOverlay = viewModel::dismissOverlay
                )

                AppScreen.HOTLIST -> HotlistScreen(
                    hotNumbers = hotNumbers,
                    onAddFromText = viewModel::addHotNumbersFromText,
                    onRemove = viewModel::removeHotNumber,
                    onResetSession = viewModel::resetHotSession
                )

                AppScreen.LOGS -> LogsScreen(
                    logs = logs,
                    onClearLogs = viewModel::clearLogs
                )

                AppScreen.CONFIG -> ConfigScreen(
                    activeSide = uiState.activeSide,
                    batches = batches,
                    onSimulateScan = { raw ->
                        viewModel.navigateTo(AppScreen.MAIN)
                        viewModel.simulateScan(raw)
                    }
                )
            }
        }
    }

    // Diálogo de revisión al tocar "Siguiente" (avisos de vacíos + info extra de números calientes)
    uiState.reviewDialog?.let { summary ->
        ColumnReviewDialog(
            summary = summary,
            onDismiss = viewModel::dismissReviewDialog,
            onConfirmNext = viewModel::confirmColumnNext
        )
    }

    // Diálogo de notas (botón gris 1)
    uiState.notesDialogSide?.let { side ->
        NotesDialog(
            side = side,
            columnSlots = viewModel.slotsFor(side),
            initialId = uiState.notesDialogInitialId,
            allNotes = notes,
            onAddNote = viewModel::addNote,
            onDeleteNote = viewModel::deleteNote,
            onDismiss = viewModel::dismissNotesDialog
        )
    }

    // Diálogo de eventos y notificaciones (botón gris 2)
    uiState.reminderDialogSide?.let { side ->
        ReminderDialog(
            side = side,
            columnSlots = viewModel.slotsFor(side),
            initialId = uiState.reminderDialogInitialId,
            allReminders = reminders,
            onSchedule = viewModel::scheduleReminder,
            onDeleteReminder = viewModel::deleteReminder,
            onDismiss = viewModel::dismissReminderDialog
        )
    }
}

@Composable
private fun TopNavBar(
    currentScreen: AppScreen,
    pendingHotCount: Int,
    onNavigate: (AppScreen) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(NfcrtsColors.TopBar)
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "NFCRTS",
            color = NfcrtsColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clickable { onNavigate(AppScreen.MAIN) }
                .padding(horizontal = 4.dp)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            NavChip(
                label = "Scan",
                selected = currentScreen == AppScreen.MAIN,
                onClick = { onNavigate(AppScreen.MAIN) }
            )
            NavChip(
                label = if (pendingHotCount > 0) "Lista ($pendingHotCount)" else "Lista",
                selected = currentScreen == AppScreen.HOTLIST,
                onClick = { onNavigate(AppScreen.HOTLIST) }
            )
            NavChip(
                label = "Logs",
                selected = currentScreen == AppScreen.LOGS,
                onClick = { onNavigate(AppScreen.LOGS) }
            )
            NavChip(
                label = "Config",
                selected = currentScreen == AppScreen.CONFIG,
                onClick = { onNavigate(AppScreen.CONFIG) }
            )
        }
    }
}

@Composable
private fun NavChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Text(
        text = label,
        color = if (selected) NfcrtsColors.TextPrimary else NfcrtsColors.TextSecondary,
        fontSize = 11.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier
            .background(
                if (selected) NfcrtsColors.GrayButton else NfcrtsColors.Surface,
                RoundedCornerShape(5.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    )
}
