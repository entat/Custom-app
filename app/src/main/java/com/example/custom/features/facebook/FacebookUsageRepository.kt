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
    val limitMessengerSentReels: Boolean = false,
    val messengerSentReelCount: Int = 0,
    val messengerReelsViewedToday: Int = 0,
    val lastDetectedSource: String = "",
    val currentlyOnFacebook: Boolean = false
) {
    val dailyLimitSeconds: Int get() = dailyLimitMinutes * 60
    val remainingSeconds: Int get() = (dailyLimitSeconds - usedSecondsToday).coerceAtLeast(0)
    val isLimitReached: Boolean get() = enabled && usedSecondsToday >= dailyLimitSeconds
}

object FacebookUsageRepository {
    const val MIN_DAILY_LIMIT_MINUTES = 1
    const val MAX_DAILY_LIMIT_MINUTES = 20

    private const val PREFS_NAME = "feature_facebook_limiter"
    private const val KEY_DATE = "date_key"
    private const val KEY_USED_SECONDS = "used_seconds"
    private const val KEY_LIMIT_MINUTES = "limit_minutes"
    private const val KEY_INCLUDE_MESSENGER = "include_messenger_app"
    private const val KEY_LIMIT_MESSENGER_REELS = "limit_messenger_sent_reels"
    private const val KEY_MESSENGER_SENT_REEL_COUNT = "messenger_sent_reel_count"
    private const val KEY_MESSENGER_REELS_VIEWED = "messenger_reels_viewed"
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
                .putInt(KEY_MESSENGER_REELS_VIEWED, 0)
                .apply()
            0
        }
        val viewedReels = if (savedDate == today) {
            prefs.getInt(KEY_MESSENGER_REELS_VIEWED, 0)
        } else 0

        val snapshot = FacebookUsageSnapshot(
            dateKey = today,
            usedSecondsToday = usedSeconds,
            dailyLimitMinutes = coerceDailyLimitMinutes(prefs.getInt(KEY_LIMIT_MINUTES, 10)),
            includeMessengerApp = prefs.getBoolean(KEY_INCLUDE_MESSENGER, false),
            limitMessengerSentReels = prefs.getBoolean(KEY_LIMIT_MESSENGER_REELS, false),
            messengerSentReelCount = prefs.getInt(KEY_MESSENGER_SENT_REEL_COUNT, 0),
            messengerReelsViewedToday = viewedReels,
            lastDetectedSource = prefs.getString(KEY_LAST_SOURCE, "").orEmpty(),
            currentlyOnFacebook = _state.value.currentlyOnFacebook
        )
        _state.value = snapshot
        return snapshot
    }

    @Synchronized
    fun setDailyLimitMinutes(context: Context, minutes: Int) {
        val clamped = coerceDailyLimitMinutes(minutes)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LIMIT_MINUTES, clamped)
            .apply()
        load(context)
    }

    fun coerceDailyLimitMinutes(minutes: Int): Int =
        minutes.coerceIn(MIN_DAILY_LIMIT_MINUTES, MAX_DAILY_LIMIT_MINUTES)

    @Synchronized
    fun setIncludeMessengerApp(context: Context, include: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_INCLUDE_MESSENGER, include)
            .apply()
        load(context)
    }

    @Synchronized
    fun setLimitMessengerSentReels(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LIMIT_MESSENGER_REELS, enabled)
            .apply()
        load(context)
    }

    @Synchronized
    fun updateMessengerSentReelCount(context: Context, count: Int) {
        val clamped = count.coerceIn(0, 100)
        val current = load(context)
        if (current.messengerSentReelCount == clamped) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_MESSENGER_SENT_REEL_COUNT, clamped)
            .apply()
        load(context)
    }

    @Synchronized
    fun recordMessengerReelViewed(context: Context): FacebookUsageSnapshot {
        val current = load(context)
        val next = (current.messengerReelsViewedToday + 1).coerceAtMost(100)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_MESSENGER_REELS_VIEWED, next)
            .apply()
        val updated = current.copy(messengerReelsViewedToday = next)
        _state.value = updated
        return updated
    }

    @Synchronized
    fun resetMessengerReelsViewed(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_MESSENGER_REELS_VIEWED, 0)
            .apply()
        load(context)
    }

    @Synchronized
    fun recordSecondOnFacebook(context: Context, sourceLabel: String): FacebookUsageSnapshot {
        val current = load(context)
        if (!current.enabled) return current
        val nextSeconds = (current.usedSecondsToday + 1).coerceAtMost(current.dailyLimitSeconds + 60)
        if (needsCounterWrite(current, nextSeconds, sourceLabel)) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_DATE, current.dateKey)
                .putInt(KEY_USED_SECONDS, nextSeconds)
                .putString(KEY_LAST_SOURCE, sourceLabel)
                .apply()
        }

        val updated = current.copy(
            usedSecondsToday = nextSeconds,
            lastDetectedSource = sourceLabel,
            currentlyOnFacebook = true
        )
        _state.value = updated
        return updated
    }

    internal fun needsCounterWrite(current: FacebookUsageSnapshot, seconds: Int, source: String): Boolean =
        current.usedSecondsToday != seconds || current.lastDetectedSource != source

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
