package com.example.custom.features.facebook

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessengerReelLimitRuleTest {

    @Test
    fun `first shared Reel is allowed and first scroll is blocked`() {
        val viewedAfterEntry = MessengerReelLimitRule.enteredFeed()
        assertFalse(MessengerReelLimitRule.shouldBlock(viewedAfterEntry))

        val viewedAfterScroll = MessengerReelLimitRule.scrolled(viewedAfterEntry)
        assertTrue(MessengerReelLimitRule.shouldBlock(viewedAfterScroll))
    }

    @Test
    fun `Messenger link remains usable only during short handoff window`() {
        assertTrue(MessengerReelLimitRule.isRecentMessengerLink(30_000L, 10_000L))
        assertFalse(MessengerReelLimitRule.isRecentMessengerLink(40_001L, 10_000L))
        assertFalse(MessengerReelLimitRule.isRecentMessengerLink(10_000L, 10_001L))
    }

    @Test
    fun `scroll count is capped safely`() {
        assertTrue(MessengerReelLimitRule.scrolled(100) == 100)
    }

    @Test
    fun `daily limit allows one active Reel from Messenger`() {
        assertFalse(
            MessengerReelLimitRule.shouldBlockDailyLimit(
                isLimitReached = true,
                messengerLimitEnabled = true,
                messengerSharedReelActive = true,
                isMessengerApp = false
            )
        )
        assertTrue(
            MessengerReelLimitRule.shouldBlockDailyLimit(
                isLimitReached = true,
                messengerLimitEnabled = true,
                messengerSharedReelActive = false,
                isMessengerApp = false
            )
        )
    }

    @Test
    fun `Messenger stays available after daily limit when shared Reel limit is enabled`() {
        assertFalse(
            MessengerReelLimitRule.shouldBlockDailyLimit(
                isLimitReached = true,
                messengerLimitEnabled = true,
                messengerSharedReelActive = false,
                isMessengerApp = true
            )
        )
        assertTrue(
            MessengerReelLimitRule.shouldBlockDailyLimit(
                isLimitReached = true,
                messengerLimitEnabled = false,
                messengerSharedReelActive = false,
                isMessengerApp = true
            )
        )
    }

    @Test
    fun `active shared Reel remains allowed after handoff window`() {
        assertTrue(
            MessengerReelLimitRule.isAllowedSharedReel(
                isReelFeed = true,
                linkedRecently = false,
                alreadyActive = true,
                isMessengerApp = false
            )
        )
        assertFalse(
            MessengerReelLimitRule.isAllowedSharedReel(
                isReelFeed = true,
                linkedRecently = false,
                alreadyActive = false,
                isMessengerApp = false
            )
        )
        assertFalse(
            MessengerReelLimitRule.isAllowedSharedReel(
                isReelFeed = true,
                linkedRecently = true,
                alreadyActive = false,
                isMessengerApp = true
            )
        )
    }
}
