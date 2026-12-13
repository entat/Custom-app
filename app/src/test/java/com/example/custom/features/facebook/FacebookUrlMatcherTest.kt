package com.example.custom.features.facebook

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FacebookUrlMatcherTest {

    @Test
    fun matchesAllFacebookHostsAndSubdomains() {
        val positiveUrls = listOf(
            "facebook.com",
            "https://www.facebook.com/groups/123",
            "m.facebook.com/watch",
            "mbasic.facebook.com/home.php",
            "touch.facebook.com",
            "web.facebook.com",
            "l.facebook.com/l.php?u=https://example.com",
            "fb.com/somepage",
            "fb.watch/abc123/",
            "fb.me/xyz"
        )
        for (url in positiveUrls) {
            assertTrue("Expected match for $url", FacebookUrlMatcher.isFacebookUrlText(url))
        }
    }

    @Test
    fun ignoresSearchQueriesAndUnrelatedDomains() {
        val negativeUrls = listOf(
            "google.com/search?q=facebook.com",
            "https://www.bing.com/search?q=m.facebook.com",
            "facebook.com.phishing.example.com",
            "myfacebook.com",
            "instagram.com",
            "youtube.com/watch?v=123",
            ""
        )
        for (url in negativeUrls) {
            assertFalse("Expected no match for $url", FacebookUrlMatcher.isFacebookUrlText(url))
        }
    }

    @Test
    fun matchesNativePackagesAndRespectsMessengerToggle() {
        assertTrue(FacebookUrlMatcher.isFacebookPackage("com.facebook.katana", includeMessengerApp = false))
        assertTrue(FacebookUrlMatcher.isFacebookPackage("com.facebook.lite", includeMessengerApp = false))
        assertFalse(FacebookUrlMatcher.isFacebookPackage("com.facebook.orca", includeMessengerApp = false))
        assertTrue(FacebookUrlMatcher.isFacebookPackage("com.facebook.orca", includeMessengerApp = true))
    }

    @Test
    fun detectsWebViewFacebookMarkers() {
        assertTrue(
            FacebookUrlMatcher.hasStrongFacebookWebViewMarkers(
                listOf("Facebook", "Log in to Facebook", "Forgot password?")
            )
        )
        assertTrue(
            FacebookUrlMatcher.hasStrongFacebookWebViewMarkers(
                listOf("פייסבוק", "מה עובר לך בראש?")
            )
        )
        assertFalse(
            FacebookUrlMatcher.hasStrongFacebookWebViewMarkers(
                listOf("Wikipedia", "Article about social media")
            )
        )
    }
}
