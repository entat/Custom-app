package com.example.custom.features.shabbat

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
}
