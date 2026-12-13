package com.example.custom

import android.app.Application
import com.example.custom.core.i18n.LanguageRepository
import com.example.custom.core.notifications.NotificationHelper
import com.example.custom.core.plugin.FeatureRegistry
import com.example.custom.core.system.ShizukuHelper
import com.example.custom.core.system.UpdateCheckWorker

class CustomApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { LanguageRepository.load(this) }
        runCatching { NotificationHelper.ensureChannels(this) }
        runCatching { ShizukuHelper.init() }
        runCatching { FeatureRegistry.onAppStart(this) }
        runCatching { UpdateCheckWorker.schedule(this) }
    }
}
