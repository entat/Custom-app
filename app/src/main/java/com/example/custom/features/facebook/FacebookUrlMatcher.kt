package com.example.custom.features.facebook

import java.util.Locale

/**
 * Pure Kotlin detector for Facebook package names, URLs/hosts, and WebView page signatures.
 * Kept free of Android framework dependencies where possible for exhaustive JVM unit testing.
 */
object FacebookUrlMatcher {

    val nativeFacebookPackages: Set<String> = setOf(
        "com.facebook.katana",       // Facebook
        "com.facebook.lite",         // Facebook Lite
        "com.facebook.pages.app",    // Meta Business Suite
        "com.facebook.adsmanager",   // Meta Ads Manager
        "com.facebook.creatorstudio",
        "com.facebook.work",         // Workplace
        "com.facebook.games"         // Facebook Gaming
    )

    val messengerPackages: Set<String> = setOf(
        "com.facebook.orca",         // Messenger
        "com.facebook.mlite"         // Messenger Lite
    )

    private val facebookHosts: Set<String> = setOf(
        "facebook.com",
        "fb.com",
        "fb.watch",
        "fb.me",
        "fb.gg",
        "facebookcorewwwi.onion"
    )

    private val knownBrowserPackages: Set<String> = setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "org.mozilla.firefox",
        "org.mozilla.firefox_beta",
        "org.mozilla.fenix",
        "org.mozilla.focus",
        "com.sec.android.app.sbrowser",
        "com.sec.android.app.sbrowser.beta",
        "com.microsoft.emmx",
        "com.brave.browser",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.opera.gx",
        "com.duckduckgo.mobile.android",
        "com.vivaldi.browser",
        "com.kiwibrowser.browser",
        "com.mi.globalbrowser",
        "com.android.browser",
        "com.UCMobile.intl",
        "com.yandex.browser",
        "org.torproject.torbrowser",
        "com.ecosia.android",
        "com.naver.whale",
        "com.cloudmosa.puffinFree"
    )

    /**
     * Common resource-id suffixes used by Android browsers and Custom Tabs for the address/URL bar.
     */
    val urlBarIdKeywords: List<String> = listOf(
        "url_bar",
        "url_field",
        "location_bar",
        "address_bar",
        "omnibox",
        "mozac_browser_toolbar_url_view",
        "bro_omnibar",
        "search_box_text",
        "url"
    )

    private val browserAddressBarIds = (urlBarIdKeywords - "url" - "search_box_text").toSet() +
        setOf("url", "location_bar_edit_text", "url_bar_text", "url_bar_title")

    internal fun isBrowserAddressBar(resourceId: String?): Boolean =
        resourceId?.lowercase(Locale.ROOT) in browserAddressBarIds

    private val urlExtractRegex = Regex(
        """(?:https?://)?([a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)+)(?::\d+)?(?:/[^\s]*)?""",
        RegexOption.IGNORE_CASE
    )

    fun isKnownBrowserPackage(packageName: String): Boolean {
        if (packageName in knownBrowserPackages) return true
        val lower = packageName.lowercase(Locale.ROOT)
        return lower.contains("browser") || lower.contains("chrome") || lower.contains("firefox")
    }

    fun isWebApkPackage(packageName: String): Boolean {
        val lower = packageName.lowercase(Locale.ROOT)
        return lower.startsWith("org.chromium.webapk") ||
            lower.contains(".webapk")
    }

    fun isFacebookPackage(packageName: String, includeMessengerApp: Boolean): Boolean {
        if (packageName in nativeFacebookPackages) return true
        if (includeMessengerApp && packageName in messengerPackages) return true
        return false
    }

    /**
     * Checks whether [rawText] (for example from a browser URL bar, Custom Tab subtitle, or WebView)
     * points to a Facebook domain as its primary host (ignoring search queries like google.com?q=facebook).
     */
    fun isFacebookUrlText(rawText: String?): Boolean {
        if (rawText.isNullOrBlank()) return false
        val trimmed = rawText.trim()
        // Ignore overly long paragraph texts in feeds/articles; URL bars & host labels are short
        if (trimmed.length > 512) return false

        // Direct single-token host check (Chrome often hides https:// and shows "m.facebook.com" or "facebook.com/...")
        val candidate = trimmed.substringBefore(' ')
            .substringBefore('\n')
            .trim()
        val match = urlExtractRegex.find(candidate) ?: return false
        val host = match.groupValues.getOrNull(1)?.lowercase(Locale.ROOT) ?: return false
        return isFacebookHost(host)
    }

    fun isFacebookHost(host: String): Boolean {
        val cleanHost = host.lowercase(Locale.ROOT).trimEnd('.')
        return facebookHosts.any { fbHost ->
            cleanHost == fbHost || cleanHost.endsWith(".$fbHost")
        }
    }

    /**
     * Secondary heuristic for WebViews / PWAs where the URL bar may be hidden
     * (e.g., Messenger in-app WebView, Facebook WebAPK, or stripped Custom Tab).
     */
    fun hasStrongFacebookWebViewMarkers(texts: Iterable<String>): Boolean {
        var score = 0
        for (raw in texts) {
            val text = raw.trim()
            if (text.isEmpty() || text.length > 200) continue
            if (isFacebookUrlText(text)) return true
            val lower = text.lowercase(Locale.ROOT)
            when {
                lower == "facebook" || lower == "פייסבוק" -> score += 2
                lower.contains("log in to facebook") || lower.contains("התחבר לפייסבוק") -> score += 3
                lower.contains("see more on facebook") || lower.contains("הצג עוד ב-facebook") -> score += 3
                lower.contains("watch more on facebook") || lower.contains("create new account") && lower.contains("facebook") -> score += 3
                lower.contains("what's on your mind") || lower.contains("מה עובר לך בראש") -> score += 2
                lower.contains("facebook lite") -> score += 2
                lower.contains("meta ©") -> score += 1
            }
            if (score >= 3) return true
        }
        return false
    }
}
