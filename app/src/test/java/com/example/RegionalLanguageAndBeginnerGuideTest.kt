package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.data.cloud.RegionalLanguageFlagValues
import com.example.data.cloud.RegionalLanguageFlags
import com.example.domain.RegionalLanguageRegistry
import com.example.domain.RegionalStringKey
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RegionalLanguageAndBeginnerGuideTest {

    @After
    fun tearDown() {
        RegionalLanguageFlags.resetForTest()
        RegionalLanguageRegistry.resetToDefaultForTest()
    }

    @Test
    fun `english is default regionalLanguages defaults false and beginnerGuide defaults true with override`() {
        RegionalLanguageFlags.resetForTest()
        RegionalLanguageRegistry.resetToDefaultForTest()
        assertEquals("en", RegionalLanguageRegistry.DEFAULT_CODE)
        assertEquals("en", RegionalLanguageRegistry.activeLanguageCode.value)
        assertFalse(RegionalLanguageFlags.isRegionalLanguagesEnabled())
        assertTrue(RegionalLanguageFlags.isBeginnerGuideV2Enabled())

        RegionalLanguageFlags.setForTest(
            RegionalLanguageFlagValues(regionalLanguagesEnabled = false, beginnerGuideV2Enabled = false)
        )
        assertFalse(RegionalLanguageFlags.isRegionalLanguagesEnabled())
        assertFalse(RegionalLanguageFlags.isBeginnerGuideV2Enabled())
        RegionalLanguageFlags.resetForTest()

        val prefs = AcademicDepthPrefsStore(ApplicationProvider.getApplicationContext())
        assertEquals("en", prefs.getSelectedLanguageCode())
    }

    @Test
    fun `all 13 indian languages resolve cleanly with english fallback for optional keys`() {
        RegionalLanguageFlags.setForTest(
            RegionalLanguageFlagValues(regionalLanguagesEnabled = true, beginnerGuideV2Enabled = true)
        )
        assertTrue(RegionalLanguageRegistry.supportedLanguages.size == 13)
        assertEquals("en", RegionalLanguageRegistry.supportedLanguages.first().code)

        RegionalLanguageRegistry.supportedLanguages.forEach { lang ->
            assertTrue(lang.nativeLabel.isNotBlank())
            val dashLabel = RegionalLanguageRegistry.resolve(RegionalStringKey.DASHBOARD_HOME, lang.code)
            assertTrue("Missing dashboard label for ${lang.code}", dashLabel.isNotBlank())
            val step1 = RegionalLanguageRegistry.resolve(RegionalStringKey.STEP_1_SCHOOL_TITLE, lang.code)
            assertTrue("Fallback failed for ${lang.code}", step1.isNotBlank())
        }

        // Unknown language code safely falls back to English
        assertEquals("en", RegionalLanguageRegistry.normalizeCode("xx_unknown"))
        assertEquals("Dashboard", RegionalLanguageRegistry.resolve(RegionalStringKey.DASHBOARD_HOME, "xx_unknown"))

        val prefs = AcademicDepthPrefsStore(ApplicationProvider.getApplicationContext())
        prefs.setSelectedLanguageCode("mr")
        assertEquals("mr", prefs.getSelectedLanguageCode())
    }
}
