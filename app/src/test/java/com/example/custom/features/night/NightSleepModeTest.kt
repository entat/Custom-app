package com.example.custom.features.night

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NightSleepModeTest {

    @Test
    fun nightWindowMatches0030To0700() {
        // Default 00:30 (30) to 07:00 (420)
        assertFalse(NightModeConfig.isMinuteInWindow(minuteOfDay = 0, startMinute = 30, endMinute = 420))   // 00:00
        assertFalse(NightModeConfig.isMinuteInWindow(minuteOfDay = 29, startMinute = 30, endMinute = 420))  // 00:29
        assertTrue(NightModeConfig.isMinuteInWindow(minuteOfDay = 30, startMinute = 30, endMinute = 420))   // 00:30
        assertTrue(NightModeConfig.isMinuteInWindow(minuteOfDay = 180, startMinute = 30, endMinute = 420))  // 03:00
        assertTrue(NightModeConfig.isMinuteInWindow(minuteOfDay = 419, startMinute = 30, endMinute = 420))  // 06:59
        assertFalse(NightModeConfig.isMinuteInWindow(minuteOfDay = 420, startMinute = 30, endMinute = 420)) // 07:00
        assertFalse(NightModeConfig.isMinuteInWindow(minuteOfDay = 1410, startMinute = 30, endMinute = 420)) // 23:30
    }

    @Test
    fun nightWindowHandlesMidnightWrapAround() {
        // 23:30 (1410) to 07:00 (420)
        assertFalse(NightModeConfig.isMinuteInWindow(1409, 1410, 420)) // 23:29
        assertTrue(NightModeConfig.isMinuteInWindow(1410, 1410, 420))  // 23:30
        assertTrue(NightModeConfig.isMinuteInWindow(0, 1410, 420))     // 00:00
        assertTrue(NightModeConfig.isMinuteInWindow(419, 1410, 420))   // 06:59
        assertFalse(NightModeConfig.isMinuteInWindow(420, 1410, 420))  // 07:00
    }

    @Test
    fun classifiesEssentialVsDistractingApps() {
        val ownPkg = "com.example.custom"

        val (fbDisp, _) = NightAppClassifier.classifyRuleBased(
            packageName = "com.facebook.katana",
            appLabel = "Facebook",
            androidCategory = ApplicationInfo.CATEGORY_SOCIAL,
            isGameFlag = false,
            isSystemApp = false,
            isBrowserIntentHandler = false,
            isDialerOrSmsHandler = false,
            ownPackageName = ownPkg
        )
        assertEquals(AppNightDisposition.DISTRACTING_BLOCKED, fbDisp)

        val (chromeDisp, _) = NightAppClassifier.classifyRuleBased(
            packageName = "com.android.chrome",
            appLabel = "Chrome",
            androidCategory = -1,
            isGameFlag = false,
            isSystemApp = false,
            isBrowserIntentHandler = true,
            isDialerOrSmsHandler = false,
            ownPackageName = ownPkg
        )
        assertEquals(AppNightDisposition.DISTRACTING_BLOCKED, chromeDisp)

        val (dialerDisp, _) = NightAppClassifier.classifyRuleBased(
            packageName = "com.google.android.dialer",
            appLabel = "Phone",
            androidCategory = -1,
            isGameFlag = false,
            isSystemApp = true,
            isBrowserIntentHandler = false,
            isDialerOrSmsHandler = true,
            ownPackageName = ownPkg
        )
        assertEquals(AppNightDisposition.ESSENTIAL_ALLOWED, dialerDisp)

        val (clockDisp, _) = NightAppClassifier.classifyRuleBased(
            packageName = "com.google.android.deskclock",
            appLabel = "Clock",
            androidCategory = -1,
            isGameFlag = false,
            isSystemApp = true,
            isBrowserIntentHandler = false,
            isDialerOrSmsHandler = false,
            ownPackageName = ownPkg
        )
        assertEquals(AppNightDisposition.ESSENTIAL_ALLOWED, clockDisp)

        val (selfDisp, _) = NightAppClassifier.classifyRuleBased(
            packageName = ownPkg,
            appLabel = "Custom Hub",
            androidCategory = -1,
            isGameFlag = false,
            isSystemApp = false,
            isBrowserIntentHandler = false,
            isDialerOrSmsHandler = false,
            ownPackageName = ownPkg
        )
        assertEquals(AppNightDisposition.ALWAYS_SYSTEM_SAFE, selfDisp)
    }
}
