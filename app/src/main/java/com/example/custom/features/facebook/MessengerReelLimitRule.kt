package com.example.custom.features.facebook

import java.util.Locale

object MessengerReelLimitRule {
    const val RECENT_MESSENGER_LINK_MS = 30_000L
    private val reelPathPattern = Regex("""(?:^|/)(?:reel|reels)(?:/|[?#]|$)""")
    private val reelPlayerIds = setOf(
        "reel_feed",
        "reels_feed",
        "reel_player",
        "reels_player",
        "reel_viewer",
        "reels_viewer",
        "reel_video_player",
        "reel_media_viewer"
    )

    fun enteredFeed(): Int = 1

    fun scrolled(viewedCount: Int): Int =
        (viewedCount + 1).coerceAtMost(100)

    fun shouldBlock(viewedCount: Int): Boolean = viewedCount > 1

    fun shouldEnforceLimit(settingEnabled: Boolean, dailyLimitReached: Boolean): Boolean =
        settingEnabled || dailyLimitReached

    fun shouldInspectWindow(detected: Boolean, isMessengerApp: Boolean, isReelFeed: Boolean): Boolean =
        detected || isMessengerApp && isReelFeed

    fun isAllowedSharedReel(
        isReelFeed: Boolean,
        linkedRecently: Boolean,
        alreadyActive: Boolean
    ): Boolean =
        isReelFeed && (linkedRecently || alreadyActive)

    fun isReelFeedMarker(
        text: String,
        description: String,
        viewId: String,
        isMessengerApp: Boolean
    ): Boolean {
        val normalizedId = viewId.substringAfterLast('/').lowercase(Locale.ROOT)
        val combinedText = "$text $description".lowercase(Locale.ROOT)
        return !isMessengerApp && reelPathPattern.containsMatchIn(combinedText) ||
            reelPlayerIds.any { normalizedId.contains(it) } ||
            listOf("reel viewer", "reels viewer", "reel player", "reels player", "reel feed", "reels feed")
                .any(combinedText::contains)
    }

    fun isSharedReelLinkMarker(text: String, description: String, viewId: String): Boolean {
        val normalizedId = viewId.substringAfterLast('/').lowercase(Locale.ROOT)
        val combinedText = "$text $description".lowercase(Locale.ROOT)
        return reelPathPattern.containsMatchIn(combinedText) ||
            normalizedId.contains("shared_reel") ||
            listOf("shared a reel", "sent you a reel", "sent a reel", "שלח לך ריל", "שלחה לך ריל")
                .any(combinedText::contains)
    }

    fun shouldBlockDailyLimit(
        isLimitReached: Boolean,
        messengerReelLimitEnabled: Boolean,
        messengerSharedReelActive: Boolean
    ): Boolean =
        isLimitReached &&
            !(messengerReelLimitEnabled && messengerSharedReelActive)

    fun isRecentMessengerLink(nowMs: Long, messengerLinkDetectedMs: Long): Boolean =
        messengerLinkDetectedMs > 0L &&
            nowMs >= messengerLinkDetectedMs &&
            nowMs - messengerLinkDetectedMs <= RECENT_MESSENGER_LINK_MS
}
