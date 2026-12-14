package com.example.custom.features.facebook

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

data class FacebookDetectionResult(
    val detected: Boolean,
    val sourceLabel: String = "",
    val packageName: String = "",
    val isBrowser: Boolean = false,
    val browserContentBounds: Rect? = null,
    val isReelFeed: Boolean = false,
    val messengerReelCountHint: Int = 0
)

/**
 * Inspects all interactive windows visible on screen (supporting split-screen, pop-up windows,
 * browsers, Chrome Custom Tabs, PWAs/WebAPKs, and embedded WebViews inside apps such as Messenger,
 * WhatsApp, Telegram, Instagram, Gmail, etc.).
 */
object FacebookWindowDetector {

    private const val MAX_NODES_PER_WINDOW = 180
    private const val MAX_DEPTH = 16

    private data class NodeVisit(
        val node: AccessibilityNodeInfo,
        val insideWebView: Boolean,
        val depth: Int
    )

    fun detectOnScreen(
        service: AccessibilityService,
        ownPackageName: String,
        includeMessengerApp: Boolean
    ): FacebookDetectionResult {
        val windows = runCatching { service.windows }.getOrNull()
        if (!windows.isNullOrEmpty()) {
            for (window in windows) {
                val root = window.root ?: continue
                val result = inspectWindowRoot(root, ownPackageName, includeMessengerApp,
                    allowBrowserBlock = window.isActive || window.isFocused)
                if (MessengerReelLimitRule.shouldInspectWindow(
                        detected = result.detected,
                        isMessengerApp = result.packageName in FacebookUrlMatcher.messengerPackages,
                        isReelFeed = result.isReelFeed
                    )
                ) return result
            }
        }

        val activeRoot = service.rootInActiveWindow ?: return FacebookDetectionResult(false)
        return inspectWindowRoot(activeRoot, ownPackageName, includeMessengerApp)
    }

