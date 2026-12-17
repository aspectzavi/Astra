package com.envisio.astra

import android.app.Application
import com.envisio.astra.core.logging.AppLogger
import com.envisio.astra.service.NotificationController

class AssistantApplication : Application() {

    lateinit var container: AstraContainer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppLogger.i(TAG, "AssistantApplication initializing...")

        container = AstraContainer(this)
        NotificationController.createNotificationChannel(this)

        AppLogger.i(TAG, "AssistantApplication initialized successfully.")
    }

    companion object {
        private const val TAG = "AssistantApplication"
        lateinit var instance: AssistantApplication
            private set
    }
}
