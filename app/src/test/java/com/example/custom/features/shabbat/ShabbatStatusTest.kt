package com.example.custom.features.shabbat

import com.example.custom.core.plugin.ReconcileAction

import org.junit.Assert.*
import org.junit.Test

class ShabbatStatusTest {
    @Test fun cachedFixRetainsSourceTime() {
        assertEquals(10L, validLocationFixTime(10, 1000))
        assertEquals(0L, validLocationFixTime(0, 1000))
        assertEquals(0L, validLocationFixTime(1001, 1000))
    }

    @Test fun nextActionSkipsPastAndDisabledAlarms() {
        val w = ShabbatWindow(10, 50, 20, 30, 9, 51)
        assertEquals(ShabbatAction.ENTRY to 10L, nextShabbatAction(w, true, 9))
        assertEquals(ShabbatAction.ALARM to 30L, nextShabbatAction(w, true, 20))
        assertEquals(ShabbatAction.EXIT to 50L, nextShabbatAction(w, false, 20))
        assertNull(nextShabbatAction(w, true, 50))
    }

    @Test fun reconcileEntersInsideWindowAndReappliesWhileActive() {
        assertEquals(
            ReconcileAction.ENTER,
            shabbatReconcileAction(enabled = true, active = false, inWindow = true, nowMillis = 100, activeWindowExitMillis = 0)
        )
        assertEquals(
            ReconcileAction.REAPPLY,
            shabbatReconcileAction(enabled = true, active = true, inWindow = true, nowMillis = 100, activeWindowExitMillis = 200)
        )
    }

    @Test fun reconcileExitsAfterWindowOrWhenDisabled() {
        // Phone was off at exit and booted on Sunday.
        assertEquals(
            ReconcileAction.EXIT,
            shabbatReconcileAction(enabled = true, active = true, inWindow = false, nowMillis = 300, activeWindowExitMillis = 200)
        )
        // Disabled mid-Shabbat: restore even though still inside the window.
        assertEquals(
            ReconcileAction.EXIT,
            shabbatReconcileAction(enabled = false, active = true, inWindow = true, nowMillis = 100, activeWindowExitMillis = 200)
        )
        // Recorded exit time passed even if the window math disagrees.
        assertEquals(
            ReconcileAction.EXIT,
            shabbatReconcileAction(enabled = true, active = true, inWindow = true, nowMillis = 200, activeWindowExitMillis = 200)
        )
    }

    @Test fun reconcileLeavesActiveSessionAloneWithoutLocation() {
        assertEquals(
            ReconcileAction.NONE,
            shabbatReconcileAction(enabled = true, active = true, inWindow = null, nowMillis = 100, activeWindowExitMillis = 0)
        )
        assertEquals(
            ReconcileAction.EXIT,
            shabbatReconcileAction(enabled = false, active = true, inWindow = null, nowMillis = 100, activeWindowExitMillis = 0)
        )
        assertEquals(
            ReconcileAction.NONE,
            shabbatReconcileAction(enabled = true, active = false, inWindow = false, nowMillis = 100, activeWindowExitMillis = 0)
        )
    }

    @Test fun failedRestoreKeepsSnapshotForRetry() {
        assertEquals(
            setOf("wifi"),
            retainedAppliedSettings(setOf("wifi", "bluetooth"), setOf("bluetooth"))
        )
        assertEquals(
            emptySet<String>(),
            retainedAppliedSettings(setOf("wifi"), setOf("wifi"))
        )
    }
}
