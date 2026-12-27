package com.opmax.ui

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.work.WorkManager

/**
 * Clears up after the AI Coach, which 1.0.3 removed: the API keys it kept, its settings, its daily job and
 * any brief still in the notification shade. Without this an update would leave someone's key on the phone
 * with no screen left to delete it from.
 */
internal object RemovedCoach {
    private val FILES = listOf("noop_ai_secure_prefs", "noop_coach_brief", "noop_coach_draft")

    fun clear(context: Context) {
        val app = context.applicationContext
        val left = FILES.filter { app.getSharedPreferences(it, Context.MODE_PRIVATE).all.isNotEmpty() }
        val prefs = OpmaxPrefs.of(app)
        val settings = prefs.all.keys.filter { it.startsWith("noop.coach") }
        if (left.isEmpty() && settings.isEmpty()) return
        // The key first, so nothing below can stop it going.
        left.forEach(app::deleteSharedPreferences)
        prefs.edit().apply { settings.forEach(::remove) }.apply()
        app.getSharedPreferences("noop_widget", Context.MODE_PRIVATE).run {
            val brief = all.keys.filter { "brief" in it.lowercase() }
            edit().apply { brief.forEach(::remove) }.apply()
        }
        runCatching { WorkManager.getInstance(app).cancelUniqueWork("opmax_coach_brief_daily") }
        runCatching {
            NotificationManagerCompat.from(app).apply {
                cancel(4213)
                cancel(4214)
                deleteNotificationChannel("noop_coach_brief")
            }
        }
    }
}
