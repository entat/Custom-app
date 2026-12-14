package com.example.custom.features.facebook

object MessengerReelLimitRule {
    const val RECENT_MESSENGER_LINK_MS = 30_000L

    fun enteredFeed(): Int = 1

    fun scrolled(viewedCount: Int): Int =
        (viewedCount + 1).coerceAtMost(100)

    fun shouldBlock(viewedCount: Int): Boolean = viewedCount > 1

    fun isAllowedSharedReel(
        isReelFeed: Boolean,
        linkedRecently: Boolean,
        alreadyActive: Boolean,
        isMessengerApp: Boolean
    ): Boolean =
        isReelFeed && !isMessengerApp && (linkedRecently || alreadyActive)

    fun shouldBlockDailyLimit(
        isLimitReached: Boolean,
        messengerLimitEnabled: Boolean,
        messengerSharedReelActive: Boolean,
        isMessengerApp: Boolean
    ): Boolean =
        isLimitReached &&
            !(messengerLimitEnabled && (messengerSharedReelActive || isMessengerApp))

    fun isRecentMessengerLink(nowMs: Long, messengerLinkDetectedMs: Long): Boolean =
        messengerLinkDetectedMs > 0L &&
            nowMs >= messengerLinkDetectedMs &&
            nowMs - messengerLinkDetectedMs <= RECENT_MESSENGER_LINK_MS
}
