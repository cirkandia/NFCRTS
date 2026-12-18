package com.nfcrts.app.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nfcrts.app.data.local.AppDatabase
import java.util.UUID
import java.util.concurrent.TimeUnit

object ReminderNotificationHelper {
    const val CHANNEL_ID = "nfcrts_reminders_channel"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Recordatorios y Eventos NFCRTS",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notificaciones agendadas sobre números NFC registrados"
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }
}

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val nfcId = inputData.getInt(KEY_NFC_ID, -1)
        val title = inputData.getString(KEY_TITLE) ?: "Recordatorio NFCRTS"
        val message = inputData.getString(KEY_MESSAGE) ?: "Revisión programada"

        ReminderNotificationHelper.ensureChannel(applicationContext)

        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

        if (canNotify) {
            val notification = NotificationCompat.Builder(applicationContext, ReminderNotificationHelper.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(if (nfcId >= 0) "ID #$nfcId — $title" else title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()

            NotificationManagerCompat.from(applicationContext)
                .notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
        }

        // Marcar recordatorio como completado en BD
        runCatching {
            AppDatabase.getInstance(applicationContext)
                .reminderDao()
                .markCompletedByWorkId(id.toString())
        }

        return Result.success()
    }

    companion object {
        const val KEY_NFC_ID = "nfc_id"
        const val KEY_TITLE = "title"
        const val KEY_MESSAGE = "message"
    }
}

object ReminderScheduler {

    fun scheduleReminder(
        context: Context,
        nfcId: Int,
        title: String,
        message: String,
        delayMinutes: Long
    ): UUID {
        ReminderNotificationHelper.ensureChannel(context)

        val safeDelay = delayMinutes.coerceAtLeast(1L)
        val inputData = Data.Builder()
            .putInt(ReminderWorker.KEY_NFC_ID, nfcId)
            .putString(ReminderWorker.KEY_TITLE, title)
            .putString(ReminderWorker.KEY_MESSAGE, message)
            .build()

        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(safeDelay, TimeUnit.MINUTES)
            .setInputData(inputData)
            .build()

        WorkManager.getInstance(context).enqueue(request)
        return request.id
    }

    fun cancelReminder(context: Context, workRequestId: String) {
        runCatching {
            WorkManager.getInstance(context).cancelWorkById(UUID.fromString(workRequestId))
        }
    }
}
