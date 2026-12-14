package com.example.custom.features.night

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NightSleepModeTest {

    @Test
    fun defaultNightWindowEndsAtSix() {
        val config = NightModeConfig()
        assertEquals(30, config.startMinutesOfDay)
        assertEquals(360, config.endMinutesOfDay)
        fun inWindow(minute: Int) = NightModeConfig.isMinuteInWindow(
            minute, config.startMinutesOfDay, config.endMinutesOfDay
        )
        assertFalse(inWindow(29))
        assertTrue(inWindow(30))
        assertTrue(inWindow(359))
        assertFalse(inWindow(360))
    }

    @Test
    fun customNightWindowCanStillEndAtSeven() {
        val config = NightModeConfig(endMinutesOfDay = 420)
        assertTrue(NightModeConfig.isMinuteInWindow(360, config.startMinutesOfDay, config.endMinutesOfDay))
        assertFalse(NightModeConfig.isMinuteInWindow(420, config.startMinutesOfDay, config.endMinutesOfDay))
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
