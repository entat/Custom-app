package com.example.custom.features.shabbat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SolarZmanimCalculatorTest {

    @Test
    fun calculatesWinterSunsetAndTzeitForJerusalem() {
        val tz = TimeZone.getTimeZone("Asia/Jerusalem")
        // Friday, Dec 11, 2026 at 12:00
        val fridayNoon = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.DECEMBER, 11, 12, 0, 0)
        }.timeInMillis

        val window = SolarZmanimCalculator.getCurrentOrNextShabbatWindow(
            nowMillis = fridayNoon,
            latitude = 31.7683,
            longitude = 35.2137,
            timeZone = tz
        )
        assertNotNull(window)
        window!!

        val entryCal = Calendar.getInstance(tz).apply { timeInMillis = window.entryTimeMillis }
        assertEquals(Calendar.FRIDAY, entryCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(16, entryCal.get(Calendar.HOUR_OF_DAY))
        assertTrue(
            "Expected Jerusalem Dec 11 sunset around 16:33-16:43, got 16:${entryCal.get(Calendar.MINUTE)}",
            entryCal.get(Calendar.MINUTE) in 33..43
        )

        val exitCal = Calendar.getInstance(tz).apply { timeInMillis = window.exitTimeMillis }
        assertEquals(Calendar.SATURDAY, exitCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(17, exitCal.get(Calendar.HOUR_OF_DAY))
        assertTrue(
            "Expected Jerusalem Dec 12 tzeit (8.5°) around 17:10-17:24, got 17:${exitCal.get(Calendar.MINUTE)}",
            exitCal.get(Calendar.MINUTE) in 10..24
        )
    }

    @Test
    fun calculatesSummerDstSunsetForJerusalem() {
        val tz = TimeZone.getTimeZone("Asia/Jerusalem")
        // Friday, June 19, 2026 (IDT UTC+3)
        val fridayMorning = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.JUNE, 19, 10, 0, 0)
        }.timeInMillis

        val window = SolarZmanimCalculator.getCurrentOrNextShabbatWindow(
            nowMillis = fridayMorning,
            latitude = 31.7683,
            longitude = 35.2137,
            timeZone = tz
        )!!

        val entryCal = Calendar.getInstance(tz).apply { timeInMillis = window.entryTimeMillis }
        assertEquals(19, entryCal.get(Calendar.HOUR_OF_DAY))
        assertTrue(
            "Expected Jerusalem June 19 sunset around 19:42-19:52, got 19:${entryCal.get(Calendar.MINUTE)}",
            entryCal.get(Calendar.MINUTE) in 42..52
        )
    }

    @Test
    fun calculatesNewYorkWinterSunsetAcrossUtcDayBoundary() {
        val tz = TimeZone.getTimeZone("America/New_York")
        val fridayMorning = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.DECEMBER, 11, 10, 0, 0)
        }.timeInMillis

        val window = SolarZmanimCalculator.getCurrentOrNextShabbatWindow(
            nowMillis = fridayMorning,
            latitude = 40.7128,
            longitude = -74.0060,
            timeZone = tz
        )!!

        val entryCal = Calendar.getInstance(tz).apply { timeInMillis = window.entryTimeMillis }
        assertEquals(Calendar.FRIDAY, entryCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(16, entryCal.get(Calendar.HOUR_OF_DAY))
        assertTrue(
            "Expected NYC Dec 11 sunset around 16:25-16:35, got 16:${entryCal.get(Calendar.MINUTE)}",
            entryCal.get(Calendar.MINUTE) in 25..35
        )
    }

    @Test
    fun schedulesSaturdayAlarmsAt0900And0906AndTracksActiveWindow() {
        val tz = TimeZone.getTimeZone("Asia/Jerusalem")
        val shabbatMorning = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.DECEMBER, 12, 8, 30, 0)
        }.timeInMillis

        val window = SolarZmanimCalculator.getCurrentOrNextShabbatWindow(
            nowMillis = shabbatMorning,
            latitude = 31.7683,
            longitude = 35.2137,
            timeZone = tz
        )!!

        assertTrue(window.contains(shabbatMorning))

        val alarm1 = Calendar.getInstance(tz).apply { timeInMillis = window.firstAlarmMillis }
        assertEquals(Calendar.SATURDAY, alarm1.get(Calendar.DAY_OF_WEEK))
        assertEquals(9, alarm1.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, alarm1.get(Calendar.MINUTE))

        val alarm2 = Calendar.getInstance(tz).apply { timeInMillis = window.secondAlarmMillis }
        assertEquals(Calendar.SATURDAY, alarm2.get(Calendar.DAY_OF_WEEK))
        assertEquals(9, alarm2.get(Calendar.HOUR_OF_DAY))
        assertEquals(6, alarm2.get(Calendar.MINUTE))
    }
}
