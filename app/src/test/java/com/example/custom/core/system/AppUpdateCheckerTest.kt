package com.example.custom.core.system

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `newer semantic versions are detected`() {
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.13", "1.0.14"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.13", "v1.1.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0", "1.0.1"))
    }

    @Test
    fun `equal and older versions are not detected as updates`() {
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.14", "1.0.14"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.1.0", "1.0.14"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.14", "1.0.13"))
    }

    @Test
    fun `only the project GitHub release apk URL is trusted`() {
        assertTrue(
            AppUpdateChecker.isTrustedApkUrl(
                "https://github.com/entat/Custom-app/releases/download/v1.0.14/app-debug.apk"
            )
        )
        assertFalse(AppUpdateChecker.isTrustedApkUrl("https://example.com/app.apk"))
        assertFalse(AppUpdateChecker.isTrustedApkUrl("https://github.com/entat/Other-app/releases/download/v1/app.apk"))
        assertFalse(AppUpdateChecker.isTrustedApkUrl("https://github.com/entat/Custom-app/releases"))
        assertFalse(AppUpdateChecker.isTrustedApkUrl("http://github.com/entat/Custom-app/releases/download/v1/app.apk"))
    }
}
