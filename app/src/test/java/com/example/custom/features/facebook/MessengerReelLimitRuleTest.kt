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
    fun `daily limit exception only applies to an active shared Reel`() {
        assertFalse(
            MessengerReelLimitRule.shouldBlockDailyLimit(
                isLimitReached = true,
                messengerReelLimitEnabled = true,
                messengerSharedReelActive = true
            )
        )
        assertTrue(
            MessengerReelLimitRule.shouldBlockDailyLimit(
                isLimitReached = true,
                messengerReelLimitEnabled = true,
                messengerSharedReelActive = false
            )
        )
    }

    @Test
    fun `daily limit turns on Reel restriction even when optional setting is off`() {
        assertTrue(MessengerReelLimitRule.shouldEnforceLimit(false, true))
        assertFalse(MessengerReelLimitRule.shouldEnforceLimit(false, false))
    }

    @Test
    fun `Messenger Reel windows are inspected when app-wide blocking is disabled`() {
        assertTrue(
            MessengerReelLimitRule.shouldInspectWindow(
                detected = false,
                isMessengerApp = true,
                isReelFeed = true
            )
        )
        assertFalse(
            MessengerReelLimitRule.shouldInspectWindow(
                detected = false,
                isMessengerApp = true,
                isReelFeed = false
            )
        )
    }

    @Test
    fun `Reels tab and shared link preview do not count as Messenger Reel feed`() {
        assertFalse(
            MessengerReelLimitRule.isReelFeedMarker(
                text = "Reels",
                description = "Reels",
                viewId = "bottom_navigation_reels",
                isMessengerApp = true
            )
        )
        assertFalse(
            MessengerReelLimitRule.isReelFeedMarker(
                text = "https://facebook.com/reel/abc",
                description = "Shared Reel",
                viewId = "message_preview",
                isMessengerApp = true
            )
        )
        assertTrue(
            MessengerReelLimitRule.isSharedReelLinkMarker(
                text = "https://facebook.com/reel/abc",
                description = "Shared Reel",
                viewId = "message_preview"
            )
        )
    }

    @Test
    fun `Reel viewer markers are detected without matching navigation labels`() {
        assertTrue(
            MessengerReelLimitRule.isReelFeedMarker(
                text = "",
                description = "",
                viewId = "reel_viewer_container",
                isMessengerApp = true
            )
        )
        assertTrue(
            MessengerReelLimitRule.isReelFeedMarker(
                text = "https://facebook.com/reel/abc",
                description = "",
                viewId = "",
                isMessengerApp = false
            )
        )
    }

    @Test
    fun `active shared Reel remains allowed after handoff window`() {
        assertTrue(
            MessengerReelLimitRule.isAllowedSharedReel(
                isReelFeed = true,
                linkedRecently = false,
                alreadyActive = true
            )
        )
        assertFalse(
            MessengerReelLimitRule.isAllowedSharedReel(
                isReelFeed = true,
                linkedRecently = false,
                alreadyActive = false
            )
        )
        assertTrue(
            MessengerReelLimitRule.isAllowedSharedReel(
                isReelFeed = true,
                linkedRecently = true,
                alreadyActive = false
            )
        )
    }
}
