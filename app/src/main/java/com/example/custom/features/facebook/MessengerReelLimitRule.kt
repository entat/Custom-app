package com.example.custom.features.facebook

import java.util.Locale

object MessengerReelLimitRule {
    enum class ReelEngagementAction {
        LIKE,
        COMMENT,
        SHARE
    }

    const val RECENT_MESSENGER_LINK_MS = 30_000L
    private val reelPathPattern = Regex("""(?:^|/)(?:reel|reels)(?:/|[?#]|$)""")
    private val sharedReelPathPattern = Regex("""(?:^|/)(?:share/r|share/reel)(?:/|[?#]|$)""")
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

    fun scrolled(viewedCount: Int): Int =
        (viewedCount + 1).coerceAtMost(100)

    fun shouldBlock(viewedCount: Int): Boolean = viewedCount > 1

    fun shouldEnforceLimit(settingEnabled: Boolean, dailyLimitReached: Boolean): Boolean =
        settingEnabled || dailyLimitReached

    fun shouldInspectWindow(detected: Boolean, isMessengerApp: Boolean, isReelFeed: Boolean): Boolean =
        detected || (isMessengerApp && isReelFeed)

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
        return (!isMessengerApp && reelPathPattern.containsMatchIn(combinedText)) ||
            reelPlayerIds.any { normalizedId == it || normalizedId.startsWith("${it}_") } ||
            listOf("reel viewer", "reels viewer", "reel player", "reels player")
                .any(combinedText::contains)
    }

    fun isMessengerReelsTitleMarker(text: String, description: String): Boolean {
        val titles = setOf("reels", "facebook reels", "רילס")
        return listOf(text, description).any { it.trim().lowercase(Locale.ROOT) in titles }
    }

    fun isMessengerCustomTabLabel(text: String?, description: String?): Boolean =
        listOf(text, description)
            .filterNotNull()
            .any { it.trim().equals("Messenger", ignoreCase = true) || it.trim() == "מסנגר" }

    fun messengerReelEngagementAction(
        description: String,
        viewId: String
    ): ReelEngagementAction? {
        val marker = "$description $viewId".lowercase(Locale.ROOT)
        return when {
            listOf("like", "liked", "likes", "אהבתי", "לייק")
                .any(marker::contains) -> ReelEngagementAction.LIKE
            listOf("comment", "comments", "תגובה", "תגובות")
                .any(marker::contains) -> ReelEngagementAction.COMMENT
            listOf("share", "shares", "שיתוף", "שתף")
                .any(marker::contains) -> ReelEngagementAction.SHARE
            else -> null
        }
    }

    fun isMessengerReelViewer(
        hasReelsTitle: Boolean,
        engagementActions: Set<ReelEngagementAction>
    ): Boolean =
        hasReelsTitle && engagementActions.size >= 2

    fun isMessengerFacebookReelsPage(
        hasFacebookHost: Boolean,
        hasReelsTitle: Boolean,
        hasMessengerTabLabel: Boolean = false,
        engagementActionCount: Int = 0
    ): Boolean =
        hasFacebookHost &&
            (hasReelsTitle || hasMessengerTabLabel && engagementActionCount >= 2)

    fun isSharedReelLinkMarker(text: String, description: String, viewId: String): Boolean {
        val normalizedId = viewId.substringAfterLast('/').lowercase(Locale.ROOT)
        val combinedText = "$text $description".lowercase(Locale.ROOT)
        return reelPathPattern.containsMatchIn(combinedText) ||
            sharedReelPathPattern.containsMatchIn(combinedText) ||
            normalizedId.contains("shared_reel") ||
            listOf("shared a reel", "sent you a reel", "sent a reel", "שלח לך ריל", "שלחה לך ריל")
                .any(combinedText::contains)
    }

    fun shouldBlockDailyLimit(isLimitReached: Boolean): Boolean = isLimitReached

    fun isRecentMessengerLink(nowMs: Long, messengerLinkDetectedMs: Long): Boolean =
        messengerLinkDetectedMs > 0L &&
            nowMs >= messengerLinkDetectedMs &&
            nowMs - messengerLinkDetectedMs <= RECENT_MESSENGER_LINK_MS
}
