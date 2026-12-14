package com.example.custom.core.backup

import org.junit.Assert.*
import org.junit.Test

class SettingsBackupTest {
    private val sample = """
        version=1
        night.start=30
        night.end=420
        night.allow=com.example.clock
        night.block=com.example.browser
        facebook.limit=20
        shabbat.offset=-10
        shabbat.hour=9
        shabbat.minute=0
        shabbat.ring=60
        shabbat.gap=5
        shabbat.angle=STANDARD_8_5
        shabbat.alarm=true
        shabbat.wifi=false
        shabbat.bluetooth=true
        shabbat.locationToggle=true
        shabbat.batterySaver=true
        shabbat.dnd=false
        shabbat.autoSync=true
    """.trimIndent()

    @Test fun roundTripsAndKeepsAllowlist() {
        val backup = SettingsBackup.parse(sample)
        assertEquals(backup, SettingsBackup.read(backup.serialize().byteInputStream()))
        assertEquals(setOf("com.example.clock"), backup.packages("night.allow"))
    }
    @Test fun rejectsBadFilesBeforeApplyingPreferences() {
        val invalid = listOf(sample + "\npermissions=true", sample + "\nfacebook.limit=10",
            sample.replace("limit=20", "limit=21"), sample.replace("version=1", "version=2"),
            sample.replace("com.example.browser", "com.example.clock"), sample.replace("wifi=false", "wifi=no"),
            sample.replace("shabbat.hour=9\n", ""), "x".repeat(33_000))
        invalid.forEach { assertTrue(runCatching { SettingsBackup.read(it.byteInputStream()) }.isFailure) }
    }
}
