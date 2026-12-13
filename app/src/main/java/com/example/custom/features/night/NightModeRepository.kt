package com.example.custom.features.night

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Locale

data class NightModeConfig(
    val enabled: Boolean = true,
    val startMinutesOfDay: Int = 30,  // 00:30
    val endMinutesOfDay: Int = 420,   // 07:00
    val forceStopWithShizuku: Boolean = true,
    val enableGrayscaleAtNight: Boolean = false,
    val enableDndAtNight: Boolean = false,
    val customAllowedPackages: Set<String> = emptySet(),
    val customBlockedPackages: Set<String> = emptySet(),
    val isNightSessionActive: Boolean = false,
    val lastBlockedLabel: String = "",
    val lastActionSummary: String = ""
) {
    fun isCurrentlyNightWindow(calendar: Calendar = Calendar.getInstance()): Boolean {
        val currentMinutes = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        return isMinuteInWindow(currentMinutes, startMinutesOfDay, endMinutesOfDay)
    }

    companion object {
        fun isMinuteInWindow(minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
            return if (startMinute <= endMinute) {
                minuteOfDay in startMinute until endMinute
            } else {
                // Wraps past midnight (e.g., 23:30 .. 07:00)
                minuteOfDay >= startMinute || minuteOfDay < endMinute
            }
        }

        fun formatMinutes(minutesOfDay: Int): String {
            val h = (minutesOfDay / 60) % 24
            val m = minutesOfDay % 60
            return String.format(Locale.US, "%02d:%02d", h, m)
        }
    }
}

object NightModeRepository {
    private const val PREFS_NAME = "feature_night_sleep_mode"

    private const val KEY_ENABLED = "enabled"
    private const val KEY_START_MIN = "start_min"
    private const val KEY_END_MIN = "end_min"
    private const val KEY_FORCE_STOP = "force_stop_shizuku"
    private const val KEY_GRAYSCALE = "grayscale"
    private const val KEY_DND = "dnd"
    private const val KEY_CUSTOM_ALLOWED = "custom_allowed"
    private const val KEY_CUSTOM_BLOCKED = "custom_blocked"
    private const val KEY_SESSION_ACTIVE = "session_active"
    private const val KEY_LAST_BLOCKED = "last_blocked"
    private const val KEY_LAST_SUMMARY = "last_summary"

    private val _state = MutableStateFlow(NightModeConfig())
    val state: StateFlow<NightModeConfig> = _state.asStateFlow()

    @Synchronized
    fun load(context: Context): NightModeConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cfg = NightModeConfig(
            enabled = p.getBoolean(KEY_ENABLED, true),
            startMinutesOfDay = p.getInt(KEY_START_MIN, 30).coerceIn(0, 1439),
            endMinutesOfDay = p.getInt(KEY_END_MIN, 420).coerceIn(0, 1439),
            forceStopWithShizuku = p.getBoolean(KEY_FORCE_STOP, true),
            enableGrayscaleAtNight = p.getBoolean(KEY_GRAYSCALE, false),
            enableDndAtNight = p.getBoolean(KEY_DND, false),
            customAllowedPackages = p.getStringSet(KEY_CUSTOM_ALLOWED, emptySet())?.toSet().orEmpty(),
            customBlockedPackages = p.getStringSet(KEY_CUSTOM_BLOCKED, emptySet())?.toSet().orEmpty(),
            isNightSessionActive = p.getBoolean(KEY_SESSION_ACTIVE, false),
            lastBlockedLabel = p.getString(KEY_LAST_BLOCKED, "").orEmpty(),
            lastActionSummary = p.getString(KEY_LAST_SUMMARY, "").orEmpty()
        )
        _state.value = cfg
        return cfg
    }

    @Synchronized
    fun update(context: Context, transform: (NightModeConfig) -> NightModeConfig): NightModeConfig {
        val current = load(context)
        val next = transform(current)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, next.enabled)
            .putInt(KEY_START_MIN, next.startMinutesOfDay)
            .putInt(KEY_END_MIN, next.endMinutesOfDay)
            .putBoolean(KEY_FORCE_STOP, next.forceStopWithShizuku)
            .putBoolean(KEY_GRAYSCALE, next.enableGrayscaleAtNight)
            .putBoolean(KEY_DND, next.enableDndAtNight)
            .putStringSet(KEY_CUSTOM_ALLOWED, next.customAllowedPackages)
            .putStringSet(KEY_CUSTOM_BLOCKED, next.customBlockedPackages)
            .putBoolean(KEY_SESSION_ACTIVE, next.isNightSessionActive)
            .putString(KEY_LAST_BLOCKED, next.lastBlockedLabel)
            .putString(KEY_LAST_SUMMARY, next.lastActionSummary)
            .apply()
        _state.value = next
        return next
    }

    fun setAppNightAllowed(context: Context, packageName: String, allowed: Boolean) {
        update(context) { cfg ->
            val newAllowed = cfg.customAllowedPackages.toMutableSet()
            val newBlocked = cfg.customBlockedPackages.toMutableSet()
            if (allowed) {
                newAllowed.add(packageName)
                newBlocked.remove(packageName)
            } else {
                newBlocked.add(packageName)
                newAllowed.remove(packageName)
            }
            cfg.copy(
                customAllowedPackages = newAllowed,
                customBlockedPackages = newBlocked
            )
        }
    }
}
