package com.example.custom.features.facebook

internal data class BrowserPageBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    companion object {
        // Never guess if browser navigation is inside the purported page, or at an unknown edge.
        fun clipToContent(page: BrowserPageBounds, address: BrowserPageBounds): BrowserPageBounds? {
            if (page.left >= page.right || page.top >= page.bottom ||
                address.left >= address.right || address.top >= address.bottom ||
                address.right <= page.left || address.left >= page.right
            ) return null
            val clipped = when {
                address.top <= page.top -> page.copy(top = maxOf(address.bottom, page.top))
                address.bottom >= page.bottom -> page.copy(bottom = minOf(address.top, page.bottom))
                else -> return null
            }
            return clipped.takeIf { it.top < it.bottom }
        }
    }
}
