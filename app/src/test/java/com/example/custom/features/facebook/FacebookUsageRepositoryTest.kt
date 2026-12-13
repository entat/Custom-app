package com.example.custom.features.facebook

import org.junit.Assert.assertEquals
import org.junit.Test

class FacebookUsageRepositoryTest {

    @Test
    fun `daily limit is selectable only up to twenty minutes`() {
        assertEquals(1, FacebookUsageRepository.coerceDailyLimitMinutes(0))
        assertEquals(10, FacebookUsageRepository.coerceDailyLimitMinutes(10))
        assertEquals(20, FacebookUsageRepository.coerceDailyLimitMinutes(20))
        assertEquals(20, FacebookUsageRepository.coerceDailyLimitMinutes(21))
    }
}
