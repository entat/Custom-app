package com.example.custom.features.facebook

object MessengerReelLimitRule {
    const val RECENT_MESSENGER_LINK_MS = 30_000L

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
