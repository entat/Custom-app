package com.example.custom.features.shabbat

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class ShabbatConfig(
    val enabled: Boolean = true,
    val isShabbatModeActive: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationLabel: String = "",
    val locationUpdatedAtMillis: Long = 0L,
    val tzeitAngle: TzeitAngle = TzeitAngle.STANDARD_8_5,
    val sunsetOffsetMinutes: Int = 0,
    val alarmEnabled: Boolean = true,
    val alarmHour: Int = 9,
    val alarmMinute: Int = 0,
    val alarmRingSeconds: Int = 60,
    val alarmGapMinutes: Int = 5,
    val toggleWifi: Boolean = true,
    val toggleBluetooth: Boolean = true,
    val toggleLocation: Boolean = true,
    val toggleBatterySaver: Boolean = true,
    val toggleDoNotDisturb: Boolean = false,
    val toggleAutoSync: Boolean = true,
    val prevWifiEnabled: Boolean? = null,
    val prevBluetoothEnabled: Boolean? = null,
    val prevLocationEnabled: Boolean? = null,
    val prevBatterySaverEnabled: Boolean? = null,
    val prevAutoSyncEnabled: Boolean? = null,
    val prevZenMode: Int? = null,
    /** Device settings this session actually changed and must restore. */
    val appliedSettings: Set<String> = emptySet(),
    /** Exit time of the window this session belongs to, 0 if manual/unknown. */
    val activeWindowExitMillis: Long = 0L,
    val lastActionSummary: String = ""
)

object ShabbatRepository {
    private const val PREFS_NAME = "feature_shabbat_mode"

    private const val KEY_ENABLED = "enabled"
    private const val KEY_ACTIVE_NOW = "active_now"
    private const val KEY_HAS_LOCATION = "has_location"
    private const val KEY_LAT = "lat"
    private const val KEY_LON = "lon"
    private const val KEY_LOC_LABEL = "loc_label"
    private const val KEY_LOC_UPDATED = "location_fix_time"
    private const val KEY_TZEIT_ANGLE = "tzeit_angle"
    private const val KEY_SUNSET_OFFSET = "sunset_offset"
    private const val KEY_ALARM_ENABLED = "alarm_enabled"
    private const val KEY_ALARM_HOUR = "alarm_hour"
    private const val KEY_ALARM_MINUTE = "alarm_minute"
    private const val KEY_ALARM_RING_SEC = "alarm_ring_sec"
    private const val KEY_ALARM_GAP_MIN = "alarm_gap_min"
    private const val KEY_TOGGLE_WIFI = "toggle_wifi"
    private const val KEY_TOGGLE_BT = "toggle_bt"
    private const val KEY_TOGGLE_LOCATION = "toggle_loc"
    private const val KEY_TOGGLE_BATTERY_SAVER = "toggle_battery_saver"
    private const val KEY_TOGGLE_DND = "toggle_dnd"
    private const val KEY_TOGGLE_SYNC = "toggle_sync"
    private const val KEY_PREV_WIFI = "prev_wifi"
    private const val KEY_PREV_BT = "prev_bt"
    private const val KEY_PREV_LOC = "prev_loc"
    private const val KEY_PREV_BS = "prev_bs"
    private const val KEY_PREV_SYNC = "prev_sync"
    private const val KEY_PREV_ZEN = "prev_zen"
    private const val KEY_APPLIED_SETTINGS = "applied_settings"
    private const val KEY_ACTIVE_WINDOW_EXIT = "active_window_exit"
    private const val KEY_LAST_SUMMARY = "last_summary"

    private val _state = MutableStateFlow(ShabbatConfig())
    val state: StateFlow<ShabbatConfig> = _state.asStateFlow()

    @Synchronized
    fun load(context: Context): ShabbatConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hasLoc = p.getBoolean(KEY_HAS_LOCATION, false)
        val angleName = p.getString(KEY_TZEIT_ANGLE, TzeitAngle.STANDARD_8_5.name)
        val angle = TzeitAngle.entries.firstOrNull { it.name == angleName } ?: TzeitAngle.STANDARD_8_5

