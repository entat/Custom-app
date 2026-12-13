package com.example.custom.features.facebook

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Locale

data class FacebookUsageSnapshot(
    val enabled: Boolean = true,
    val dateKey: String = "",
    val usedSecondsToday: Int = 0,
    val dailyLimitMinutes: Int = 10,
    val includeMessengerApp: Boolean = false,
    val lastDetectedSource: String = "",
    val currentlyOnFacebook: Boolean = false
) {
    val dailyLimitSeconds: Int get() = dailyLimitMinutes * 60
    val remainingSeconds: Int get() = (dailyLimitSeconds - usedSecondsToday).coerceAtLeast(0)
    val isLimitReached: Boolean get() = enabled && usedSecondsToday >= dailyLimitSeconds
}

object FacebookUsageRepository {
    private const val PREFS_NAME = "feature_facebook_limiter"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_DATE = "date_key"
    private const val KEY_USED_SECONDS = "used_seconds"
    private const val KEY_LIMIT_MINUTES = "limit_minutes"
    private const val KEY_INCLUDE_MESSENGER = "include_messenger_app"
    private const val KEY_LAST_SOURCE = "last_source"

    private val _state = MutableStateFlow(FacebookUsageSnapshot())
    val state: StateFlow<FacebookUsageSnapshot> = _state.asStateFlow()

    @Synchronized
    fun load(context: Context): FacebookUsageSnapshot {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val today = currentDateKey()
        val savedDate = prefs.getString(KEY_DATE, null)
        val usedSeconds = if (savedDate == today) {
            prefs.getInt(KEY_USED_SECONDS, 0)
        } else {
            prefs.edit()
                .putString(KEY_DATE, today)
                .putInt(KEY_USED_SECONDS, 0)
                .apply()
            0
        }

        val snapshot = FacebookUsageSnapshot(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            dateKey = today,
            usedSecondsToday = usedSeconds,
            dailyLimitMinutes = prefs.getInt(KEY_LIMIT_MINUTES, 10).coerceIn(1, 180),
            includeMessengerApp = prefs.getBoolean(KEY_INCLUDE_MESSENGER, false),
            lastDetectedSource = prefs.getString(KEY_LAST_SOURCE, "").orEmpty(),
            currentlyOnFacebook = _state.value.currentlyOnFacebook
        )
        _state.value = snapshot
        return snapshot
    }

    @Synchronized
    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
        load(context)
    }

    @Synchronized
    fun setDailyLimitMinutes(context: Context, minutes: Int) {
        val clamped = minutes.coerceIn(1, 180)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LIMIT_MINUTES, clamped)
            .apply()
        load(context)
    }

    @Synchronized
    fun setIncludeMessengerApp(context: Context, include: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_INCLUDE_MESSENGER, include)
            .apply()
        load(context)
    }

    @Synchronized
    fun recordSecondOnFacebook(context: Context, sourceLabel: String): FacebookUsageSnapshot {
        val current = load(context)
        if (!current.enabled) return current
        val nextSeconds = (current.usedSecondsToday + 1).coerceAtMost(current.dailyLimitSeconds + 60)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DATE, current.dateKey)
            .putInt(KEY_USED_SECONDS, nextSeconds)
            .putString(KEY_LAST_SOURCE, sourceLabel)
            .apply()

        val updated = current.copy(
            usedSecondsToday = nextSeconds,
            lastDetectedSource = sourceLabel,
            currentlyOnFacebook = true
        )
        _state.value = updated
        return updated
    }

    @Synchronized
    fun updatePresence(context: Context, onFacebook: Boolean, sourceLabel: String = "") {
        val current = load(context)
        if (sourceLabel.isNotBlank() && sourceLabel != current.lastDetectedSource) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_SOURCE, sourceLabel)
                .apply()
        }
        _state.value = current.copy(
            currentlyOnFacebook = onFacebook,
            lastDetectedSource = if (sourceLabel.isNotBlank()) sourceLabel else current.lastDetectedSource
        )
    }

    @Synchronized
    fun resetTodayForTestingOrManualClear(context: Context) {
        val today = currentDateKey()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DATE, today)
            .putInt(KEY_USED_SECONDS, 0)
            .apply()
        load(context)
    }

    fun currentDateKey(calendar: Calendar = Calendar.getInstance()): String {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    fun formatDuration(seconds: Int): String {
        val mins = seconds / 60
        val secs = seconds % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
