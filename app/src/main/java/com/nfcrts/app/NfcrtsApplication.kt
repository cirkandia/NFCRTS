package com.nfcrts.app

import android.app.Application
import com.nfcrts.app.reminders.ReminderNotificationHelper

class NfcrtsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderNotificationHelper.ensureChannel(this)
    }
}
