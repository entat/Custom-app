package com.example.custom.features.facebook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserPageBoundsTest {
    @Test fun leavesTopNavigationUncovered() {
        val page = BrowserPageBounds(0, 80, 400, 800)
        val address = BrowserPageBounds(40, 40, 330, 110)
        assertEquals(page.copy(top = 110), BrowserPageBounds.clipToContent(page, address))
    }

    @Test fun leavesBottomNavigationUncovered() {
        val page = BrowserPageBounds(0, 80, 400, 800)
        val address = BrowserPageBounds(40, 770, 330, 825)
        assertEquals(page.copy(bottom = 770), BrowserPageBounds.clipToContent(page, address))
    }

    @Test fun doesNotCoverUntrustedGeometry() {
        val page = BrowserPageBounds(0, 80, 400, 800)
        assertNull(BrowserPageBounds.clipToContent(page, BrowserPageBounds(40, 200, 330, 270)))
        assertNull(BrowserPageBounds.clipToContent(page, BrowserPageBounds(500, 40, 600, 70)))
        assertNull(BrowserPageBounds.clipToContent(page, BrowserPageBounds(40, 40, 330, 850)))
    }

    @Test fun browserAddressDetectionDoesNotMatchSuggestionsOrLinks() {
        assertTrue(FacebookUrlMatcher.isBrowserAddressBar("url_bar"))
        assertFalse(FacebookUrlMatcher.isBrowserAddressBar("suggestion_url"))
        assertFalse(FacebookUrlMatcher.isBrowserAddressBar("search_box_text"))
    }
}
