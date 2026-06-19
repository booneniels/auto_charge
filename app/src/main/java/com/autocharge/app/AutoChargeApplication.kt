package com.autocharge.app

import android.app.Application
import com.autocharge.app.notification.NotificationChannels
import com.autocharge.app.observability.LogTreePlanter
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class AutoChargeApplication : Application() {

    @Inject lateinit var logTreePlanter: LogTreePlanter
    @Inject lateinit var notificationChannels: NotificationChannels

    override fun onCreate() {
        super.onCreate()
        logTreePlanter.plant()
        notificationChannels.ensureCreated()
    }
}