    private fun inspectBrowser(root: AccessibilityNodeInfo, pkg: String): FacebookDetectionResult {
        val queue = ArrayDeque<NodeVisit>()
        queue.add(NodeVisit(root, false, 0))
        var visited = 0
        var facebookAddress = false
        var addressFocused = false
        var addressBounds: Rect? = null
        var contentBounds: Rect? = null
        try {
            while (queue.isNotEmpty() && visited++ < MAX_NODES_PER_WINDOW) {
                val visit = queue.removeFirst()
                val node = visit.node
                try {
                    if (!node.isVisibleToUser && node !== root) continue
                    val isWebContent = node.className?.toString() == "android.webkit.WebView"
                    if (isWebContent) {
                        val bounds = Rect().also(node::getBoundsInScreen)
                        if (!bounds.isEmpty && (contentBounds == null ||
                            bounds.width().toLong() * bounds.height() >
                            contentBounds.width().toLong() * contentBounds.height())) contentBounds = bounds
                        // Web content can contain links and labels that look like an address bar.
                        continue
                    }
                    val id = node.viewIdResourceName?.substringAfterLast('/')
                    if (FacebookUrlMatcher.isBrowserAddressBar(id)) {
                        addressFocused = addressFocused || node.isFocused
                        if (FacebookUrlMatcher.isFacebookUrlText(node.text?.toString()) ||
                            FacebookUrlMatcher.isFacebookUrlText(node.contentDescription?.toString())) {
                            facebookAddress = true
                            addressBounds = Rect().also(node::getBoundsInScreen)
                        }
                    }
                    if (visit.depth < MAX_DEPTH) {
                        for (i in 0 until node.childCount) {
                            if (visited + queue.size >= MAX_NODES_PER_WINDOW) break
                            val child = node.getChild(i) ?: continue
                            queue.add(NodeVisit(child, false, visit.depth + 1))
                        }
                    }
                } finally {
                    if (node !== root) recycle(node)
                }
            }
        } finally {
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst().node
                if (node !== root) recycle(node)
            }
        }
        if (!facebookAddress || addressFocused) return FacebookDetectionResult(false)
        val bounds = contentBounds?.let { content ->
            addressBounds?.takeUnless(Rect::isEmpty)?.let { bar ->
                BrowserPageBounds.clipToContent(
                    BrowserPageBounds(content.left, content.top, content.right, content.bottom),
                    BrowserPageBounds(bar.left, bar.top, bar.right, bar.bottom)
                )?.let { Rect(it.left, it.top, it.right, it.bottom) }
            }
        }
        return FacebookDetectionResult(true, "Browser ($pkg)", pkg, isBrowser = true,
            browserContentBounds = bounds)
    }

    @Suppress("DEPRECATION")
    private fun recycle(node: AccessibilityNodeInfo) = node.recycle()

    private data class ReelScanResult(
        val isReelFeed: Boolean = false,
        val messengerReelCount: Int = 0
    )

    private fun scanReelNodes(root: AccessibilityNodeInfo): ReelScanResult {
        val queue = ArrayDeque<NodeVisit>()
        val reelMarkers = LinkedHashSet<String>()
        var isReelFeed = false
        var visited = 0
        queue.add(NodeVisit(root, false, 0))

        try {
            while (queue.isNotEmpty() && visited++ < MAX_NODES_PER_WINDOW) {
                val visit = queue.removeFirst()
                val node = visit.node
                try {
                    val text = node.text?.toString().orEmpty()
                    val description = node.contentDescription?.toString().orEmpty()
                    val viewId = node.viewIdResourceName?.lowercase(Locale.ROOT).orEmpty()
                    val combined = "$text $description $viewId".trim()
                    val lower = combined.lowercase(Locale.ROOT)

                    if (viewId.contains("reel") ||
                        lower.contains("/reel") ||
                        lower.contains("/reels") ||
                        lower.contains("reel_") ||
                        lower.matches(Regex("""(?i)^.*\breel\b.*$""")) ||
                        lower.contains("ריל")) {
                        isReelFeed = true
                        val marker = combined
                            .lineSequence()
                            .firstOrNull()
                            .orEmpty()
                            .trim()
                            .take(160)
                        if (marker.isNotBlank()) reelMarkers.add(marker)
                    }

                    if (visit.depth < MAX_DEPTH) {
                        for (i in 0 until node.childCount) {
                            val child = node.getChild(i) ?: continue
                            queue.add(NodeVisit(child, false, visit.depth + 1))
                        }
                    }
                } finally {
                    if (node !== root) recycle(node)
                }
            }
        } finally {
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst().node
                if (node !== root) recycle(node)
            }
        }

        val count = reelMarkers
            .map { it.lowercase(Locale.ROOT).substringBefore("•").trim() }
            .distinct()
            .size
            .coerceAtLeast(if (reelMarkers.isNotEmpty()) 1 else 0)
        return ReelScanResult(isReelFeed, count)
    }

    private fun inspectWindowRoot(
        root: AccessibilityNodeInfo,
        ownPackageName: String,
        includeMessengerApp: Boolean,
        allowBrowserBlock: Boolean = true
    ): FacebookDetectionResult {
        val queue = ArrayDeque<NodeVisit>()
        try {
            val pkg = root.packageName?.toString().orEmpty()
            if (pkg.isEmpty() || pkg == ownPackageName) {
                return FacebookDetectionResult(false)
            }

            if (pkg == "com.android.systemui" || pkg.contains("inputmethod") || pkg.contains("keyboard")) {
                return FacebookDetectionResult(false)
            }

            if (pkg in FacebookUrlMatcher.messengerPackages) {
                val reelScan = scanReelNodes(root)
                return FacebookDetectionResult(
                    detected = includeMessengerApp,
                    sourceLabel = "Messenger",
                    packageName = pkg,
                    isReelFeed = reelScan.isReelFeed,
                    messengerReelCountHint = reelScan.messengerReelCount
                )
            }

            if (FacebookUrlMatcher.isFacebookPackage(pkg, includeMessengerApp)) {
                val label = if (pkg in FacebookUrlMatcher.messengerPackages) "Messenger" else "אפליקציית Facebook"
                val reelScan = scanReelNodes(root)
                return FacebookDetectionResult(
                    detected = true,
                    sourceLabel = label,
                    packageName = pkg,
                    isReelFeed = reelScan.isReelFeed,
                    messengerReelCountHint = reelScan.messengerReelCount
                )
            }

            val isBrowser = FacebookUrlMatcher.isKnownBrowserPackage(pkg)
            val isWebApk = FacebookUrlMatcher.isWebApkPackage(pkg)
            if (isBrowser && !isWebApk) {
                if (!allowBrowserBlock) return FacebookDetectionResult(false)
                return inspectBrowser(root, pkg)
            }
            val collectedWebViewTexts = ArrayList<String>(24)
            var hasWebViewNode = false
            var visited = 0

            queue.add(NodeVisit(root, insideWebView = false, depth = 0))

            while (queue.isNotEmpty() && visited < MAX_NODES_PER_WINDOW) {
                val visit = queue.removeFirst()
                val node = visit.node
                visited++

                try {
                    val className = node.className?.toString().orEmpty()
                    val nowInWebView = visit.insideWebView || className.contains("WebView", ignoreCase = true)
                    if (nowInWebView) hasWebViewNode = true

                    val viewId = node.viewIdResourceName?.lowercase(Locale.ROOT).orEmpty()
                    val text = node.text?.toString()
                    val desc = node.contentDescription?.toString()

                    val isUrlBarNode = viewId.isNotEmpty() &&
                        FacebookUrlMatcher.urlBarIdKeywords.any { keyword -> viewId.contains(keyword) }

                    if (isUrlBarNode || isBrowser || nowInWebView || isWebApk) {
                        if (FacebookUrlMatcher.isFacebookUrlText(text) || FacebookUrlMatcher.isFacebookUrlText(desc)) {
                            val source = when {
                                isWebApk -> "Facebook PWA"
                                isBrowser -> "דפדפן ($pkg)"
                                else -> "דפדפן פנימי ($pkg)"
                            }
                            return FacebookDetectionResult(detected = true, sourceLabel = source, packageName = pkg)
                        }
                    }

                    if (!isBrowser && !nowInWebView && (viewId.contains("url") || viewId.contains("domain") || viewId.contains("subtitle") || viewId.contains("title"))) {
                        if (FacebookUrlMatcher.isFacebookUrlText(text) || FacebookUrlMatcher.isFacebookUrlText(desc)) {
                            return FacebookDetectionResult(
                                detected = true,
                                sourceLabel = "דפדפן פנימי ($pkg)",
                                packageName = pkg
                            )
                        }
                    }

                    if ((nowInWebView || isWebApk) && collectedWebViewTexts.size < 30) {
                        if (!text.isNullOrBlank()) collectedWebViewTexts.add(text)
                        if (!desc.isNullOrBlank()) collectedWebViewTexts.add(desc)
                    }

                    if (visit.depth < MAX_DEPTH && visited + queue.size < MAX_NODES_PER_WINDOW) {
                        val childCount = node.childCount
                        for (i in 0 until childCount) {
                            val child = node.getChild(i) ?: continue
                            queue.add(NodeVisit(child, nowInWebView, visit.depth + 1))
                        }
                    }
                } finally {
                    if (node !== root) {
                        @Suppress("DEPRECATION")
                        node.recycle()
                    }
                }
            }

            if ((hasWebViewNode || isWebApk) && FacebookUrlMatcher.hasStrongFacebookWebViewMarkers(collectedWebViewTexts)) {
                val source = if (isWebApk) "Facebook PWA" else "WebView ($pkg)"
                return FacebookDetectionResult(detected = true, sourceLabel = source, packageName = pkg)
            }

            return FacebookDetectionResult(false)
        } finally {
            while (queue.isNotEmpty()) {
                val remaining = queue.removeFirst().node
                if (remaining !== root) {
                    @Suppress("DEPRECATION")
                    remaining.recycle()
                }
            }
            @Suppress("DEPRECATION")
            root.recycle()
        }
    }
}
