package com.autocharge.app

import android.app.Application
import com.autocharge.app.notification.NotificationChannels
import com.autocharge.app.observability.LogTreePlanter
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import timber.log.Timber

@HiltAndroidApp
class AutoChargeApplication : Application() {

    @Inject lateinit var logTreePlanter: LogTreePlanter
    @Inject lateinit var notificationChannels: NotificationChannels

    override fun onCreate() {
        super.onCreate()
        logTreePlanter.plant()
        notificationChannels.ensureCreated()
        Timber.tag(TAG).i(
            "Application onCreate (debug=%s, pid=%d)",
            BuildConfig.DEBUG,
            android.os.Process.myPid(),
        )
    }

    private companion object {
        const val TAG = "AutoCharge/App"
    }
}
