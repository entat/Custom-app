package com.example.custom.features.facebook

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

data class FacebookDetectionResult(
    val detected: Boolean,
    val sourceLabel: String = "",
    val packageName: String = ""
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
                val result = inspectWindowRoot(root, ownPackageName, includeMessengerApp)
                if (result.detected) return result
            }
        }

        val activeRoot = service.rootInActiveWindow ?: return FacebookDetectionResult(false)
        return inspectWindowRoot(activeRoot, ownPackageName, includeMessengerApp)
    }

    private fun inspectWindowRoot(
        root: AccessibilityNodeInfo,
        ownPackageName: String,
        includeMessengerApp: Boolean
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

            if (FacebookUrlMatcher.isFacebookPackage(pkg, includeMessengerApp)) {
                val label = if (pkg in FacebookUrlMatcher.messengerPackages) "Messenger" else "אפליקציית Facebook"
                return FacebookDetectionResult(detected = true, sourceLabel = label, packageName = pkg)
            }

            val isBrowser = FacebookUrlMatcher.isKnownBrowserPackage(pkg)
            val isWebApk = FacebookUrlMatcher.isWebApkPackage(pkg)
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
