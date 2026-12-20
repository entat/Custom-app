package com.example.custom.features.shabbat

import com.example.custom.core.plugin.ReconcileAction

internal enum class ShabbatAction { ENTRY, ALARM, EXIT }

internal fun validLocationFixTime(fix: Long, now: Long): Long = fix.takeIf { it in 1..now } ?: 0L

internal fun nextShabbatAction(window: ShabbatWindow, alarms: Boolean, now: Long): Pair<ShabbatAction, Long>? =
    buildList {
        add(ShabbatAction.ENTRY to window.entryTimeMillis)
        if (alarms) {
            add(ShabbatAction.ALARM to window.firstAlarmMillis)
            add(ShabbatAction.ALARM to window.secondAlarmMillis)
        }
        add(ShabbatAction.EXIT to window.exitTimeMillis)
    }.filter { it.second > now }.minByOrNull { it.second }

/**
 * Decides how Shabbat mode should converge after boot, a clock change, an
 * app start, or a settings change.
 *
 * [inWindow] is null when the window cannot be computed (no saved location);
 * in that case an active session is left alone unless the feature was
 * disabled, because exiting on missing data could restore settings in the
 * middle of Shabbat.
 */
internal fun shabbatReconcileAction(
    enabled: Boolean,
    active: Boolean,
    inWindow: Boolean?,
    nowMillis: Long,
    activeWindowExitMillis: Long
): ReconcileAction = when {
    active && !enabled -> ReconcileAction.EXIT
    active && activeWindowExitMillis > 0L && nowMillis >= activeWindowExitMillis ->
        ReconcileAction.EXIT
    active && inWindow == false -> ReconcileAction.EXIT
    active && inWindow == true -> ReconcileAction.REAPPLY
    !active && enabled && inWindow == true -> ReconcileAction.ENTER
    else -> ReconcileAction.NONE
}

/** Settings whose restore snapshot must be kept because restoring failed. */
internal fun retainedAppliedSettings(
    applied: Set<String>,
    restored: Set<String>
): Set<String> = applied - restored
