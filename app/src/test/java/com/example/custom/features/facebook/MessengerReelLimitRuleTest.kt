package com.example.custom.features.facebook

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessengerReelLimitRuleTest {

    @Test
    fun `first shared Reel is allowed and first scroll is blocked`() {
        val viewedAfterEntry = 1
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
    fun `daily limit blocks even an active shared Messenger Reel`() {
        assertTrue(MessengerReelLimitRule.shouldBlockDailyLimit(isLimitReached = true))
        assertFalse(MessengerReelLimitRule.shouldBlockDailyLimit(isLimitReached = false))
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
        assertTrue(
            MessengerReelLimitRule.isSharedReelLinkMarker(
                text = "https://facebook.com/share/r/abc",
                description = "Shared video",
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
    fun `embedded Facebook Reels page is identified by its title and player actions`() {
        val actions = setOf(
            MessengerReelLimitRule.ReelEngagementAction.LIKE,
            MessengerReelLimitRule.ReelEngagementAction.COMMENT,
            MessengerReelLimitRule.ReelEngagementAction.SHARE
        )
        assertTrue(MessengerReelLimitRule.isMessengerReelsTitleMarker("Reels", ""))
        assertTrue(MessengerReelLimitRule.isMessengerReelsTitleMarker("Reels", "Reels"))
        assertTrue(MessengerReelLimitRule.isMessengerReelViewer(true, actions))
        assertFalse(MessengerReelLimitRule.isMessengerReelViewer(true, emptySet()))
        assertFalse(MessengerReelLimitRule.isMessengerReelViewer(false, actions))
        assertTrue(
            MessengerReelLimitRule.messengerReelEngagementAction(
                description = "Like · 866",
                viewId = ""
            ) == MessengerReelLimitRule.ReelEngagementAction.LIKE
        )
        assertTrue(
            MessengerReelLimitRule.messengerReelEngagementAction(
                description = "תגובות · 18",
                viewId = ""
            ) == MessengerReelLimitRule.ReelEngagementAction.COMMENT
        )
        assertTrue(
            MessengerReelLimitRule.messengerReelEngagementAction(
                description = "",
                viewId = "share_button"
            ) == MessengerReelLimitRule.ReelEngagementAction.SHARE
        )
    }

    @Test
    fun `Facebook URL and Reels title identify the Messenger embedded Reels screen`() {
        assertTrue(FacebookUrlMatcher.isFacebookUrlText("facebook.com"))
        assertTrue(MessengerReelLimitRule.isMessengerReelsTitleMarker("Reels", "Reels"))
        assertTrue(MessengerReelLimitRule.isMessengerFacebookReelsPage(true, true))
        assertFalse(MessengerReelLimitRule.isMessengerFacebookReelsPage(false, true))
        assertFalse(MessengerReelLimitRule.isMessengerFacebookReelsPage(true, false))
    }

    @Test
    fun `Messenger custom tab with Facebook host and Reel actions is recognized`() {
        assertTrue(
            MessengerReelLimitRule.isMessengerFacebookReelsPage(
                hasFacebookHost = true,
                hasMessengerTabLabel = true,
                hasReelsTitle = false,
                engagementActionCount = 2
            )
        )
        assertFalse(
            MessengerReelLimitRule.isMessengerFacebookReelsPage(
                hasFacebookHost = true,
                hasMessengerTabLabel = true,
                hasReelsTitle = false,
                engagementActionCount = 1
            )
        )
        assertFalse(
            MessengerReelLimitRule.isMessengerFacebookReelsPage(
                hasFacebookHost = true,
                hasMessengerTabLabel = false,
                hasReelsTitle = false,
                engagementActionCount = 3
            )
        )
    }

    @Test
    fun `only Messenger-labeled custom tabs get the Messenger Reel exception`() {
        assertTrue(MessengerReelLimitRule.isMessengerCustomTabLabel("Messenger", ""))
        assertTrue(MessengerReelLimitRule.isMessengerCustomTabLabel(null, "Messenger"))
        assertFalse(MessengerReelLimitRule.isMessengerCustomTabLabel("Chrome", ""))
        assertFalse(MessengerReelLimitRule.isMessengerCustomTabLabel("Messenger chat", ""))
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
