package com.example.custom.core.i18n

import androidx.compose.ui.unit.LayoutDirection
import com.example.custom.core.plugin.FeatureCategory
import com.example.custom.features.shabbat.TzeitAngle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLocalizationTest {

    @Test
    fun languageCodeRoundTripAndLayoutDirections() {
        assertEquals(AppLanguage.HEBREW, AppLanguage.fromCode("he"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromCode("system"))
        assertEquals(AppLanguage.HEBREW, AppLanguage.fromCode("unknown"))

        assertEquals(LayoutDirection.Rtl, LanguageRepository.layoutDirection(AppLanguage.HEBREW))
        assertEquals(LayoutDirection.Ltr, LanguageRepository.layoutDirection(AppLanguage.ENGLISH))
        assertTrue(LanguageRepository.isHebrew(AppLanguage.HEBREW))
        assertFalse(LanguageRepository.isHebrew(AppLanguage.ENGLISH))
    }

    @Test
    fun englishAndHebrewStringsAreDistinctAndComplete() {
        val he = AppStrings.Hebrew
        val en = AppStrings.English

        assertNotEquals(he.settingsTitle, en.settingsTitle)
        assertNotEquals(he.fbTitle, en.fbTitle)
        assertNotEquals(he.nightTitle, en.nightTitle)
        assertNotEquals(he.shabbatTitle, en.shabbatTitle)

        FeatureCategory.entries.forEach { cat ->
            assertTrue(he.categoryTitle(cat).isNotBlank())
            assertTrue(en.categoryTitle(cat).isNotBlank())
        }
        TzeitAngle.entries.forEach { angle ->
            assertTrue(he.tzeitLabel(angle).isNotBlank())
            assertTrue(en.tzeitLabel(angle).isNotBlank())
        }
    }
}