        val config = ShabbatConfig(
            enabled = p.getBoolean(KEY_ENABLED, true),
            isShabbatModeActive = p.getBoolean(KEY_ACTIVE_NOW, false),
            latitude = if (hasLoc) Double.fromBits(p.getLong(KEY_LAT, 0L)) else null,
            longitude = if (hasLoc) Double.fromBits(p.getLong(KEY_LON, 0L)) else null,
            locationLabel = p.getString(KEY_LOC_LABEL, "").orEmpty(),
            locationUpdatedAtMillis = p.getLong(KEY_LOC_UPDATED, 0L),
            tzeitAngle = angle,
            sunsetOffsetMinutes = p.getInt(KEY_SUNSET_OFFSET, 0),
            alarmEnabled = p.getBoolean(KEY_ALARM_ENABLED, true),
            alarmHour = p.getInt(KEY_ALARM_HOUR, 9),
            alarmMinute = p.getInt(KEY_ALARM_MINUTE, 0),
            alarmRingSeconds = p.getInt(KEY_ALARM_RING_SEC, 60),
            alarmGapMinutes = p.getInt(KEY_ALARM_GAP_MIN, 5),
            toggleWifi = p.getBoolean(KEY_TOGGLE_WIFI, true),
            toggleBluetooth = p.getBoolean(KEY_TOGGLE_BT, true),
            toggleLocation = p.getBoolean(KEY_TOGGLE_LOCATION, true),
            toggleBatterySaver = p.getBoolean(KEY_TOGGLE_BATTERY_SAVER, true),
            toggleDoNotDisturb = p.getBoolean(KEY_TOGGLE_DND, false),
            toggleAutoSync = p.getBoolean(KEY_TOGGLE_SYNC, true),
            prevWifiEnabled = if (p.contains(KEY_PREV_WIFI)) p.getBoolean(KEY_PREV_WIFI, true) else null,
            prevBluetoothEnabled = if (p.contains(KEY_PREV_BT)) p.getBoolean(KEY_PREV_BT, false) else null,
            prevLocationEnabled = if (p.contains(KEY_PREV_LOC)) p.getBoolean(KEY_PREV_LOC, true) else null,
            prevBatterySaverEnabled = if (p.contains(KEY_PREV_BS)) p.getBoolean(KEY_PREV_BS, false) else null,
            prevAutoSyncEnabled = if (p.contains(KEY_PREV_SYNC)) p.getBoolean(KEY_PREV_SYNC, true) else null,
            prevZenMode = if (p.contains(KEY_PREV_ZEN)) p.getInt(KEY_PREV_ZEN, 0) else null,
            appliedSettings = p.getStringSet(KEY_APPLIED_SETTINGS, emptySet())?.toSet().orEmpty(),
            activeWindowExitMillis = p.getLong(KEY_ACTIVE_WINDOW_EXIT, 0L),
            lastActionSummary = p.getString(KEY_LAST_SUMMARY, "").orEmpty()
        )
        _state.value = config
        return config
    }

    @Synchronized
    fun update(
        context: Context,
        commit: Boolean = false,
        transform: (ShabbatConfig) -> ShabbatConfig
    ): ShabbatConfig {
        val current = load(context)
        val next = transform(current)
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        editor.putBoolean(KEY_ENABLED, next.enabled)
        editor.putBoolean(KEY_ACTIVE_NOW, next.isShabbatModeActive)
        if (next.latitude != null && next.longitude != null) {
            editor.putBoolean(KEY_HAS_LOCATION, true)
            editor.putLong(KEY_LAT, next.latitude.toRawBits())
            editor.putLong(KEY_LON, next.longitude.toRawBits())
        } else {
            editor.putBoolean(KEY_HAS_LOCATION, false)
        }
        editor.putString(KEY_LOC_LABEL, next.locationLabel)
        editor.putLong(KEY_LOC_UPDATED, next.locationUpdatedAtMillis)
        editor.putString(KEY_TZEIT_ANGLE, next.tzeitAngle.name)
        editor.putInt(KEY_SUNSET_OFFSET, next.sunsetOffsetMinutes)
        editor.putBoolean(KEY_ALARM_ENABLED, next.alarmEnabled)
        editor.putInt(KEY_ALARM_HOUR, next.alarmHour)
        editor.putInt(KEY_ALARM_MINUTE, next.alarmMinute)
        editor.putInt(KEY_ALARM_RING_SEC, next.alarmRingSeconds)
        editor.putInt(KEY_ALARM_GAP_MIN, next.alarmGapMinutes)
        editor.putBoolean(KEY_TOGGLE_WIFI, next.toggleWifi)
        editor.putBoolean(KEY_TOGGLE_BT, next.toggleBluetooth)
        editor.putBoolean(KEY_TOGGLE_LOCATION, next.toggleLocation)
        editor.putBoolean(KEY_TOGGLE_BATTERY_SAVER, next.toggleBatterySaver)
        editor.putBoolean(KEY_TOGGLE_DND, next.toggleDoNotDisturb)
        editor.putBoolean(KEY_TOGGLE_SYNC, next.toggleAutoSync)

        if (next.prevWifiEnabled != null) editor.putBoolean(KEY_PREV_WIFI, next.prevWifiEnabled) else editor.remove(KEY_PREV_WIFI)
        if (next.prevBluetoothEnabled != null) editor.putBoolean(KEY_PREV_BT, next.prevBluetoothEnabled) else editor.remove(KEY_PREV_BT)
        if (next.prevLocationEnabled != null) editor.putBoolean(KEY_PREV_LOC, next.prevLocationEnabled) else editor.remove(KEY_PREV_LOC)
        if (next.prevBatterySaverEnabled != null) editor.putBoolean(KEY_PREV_BS, next.prevBatterySaverEnabled) else editor.remove(KEY_PREV_BS)
        if (next.prevAutoSyncEnabled != null) editor.putBoolean(KEY_PREV_SYNC, next.prevAutoSyncEnabled) else editor.remove(KEY_PREV_SYNC)
        if (next.prevZenMode != null) editor.putInt(KEY_PREV_ZEN, next.prevZenMode) else editor.remove(KEY_PREV_ZEN)
        editor.putString(KEY_LAST_SUMMARY, next.lastActionSummary)
        editor.putStringSet(KEY_APPLIED_SETTINGS, next.appliedSettings)
        editor.putLong(KEY_ACTIVE_WINDOW_EXIT, next.activeWindowExitMillis)
        // Snapshot/restore writes use commit() so a crash or reboot right
        // after changing device settings cannot lose the restore values.
        if (commit) editor.commit() else editor.apply()

        _state.value = next
        // Any change that can move the window or the desired device state
        // reconciles immediately, whichever caller made it. This is what
        // makes disabling the feature mid-Shabbat restore settings, and
        // enabling it inside the window enter right away.
        val reconcileRelevant = current.enabled != next.enabled ||
            current.toggleWifi != next.toggleWifi ||
            current.toggleBluetooth != next.toggleBluetooth ||
            current.toggleLocation != next.toggleLocation ||
            current.toggleBatterySaver != next.toggleBatterySaver ||
            current.toggleDoNotDisturb != next.toggleDoNotDisturb ||
            current.toggleAutoSync != next.toggleAutoSync ||
            current.tzeitAngle != next.tzeitAngle ||
            current.sunsetOffsetMinutes != next.sunsetOffsetMinutes ||
            current.latitude != next.latitude ||
            current.longitude != next.longitude
        if (reconcileRelevant) {
            val appContext = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                ShabbatDeviceController.reconcile(appContext)
            }
        }
        return next
    }
}
