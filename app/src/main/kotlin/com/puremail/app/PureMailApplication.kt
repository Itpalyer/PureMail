package com.puremail.app

import android.app.Application
import com.puremail.core.mailengine.MailSyncWorker
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class PureMailApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        MailSyncWorker.schedulePeriodicSync(this)
    }
}
