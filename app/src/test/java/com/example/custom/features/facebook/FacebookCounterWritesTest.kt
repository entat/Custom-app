package com.example.custom.features.facebook

import org.junit.Assert.*
import org.junit.Test

class FacebookCounterWritesTest {
    @Test fun repeatedSaturatedTicksHaveNoChangedPreferences() {
        val capped = FacebookUsageSnapshot(usedSecondsToday = 660, lastDetectedSource = "Chrome")
        assertEquals(0, (1..120).count { FacebookUsageRepository.needsCounterWrite(capped, 660, "Chrome") })
        assertTrue(FacebookUsageRepository.needsCounterWrite(capped, 660, "Facebook"))
    }

    @Test fun increasingQuotaAndMidnightStillPersistChangedCounter() {
        val capped = FacebookUsageSnapshot(usedSecondsToday = 660, lastDetectedSource = "Chrome")
        assertTrue(FacebookUsageRepository.needsCounterWrite(capped.copy(dailyLimitMinutes = 15), 661, "Chrome"))
        assertTrue(FacebookUsageRepository.needsCounterWrite(capped.copy(usedSecondsToday = 0), 1, "Chrome"))
    }
}
