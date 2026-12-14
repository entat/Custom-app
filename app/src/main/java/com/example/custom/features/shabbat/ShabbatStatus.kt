package com.example.custom.features.shabbat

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
