package com.example.custom.features.night

import com.example.custom.core.plugin.ReconcileAction

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NightRecoveryTest {
    private fun at(hour: Int) = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(2026, Calendar.DECEMBER, 14, hour, 0)
    }

    @Test fun testRunsOutsideScheduleAndExpires() {
        val noon = at(12)
        val mode = NightModeConfig(testUntilElapsedMillis = 120_000L)
        assertTrue(mode.shouldEnforce(noon.timeInMillis, noon, 1L))
        assertFalse(mode.shouldRunScheduled(noon.timeInMillis, noon))
        assertFalse(mode.shouldEnforce(noon.timeInMillis, noon, 120_000L))
        assertFalse(mode.copy(enabled = false).shouldEnforce(noon.timeInMillis, noon, 1L))
    }

    @Test fun secondTapCannotExtendTestAndTestDoesNotCrossTheScheduleBoundary() {
        val duration = 120_000L
        assertTrue(canStartNightTest(true, false, false, duration + 1, duration))
        assertFalse(canStartNightTest(true, true, false, duration + 1, duration))
        assertFalse(canStartNightTest(true, false, true, duration + 1, duration))
        assertFalse(canStartNightTest(true, false, false, duration, duration))
        assertFalse(canStartNightTest(false, false, false, duration + 1, duration))
    }

    @Test fun ambiguousOrMissingFocusFailsOpen() {
        assertNull(NightBlockPolicy.singleFocusedWindow(listOf(false, false)) { it })
        assertNull(NightBlockPolicy.singleFocusedWindow(listOf(true, true)) { it })
        assertEquals(true, NightBlockPolicy.singleFocusedWindow(listOf(false, true)) { it })
    }

    @Test fun releaseSuppressesEnforcementUntilTheNightEnds() {
        val night = at(2)
        val mode = NightModeConfig(releasedUntilMillis = at(7).timeInMillis)
        assertFalse(mode.shouldEnforce(night.timeInMillis, night, 1L))
        val next = at(2).apply { add(Calendar.DAY_OF_YEAR, 1) }
        assertTrue(mode.shouldEnforce(next.timeInMillis, next, 1L))
    }

    @Test fun incidentalWindowsCannotTriggerBlocker() {
        assertFalse(NightBlockPolicy.isEligibleWindow(false, true))
        assertFalse(NightBlockPolicy.isEligibleWindow(true, false))
        assertTrue(NightBlockPolicy.isEligibleWindow(true, true))
        assertFalse(NightBlockPolicy.canTarget(false))
        assertTrue(NightBlockPolicy.canTarget(true))
    }

    @Test fun recoveryPackagesCannotBeBlockedByNormalClassification() {
        assertTrue(NightAppClassifier.isAlwaysSystemSafe("com.android.settings", "test"))
        assertTrue(NightAppClassifier.isAlwaysSystemSafe("com.android.systemui", "test"))
        assertTrue(NightAppClassifier.isAlwaysSystemSafe("vendor.settings", "test", setOf("vendor.settings")))
        assertTrue(NightAppClassifier.isAlwaysSystemSafe("test", "test"))
    }

    @Test fun reconcileConvergesSessionWithWindow() {
        // Booted at 02:00 with no session: enter.
        assertEquals(
            ReconcileAction.ENTER,
            nightReconcileAction(enabled = true, sessionActive = false, shouldRun = true)
        )
        // Booted at 07:00 with a session still marked active: exit/restore.
        assertEquals(
            ReconcileAction.EXIT,
            nightReconcileAction(enabled = true, sessionActive = true, shouldRun = false)
        )
        // Disabled mid-night: exit even though still inside the window.
        assertEquals(
            ReconcileAction.EXIT,
            nightReconcileAction(enabled = false, sessionActive = true, shouldRun = true)
        )
        // Reboot inside the window: re-apply without overwriting snapshot.
        assertEquals(
            ReconcileAction.REAPPLY,
            nightReconcileAction(enabled = true, sessionActive = true, shouldRun = true)
        )
        assertEquals(
            ReconcileAction.NONE,
            nightReconcileAction(enabled = true, sessionActive = false, shouldRun = false)
        )
        assertEquals(
            ReconcileAction.NONE,
            nightReconcileAction(enabled = false, sessionActive = false, shouldRun = false)
        )
    }
}
