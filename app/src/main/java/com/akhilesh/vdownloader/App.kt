package com.akhilesh.vdownloader

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        HistoryStore.init(this)

        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, "Downloads in progress", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT)
        )

        // Unpacking Python + yt-dlp takes a few seconds the first time; start it early.
        // Then keep yt-dlp fresh (sites change often): update at most once a day.
        appScope.launch {
            runCatching { Engine.ensureReady(this@App) }
            val prefs = getSharedPreferences("engine", MODE_PRIVATE)
            val last = prefs.getLong("lastUpdate", 0L)
            if (System.currentTimeMillis() - last > 24 * 3600 * 1000L) {
                runCatching { Engine.update(this@App) }
                    .onSuccess { prefs.edit().putLong("lastUpdate", System.currentTimeMillis()).apply() }
            }
        }
    }

    companion object {
        const val CHANNEL_PROGRESS = "progress"
        const val CHANNEL_DONE = "done"
    }
}
